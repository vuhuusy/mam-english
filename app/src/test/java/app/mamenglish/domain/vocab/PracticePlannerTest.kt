package app.mamenglish.domain.vocab

import app.mamenglish.data.vocab.VocabExtras
import app.mamenglish.domain.srs.Rating
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class PracticePlannerTest {
    private fun word(text: String, mean: String) = PracticeWord(
        id = "v:w:$text", text = text, meaningVi = mean,
        exampleEn = "I need to $text it now.", exampleVi = "…",
        neighbours = listOf("alpha" to "a", "beta" to "b", "gamma" to "c", "delta" to "d"),
        confusable = listOf(Blank("We ___ a decision.", "made", listOf("made", "did"), "…", "make a decision")),
        wordForm = emptyList(),
        sentences = emptyList(),
    )

    @Test
    fun everyWordStartsWithRecallAndWordsInterleave() {
        val words = listOf(word("make", "làm"), word("take", "lấy"), word("keep", "giữ"))
        repeat(20) { seed ->
            val tasks = PracticePlanner(Random(seed)).plan(words)
            words.forEach { w -> assertEquals(VocabActivity.Recall, tasks.first { it.wordId == w.id }.activity) }
            tasks.zipWithNext().forEach { (a, b) -> assertNotEquals("adjacent tasks for the same word", a.wordId, b.wordId) }
            assertEquals(VocabActivity.Sentence, tasks.last().activity)
            tasks.filter { it.options.isNotEmpty() }.forEach { assertTrue(it.answer in it.options) }
        }
    }

    @Test
    fun curatedMistakeItemsComeFirst() {
        val tasks = PracticePlanner(Random(1)).plan(listOf(word("make", "làm")), perWord = 1, sentenceTask = false)
        assertEquals(listOf(VocabActivity.Recall, VocabActivity.Context), tasks.map { it.activity })
        assertEquals("make a decision", tasks[1].explanation)
    }

    @Test
    fun blanksInflectedForms() {
        assertEquals("She ___ late." to "decided", PracticePlanner.blankOut("She decided late.", "decide"))
        assertEquals("___ books." to "Books", PracticePlanner.blankOut("Books books.", "book"))
        assertNull(PracticePlanner.blankOut("No match here.", "decide"))
    }

    @Test
    fun weakestResultIsTheSessionRating() {
        assertEquals(Rating.Again, PracticePlanner.sessionRating(listOf(Rating.Good, Rating.Again, Rating.Easy)))
        assertEquals(Rating.Hard, PracticePlanner.sessionRating(listOf(Rating.Good, Rating.Hard)))
    }

    @Test
    fun sentenceChecksAreBasic() {
        assertTrue(PracticePlanner.checkSentence("I decided to stay home.", "decide").isEmpty())
        val issues = PracticePlanner.checkSentence("go home", "decide")
        assertTrue(SentenceIssue.MissingWord in issues && SentenceIssue.TooShort in issues && SentenceIssue.Capital in issues)
    }

    @Test
    fun extrasAssetParsesAndExercisesAreConsistent() {
        val extras = Json { ignoreUnknownKeys = true }
            .decodeFromString(VocabExtras.serializer(), File("src/main/assets/vocab/extras.json").readText())
        assertTrue(extras.collocations.size >= 30)
        (extras.families.flatMap { it.exercises } + extras.confusables.flatMap { it.exercises }).forEach { e ->
            assertEquals(e.sentence, 1, e.sentence.split("___").size - 1)
            assertTrue(e.sentence, e.answer in e.options)
        }
    }
}
