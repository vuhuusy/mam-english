package app.mamenglish.data.account

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Why the learner is studying; decides which topics the personalised path favours. */
enum class LearningGoal { COMMUNICATION, IELTS, WORK, TRAVEL }

/**
 * CEFR level used for the path. A0 = true beginner (below A1); placement never assigns above C1
 * because the test has no C2 items.
 */
enum class Level {
    A0, A1, A2, B1, B2, C1;

    val cefr: String get() = if (this == A0) "A1" else name
    fun up() = entries.getOrElse(ordinal + 1) { this }
    fun down() = entries.getOrElse(ordinal - 1) { this }

    companion object {
        fun of(s: String?) = entries.firstOrNull { it.name == s }
    }
}

/** One automatic level change, so Home can explain it once. */
data class LevelChange(val from: Level, val to: Level, val at: Long)

data class LearnerProfile(
    val goal: LearningGoal? = null,
    /** Minutes per day the learner chose: 5, 10, 15 or 20. */
    val dailyMinutes: Int = 10,
    /** Level from the placement test, then adjusted automatically by results. */
    val level: Level? = null,
    val placementAt: Long? = null,
    /** Placement score per skill (0..100), for the result screen and a later re-test. */
    val placementVocab: Int? = null,
    val placementListening: Int? = null,
    val placementGrammar: Int? = null,
    val placementReading: Int? = null,
    /** Level per skill from the placement test, keyed by skill name (VOCAB, GRAMMAR, LISTENING, READING). */
    val skillLevels: Map<String, Level> = emptyMap(),
    /** Estimated words known at placement. */
    val vocabSize: Int? = null,
    /** Grammar topics missed at or below the learner's level. */
    val grammarGaps: List<String> = emptyList(),
    val placementCorrect: Int? = null,
    val placementAnswered: Int? = null,
    val lastLevelChange: LevelChange? = null,
    /** Last day (epoch day) the adaptive rules ran, so they run at most once a day. */
    val adaptedOnDay: Long? = null,
    val updatedAt: Long = 0,
) {
    val onboarded: Boolean get() = goal != null && level != null

    /** New words introduced per session for the chosen time budget. */
    val newPerSession: Int get() = when {
        dailyMinutes <= 5 -> 5
        dailyMinutes <= 10 -> 8
        dailyMinutes <= 15 -> 10
        else -> 15
    }

    /** Practice items per day that roughly fill the time budget (~15 s per item). */
    val dailyTarget: Int get() = dailyMinutes * 4
}

/**
 * The signed-in learner's profile, kept in its own DataStore so sign-out can wipe it without
 * touching device preferences (theme, sounds). Mirrored to Firestore by [app.mamenglish.data.sync.CloudSync].
 */
