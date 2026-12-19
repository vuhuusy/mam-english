package app.mamenglish.data.placement

import android.content.res.AssetManager
import app.mamenglish.data.account.Level
import app.mamenglish.data.content.ExplainLang
import app.mamenglish.data.vocab.VocabItem
import app.mamenglish.data.vocab.VocabRepository
import app.mamenglish.domain.placement.PlacementItem
import app.mamenglish.domain.placement.Skill
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.random.Random

@Serializable
private data class BankFile(val version: Int, val items: List<BankItem>)

@Serializable
private data class BankItem(
    val id: String,
    val skill: String,
    val level: String,
    val prompt: String,
    val options: List<String>,
    val answer: Int,
    val topic: String? = null,
    val text: String? = null,
    val speak: String? = null,
)

/**
 * Builds a fresh item bank for one placement test: authored grammar items plus vocabulary and
 * listening items drawn from the graded word list, so every test is different.
 */
class PlacementBank(
    private val assets: AssetManager,
    private val vocab: VocabRepository,
    private val io: CoroutineDispatcher,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun build(explain: ExplainLang, random: Random = Random.Default): List<PlacementItem> {
        val authored = withContext(io) {
            assets.open(BANK).use { json.decodeFromString(BankFile.serializer(), it.readBytes().decodeToString()) }
        }.items.mapNotNull { b ->
            val level = Level.of(b.level) ?: return@mapNotNull null
            val skill = Skill.entries.firstOrNull { it.name == b.skill } ?: return@mapNotNull null
            shuffle(PlacementItem(b.id, skill, level, b.prompt, b.speak, b.options, b.answer, text = b.text, topic = b.topic), random)
        }
        val index = vocab.index()
        val words = PLACEMENT_LEVELS.flatMap { level ->
            val pool = index.filter { it.level == level.cefr && it.type == "word" }
            val picked = pool.shuffled(random).take(PER_LEVEL * 2 + DISTRACTOR_POOL)
            // Short dictionary glosses are single-sense and reliable; long ones often lead with a rare sense.
            val items = vocab.items(picked.map { it.id })
                .filter { it.meaningVi.isNotBlank() && it.meaningVi.length <= MAX_GLOSS && it.meaningEn.isNotBlank() && ' ' !in it.text }
            // Hearing single words suits the lower levels; higher levels are tested with whole sentences.
            vocabItems(level, items, explain, random) + if (level.ordinal <= Level.A2.ordinal) listeningItems(level, items, random) else emptyList()
        }
        return authored + words
    }

    private fun vocabItems(level: Level, items: List<VocabItem>, explain: ExplainLang, random: Random): List<PlacementItem> {
        fun meaning(i: VocabItem) = firstSense(if (explain == ExplainLang.VI) i.meaningVi else i.meaningEn)
        val targets = items.take(PER_LEVEL)
        return targets.mapNotNull { t ->
            val distractors = items.asSequence().filter { it.id != t.id && it.pos == t.pos }
                .map(::meaning).filter { it.isNotBlank() && !it.equals(meaning(t), true) }.distinct().take(3).toList()
                .ifEmpty { return@mapNotNull null }
            if (distractors.size < 3) return@mapNotNull null
            shuffle(PlacementItem("v-${t.id}", Skill.VOCAB, level, t.text, null, listOf(meaning(t)) + distractors, 0), random)
        }
    }

    /** Hear a word, pick its spelling. Distractors share the first letter when possible, which is harder. */
    private fun listeningItems(level: Level, items: List<VocabItem>, random: Random): List<PlacementItem> {
        val targets = items.drop(PER_LEVEL).take(PER_LEVEL)
        return targets.mapNotNull { t ->
            val others = items.filter { it.id != t.id && !it.text.equals(t.text, true) }
            val similar = others.sortedBy { if (it.text.first().equals(t.text.first(), true)) 0 else 1 }
            val distractors = similar.map { it.text }.distinct().take(3)
            if (distractors.size < 3) return@mapNotNull null
            shuffle(PlacementItem("l-${t.id}", Skill.LISTENING, level, "", t.text, listOf(t.text) + distractors, 0), random)
        }
    }

    private fun shuffle(item: PlacementItem, random: Random): PlacementItem {
        val order = item.options.indices.shuffled(random)
        return item.copy(options = order.map { item.options[it] }, answer = order.indexOf(item.answer))
    }

    companion object {
        private const val BANK = "placement/bank.json"
        private const val PER_LEVEL = 8
        private const val DISTRACTOR_POOL = 120
        private const val MAX_GLOSS = 40
        private val PLACEMENT_LEVELS = listOf(Level.A1, Level.A2, Level.B1, Level.B2, Level.C1)

        /** "đi; rời khỏi, (thông tục) chuồn" -> "đi": the first sense keeps options short and fair. */
        fun firstSense(s: String): String =
            s.split(';', '|').first().replace(Regex("\\s*\\([^)]*\\)"), "").trim().removeSuffix(".").take(60)

    }
}
