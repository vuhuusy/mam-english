package app.mamenglish.data.sync

import android.util.Log
import app.mamenglish.data.account.AccountUser
import app.mamenglish.data.account.LearnerProfile
import app.mamenglish.data.account.Level
import app.mamenglish.data.account.LearningGoal
import app.mamenglish.data.account.ProfileRepository
import app.mamenglish.data.db.CardEntity
import app.mamenglish.data.db.LessonProgressEntity
import app.mamenglish.data.db.PhonemeProgressEntity
import app.mamenglish.data.db.PhonemeSessionEntity
import app.mamenglish.data.db.PhonicsDao
import app.mamenglish.data.db.ReviewLogEntity
import app.mamenglish.data.db.StudyDao
import app.mamenglish.data.vocab.VocabPrefs
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.WriteBatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URLDecoder
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneOffset

/**
 * Mirrors progress to Firestore under `users/{uid}`:
 *
 *  - `users/{uid}`                 profile, saved words, account name/email
 *  - `cards/{wordId}`              FSRS state per vocabulary item
 *  - `lessons/{lessonId}`          best score per course lesson
 *  - `phonemes/{symbol}`           Sounds progress per phoneme
 *  - `reviewDays/{yyyy-MM-dd}`     review history, one document per UTC day (array of entries)
 *  - `drillDays/{yyyy-MM-dd}`      listening-drill sessions, same layout
 *
 * Writes are fire-and-forget: Firestore queues them on disk while offline. [restore] merges the
 * cloud into this device once per account (see [SyncMerge] for the rules).
 */
