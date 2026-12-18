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
}
