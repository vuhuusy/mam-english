package app.mamenglish.domain.srs

import java.time.Duration
import java.time.Instant
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

/**
 * Kotlin port of FSRS-6 (Free Spaced Repetition Scheduler), following the reference
 * implementation py-fsrs 6.x (MIT, Open Spaced Repetition). Golden vectors generated from
 * py-fsrs are asserted in FsrsTest, so any deviation from the reference shows up in CI.
 *
 * Model in one paragraph: each card has Stability S (days until recall probability decays
 * to 90%), Difficulty D in [1, 10], and Retrievability R(t) = (1 + F * t / S)^-decay.
 * A review updates S and D from the grade and the R at review time; the next interval is the
 * t at which R drops to [desiredRetention].
 */
enum class Rating(val value: Int) { Again(1), Hard(2), Good(3), Easy(4) }

enum class CardPhase(val value: Int) {
    Learning(1), Review(2), Relearning(3);

    companion object {
        fun of(value: Int): CardPhase = entries.first { it.value == value }
    }
}

data class SrsCard(
    val phase: CardPhase = CardPhase.Learning,
    /** Index into learning/relearning steps; null while in [CardPhase.Review]. */
    val step: Int? = 0,
    val stability: Double? = null,
    val difficulty: Double? = null,
    val due: Instant,
    val lastReview: Instant? = null,
)

data class FsrsConfig(
    val parameters: DoubleArray = DEFAULT_PARAMETERS,
    val desiredRetention: Double = 0.9,
    val learningSteps: List<Duration> = listOf(Duration.ofMinutes(1), Duration.ofMinutes(10)),
    val relearningSteps: List<Duration> = listOf(Duration.ofMinutes(10)),
    val maximumIntervalDays: Int = 36_500,
    val enableFuzzing: Boolean = true,
) {
    init {
        require(parameters.size == 21) { "FSRS-6 expects 21 parameters, got ${parameters.size}" }
        require(desiredRetention in 0.7..0.99) { "desiredRetention out of sane range: $desiredRetention" }
    }

    // DoubleArray has identity equality; override so config comparisons behave like a value type.
    override fun equals(other: Any?): Boolean = other is FsrsConfig &&
        parameters.contentEquals(other.parameters) &&
        desiredRetention == other.desiredRetention &&
        learningSteps == other.learningSteps &&
        relearningSteps == other.relearningSteps &&
        maximumIntervalDays == other.maximumIntervalDays &&
        enableFuzzing == other.enableFuzzing

    override fun hashCode(): Int = parameters.contentHashCode() * 31 + desiredRetention.hashCode()

    companion object {
        val DEFAULT_PARAMETERS = doubleArrayOf(
            0.212, 1.2931, 2.3065, 8.2956, 6.4133, 0.8334, 3.0194, 0.001, 1.8722, 0.1666,
            0.796, 1.4835, 0.0614, 0.2629, 1.6483, 0.6014, 1.8729, 0.5425, 0.0912, 0.0658,
            0.1542,
        )
    }
}

