package app.mamenglish.domain.path

import app.mamenglish.data.account.Level
import org.junit.Assert.assertEquals
import org.junit.Test

class AdaptiveRulesTest {
    private val day = 24 * 3600 * 1000L
    private val now = 100 * day
    private fun reviews(n: Int, good: Int, level: String = "B1", at: Long = now - day) =
        List(n) { LevelledReview(level, it < good, at) }

    @Test
    fun movesUpAfterSustainedSuccessAtLevel() {
        assertEquals(Level.B2, AdaptiveRules.decide(Level.B1, reviews(50, 47), now, null))
    }

    @Test
    fun needsEnoughEvidence() {
        assertEquals(Level.B1, AdaptiveRules.decide(Level.B1, reviews(20, 20), now, null))
    }

    @Test
    fun easyWorkBelowLevelDoesNotCountTowardsMovingUp() {
        assertEquals(Level.B1, AdaptiveRules.decide(Level.B1, reviews(60, 60, level = "A2"), now, null))
    }

    @Test
    fun movesDownWhenPracticeIsMostlyWrong() {
        assertEquals(Level.A2, AdaptiveRules.decide(Level.B1, reviews(50, 20), now, null))
    }

    @Test
    fun ignoresOldReviewsAndRespectsCooldown() {
        assertEquals(Level.B1, AdaptiveRules.decide(Level.B1, reviews(50, 50, at = now - 30 * day), now, null))
        assertEquals(Level.B1, AdaptiveRules.decide(Level.B1, reviews(50, 50), now, lastChangeAt = now - 2 * day))
    }
}
