package app.mamenglish.data.sync

import app.mamenglish.data.account.LearnerProfile
import app.mamenglish.data.db.CardEntity
import app.mamenglish.data.db.LessonProgressEntity
import app.mamenglish.data.db.PhonemeProgressEntity
import app.mamenglish.data.db.PhonemeSessionEntity
import app.mamenglish.data.db.ReviewLogEntity

/**
 * Conflict rules for merging this device with the cloud. Progress only moves forward, so for each
 * record the copy reflecting more practice wins; histories are unions. Pure, unit-tested.
 */
object SyncMerge {

    /** The card reviewed more recently wins; ties go to the one with more reviews. */
    fun card(local: CardEntity?, remote: CardEntity?): CardEntity? = when {
        local == null -> remote
        remote == null -> local
        else -> maxOf(local, remote, compareBy<CardEntity>({ it.lastReviewAt ?: 0 }, { it.reps }, { it.dueAt }))
    }

    /** Best score ever, first completion time. */
    fun lesson(local: LessonProgressEntity?, remote: LessonProgressEntity?): LessonProgressEntity? = when {
        local == null -> remote
        remote == null -> local
        else -> LessonProgressEntity(local.lessonId, minOf(local.completedAt, remote.completedAt), maxOf(local.bestScorePercent, remote.bestScorePercent))
    }

    fun phoneme(local: PhonemeProgressEntity?, remote: PhonemeProgressEntity?): PhonemeProgressEntity? = when {
        local == null -> remote
        remote == null -> local
        else -> maxOf(local, remote, compareBy<PhonemeProgressEntity>({ it.lastPracticedAt ?: 0 }, { it.attempts }))
    }

    /** The more recently changed profile wins as a whole (it is edited in one place at a time). */
    fun profile(local: LearnerProfile, remote: LearnerProfile?): LearnerProfile =
        if (remote != null && remote.updatedAt > local.updatedAt) remote else local

    fun logKey(l: ReviewLogEntity) = "${l.wordId}|${l.reviewedAt}|${l.exerciseType}|${l.rating}"
    fun sessionKey(s: PhonemeSessionEntity) = "${s.finishedAt}|${s.mode}|${s.total}"

    /** For keyed records: which merged rows must be written locally and which uploaded. */
    data class Plan<T>(val toLocal: List<T>, val toRemote: List<T>)

    fun <T> plan(local: Map<String, T>, remote: Map<String, T>, merge: (T?, T?) -> T?): Plan<T> {
        val toLocal = ArrayList<T>()
        val toRemote = ArrayList<T>()
        for (key in local.keys + remote.keys) {
            val l = local[key]
            val r = remote[key]
            val m = merge(l, r) ?: continue
            if (m != l) toLocal += m
            if (m != r) toRemote += m
        }
        return Plan(toLocal, toRemote)
    }

    /** Append-only histories: each side receives what it lacks. */
    fun <T> union(local: List<T>, remote: List<T>, key: (T) -> String): Plan<T> {
        val lk = local.mapTo(HashSet(), key)
        val rk = remote.mapTo(HashSet(), key)
        return Plan(
            toLocal = remote.filter { key(it) !in lk }.distinctBy(key),
            toRemote = local.filter { key(it) !in rk }.distinctBy(key),
        )
    }
}