class FsrsScheduler(
    private val config: FsrsConfig = FsrsConfig(),
    private val random: Random = Random.Default,
) {
    private val w = config.parameters
    private val decay = -w[20]
    private val factor = 0.9.pow(1.0 / decay) - 1.0

    fun newCard(now: Instant): SrsCard = SrsCard(due = now)

    /** Probability of recall at [now]; 0 for a card never reviewed. */
    fun retrievability(card: SrsCard, now: Instant): Double {
        val s = card.stability ?: return 0.0
        val last = card.lastReview ?: return 0.0
        val elapsedDays = max(0L, Duration.between(last, now).toDays())
        return (1.0 + factor * elapsedDays / s).pow(decay)
    }

    fun review(card: SrsCard, rating: Rating, now: Instant): SrsCard {
        // py-fsrs uses timedelta.days, i.e. floor of whole days; Duration.toDays truncates the
        // same way for non-negative spans.
        val daysSinceLast: Long? = card.lastReview?.let { Duration.between(it, now).toDays() }
        val sameDay = daysSinceLast != null && daysSinceLast < 1

        var phase = card.phase
        var step = card.step
        val stability: Double
        val difficulty: Double
        val interval: Duration

        when (card.phase) {
            CardPhase.Learning, CardPhase.Relearning -> {
                val s0 = card.stability
                val d0 = card.difficulty
                if (s0 == null || d0 == null) {
                    stability = initialStability(rating)
                    difficulty = clampD(initialDifficulty(rating))
                } else if (sameDay) {
                    stability = shortTermStability(s0, rating)
                    difficulty = nextDifficulty(d0, rating)
                } else {
                    stability = nextStability(d0, s0, retrievability(card, now), rating)
                    difficulty = nextDifficulty(d0, rating)
                }

                val steps = if (card.phase == CardPhase.Learning) config.learningSteps else config.relearningSteps
                val currentStep = step ?: 0
                if (steps.isEmpty() || (currentStep >= steps.size && rating != Rating.Again)) {
                    phase = CardPhase.Review
                    step = null
                    interval = Duration.ofDays(nextIntervalDays(stability))
                } else {
                    when (rating) {
                        Rating.Again -> {
                            step = 0
                            interval = steps[0]
                        }
                        Rating.Hard -> {
                            interval = when {
                                currentStep == 0 && steps.size == 1 -> steps[0].multipliedBy(3).dividedBy(2)
                                currentStep == 0 -> steps[0].plus(steps[1]).dividedBy(2)
                                else -> steps[currentStep]
                            }
                        }
                        Rating.Good -> {
                            if (currentStep + 1 == steps.size) {
                                phase = CardPhase.Review
                                step = null
                                interval = Duration.ofDays(nextIntervalDays(stability))
                            } else {
                                step = currentStep + 1
                                interval = steps[currentStep + 1]
                            }
                        }
                        Rating.Easy -> {
                            phase = CardPhase.Review
                            step = null
                            interval = Duration.ofDays(nextIntervalDays(stability))
                        }
                    }
                }
            }

            CardPhase.Review -> {
                val s0 = requireNotNull(card.stability) { "Review card without stability" }
                val d0 = requireNotNull(card.difficulty) { "Review card without difficulty" }
                stability = if (sameDay) {
                    shortTermStability(s0, rating)
                } else {
                    nextStability(d0, s0, retrievability(card, now), rating)
                }
                difficulty = nextDifficulty(d0, rating)

                if (rating == Rating.Again && config.relearningSteps.isNotEmpty()) {
                    phase = CardPhase.Relearning
                    step = 0
                    interval = config.relearningSteps[0]
                } else {
                    interval = Duration.ofDays(nextIntervalDays(stability))
                }
            }
        }

        val finalInterval = if (config.enableFuzzing && phase == CardPhase.Review) fuzz(interval) else interval
        return SrsCard(
            phase = phase,
            step = step,
            stability = stability,
            difficulty = difficulty,
            due = now.plus(finalInterval),
            lastReview = now,
        )
    }

    // ---- model formulas (names mirror py-fsrs) ----

    private fun clampS(s: Double) = max(s, STABILITY_MIN)
    private fun clampD(d: Double) = d.coerceIn(1.0, 10.0)

    private fun initialStability(r: Rating) = clampS(w[r.value - 1])

    private fun initialDifficulty(r: Rating) = w[4] - exp(w[5] * (r.value - 1)) + 1

    internal fun nextIntervalDays(stability: Double): Long {
        val raw = (stability / factor) * (config.desiredRetention.pow(1.0 / decay) - 1)
        // Python's round() is round-half-to-even; Math.rint matches it.
        val rounded = Math.rint(raw).toLong()
        return rounded.coerceIn(1L, config.maximumIntervalDays.toLong())
    }

    private fun shortTermStability(s: Double, r: Rating): Double {
        var inc = exp(w[17] * (r.value - 3 + w[18])) * s.pow(-w[19])
        if (r != Rating.Again) inc = max(inc, 1.0)
        return clampS(s * inc)
    }

    private fun nextDifficulty(d: Double, r: Rating): Double {
        val delta = -(w[6] * (r.value - 3))
        val damped = d + (10.0 - d) * delta / 9.0
        val target = initialDifficulty(Rating.Easy)
        return clampD(w[7] * target + (1 - w[7]) * damped)
    }

    private fun nextStability(d: Double, s: Double, r: Double, rating: Rating): Double {
        val next = if (rating == Rating.Again) {
            val longTerm = w[11] * d.pow(-w[12]) * ((s + 1).pow(w[13]) - 1) * exp((1 - r) * w[14])
            val shortTerm = s / exp(w[17] * w[18])
            min(longTerm, shortTerm)
        } else {
            val hardPenalty = if (rating == Rating.Hard) w[15] else 1.0
            val easyBonus = if (rating == Rating.Easy) w[16] else 1.0
            s * (1 + exp(w[8]) * (11 - d) * s.pow(-w[9]) * (exp((1 - r) * w[10]) - 1) * hardPenalty * easyBonus)
        }
        return clampS(next)
    }

    private fun fuzz(interval: Duration): Duration {
        val days = interval.toDays()
        if (days < 3) return interval // py-fsrs: no fuzz below 2.5 days
        var delta = 1.0
        for ((start, end, f) in FUZZ_RANGES) {
            delta += f * max(min(days.toDouble(), end) - start, 0.0)
        }
        var minIvl = max(2L, Math.rint(days - delta).toLong())
        val maxIvl = min(Math.rint(days + delta).toLong(), config.maximumIntervalDays.toLong())
        minIvl = min(minIvl, maxIvl)
        val fuzzed = floor(random.nextDouble() * (maxIvl - minIvl + 1) + minIvl).toLong()
        return Duration.ofDays(min(fuzzed, config.maximumIntervalDays.toLong()))
    }

    private companion object {
        const val STABILITY_MIN = 0.001
        val FUZZ_RANGES = listOf(
            Triple(2.5, 7.0, 0.15),
            Triple(7.0, 20.0, 0.1),
            Triple(20.0, Double.POSITIVE_INFINITY, 0.05),
        )
    }
}
