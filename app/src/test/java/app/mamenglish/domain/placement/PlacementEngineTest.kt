package app.mamenglish.domain.placement

import app.mamenglish.data.account.Level
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PlacementEngineTest {

    private val levels = listOf(Level.A1, Level.A2, Level.B1, Level.B2, Level.C1)
    private val bank = Skill.entries.flatMap { s ->
        levels.flatMap { l -> List(10) { i -> PlacementItem("$s-$l-$i", s, l, "q", null, listOf("a", "b", "c", "d"), 0, topic = "t-$l") } }
    }

    /** A simulated learner who answers correctly up to [trueLevel] and wrongly above it. */
    private fun run(trueLevel: Level, seed: Int = 1): PlacementResult {
        val e = PlacementEngine(bank, random = Random(seed))
        while (true) {
            val item = e.next() ?: break
            e.answer(item, item.level.ordinal <= trueLevel.ordinal)
        }
        return e.result()
    }

    @Test
    fun placesConsistentLearnersAtTheirLevel() {
        listOf(Level.A1, Level.A2, Level.B1, Level.B2, Level.C1).forEach { lv ->
            assertEquals("true level $lv", lv, run(lv).level)
        }
    }

    @Test
    fun beginnerWhoMissesEverythingStopsEarlyAsA0() {
        val e = PlacementEngine(bank, random = Random(3))
        while (true) {
            val item = e.next() ?: break
            e.answer(item, false)
        }
        val r = e.result()
        assertEquals(Level.A0, r.level)
        assertTrue("stopped early, answered ${r.answered}", r.answered < PlacementEngine.DEFAULT_LENGTH)
    }

    @Test
    fun rotatesSkillsAndNeverRepeatsAnItem() {
        val e = PlacementEngine(bank, random = Random(5))
        val seen = mutableListOf<PlacementItem>()
        while (true) {
            val item = e.next() ?: break
            seen += item
            e.answer(item, true)
        }
        assertEquals(seen.size, seen.map { it.id }.toSet().size)
        assertEquals(listOf(Skill.VOCAB, Skill.GRAMMAR, Skill.LISTENING), seen.take(3).map { it.skill })
    }

    @Test
    fun reportsGrammarGapsAtOrBelowTheLevel() {
        // Knows B1 except grammar at A2.
        val e = PlacementEngine(bank, random = Random(9))
        while (true) {
            val item = e.next() ?: break
            val ok = item.level.ordinal <= Level.B1.ordinal && !(item.skill == Skill.GRAMMAR && item.level == Level.A2)
            e.answer(item, ok)
        }
        val r = e.result()
        assertTrue(r.grammarGaps.isEmpty() || r.grammarGaps.all { it == "t-A2" || it == "t-A1" || it == "t-B1" })
        assertEquals(PlacementEngine.DEFAULT_LENGTH, r.answered)
        assertTrue(r.vocabSize > 0)
    }

    @Test
    fun abilityBinsMapToLevels() {
        assertEquals(Level.A0, PlacementEngine.levelOf(-1.0))
        assertEquals(Level.A1, PlacementEngine.levelOf(0.0))
        assertEquals(Level.B1, PlacementEngine.levelOf(2.2))
        assertEquals(Level.C1, PlacementEngine.levelOf(4.9))
    }
}
