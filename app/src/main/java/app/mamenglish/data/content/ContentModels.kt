package app.mamenglish.data.content

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Language used for explanations; the target language is always English. */
enum class ExplainLang { VI, EN }

@Serializable
data class Bilingual(val vi: String, val en: String) {
    fun pick(lang: ExplainLang): String = if (lang == ExplainLang.VI) vi else en
}

@Serializable
data class Example(val en: String, val vi: String)

@Serializable
data class Curriculum(
    val version: Int,
    val units: List<CourseUnit>,
    val words: List<Word>,
)

@Serializable
data class CourseUnit(
    val id: String,
    val title: Bilingual,
    val description: Bilingual,
    val emoji: String,
    val lessons: List<Lesson>,
)

@Serializable
data class Lesson(
    val id: String,
    val title: Bilingual,
    val wordIds: List<String>,
    val pattern: SentencePattern? = null,
)

/** A reusable sentence frame ("My name is ___.") so beginners can produce sentences on day one. */
@Serializable
data class SentencePattern(
    val structure: String,
    val explanation: Bilingual,
    val examples: List<Example>,
)

@Serializable
data class Word(
    val id: String,
    val text: String,
    /** General American IPA, broad transcription. */
    val ipa: String,
    @SerialName("pos") val partOfSpeech: String,
    val meaning: Bilingual,
    val example: Example,
    val topic: String,
    /** word | phrase | phrasal | idiom | proverb | sentence. Course lessons only contain words. */
    val kind: String = "word",
)

@Serializable
data class IpaChart(
    val phonemes: List<Phoneme>,
    val minimalPairs: List<MinimalPair>,
    val contrasts: List<Contrast> = emptyList(),
    /** Voiceless/voiced partners sharing place and manner, e.g. ["s", "z"]. */
    val voicingPairs: List<List<String>> = emptyList(),
    val accent: String = "",
) {
    fun phoneme(symbol: String): Phoneme? = phonemes.firstOrNull { it.symbol == symbol }

    /** All chart symbols, for tokenising transcriptions. */
    val symbols: List<String> get() = phonemes.map { it.symbol }

    fun voicingPartner(symbol: String): String? =
        voicingPairs.firstOrNull { symbol in it }?.firstOrNull { it != symbol }

    fun contrastsOf(symbol: String): List<Contrast> = contrasts.filter { it.a == symbol || it.b == symbol }
}

@Serializable
enum class PhonemeCategory {
    @SerialName("short_vowel") ShortVowel,
    @SerialName("long_vowel") LongVowel,
    @SerialName("diphthong") Diphthong,
    @SerialName("consonant") Consonant,
}

@Serializable
data class Phoneme(
    val symbol: String,
    val category: PhonemeCategory,
    val voiced: Boolean? = null,
    /** Example words; the sound is shown via the word since TTS can't voice isolated phonemes reliably. */
    val examples: List<String>,
    val tip: Bilingual,
    /** Detailed lesson (Vietnamese); absent in content built before the Sounds upgrade. */
    val lesson: PhonemeLesson? = null,
) {
    val isVowel get() = category != PhonemeCategory.Consonant
}

@Serializable
data class PhonemeLesson(
    val name: String,
    val cls: PhonemeClass,
    /** Difficulty for Vietnamese speakers: 1 easy, 2 medium, 3 hard. */
    val level: Int,
    val art: Articulation,
    val examples: List<LessonExample>,
    val spelling: String,
    val mistakes: Mistakes,
    /** Accent or allophone note. */
    val note: String? = null,
)

/** Articulatory classification; vowel fields or consonant fields are set depending on [type]. */
@Serializable
data class PhonemeClass(
    val type: String,
    val height: String? = null,
    val backness: String? = null,
    val rounded: Boolean? = null,
    val rhotic: Boolean = false,
    val tense: Boolean = false,
    val start: String? = null,
    val end: String? = null,
    val place: String? = null,
    val manner: String? = null,
    val voiced: Boolean? = null,
)

@Serializable
data class Articulation(
    val lips: String,
    val tongue: String,
    val jaw: String,
    val voice: String,
    val air: String,
    val steps: List<String>,
)

/** [from] until [to] index the letters of [word] that spell the target sound. */
@Serializable
data class LessonExample(val word: String, val ipa: String, val vi: String, val from: Int, val to: Int)

@Serializable
data class Mistakes(
    val errors: List<String>,
    val confused: List<String>,
    val why: String,
    val fix: String,
    val tips: List<String>,
)

@Serializable
data class Contrast(
    val id: String,
    val a: String,
    val b: String,
    val difference: String,
    val tip: String,
    val pairs: List<MinimalPair>,
)

@Serializable
data class MinimalPair(
    val a: String,
    val b: String,
    val ipaA: String,
    val ipaB: String,
    /** e.g. "/ɪ/ – /iː/" */
    val contrast: String = "",
)
