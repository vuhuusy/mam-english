package app.mamenglish.domain.practice

import app.mamenglish.domain.srs.Rating
import kotlin.math.min
import kotlin.random.Random

/**
 * Exercise formats ordered by retrieval effort. Recognition (choose) is easier than recall
 * (type); learners start with recognition and graduate to recall as memory stabilises
 * ("desirable difficulties": effortful but still-successful retrieval is what strengthens memory).
 */
enum class ExerciseType {
    /** See/hear the English word, pick its meaning. Receptive recognition. */
    MeaningChoice,
    /** Hear the word only, pick the written word. Trains sound-to-form mapping. */
    ListeningChoice,
    /** See the meaning, pick the English word. Productive recognition. */
    WordChoice,
    /** See the meaning, type the English word. Productive recall (hardest). */
    Typing,
}

data class Exercise(
    val type: ExerciseType,
    val targetId: String,
    /** Option ids for choice exercises (contains [targetId]); empty for [ExerciseType.Typing]. */
    val optionIds: List<String>,
)

object ExercisePlanner {

    /**
     * Picks the exercise format for a card. [stabilityDays] null means the card has never been
     * reviewed. The thresholds are deliberately coarse; FSRS already personalises *when* we
     * review, this only decides *how hard* the retrieval is.
     */
    fun typeFor(stabilityDays: Double?, random: Random): ExerciseType = when {
        stabilityDays == null -> ExerciseType.MeaningChoice
        stabilityDays < 1.0 -> if (random.nextBoolean()) ExerciseType.MeaningChoice else ExerciseType.ListeningChoice
        stabilityDays < 4.0 -> if (random.nextBoolean()) ExerciseType.ListeningChoice else ExerciseType.WordChoice
        stabilityDays < 10.0 -> if (random.nextInt(3) == 0) ExerciseType.WordChoice else ExerciseType.Typing
        else -> ExerciseType.Typing
    }

    /**
     * Builds an exercise. Distractors prefer items from the same topic: similar-meaning options
     * force discrimination, which is where most of the interleaving benefit comes from.
     */
    fun build(
        type: ExerciseType,
        targetId: String,
        sameTopicIds: List<String>,
        allIds: List<String>,
        random: Random,
        optionCount: Int = 4,
    ): Exercise {
        if (type == ExerciseType.Typing) return Exercise(type, targetId, emptyList())
        val wanted = optionCount - 1
        val pool = sameTopicIds.filter { it != targetId }.shuffled(random).take(wanted).toMutableList()
        if (pool.size < wanted) {
            pool += allIds.filter { it != targetId && it !in pool }.shuffled(random).take(wanted - pool.size)
        }
        return Exercise(type, targetId, (pool + targetId).shuffled(random))
    }
}

object Grader {

    /**
     * Maps an exercise outcome to an FSRS rating so beginners never have to self-assess
     * (self-ratings are unreliable for novices). Fast + correct on a recall task -> Easy.
     */
    fun rate(type: ExerciseType, correct: Boolean, nearMiss: Boolean, elapsedMs: Long): Rating = when {
        !correct -> Rating.Again
        nearMiss -> Rating.Hard
        type == ExerciseType.Typing && elapsedMs < 6_000 -> Rating.Easy
        type != ExerciseType.Typing && elapsedMs < 2_500 -> Rating.Easy
        elapsedMs > 20_000 -> Rating.Hard
        else -> Rating.Good
    }

    enum class TypingResult { Exact, NearMiss, Wrong }

    /** Accepts one typo for words of 5+ letters; reported as a near miss (graded Hard). */
    fun checkTyping(expected: String, actual: String): TypingResult {
        val e = normalize(expected)
        val a = normalize(actual)
        if (a.isEmpty()) return TypingResult.Wrong
        if (e == a) return TypingResult.Exact
        return if (e.length >= 5 && levenshtein(e, a) <= 1) TypingResult.NearMiss else TypingResult.Wrong
    }

    fun normalize(s: String): String = s.lowercase()
        .replace('’', '\'')
        .replace(Regex("[^a-z0-9' ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun levenshtein(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = min(min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }
}

object Interleaver {

    /**
     * Reorders [items] so consecutive items come from different groups whenever possible
     * (greedy: always take from the largest remaining group that differs from the last one).
     * Order inside a group is preserved, so earlier-due cards still come first.
     */
    fun <T> interleave(items: List<T>, groupOf: (T) -> String): List<T> {
        val queues = LinkedHashMap<String, ArrayDeque<T>>()
        items.forEach { queues.getOrPut(groupOf(it)) { ArrayDeque() }.addLast(it) }
        val out = ArrayList<T>(items.size)
        var last: String? = null
        while (out.size < items.size) {
            val candidates = queues.filter { it.value.isNotEmpty() }
            val pick = candidates.filter { it.key != last }.maxByOrNull { it.value.size }
                ?: candidates.maxBy { it.value.size }
            out += pick.value.removeFirst()
            last = pick.key
        }
        return out
    }
}

object Shadowing {

    /**
     * Word-level similarity between the target sentence and what the speech recogniser heard,
     * in [0, 1]: LCS of normalised tokens over the target length. Order-sensitive on purpose:
     * shadowing is about reproducing rhythm and sequence, not just the bag of words.
     */
    fun score(target: String, heard: String): Double {
        val t = Grader.normalize(target).split(' ').filter { it.isNotEmpty() }
        val h = Grader.normalize(heard).split(' ').filter { it.isNotEmpty() }
        if (t.isEmpty()) return 0.0
        val dp = Array(t.size + 1) { IntArray(h.size + 1) }
        for (i in 1..t.size) for (j in 1..h.size) {
            dp[i][j] = if (t[i - 1] == h[j - 1]) dp[i - 1][j - 1] + 1 else maxOf(dp[i - 1][j], dp[i][j - 1])
        }
        return dp[t.size][h.size].toDouble() / t.size
    }
}