class CloudSync(
    private val study: StudyDao,
    private val phonics: PhonicsDao,
    private val profile: ProfileRepository,
    private val vocabPrefs: VocabPrefs,
    private val scope: CoroutineScope,
) : SyncSink {

    /** Signed-in account, or null: writes are dropped while nobody is signed in. */
    @Volatile var uid: String? = null

    private fun db() = FirebaseFirestore.getInstance()
    private fun user(uid: String) = db().collection("users").document(uid)

    private fun write(block: (WriteBatch, DocumentReference) -> Unit) {
        val u = uid ?: return
        scope.launch {
            runCatching {
                val batch = db().batch()
                block(batch, user(u))
                batch.commit() // not awaited: completes when online, survives restarts
            }.onFailure { Log.w(TAG, "queueing write failed", it) }
        }
    }

    override fun cardsChanged(cards: List<CardEntity>) = cards.chunked(MAX_BATCH).forEach { chunk ->
        write { b, u -> chunk.forEach { b.set(u.collection(CARDS).document(enc(it.wordId)), it.toMap()) } }
    }

    override fun logsAdded(logs: List<ReviewLogEntity>) = logs.groupBy { day(it.reviewedAt) }.forEach { (d, items) ->
        write { b, u -> b.set(u.collection(REVIEW_DAYS).document(d), mapOf(ITEMS to FieldValue.arrayUnion(*items.map { it.toMap() }.toTypedArray())), SetOptions.merge()) }
    }

    override fun lessonChanged(progress: LessonProgressEntity) =
        write { b, u -> b.set(u.collection(LESSONS).document(enc(progress.lessonId)), progress.toMap()) }

    override fun phonemesChanged(rows: List<PhonemeProgressEntity>) =
        write { b, u -> rows.forEach { b.set(u.collection(PHONEMES).document(enc(it.symbol)), it.toMap()) } }

    override fun drillSessionAdded(session: PhonemeSessionEntity) =
        write { b, u -> b.set(u.collection(DRILL_DAYS).document(day(session.finishedAt)), mapOf(ITEMS to FieldValue.arrayUnion(session.toMap())), SetOptions.merge()) }

    override fun savedWordsChanged(ids: Set<String>) =
        write { b, u -> b.set(u, mapOf(SAVED to ids.toList()), SetOptions.merge()) }

    override fun profileChanged(profile: LearnerProfile) =
        write { b, u -> b.set(u, mapOf(PROFILE to profile.toMap()), SetOptions.merge()) }

    /**
     * Merges cloud and device for [account] in both directions. Reads from the server only: a
     * cache read while offline would look like an empty account and hide existing progress.
     * Returns false when the server can't be reached.
     */
    suspend fun restore(account: AccountUser, since: Long? = null): Boolean {
        val u = user(account.uid)
        val root = runCatching { u.get(Source.SERVER).await() }.getOrElse {
            Log.w(TAG, "restore: server unreachable", it)
            return false
        }
        // Full read the first time on a device; afterwards only what changed since the last pull
        // (minus a day for clock skew), which keeps Firestore reads small for big decks.
        val from = since?.minus(SKEW_MS)
        suspend fun all(name: String) = when {
            from == null -> u.collection(name).get(Source.SERVER).await().documents
            name == REVIEW_DAYS || name == DRILL_DAYS ->
                u.collection(name).whereGreaterThanOrEqualTo(FieldPath.documentId(), day(from)).get(Source.SERVER).await().documents
            else -> u.collection(name).whereGreaterThanOrEqualTo(UPDATED, from).get(Source.SERVER).await().documents
        }

        // Cards
        val remoteCards = all(CARDS).mapNotNull { it.toCard() }.associateBy { it.wordId }
        val cards = SyncMerge.plan(study.allCards().associateBy { it.wordId }, remoteCards, SyncMerge::card).onlyChangedSince(from) { it.lastReviewAt }
        if (cards.toLocal.isNotEmpty()) study.upsertCards(cards.toLocal)

        // Lessons
        val remoteLessons = all(LESSONS).mapNotNull { it.toLesson() }.associateBy { it.lessonId }
        val lessons = SyncMerge.plan(study.allLessonProgress().associateBy { it.lessonId }, remoteLessons, SyncMerge::lesson).onlyChangedSince(from) { it.completedAt }
        if (lessons.toLocal.isNotEmpty()) study.saveLessonProgress(lessons.toLocal)

        // Phonemes
        val remotePhonemes = all(PHONEMES).mapNotNull { it.toPhoneme() }.associateBy { it.symbol }
        val phonemes = SyncMerge.plan(phonics.progress().associateBy { it.symbol }, remotePhonemes, SyncMerge::phoneme).onlyChangedSince(from) { it.lastPracticedAt }
        if (phonemes.toLocal.isNotEmpty()) phonics.upsert(phonemes.toLocal)

        // Histories
        val remoteLogs = all(REVIEW_DAYS).flatMap { d -> d.items().mapNotNull(::logOf) }
        val logs = SyncMerge.union(study.allLogs().filter { from == null || it.reviewedAt >= from }, remoteLogs, SyncMerge::logKey)
        if (logs.toLocal.isNotEmpty()) study.insertLogs(logs.toLocal.map { it.copy(id = 0) })

        val remoteSessions = all(DRILL_DAYS).flatMap { d -> d.items().mapNotNull(::sessionOf) }
        val sessions = SyncMerge.union(phonics.allSessions().filter { from == null || it.finishedAt >= from }, remoteSessions, SyncMerge::sessionKey)
        if (sessions.toLocal.isNotEmpty()) phonics.insertSessions(sessions.toLocal.map { it.copy(id = 0) })

        // Profile and saved words
        @Suppress("UNCHECKED_CAST")
        val remoteProfile = (root.get(PROFILE) as? Map<String, Any?>)?.let(::profileOf)
        val localProfile = profile.current()
        val mergedProfile = SyncMerge.profile(localProfile, remoteProfile)
        if (mergedProfile != localProfile) profile.write(mergedProfile)
        @Suppress("UNCHECKED_CAST")
        val remoteSaved = (root.get(SAVED) as? List<String>).orEmpty().toSet()
        val saved = vocabPrefs.savedNow() + remoteSaved
        vocabPrefs.setSaved(saved)

        // Upload what the cloud lacks. Not awaited: Firestore delivers the queue in the background.
        uid = account.uid
        cardsChanged(cards.toRemote)
        lessons.toRemote.forEach(::lessonChanged)
        phonemes.toRemote.chunked(MAX_BATCH).forEach(::phonemesChanged)
        logsAdded(logs.toRemote)
        sessions.toRemote.forEach(::drillSessionAdded)
        write { b, ref ->
            b.set(ref, buildMap {
                put("name", account.name)
                put("email", account.email)
                put("lastSeenAt", FieldValue.serverTimestamp())
                put(SAVED, saved.toList())
                if (mergedProfile.updatedAt > 0 && mergedProfile != remoteProfile) put(PROFILE, mergedProfile.toMap())
            }, SetOptions.merge())
        }
        Log.i(TAG, "restore: cards ${cards.toLocal.size}↓ ${cards.toRemote.size}↑, logs ${logs.toLocal.size}↓ ${logs.toRemote.size}↑")
        return true
    }

    /** Waits (bounded) for queued writes to reach the server; false if some are still pending. */
    suspend fun flush(timeoutMs: Long = 8_000): Boolean =
        withTimeoutOrNull(timeoutMs) { runCatching { db().waitForPendingWrites().await() }.isSuccess } ?: false

    /** Drops the local Firestore cache so the next account can't read this one's cached documents. */
    suspend fun clearCache() {
        runCatching {
            db().terminate().await()
            db().clearPersistence().await()
        }.onFailure { Log.w(TAG, "clearing cache failed", it) }
    }

    /**
     * In an incremental pull the remote side only holds recent documents, so "missing remotely"
     * means "unchanged", not "never uploaded": only upload local rows that changed in the window.
     */
    private fun <T> SyncMerge.Plan<T>.onlyChangedSince(from: Long?, changedAt: (T) -> Long?): SyncMerge.Plan<T> =
        if (from == null) this else copy(toRemote = toRemote.filter { (changedAt(it) ?: 0) >= from })

    private fun DocumentSnapshot.items(): List<Map<String, Any?>> {
        @Suppress("UNCHECKED_CAST")
        return (get(ITEMS) as? List<Map<String, Any?>>).orEmpty()
    }

    companion object {
        private const val TAG = "CloudSync"
        private const val MAX_BATCH = 400
        private const val CARDS = "cards"
        private const val LESSONS = "lessons"
        private const val PHONEMES = "phonemes"
        private const val REVIEW_DAYS = "reviewDays"
        private const val DRILL_DAYS = "drillDays"
        private const val ITEMS = "items"
        private const val SAVED = "saved"
        private const val PROFILE = "profile"
        private const val UPDATED = "u"
        private const val SKEW_MS = 24 * 3600 * 1000L

        /** Firestore ids can't contain '/'; ids are URL-encoded both ways. */
        fun enc(id: String): String = URLEncoder.encode(id, "UTF-8")
        fun dec(id: String): String = URLDecoder.decode(id, "UTF-8")
        fun day(epochMs: Long): String = Instant.ofEpochMilli(epochMs).atZone(ZoneOffset.UTC).toLocalDate().toString()

        private fun Any?.long(): Long? = (this as? Number)?.toLong()
        private fun Any?.int(): Int? = (this as? Number)?.toInt()
        private fun Any?.double(): Double? = (this as? Number)?.toDouble()

        fun CardEntity.toMap() = mapOf(UPDATED to System.currentTimeMillis(), "p" to phase, "st" to step, "s" to stability, "d" to difficulty, "due" to dueAt, "lr" to lastReviewAt, "r" to reps, "l" to lapses)
        private fun DocumentSnapshot.toCard(): CardEntity? = runCatching {
            CardEntity(dec(id), get("p").int()!!, get("st").int(), get("s").double(), get("d").double(), get("due").long()!!, get("lr").long(), get("r").int() ?: 0, get("l").int() ?: 0)
        }.getOrNull()

        fun LessonProgressEntity.toMap() = mapOf(UPDATED to System.currentTimeMillis(), "at" to completedAt, "best" to bestScorePercent)
        private fun DocumentSnapshot.toLesson(): LessonProgressEntity? = runCatching {
            LessonProgressEntity(dec(id), get("at").long()!!, get("best").int()!!)
        }.getOrNull()

        fun PhonemeProgressEntity.toMap() = mapOf(
            UPDATED to System.currentTimeMillis(), "a" to attempts, "c" to correct, "rb" to recentBits, "rc" to recentCount, "lp" to lastPracticedAt, "m" to masteredAt,
            "p" to phase, "st" to step, "s" to stability, "d" to difficulty, "due" to dueAt, "lr" to lastReviewAt,
        )
        private fun DocumentSnapshot.toPhoneme(): PhonemeProgressEntity? = runCatching {
            PhonemeProgressEntity(
                dec(id), get("a").int()!!, get("c").int()!!, get("rb").int() ?: 0, get("rc").int() ?: 0, get("lp").long(), get("m").long(),
                get("p").int() ?: 0, get("st").int(), get("s").double(), get("d").double(), get("due").long(), get("lr").long(),
            )
        }.getOrNull()

        fun ReviewLogEntity.toMap() = mapOf("w" to wordId, "r" to rating, "x" to exerciseType, "e" to elapsedMs, "t" to reviewedAt)
        fun logOf(m: Map<String, Any?>): ReviewLogEntity? = runCatching {
            ReviewLogEntity(0, m["w"] as String, m["r"].int()!!, m["x"] as String, m["e"].long() ?: 0, m["t"].long()!!)
        }.getOrNull()

        fun PhonemeSessionEntity.toMap() = mapOf("s" to startedAt, "f" to finishedAt, "m" to mode, "n" to total, "c" to correct)
        fun sessionOf(m: Map<String, Any?>): PhonemeSessionEntity? = runCatching {
            PhonemeSessionEntity(0, m["s"].long()!!, m["f"].long()!!, m["m"] as String, m["n"].int()!!, m["c"].int()!!)
        }.getOrNull()

        fun LearnerProfile.toMap() = mapOf(
            "goal" to goal?.name, "minutes" to dailyMinutes, "level" to level?.name, "placedAt" to placementAt,
            "pv" to placementVocab, "pl" to placementListening, "pg" to placementGrammar, "pr" to placementReading,
            "skills" to skillLevels.takeIf { it.isNotEmpty() }?.let(ProfileRepository::encodeSkills), "vs" to vocabSize,
            "gaps" to grammarGaps, "pc" to placementCorrect, "pa" to placementAnswered,
            "change" to lastLevelChange?.let(ProfileRepository::encodeChange), "adapted" to adaptedOnDay, "updatedAt" to updatedAt,
        )
        fun profileOf(m: Map<String, Any?>): LearnerProfile = LearnerProfile(
            goal = (m["goal"] as? String)?.let { g -> LearningGoal.entries.firstOrNull { it.name == g } },
            dailyMinutes = m["minutes"].int() ?: 10,
            level = Level.of(m["level"] as? String),
            placementAt = m["placedAt"].long(),
            placementVocab = m["pv"].int(),
            placementListening = m["pl"].int(),
            placementGrammar = m["pg"].int(),
            placementReading = m["pr"].int(),
            skillLevels = (m["skills"] as? String)?.let(ProfileRepository::decodeSkills).orEmpty(),
            vocabSize = m["vs"].int(),
            grammarGaps = (m["gaps"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
            placementCorrect = m["pc"].int(),
            placementAnswered = m["pa"].int(),
            lastLevelChange = (m["change"] as? String)?.let(ProfileRepository::decodeChange),
            adaptedOnDay = m["adapted"].long(),
            updatedAt = m["updatedAt"].long() ?: 0,
        )

    }
}
