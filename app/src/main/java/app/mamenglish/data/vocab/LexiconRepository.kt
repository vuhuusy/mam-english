package app.mamenglish.data.vocab

import app.mamenglish.data.content.ContentRepository
import app.mamenglish.data.content.Word
import kotlin.random.Random

/**
 * Single lookup for anything that can be studied: course words (ids like "greetings.hello") and graded
 * vocabulary items (ids "v:…"). Review and lessons go through this so FSRS doesn't care where a card came from.
 */
class LexiconRepository(
    private val content: ContentRepository,
    private val vocab: VocabRepository,
) {
    suspend fun word(id: String): Word? =
        if (VocabRepository.isVocabId(id)) vocab.words(listOf(id)).firstOrNull() else content.word(id)

    suspend fun words(ids: List<String>): List<Word> {
        val (v, c) = ids.partition { VocabRepository.isVocabId(it) }
        val all = (content.words(c) + vocab.words(v)).associateBy { it.id }
        return ids.mapNotNull { all[it] }
    }

    /** (same-topic ids, wider pool) used to draw plausible distractors for [word]. */
    suspend fun distractorPools(word: Word, random: Random = Random.Default): Pair<List<String>, List<String>> {
        if (VocabRepository.isVocabId(word.id)) return vocab.neighbourIds(word.id, random = random)
        val curriculum = content.curriculum()
        val sameTopic = curriculum.words.filter { it.topic == word.topic }.map { it.id }
        return sameTopic to curriculum.words.map { it.id }
    }
}
