package app.mamenglish.domain.phonics

import app.mamenglish.domain.srs.CardPhase
import app.mamenglish.domain.srs.Rating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import kotlin.random.Random

class IpaTextTest {
    private val symbols = listOf(
        "ɪ", "e", "æ", "ʌ", "ʊ", "ə", "ɚ", "i", "iː", "uː", "ɑː", "ɔː", "ɝː", "eɪ", "aɪ", "ɔɪ", "aʊ", "oʊ",
        "p", "b", "t", "d", "k", "ɡ", "f", "v", "θ", "ð", "s", "z", "ʃ", "ʒ", "h", "tʃ", "dʒ", "m", "n", "ŋ", "l", "r", "j", "w",
    )
    private val vowels = symbols.take(18).toSet()

    @Test
    fun tokenizesLongestMatchAndRespectsBoundaries() {
        assertEquals(listOf("ʃ", "iː", "p"), IpaText.tokens("/ʃiːp/", symbols))
        assertEquals(listOf("t", "iː", "tʃ", "ɚ"), IpaText.tokens("/ˈtiː.tʃɚ/", symbols))
        assertEquals(listOf("h", "æ", "p", "i"), IpaText.tokens("/ˈhæp.i/", symbols))
        // A syllable dot separates t and ʃ, so they are not read as the affricate.
        assertEquals(listOf("n", "ʌ", "t", "ʃ", "e", "l"), IpaText.tokens("/ˈnʌt.ʃel/", symbols))
    }

    @Test
    fun substitutesOnePhoneme() {
        assertEquals("/ʃɪp/", IpaText.substitute("/ʃiːp/", symbols, "iː", "ɪ"))
        assertEquals("/ˈtiː.ʃɚ/", IpaText.substitute("/ˈtiː.tʃɚ/", symbols, "tʃ", "ʃ"))
        assertNull(IpaText.substitute("/ʃiːp/", symbols, "θ", "s"))
    }

    @Test
    fun normalizesWiktionaryNotation() {
        assertEquals("/ˈwɔː.tɚ/", IpaText.normalize("/ˈwɔ.tɚ/"))
        assertEquals("/ˈbɝːd/", IpaText.normalize("/ˈbɝd/"))
        assertEquals("/hɑːt/", IpaText.normalize("/hɑt/"))
        assertEquals("/ˈmeʒ.ɚ/", IpaText.normalize("/ˈmɛʒ.ɚ/"))
        assertEquals("/əˈbaʊt/", IpaText.normalize("/əˈbaʊ̯t/"))
        assertEquals("/ˈtiː.tʃɚ/", IpaText.normalize("/ˈti.t͡ʃɚ/"))
        assertEquals("/ˈhæpi/", IpaText.normalize("/ˈhæpi/"))
        assertEquals("/rɪŋ/", IpaText.normalize("/ɹɪŋ/"))
    }

    @Test
    fun syllabifiesWithMarksAndByMaximalOnset() {
        val marked = IpaText.syllables("/ˈtiː.tʃɚ/", symbols, vowels)
        assertEquals(2, marked.size)
        assertEquals(IpaText.Stress.Primary, marked[0].stress)
        val unmarked = IpaText.syllables("/ˈhæpi/", symbols, vowels)
        assertEquals(listOf(listOf("h", "æ"), listOf("p", "i")), unmarked.map { it.phonemes })
        val cluster = IpaText.syllables("/ɪnˈstruː.mənt/", symbols, vowels)
        assertEquals(listOf("ɪ", "n"), cluster[0].phonemes)
        assertEquals(listOf("s", "t", "r", "uː"), cluster[1].phonemes)
        assertEquals(IpaText.Stress.Primary, IpaText.syllables("/kæt/", symbols, vowels).single().stress)
    }
}

class MasteryTest {
    private val now = Instant.parse("2026-12-19T00:00:00Z")

    private fun answered(results: List<Boolean>): PhonemeRecord =
        results.fold(PhonemeRecord("θ")) { r, ok -> r.record(ok, now) }

    @Test
    fun openingAPageNeverMasters() {
        assertEquals(PhonemeStatus.NotStarted, Mastery.status(null, now))
        assertEquals(PhonemeStatus.NotStarted, Mastery.status(PhonemeRecord("θ"), now))
    }

    @Test
    fun masteryNeedsVolumeAccuracyAndSpacing() {
        val tenRight = answered(List(10) { true })
        assertFalse("still in learning steps", Mastery.meetsMastery(tenRight))
        assertTrue(Mastery.meetsMastery(tenRight.copy(phase = CardPhase.Review)))
        assertFalse(Mastery.meetsMastery(answered(List(5) { true }).copy(phase = CardPhase.Review)))
        val shaky = answered(List(10) { it % 3 != 0 }).copy(phase = CardPhase.Review)
        assertFalse(Mastery.meetsMastery(shaky))
    }