class ProfileRepository(
    private val store: DataStore<Preferences>,
    private val sync: () -> app.mamenglish.data.sync.SyncSink = { app.mamenglish.data.sync.NoSync },
) {

    val profile: Flow<LearnerProfile> = store.data.map { p ->
        LearnerProfile(
            goal = p[GOAL]?.let { g -> LearningGoal.entries.firstOrNull { it.name == g } },
            dailyMinutes = p[MINUTES] ?: 10,
            level = Level.of(p[LEVEL]),
            placementAt = p[PLACED_AT],
            placementVocab = p[P_VOCAB],
            placementListening = p[P_LISTEN],
            placementGrammar = p[P_GRAMMAR],
            placementReading = p[P_READING],
            skillLevels = p[SKILLS]?.let(::decodeSkills).orEmpty(),
            vocabSize = p[VOCAB_SIZE],
            grammarGaps = p[GAPS]?.split(',')?.filter { it.isNotBlank() }.orEmpty(),
            placementCorrect = p[P_CORRECT],
            placementAnswered = p[P_ANSWERED],
            lastLevelChange = p[CHANGE]?.let(::decodeChange),
            adaptedOnDay = p[ADAPTED],
            updatedAt = p[UPDATED] ?: 0,
        )
    }

    /** Account the local data belongs to; a different account signing in starts from a clean slate. */
    val lastUid: Flow<String?> = store.data.map { it[LAST_UID] }

    suspend fun current(): LearnerProfile = profile.first()

    /** Account whose cloud data has been merged into this device at least once. */
    val restoredUid: Flow<String?> = store.data.map { it[RESTORED_UID] }

    /** When this device last pulled changes from the cloud. */
    val lastPullAt: Flow<Long?> = store.data.map { it[LAST_PULL] }

    suspend fun setLastPullAt(at: Long) = store.edit { it[LAST_PULL] = at }
    suspend fun setLastUid(uid: String) = store.edit { it[LAST_UID] = uid }
    suspend fun setRestoredUid(uid: String) = store.edit { it[RESTORED_UID] = uid }

    /** Changes the profile locally and mirrors it to the cloud. */
    suspend fun update(now: Long, change: (LearnerProfile) -> LearnerProfile): LearnerProfile {
        val next = change(current()).copy(updatedAt = now)
        write(next)
        sync().profileChanged(next)
        return next
    }

    /** Replaces the profile wholesale (used when the cloud copy is newer). */
    suspend fun write(p: LearnerProfile) = store.edit { e ->
        e.putOrRemove(GOAL, p.goal?.name)
        e[MINUTES] = p.dailyMinutes
        e.putOrRemove(LEVEL, p.level?.name)
        e.putOrRemove(PLACED_AT, p.placementAt)
        e.putOrRemove(P_VOCAB, p.placementVocab)
        e.putOrRemove(P_LISTEN, p.placementListening)
        e.putOrRemove(P_GRAMMAR, p.placementGrammar)
        e.putOrRemove(P_READING, p.placementReading)
        e.putOrRemove(SKILLS, p.skillLevels.takeIf { it.isNotEmpty() }?.let(::encodeSkills))
        e.putOrRemove(VOCAB_SIZE, p.vocabSize)
        e.putOrRemove(GAPS, p.grammarGaps.takeIf { it.isNotEmpty() }?.joinToString(","))
        e.putOrRemove(P_CORRECT, p.placementCorrect)
        e.putOrRemove(P_ANSWERED, p.placementAnswered)
        e.putOrRemove(CHANGE, p.lastLevelChange?.let(::encodeChange))
        e.putOrRemove(ADAPTED, p.adaptedOnDay)
        e[UPDATED] = p.updatedAt
    }

    /** Wipes the learner's profile (keeps nothing, including the last account id). */
    suspend fun clear() = store.edit { it.clear() }

    private fun <T> androidx.datastore.preferences.core.MutablePreferences.putOrRemove(key: Preferences.Key<T>, v: T?) {
        if (v == null) remove(key) else this[key] = v
    }

    companion object {
        private val GOAL = stringPreferencesKey("goal")
        private val MINUTES = intPreferencesKey("daily_minutes")
        private val LEVEL = stringPreferencesKey("level")
        private val PLACED_AT = longPreferencesKey("placement_at")
        private val P_VOCAB = intPreferencesKey("placement_vocab")
        private val P_LISTEN = intPreferencesKey("placement_listening")
        private val P_GRAMMAR = intPreferencesKey("placement_grammar")
        private val P_READING = intPreferencesKey("placement_reading")
        private val SKILLS = stringPreferencesKey("skill_levels")
        private val VOCAB_SIZE = intPreferencesKey("vocab_size")
        private val GAPS = stringPreferencesKey("grammar_gaps")
        private val P_CORRECT = intPreferencesKey("placement_correct")
        private val P_ANSWERED = intPreferencesKey("placement_answered")
        private val CHANGE = stringPreferencesKey("last_level_change")
        private val ADAPTED = longPreferencesKey("adapted_on_day")
        private val UPDATED = longPreferencesKey("updated_at")
        private val LAST_UID = stringPreferencesKey("last_uid")
        private val RESTORED_UID = stringPreferencesKey("restored_uid")
        private val LAST_PULL = longPreferencesKey("last_pull_at")

        fun encodeSkills(m: Map<String, Level>) = m.entries.joinToString(",") { "${it.key}=${it.value.name}" }
        fun decodeSkills(s: String): Map<String, Level> = s.split(',').mapNotNull { part ->
            val (k, v) = part.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
            Level.of(v)?.let { k to it }
        }.toMap()

        fun encodeChange(c: LevelChange) = "${c.from.name}>${c.to.name}@${c.at}"
        fun decodeChange(s: String): LevelChange? = runCatching {
            val (levels, at) = s.split('@')
            val (from, to) = levels.split('>')
            LevelChange(Level.valueOf(from), Level.valueOf(to), at.toLong())
        }.getOrNull()
    }
}
