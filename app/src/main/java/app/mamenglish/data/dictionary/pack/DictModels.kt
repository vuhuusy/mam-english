package app.mamenglish.data.dictionary.pack

import kotlinx.serialization.Serializable

/*
 * JSON stored in headword.data by scripts/dictionary/build_dict.py (schema_version 1).
 * Keys are deliberately short to keep a ~1M-entry pack small; every field has a default so the app
 * tolerates packs built with fewer sources.
 */

@Serializable
data class DictData(
    val w: String,
    val ipa: DictIpa? = null,
    /** Wiktionary blocks, one per part of speech. */
    val pos: List<PosBlock> = emptyList(),
    /** Wiktionary translations into Vietnamese, grouped by the English sense they translate. */
    val vi: List<ViTranslation> = emptyList(),
    /** Hồ Ngọc Đức Anh–Việt blocks. */
    val hnd: List<HndBlock> = emptyList(),
    /** Open English WordNet senses with synonyms/antonyms. */
    val wn: List<WordNetSense> = emptyList(),
)

@Serializable
data class DictIpa(val us: String? = null, val uk: String? = null)

@Serializable
data class PosBlock(
    val p: String,
    val s: List<WiktSense> = emptyList(),
    /** Lemma when every sense is an inflected form ("ran" -> "run"). */
    val of: String? = null,
)

@Serializable
data class WiktSense(val g: String, val t: List<String> = emptyList(), val x: List<String> = emptyList())

@Serializable
data class ViTranslation(val s: String = "", val t: List<String> = emptyList())

@Serializable
data class HndBlock(
    val p: String? = null,
    /** Original phrase when this block was indexed from another headword's idiom list. */
    val e: String? = null,
    val m: List<HndMeaning> = emptyList(),
    /** Idioms / phrasal verbs listed under this headword ("to give up" -> meanings). Pack v2+. */
    val ph: List<HndPhrase> = emptyList(),
)

@Serializable
data class HndPhrase(val e: String, val m: List<HndMeaning> = emptyList())

/** [x] holds (English phrase, Vietnamese translation) pairs. */
@Serializable
data class HndMeaning(val t: String = "", val x: List<List<String>> = emptyList())

@Serializable
data class WordNetSense(
    val p: String = "",
    val d: String = "",
    val syn: List<String> = emptyList(),
    val ant: List<String> = emptyList(),
    val x: List<String> = emptyList(),
)

enum class WordLevel { NGSL, NAWL }

data class DictHit(
    val id: Long,
    val word: String,
    val ipa: String?,
    val level: WordLevel?,
    val previewVi: String?,
    val previewEn: String?,
)

data class DictEntry(
    val id: Long,
    val word: String,
    val ipaUs: String?,
    val ipaUk: String?,
    val level: WordLevel?,
    val data: DictData,
)

data class SentencePair(val en: String, val vi: String)

data class PackInfo(
    val version: String,
    val builtAt: String,
    val headwords: Int,
    val sentences: Int,
    val sizeBytes: Long,
    val sources: List<String>,
)