    @Test
    fun weakOrDueSoundsNeedRevision() {
        val weak = answered(listOf(true, false, false, true, false))
        assertEquals(PhonemeStatus.NeedsRevision, Mastery.status(weak, now))
        val mastered = answered(List(10) { true }).copy(masteredAt = now, phase = CardPhase.Review, due = now.plusSeconds(86_400))
        assertEquals(PhonemeStatus.Mastered, Mastery.status(mastered, now))
        assertEquals(PhonemeStatus.NeedsRevision, Mastery.status(mastered.copy(due = now.minusSeconds(60)), now))
        assertEquals(PhonemeStatus.Learning, Mastery.status(answered(listOf(true, true)), now))
    }

    @Test
    fun recentWindowKeepsNewestAnswers() {
        val r = answered(List(25) { true } + List(5) { false })
        assertEquals(Mastery.WINDOW, r.recentCount)
        assertEquals(0.0, r.recentAccuracy(5), 1e-9)
        assertEquals(0.5, r.recentAccuracy(10), 1e-9)
    }

    @Test
    fun sessionRatingFromAccuracy() {
        assertEquals(Rating.Good, Mastery.sessionRating(9, 10))
        assertEquals(Rating.Hard, Mastery.sessionRating(6, 10))
        assertEquals(Rating.Again, Mastery.sessionRating(2, 10))
    }
}

class DrillGeneratorTest {
    private val symbols = listOf("ɪ", "iː", "θ", "s", "t", "ʃ", "p", "k", "n", "ŋ", "f", "ð", "d", "e")
    private val contrasts = listOf(
        DrillContrast("i", "ɪ", "iː", listOf(
            DrillWord("ship", "/ʃɪp/") to DrillWord("sheep", "/ʃiːp/"),
            DrillWord("sit", "/sɪt/") to DrillWord("seat", "/siːt/"),
            DrillWord("fit", "/fɪt/") to DrillWord("feet", "/fiːt/"),
            DrillWord("hit", "/hɪt/") to DrillWord("heat", "/hiːt/"),
        ), 2),
        DrillContrast("th", "θ", "s", listOf(
            DrillWord("think", "/θɪŋk/") to DrillWord("sink", "/sɪŋk/"),
            DrillWord("thing", "/θɪŋ/") to DrillWord("sing", "/sɪŋ/"),
            DrillWord("path", "/pæθ/") to DrillWord("pass", "/pæs/"),
            DrillWord("thick", "/θɪk/") to DrillWord("sick", "/sɪk/"),
        ), 3),
    )
    private val examples = mapOf(
        "θ" to listOf(DrillWord("three", "/θriː/"), DrillWord("bath", "/bæθ/"), DrillWord("think", "/θɪŋk/")),
        "s" to listOf(DrillWord("sun", "/sʌn/"), DrillWord("bus", "/bʌs/"), DrillWord("class", "/klæs/")),
        "t" to listOf(DrillWord("ten", "/ten/"), DrillWord("time", "/taɪm/")),
        "f" to listOf(DrillWord("fish", "/fɪʃ/"), DrillWord("five", "/faɪv/")),
        "ɪ" to listOf(DrillWord("sit", "/sɪt/"), DrillWord("big", "/bɪɡ/")),
        "iː" to listOf(DrillWord("see", "/siː/"), DrillWord("eat", "/iːt/")),
    )
    private val confusable = mapOf("θ" to listOf("s", "t", "f"), "s" to listOf("ʃ", "θ"), "ɪ" to listOf("iː", "e"), "iː" to listOf("ɪ"))

    private fun gen(seed: Int) = DrillGenerator(contrasts, examples, symbols, confusable, Random(seed))

    @Test
    fun everyQuestionHasExactlyOneCorrectOption() {
        repeat(30) { seed ->
            gen(seed).session(12).forEach { q ->
                assertEquals(q.type.name, 1, q.options.count { it.id == q.answerId })
                assertEquals(q.options.size, q.options.map { it.id }.distinct().size)
            }
        }
    }

    @Test
    fun sessionIsOrderedByDifficultyAndCoversTypes() {
        val s = gen(1).session(12)
        assertEquals(12, s.size)
        assertEquals(s.map { it.type.ordinal }.sorted(), s.map { it.type.ordinal })
        assertTrue(s.map { it.type }.toSet().size >= 5)
    }

    @Test
    fun targetSoundDistractorsLackTheSound() {
        repeat(30) { seed ->
            gen(seed).session(12).filter { it.type == DrillType.TargetSound }.forEach { q ->
                val bySound = q.options.filter { o ->
                    val ipa = (examples.values.flatten()).first { it.word == o.id }.ipa
                    q.target in IpaText.tokens(ipa, symbols)
                }
                assertEquals(listOf(q.answerId), bySound.map { it.id })
            }
        }
    }

    @Test
    fun focusPrefersThatSound() {
        val s = gen(3).session(10, focus = setOf("θ"))
        assertTrue(s.count { it.target == "θ" } >= s.size / 2)
    }

    @Test
    fun wordToIpaHasTheRightTranscription() {
        repeat(20) { seed ->
            gen(seed).session(12, types = listOf(DrillType.WordToIpa)).forEach { q ->
                assertNotNull(q.answerWord)
                assertEquals(q.answerWord!!.ipa, q.answerId)
            }
        }
    }
}
