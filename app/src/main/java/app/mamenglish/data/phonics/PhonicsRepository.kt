package app.mamenglish.data.phonics

import app.mamenglish.data.content.ContentRepository
import app.mamenglish.data.content.IpaChart
import app.mamenglish.data.db.PhonemeAttemptEntity
import app.mamenglish.data.db.PhonemeProgressEntity
import app.mamenglish.data.db.PhonemeSessionEntity
import app.mamenglish.data.db.PhonicsDao
import app.mamenglish.data.db.TypeAccuracy
import app.mamenglish.data.settings.SettingsRepository
import app.mamenglish.data.sync.NoSync
import app.mamenglish.data.sync.SyncSink
import app.mamenglish.domain.phonics.DrillContrast
import app.mamenglish.domain.phonics.DrillGenerator
import app.mamenglish.domain.phonics.DrillWord
import app.mamenglish.domain.phonics.Mastery
import app.mamenglish.domain.phonics.PhonemeRecord
import app.mamenglish.domain.phonics.PhonemeStatus
import app.mamenglish.domain.srs.CardPhase
import app.mamenglish.domain.srs.FsrsConfig
import app.mamenglish.domain.srs.FsrsScheduler
import app.mamenglish.domain.srs.SrsCard
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant

/** One graded answer in a drill. */
data class PhonemeAnswer(val symbol: String, val exerciseType: String, val correct: Boolean, val at: Instant)

data class PhonicsOverview(
    val records: Map<String, PhonemeRecord>,
    val statuses: Map<String, PhonemeStatus>,
    val mastered: Int,
    val studied: Int,
    val total: Int,
    /** Sounds to practise now: weak or lapsed first, then due learning sounds. */
    val revision: List<String>,
    /** Next sound to learn: the first not-started one, easiest category first. */
    val next: String?,
    val listeningAccuracy: Double?,
)

/**
 * Progress for the Sounds module. Each phoneme has an exercise record plus an FSRS card; the card
 * is reviewed once per drill session with a rating from that session's accuracy on the sound, so
 * weak sounds come back soon and mastered ones are spaced out.
 */
