package app.mamenglish.data.content

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Parses the bundled assets with the production models, so schema drift fails CI, not the app. */
class ContentAssetsTest {
    private val json = Json { ignoreUnknownKeys = true }
    private fun asset(name: String) = File("src/main/assets/content/$name").readText()

    @Test
    fun curriculumParsesAndIsConsistent() {
        val c = json.decodeFromString(Curriculum.serializer(), asset("curriculum.json"))
        val ids = c.words.map { it.id }.toSet()
        assertEquals(c.words.size, ids.size)
        val lessonWordIds = c.units.flatMap { u -> u.lessons.flatMap { it.wordIds } }
        assertTrue(lessonWordIds.all { it in ids })
        assertEquals(ids, lessonWordIds.toSet())
        assertTrue(c.units.flatMap { it.lessons }.all { it.wordIds.size >= 4 }) // needs 4 options per MCQ
    }

    @Test
    fun ipaChartParses() {
        val chart = json.decodeFromString(IpaChart.serializer(), asset("ipa.json"))
        assertTrue(chart.phonemes.size >= 40)
        assertTrue(chart.minimalPairs.isNotEmpty())
        assertTrue(chart.phonemes.all { it.examples.isNotEmpty() })
    }

    @Test
    fun everyPhonemeHasLessonAndDiagram() {
        val chart = json.decodeFromString(IpaChart.serializer(), asset("ipa.json"))
        val diagrams = json.decodeFromString(DiagramSet.serializer(), asset("ipa_diagrams.json"))
        for (p in chart.phonemes) {
            val lesson = requireNotNull(p.lesson) { "no lesson for /${p.symbol}/" }
            assertTrue("/${p.symbol}/ examples", lesson.examples.size in 5..10)
            assertTrue("/${p.symbol}/ steps", lesson.art.steps.size >= 2)
            lesson.examples.forEach { e -> assertTrue("${e.word} highlight", e.from in 0 until e.to && e.to <= e.word.length) }
            val d = requireNotNull(diagrams.phonemes[p.symbol]) { "no diagram for /${p.symbol}/" }
            assertTrue(d.side.isNotEmpty() && d.front.isNotEmpty())
            // Voicing in the diagram must agree with the lesson's classification.
            lesson.cls.voiced?.let { assertEquals("/${p.symbol}/ voicing", it, d.voiced) }
            assertEquals("/${p.symbol}/ nasal", lesson.cls.manner == "nasal", d.nasal)
        }
        assertTrue(chart.contrasts.size >= 8)
        val vowels = chart.phonemes.filter { it.isVowel }.map { it.symbol }.toSet()
        assertEquals(vowels, diagrams.vowelChart.keys)
    }
}
