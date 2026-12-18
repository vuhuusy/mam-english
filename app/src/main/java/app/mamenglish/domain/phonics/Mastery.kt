package app.mamenglish.domain.phonics

import app.mamenglish.domain.srs.CardPhase
import app.mamenglish.domain.srs.Rating
import java.time.Instant

enum class PhonemeStatus { NotStarted, Learning, Mastered, NeedsRevision }

/** Exercise record for one phoneme; mirrors the phoneme_progress table. */
data class PhonemeRecord(
    val symbol: String,
    val attempts: Int = 0,
    val correct: Int = 0,
    /** Most recent outcomes, newest in bit 0 (1 = correct); [recentCount] of them are valid. */
    val recentBits: Int = 0,
    val recentCount: Int = 0,
    val lastPracticedAt: Instant? = null,
    /** First time the mastery criteria were met; afterwards the sound can only "need revision". */
    val masteredAt: Instant? = null,
    val phase: CardPhase = CardPhase.Learning,
    val due: Instant? = null,
) {
    val accuracy: Double get() = if (attempts == 0) 0.0 else correct.toDouble() / attempts

    /** Accuracy over the last [n] recorded answers (or fewer if not available). */
    fun recentAccuracy(n: Int = Mastery.RECENT): Double {
        val k = minOf(n, recentCount)
        if (k == 0) return 0.0
        val mask = (1 shl k) - 1
        return Integer.bitCount(recentBits and mask).toDouble() / k
    }

    fun record(correct: Boolean, at: Instant): PhonemeRecord = copy(
        attempts = attempts + 1,
        correct = this.correct + if (correct) 1 else 0,
        recentBits = ((recentBits shl 1) or (if (correct) 1 else 0)) and ((1 shl Mastery.WINDOW) - 1),
        recentCount = minOf(recentCount + 1, Mastery.WINDOW),
        lastPracticedAt = at,
    )
}

/**
 * Mastery comes from exercise results only (never from opening a page):
 *  - Mastered: at least [MIN_ATTEMPTS] answers, ≥ [MASTERED_ACCURACY] over the last [RECENT], and the
 *    spaced-repetition card has graduated to review (so the sound was answered correctly across
 *    separate sessions, not only in one burst).
 *  - Needs revision: weak recent accuracy, or a mastered sound that has come due again.
 */
object Mastery {
    const val WINDOW = 20
    const val RECENT = 10
    const val MIN_ATTEMPTS = 8
    const val MASTERED_ACCURACY = 0.85
    const val WEAK_ACCURACY = 0.6
    const val MIN_FOR_WEAK = 4

    fun meetsMastery(r: PhonemeRecord): Boolean =
        r.attempts >= MIN_ATTEMPTS && r.recentAccuracy() >= MASTERED_ACCURACY && r.phase == CardPhase.Review

    fun status(r: PhonemeRecord?, now: Instant): PhonemeStatus {
        if (r == null || r.attempts == 0) return PhonemeStatus.NotStarted
        val weak = r.recentCount >= MIN_FOR_WEAK && r.recentAccuracy(5) < WEAK_ACCURACY
        val due = r.due != null && !r.due.isAfter(now)
        if (r.masteredAt != null) {
            return if (weak || due) PhonemeStatus.NeedsRevision else PhonemeStatus.Mastered
        }
        return if (weak) PhonemeStatus.NeedsRevision else PhonemeStatus.Learning
    }

    /** One FSRS rating per phoneme per session, from that session's accuracy on it. */
    fun sessionRating(correct: Int, total: Int): Rating {
        val acc = if (total == 0) 0.0 else correct.toDouble() / total
        return when {
            acc >= 0.9 -> Rating.Good
            acc >= 0.6 -> Rating.Hard
            else -> Rating.Again
        }
    }

    /** Weakest first: lowest recent accuracy, then most overdue. */
    fun weakest(records: Collection<PhonemeRecord>, now: Instant): List<PhonemeRecord> =
        records.filter { status(it, now) == PhonemeStatus.NeedsRevision }
            .sortedWith(compareBy<PhonemeRecord> { it.recentAccuracy(5) }.thenBy { it.due ?: Instant.MAX })
}
