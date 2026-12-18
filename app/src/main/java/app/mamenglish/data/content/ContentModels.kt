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
)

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
)

@Serializable
data class MinimalPair(
    val a: String,
    val b: String,
    val ipaA: String,
    val ipaB: String,
    /** e.g. "/ɪ/ – /iː/" */
    val contrast: String,
)
