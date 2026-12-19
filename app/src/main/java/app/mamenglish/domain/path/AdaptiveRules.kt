package app.mamenglish.domain.path

import app.mamenglish.data.account.Level

/** A review answer with the CEFR level of its word ("A1" for course words). */
data class LevelledReview(val level: String, val good: Boolean, val at: Long)

/**
 * Moves the learner's level with their results: consistently easy work at their level moves them
 * up, consistently hard work moves them down. Changes need enough evidence (40 answers in two
 * weeks) and at least a week between them, so one good or bad day changes nothing.
 */
object AdaptiveRules {
    const val MIN_EVIDENCE = 40
    const val UP_ACCURACY = 0.9
    const val DOWN_ACCURACY = 0.6
    private const val WINDOW_MS = 14L * 24 * 3600 * 1000
    private const val COOLDOWN_MS = 7L * 24 * 3600 * 1000

    fun decide(level: Level, reviews: List<LevelledReview>, now: Long, lastChangeAt: Long?): Level {
        if (lastChangeAt != null && now - lastChangeAt < COOLDOWN_MS) return level
        val recent = reviews.filter { now - it.at <= WINDOW_MS }
        // Evidence for moving up: work at or above the current level.
        val atLevel = recent.filter { cefrIndex(it.level) >= cefrIndex(level.cefr) }
        if (atLevel.size >= MIN_EVIDENCE && atLevel.count { it.good }.toDouble() / atLevel.size >= UP_ACCURACY && level != Level.C1) {
            return level.up()
        }
        // Evidence for moving down: the learner's everyday practice.
        if (recent.size >= MIN_EVIDENCE && recent.count { it.good }.toDouble() / recent.size < DOWN_ACCURACY && level != Level.A0) {
            return level.down()
        }
        return level
    }

    private fun cefrIndex(s: String) = listOf("A1", "A2", "B1", "B2", "C1", "C2").indexOf(s).coerceAtLeast(0)
}
