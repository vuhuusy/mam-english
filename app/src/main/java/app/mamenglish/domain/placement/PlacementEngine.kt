package app.mamenglish.domain.placement

import app.mamenglish.data.account.Level
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

enum class Skill { VOCAB, GRAMMAR, LISTENING, READING }

/**
 * One multiple-choice question. [level] is the item's difficulty (A1..C1). [speak] is played by
 * TTS for listening items; [text] is the passage of a reading item; [topic] names the grammar
 * point a grammar item tests, so wrong answers can be reported as gaps.
 */
data class PlacementItem(
    val id: String,
    val skill: Skill,
    val level: Level,
    val prompt: String,
    val speak: String? = null,
    val options: List<String>,
    val answer: Int,
    val text: String? = null,
    val topic: String? = null,
)

data class PlacementResult(
    val level: Level,
    /** Per-skill level estimate, shown on the result screen. */
    val skillLevels: Map<Skill, Level>,
    /** Per-skill share of correct answers, 0..100. */
    val skillScores: Map<Skill, Int>,
    val answered: Int,
    val correct: Int = 0,
    /** Estimated number of words known (of the ~8,000 graded words), rounded to 100. */
    val vocabSize: Int = 0,
    /** Grammar topics answered wrongly at or below the learner's level: gaps to fix first. */
    val grammarGaps: List<String> = emptyList(),
)

/**
 * Short adaptive test. Ability is a number on the CEFR scale (A1 = 0 … C1 = 4) updated Elo-style
 * after each answer, and the next item is drawn at the level closest to the current estimate,
 * rotating through vocabulary, grammar and listening. 24 items ≈ 8 minutes; the test ends early
 * for a learner who misses the easiest items repeatedly (a true beginner).
 */
class PlacementEngine(
    private val bank: List<PlacementItem>,
    private val length: Int = DEFAULT_LENGTH,
    private val random: Random = Random.Default,
    start: Double = 1.0,
) {
    var ability: Double = start
        private set
    private val skillAbility = Skill.entries.associateWith { start }.toMutableMap()
    private val asked = mutableSetOf<String>()
    private val results = mutableListOf<Pair<PlacementItem, Boolean>>()
    private var missesAtBottom = 0

    val answered: Int get() = results.size
    val total: Int get() = length

    val finished: Boolean
        get() = results.size >= length || missesAtBottom >= BEGINNER_STOP

    fun next(): PlacementItem? {
        if (finished) return null
        val skill = Skill.entries[results.size % Skill.entries.size]
        val target = ability.roundToInt().coerceIn(0, MAX_INDEX)
        // Closest level first; among equals, random so two learners don't see identical tests.
        return bank.asSequence()
            .filter { it.skill == skill && it.id !in asked }
            .groupBy { kotlin.math.abs(index(it.level) - target) }
            .minByOrNull { it.key }
            ?.value?.random(random)
            ?.also { asked += it.id }
    }

    fun answer(item: PlacementItem, correct: Boolean) {
        val n = results.size
        val k = max(MIN_STEP, FIRST_STEP / (1 + n * DECAY))
        ability = update(ability, index(item.level), correct, k)
        skillAbility[item.skill] = update(skillAbility.getValue(item.skill), index(item.level), correct, k * SKILL_GAIN)
        results += item to correct
        missesAtBottom = if (!correct && index(item.level) == 0) missesAtBottom + 1 else if (correct) 0 else missesAtBottom
    }

    fun result(): PlacementResult {
        val level = if (missesAtBottom >= BEGINNER_STOP) Level.A0 else levelOf(ability)
        val asked = results.map { it.first.skill }.toSet()
        return PlacementResult(
            level = level,
            // A skill the test never reached (early stop) takes the overall level.
            skillLevels = Skill.entries.associateWith { if (it in asked) levelOf(skillAbility.getValue(it)) else level },
            skillScores = Skill.entries.associateWith { s ->
                val r = results.filter { it.first.skill == s }
                if (r.isEmpty()) 0 else (100.0 * r.count { it.second } / r.size).roundToInt()
            },
            answered = results.size,
            correct = results.count { it.second },
            vocabSize = if (level == Level.A0) 0 else vocabSize(skillAbility.getValue(Skill.VOCAB)),
            grammarGaps = results
                .filter { (item, ok) -> !ok && item.skill == Skill.GRAMMAR && item.topic != null && item.level.ordinal <= maxOf(level.ordinal, Level.A1.ordinal) }
                .mapNotNull { it.first.topic }
                .distinct(),
        )
    }

    companion object {
        const val DEFAULT_LENGTH = 32

        /** Words per CEFR level in the app's graded list (single words only). */
        private val WORDS_PER_LEVEL = listOf(1052, 1211, 2073, 2372, 875)

        /**
         * Known share of each level's words from the vocabulary ability: about 80 % of the level the
         * learner sits at, falling off above it. A rough guide, shown as an estimate.
         */
        fun vocabSize(theta: Double): Int {
            val words = WORDS_PER_LEVEL.mapIndexed { i, n -> n / (1.0 + exp(-SLOPE * (theta - i + 0.4))) }.sum()
            return ((words / 100).roundToInt() * 100).coerceAtLeast(0)
        }
        private const val MAX_INDEX = 4
        private const val FIRST_STEP = 1.1
        private const val MIN_STEP = 0.3
        private const val DECAY = 0.12
        private const val SKILL_GAIN = 1.4
        private const val BEGINNER_STOP = 5
        /** Steepness of the success curve: one level above ability ≈ 15 % chance. */
        private const val SLOPE = 1.7

        fun index(level: Level): Int = (level.ordinal - 1).coerceIn(0, MAX_INDEX)

        fun update(theta: Double, difficulty: Int, correct: Boolean, k: Double): Double {
            val p = 1.0 / (1.0 + exp(-SLOPE * (theta - difficulty)))
            // With four options a guess succeeds 25 % of the time; discount lucky answers.
            val expected = 0.25 + 0.75 * p
            return (theta + k * ((if (correct) 1.0 else 0.0) - expected)).coerceIn(-1.5, 5.0)
        }

        /**
         * Bins on the ability scale. A learner who knows level L and nothing above settles at about
         * L + 0.4 (correct at L, wrong at L + 1), so each bin runs from L − 0.1 to L + 0.9.
         */
        fun levelOf(theta: Double): Level = when {
            theta < -0.1 -> Level.A0
            theta < 0.9 -> Level.A1
            theta < 1.9 -> Level.A2
            theta < 2.9 -> Level.B1
            theta < 3.9 -> Level.B2
            else -> Level.C1
        }
    }
}
