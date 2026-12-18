package app.mamenglish.domain.vocab

import app.mamenglish.domain.srs.Rating
import kotlin.random.Random

/** Vocabulary activities beyond flashcards. Names double as review-log "dimensions". */
enum class VocabActivity { Recall, Meaning, Listening, Context, FillBlank, WordForm, Sentence }

/** What the planner needs to know about one word. */
data class PracticeWord(
    val id: String,
    val text: String,
    val meaningVi: String,
    val exampleEn: String,
    val exampleVi: String,
    /** Distractor words (same type and level, ideally same topic). */
    val neighbours: List<Pair<String, String>>,
    /** Curated confusable-word exercises involving this word. */
    val confusable: List<Blank>,
    /** Curated word-form exercises from this word's family. */
    val wordForm: List<Blank>,
    /** Extra natural sentences containing the word (e.g. collocation examples): EN to VI. */
    val sentences: List<Pair<String, String>>,
)

data class Blank(val sentence: String, val answer: String, val options: List<String>, val vi: String, val why: String = "")

data class VocabTask(
    val activity: VocabActivity,
    val wordId: String,
    val word: String,
    /** Sentence with "___" for context/fill-blank/word-form. */
    val sentence: String? = null,
    val options: List<String> = emptyList(),
    val answer: String = "",
    val translation: String? = null,
    val explanation: String? = null,
)

/**
 * Builds a mixed practice session: every word starts with active recall, then 2–3 other activities
 * chosen from what its data supports (curated confusable/word-form items first, since they target
 * known Vietnamese-learner mistakes). Words are interleaved so the same word never appears twice in
 * a row, and the session ends with one sentence-writing task.
 */
class PracticePlanner(private val random: Random = Random.Default) {

    fun plan(words: List<PracticeWord>, perWord: Int = 3, sentenceTask: Boolean = true): List<VocabTask> {
        val queues = words.map { w -> ArrayDeque(listOf(recall(w)) + extras(w).take(perWord)) }
        val out = ArrayList<VocabTask>()
        // Interleave words (better retention than blocked practice): always take from the fullest queue
        // whose word differs from the previous task, so the same word never appears twice in a row.
        while (true) {
            val last = out.lastOrNull()?.wordId
            val open = queues.filter { it.isNotEmpty() }
            if (open.isEmpty()) break
            val pick = open.filter { it.first().wordId != last }.ifEmpty { open }
            val max = pick.maxOf { it.size }
            out += pick.filter { it.size == max }.random(random).removeFirst()
        }
        if (sentenceTask) {
            val last = out.lastOrNull()?.wordId
            words.filter { it.id != last }.ifEmpty { words }.randomOrNull(random)?.let { w ->
                out += VocabTask(VocabActivity.Sentence, w.id, w.text, translation = w.meaningVi)
            }
        }
        return out
    }

    private fun recall(w: PracticeWord) = VocabTask(
        VocabActivity.Recall, w.id, w.word(), answer = w.meaningVi,
        sentence = w.exampleEn.ifBlank { null }, translation = w.exampleVi.ifBlank { null },
    )

    private fun PracticeWord.word() = text

    private fun extras(w: PracticeWord): List<VocabTask> {
        val candidates = ArrayList<VocabTask>()
        w.confusable.randomOrNull(random)?.let { b ->
            candidates += VocabTask(VocabActivity.Context, w.id, w.text, b.sentence, b.options.shuffled(random), b.answer, b.vi, b.why)
        }
        w.wordForm.firstOrNull { it.answer.equals(w.text, true) }?.let { b ->
            candidates += VocabTask(VocabActivity.WordForm, w.id, w.text, b.sentence, b.options.shuffled(random), b.answer, b.vi)
        } ?: w.wordForm.randomOrNull(random)?.let { b ->
            candidates += VocabTask(VocabActivity.WordForm, w.id, w.text, b.sentence, b.options.shuffled(random), b.answer, b.vi)
        }
        meaning(w)?.let { candidates += it }
        listening(w)?.let { candidates += it }
        val sentences = (listOfNotNull((w.exampleEn to w.exampleVi).takeIf { w.exampleEn.isNotBlank() }) + w.sentences)
        sentences.shuffled(random).firstNotNullOfOrNull { (en, vi) -> blankOut(en, w.text)?.let { Triple(it.first, it.second, vi) } }?.let { (blanked, form, vi) ->
            if (random.nextBoolean()) {
                candidates += VocabTask(VocabActivity.FillBlank, w.id, w.text, blanked, answer = form, translation = vi)
            } else {
                val opts = (listOf(form) + w.neighbours.map { it.first }.filter { !it.equals(form, true) && ' ' !in it }.shuffled(random).take(3)).shuffled(random)
                if (opts.size >= 3) candidates += VocabTask(VocabActivity.Context, w.id, w.text, blanked, opts, form, vi)
            }
        }
        // Curated items first (they target real mistakes), the rest shuffled for variety.
        val curated = candidates.filter { it.explanation != null || it.activity == VocabActivity.WordForm }
        return curated + (candidates - curated.toSet()).shuffled(random)
    }

    private fun meaning(w: PracticeWord): VocabTask? {
        val wrong = w.neighbours.map { it.second }.filter { it.isNotBlank() && it != w.meaningVi }.distinct().shuffled(random).take(3)
        if (wrong.size < 2) return null
        return VocabTask(VocabActivity.Meaning, w.id, w.text, options = (wrong + w.meaningVi).shuffled(random), answer = w.meaningVi)
    }

    private fun listening(w: PracticeWord): VocabTask? {
        val wrong = w.neighbours.map { it.first }.filter { !it.equals(w.text, true) }.distinct().shuffled(random).take(3)
        if (wrong.size < 2) return null
        return VocabTask(VocabActivity.Listening, w.id, w.text, options = (wrong + w.text).shuffled(random), answer = w.text)
    }

    companion object {
        /** Replaces the first occurrence of [word] (or an inflection starting with its stem) with ___ . */
        fun blankOut(sentence: String, word: String): Pair<String, String>? {
            if (' ' in word.trim()) return null
            val stem = word.lowercase().let { if (it.length > 4 && it.endsWith("e")) it.dropLast(1) else it }
            val m = Regex("\\b" + Regex.escape(stem) + "[a-z]{0,4}\\b", RegexOption.IGNORE_CASE).find(sentence) ?: return null
            return sentence.replaceRange(m.range, "___") to m.value
        }

        /** One FSRS rating per word per session: the weakest result wins. */
        fun sessionRating(results: List<Rating>): Rating = results.minByOrNull { it.value } ?: Rating.Good

        /** Basic, honest checks for a learner-written sentence (no AI). */
        fun checkSentence(sentence: String, word: String): List<SentenceIssue> {
            val s = sentence.trim()
            val issues = ArrayList<SentenceIssue>()
            if (blankOut(s, word) == null && !s.contains(word, ignoreCase = true)) issues += SentenceIssue.MissingWord
            if (s.split(Regex("\\s+")).count { it.isNotBlank() } < 4) issues += SentenceIssue.TooShort
            if (s.isNotEmpty() && !s.first().isUpperCase()) issues += SentenceIssue.Capital
            if (s.isNotEmpty() && s.last() !in ".!?") issues += SentenceIssue.Punctuation
            return issues
        }
    }
}

enum class SentenceIssue { MissingWord, TooShort, Capital, Punctuation }
