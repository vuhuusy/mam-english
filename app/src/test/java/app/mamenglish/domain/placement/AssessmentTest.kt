package app.mamenglish.domain.placement

import app.mamenglish.data.account.Level
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssessmentTest {

    @Test
    fun weakSkillBecomesTheFirstFocus() {
        val skills = mapOf(Skill.VOCAB to Level.B1, Skill.GRAMMAR to Level.B2, Skill.LISTENING to Level.A2, Skill.READING to Level.B1)
        val a = Assessor.assess(Level.B1, skills, 2400, listOf("past_perfect"), dailyMinutes = 10, newWordsPerDay = 8)
        assertEquals(Skill.LISTENING, a.focus)
        assertEquals(Skill.GRAMMAR, a.strongest)
        assertEquals(listOf(PhaseKind.FOCUS_SKILL, PhaseKind.GRAMMAR_GAPS, PhaseKind.BUILD_LEVEL, PhaseKind.NEXT_LEVEL), a.roadmap.map { it.kind })
        assertEquals(Level.B2, a.nextLevel)
        // B1 -> B2 is about 200 hours: 40 months at 10 min/day, 20 months at 20 min/day.
        assertEquals(40, a.monthsToNext)
        assertEquals(20, a.monthsToNextAt20)
    }

    @Test
    fun evenProfileHasNoFocusOrStrength() {
        val skills = Skill.entries.associateWith { Level.A2 }
        val a = Assessor.assess(Level.A2, skills, 1500, emptyList(), 20, 15)
        assertNull(a.focus)
        assertNull(a.strongest)
        assertEquals(listOf(PhaseKind.BUILD_LEVEL, PhaseKind.NEXT_LEVEL), a.roadmap.map { it.kind })
    }

    @Test
    fun beginnerStartsWithTheBasics() {
        val a = Assessor.assess(Level.A0, emptyMap(), 0, emptyList(), 5, 5)
        assertEquals(PhaseKind.BASICS, a.roadmap.first().kind)
        assertEquals(Level.A1, a.roadmap.first { it.kind == PhaseKind.BUILD_LEVEL }.level)
        assertTrue(a.roadmap.all { it.weeks >= 1 })
        assertEquals(Level.A2, a.roadmap.last().level)
    }

    @Test
    fun vocabularyStageFollowsTheVocabularyLevel() {
        val skills = mapOf(Skill.VOCAB to Level.A2, Skill.GRAMMAR to Level.B1, Skill.LISTENING to Level.B1, Skill.READING to Level.B1)
        val a = Assessor.assess(Level.B1, skills, 1600, emptyList(), 10, 8)
        assertEquals(Level.A2, a.roadmap.first { it.kind == PhaseKind.BUILD_LEVEL }.level)
    }

    @Test
    fun vocabularyEstimateGrowsWithAbility() {
        val sizes = listOf(-1.0, 0.4, 1.4, 2.4, 3.4, 4.4).map { PlacementEngine.vocabSize(it) }
        assertEquals(sizes, sizes.sorted())
        assertTrue("B1 learner knows a few thousand words: ${sizes[3]}", sizes[3] in 2500..5500)
    }
}