class PhonicsRepository(
    private val dao: PhonicsDao,
    private val content: ContentRepository,
    private val settings: SettingsRepository,
    private val clock: Clock,
    private val sync: () -> SyncSink = { NoSync },
) {
    fun now(): Instant = clock.instant()

    fun observeRecords(): Flow<Map<String, PhonemeRecord>> =
        dao.observeProgress().map { rows -> rows.associate { it.symbol to it.toRecord() } }

    fun observeTypeAccuracy(): Flow<List<TypeAccuracy>> = dao.observeTypeAccuracy()

    fun observeSessions(limit: Int = 20) = dao.observeSessions(limit)

    fun overview(chart: IpaChart, records: Map<String, PhonemeRecord>, types: List<TypeAccuracy>, now: Instant): PhonicsOverview {
        val statuses = chart.phonemes.associate { it.symbol to Mastery.status(records[it.symbol], now) }
        // Weak or lapsed sounds first, then learning sounds whose spaced-repetition card is due.
        val dueLearning = records.values
            .filter { statuses[it.symbol] == PhonemeStatus.Learning && it.due != null && !it.due.isAfter(now) }
            .sortedBy { it.due }
        val revision = Mastery.weakest(records.values, now).map { it.symbol } + dueLearning.map { it.symbol }
        val next = chart.phonemes
            .filter { statuses[it.symbol] == PhonemeStatus.NotStarted }
            .minByOrNull { (it.lesson?.level ?: 2) * 100 + chart.phonemes.indexOf(it) }
            ?.symbol
        val total = types.sumOf { it.total }
        return PhonicsOverview(
            records = records,
            statuses = statuses,
            mastered = statuses.count { it.value == PhonemeStatus.Mastered },
            studied = statuses.count { it.value != PhonemeStatus.NotStarted },
            total = chart.phonemes.size,
            revision = revision.distinct(),
            next = next,
            listeningAccuracy = if (total == 0) null else types.sumOf { it.correct }.toDouble() / total,
        )
    }

    suspend fun generator(): DrillGenerator {
        val chart = content.ipaChart()
        val level = chart.phonemes.associate { it.symbol to (it.lesson?.level ?: 2) }
        val contrasts = chart.contrasts.map { c ->
            DrillContrast(
                id = c.id,
                a = c.a,
                b = c.b,
                pairs = c.pairs.map { DrillWord(it.a, it.ipaA) to DrillWord(it.b, it.ipaB) },
                level = maxOf(level[c.a] ?: 2, level[c.b] ?: 2),
            )
        }
        val examples = chart.phonemes.associate { p -> p.symbol to p.lesson?.examples.orEmpty().map { DrillWord(it.word, it.ipa) } }
        val confusable = chart.phonemes.associate { p -> p.symbol to p.lesson?.mistakes?.confused.orEmpty() }
        return DrillGenerator(contrasts, examples, chart.symbols, confusable)
    }

    /** Persists a finished session: attempts, history and the per-phoneme records and cards. */
    suspend fun saveSession(mode: String, startedAt: Instant, answers: List<PhonemeAnswer>) {
        if (answers.isEmpty()) return
        val now = now()
        val retention = settings.settings.first().desiredRetention.toDouble()
        val scheduler = FsrsScheduler(FsrsConfig(desiredRetention = retention))
        val existing = dao.progress().associateBy { it.symbol }
        val updated = answers.groupBy { it.symbol }.map { (symbol, list) ->
            val row = existing[symbol]
            var record = row?.toRecord() ?: PhonemeRecord(symbol)
            list.sortedBy { it.at }.forEach { record = record.record(it.correct, it.at) }
            val card = row?.toCard() ?: scheduler.newCard(now)
            val rating = Mastery.sessionRating(list.count { it.correct }, list.size)
            val next = scheduler.review(card, rating, now)
            record = record.copy(phase = next.phase, due = next.due)
            if (record.masteredAt == null && Mastery.meetsMastery(record)) record = record.copy(masteredAt = now)
            record.toEntity(next)
        }
        val session = PhonemeSessionEntity(startedAt = startedAt.toEpochMilli(), finishedAt = now.toEpochMilli(), mode = mode,
            total = answers.size, correct = answers.count { it.correct })
        dao.saveSession(
            session,
            answers.map { PhonemeAttemptEntity(sessionId = 0, symbol = it.symbol, exerciseType = it.exerciseType, correct = it.correct, at = it.at.toEpochMilli()) },
            updated,
        )
        sync().phonemesChanged(updated)
        sync().drillSessionAdded(session)
    }
}

private fun PhonemeProgressEntity.toRecord() = PhonemeRecord(
    symbol = symbol,
    attempts = attempts,
    correct = correct,
    recentBits = recentBits,
    recentCount = recentCount,
    lastPracticedAt = lastPracticedAt?.let(Instant::ofEpochMilli),
    masteredAt = masteredAt?.let(Instant::ofEpochMilli),
    phase = CardPhase.of(phase),
    due = dueAt?.let(Instant::ofEpochMilli),
)

private fun PhonemeProgressEntity.toCard() = SrsCard(
    phase = CardPhase.of(phase),
    step = step,
    stability = stability,
    difficulty = difficulty,
    due = Instant.ofEpochMilli(dueAt ?: 0),
    lastReview = lastReviewAt?.let(Instant::ofEpochMilli),
)

private fun PhonemeRecord.toEntity(card: SrsCard) = PhonemeProgressEntity(
    symbol = symbol,
    attempts = attempts,
    correct = correct,
    recentBits = recentBits,
    recentCount = recentCount,
    lastPracticedAt = lastPracticedAt?.toEpochMilli(),
    masteredAt = masteredAt?.toEpochMilli(),
    phase = card.phase.value,
    step = card.step,
    stability = card.stability,
    difficulty = card.difficulty,
    dueAt = card.due.toEpochMilli(),
    lastReviewAt = card.lastReview?.toEpochMilli(),
)
