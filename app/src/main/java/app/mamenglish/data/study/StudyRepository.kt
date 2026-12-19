package app.mamenglish.data.study

import app.mamenglish.data.db.CardEntity
import app.mamenglish.data.db.LessonProgressEntity
import app.mamenglish.data.db.ReviewLogEntity
import app.mamenglish.data.db.StudyDao
import app.mamenglish.data.settings.SettingsRepository
import app.mamenglish.data.sync.NoSync
import app.mamenglish.data.sync.SyncSink
import app.mamenglish.domain.practice.ExerciseType
import app.mamenglish.domain.srs.CardPhase
import app.mamenglish.domain.srs.FsrsConfig
import app.mamenglish.domain.srs.FsrsScheduler
import app.mamenglish.domain.srs.Rating
import app.mamenglish.domain.srs.SrsCard
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.Instant

/** Single entry point for everything that mutates learning progress. */
class StudyRepository(
    private val dao: StudyDao,
    private val settings: SettingsRepository,
    private val clock: Clock,
    private val sync: () -> SyncSink = { NoSync },
) {
    fun now(): Instant = clock.instant()

    private suspend fun scheduler(): FsrsScheduler {
        val retention = settings.settings.first().desiredRetention.toDouble()
        return FsrsScheduler(FsrsConfig(desiredRetention = retention))
    }

    suspend fun dueCards(limit: Int): List<CardEntity> = dao.dueCards(now().toEpochMilli(), limit)

    suspend fun cards(wordIds: List<String>): Map<String, CardEntity> =
        dao.cards(wordIds).associateBy { it.wordId }

    /**
     * Applies one graded retrieval attempt. Creates the card on first contact, so a word enters
     * the SRS deck the moment it is first practised in a lesson.
     */
    suspend fun recordReview(wordId: String, rating: Rating, type: ExerciseType, elapsedMs: Long): CardEntity {
        val now = now()
        val existing = dao.card(wordId)
        val scheduler = scheduler()
        val before = existing?.toDomain() ?: scheduler.newCard(now)
        val after = scheduler.review(before, rating, now)
        val wasReview = existing?.phase == CardPhase.Review.value
        val entity = CardEntity(
            wordId = wordId,
            phase = after.phase.value,
            step = after.step,
            stability = after.stability,
            difficulty = after.difficulty,
            dueAt = after.due.toEpochMilli(),
            lastReviewAt = after.lastReview?.toEpochMilli(),
            reps = (existing?.reps ?: 0) + 1,
            lapses = (existing?.lapses ?: 0) + if (wasReview && rating == Rating.Again) 1 else 0,
        )
        val log = ReviewLogEntity(
            wordId = wordId,
            rating = rating.value,
            exerciseType = type.name,
            elapsedMs = elapsedMs,
            reviewedAt = now.toEpochMilli(),
        )
        dao.saveReview(entity, log)
        sync().cardsChanged(listOf(entity))
        sync().logsAdded(listOf(log))
        return entity
    }

    /**
     * One practice session's result for a word: a single FSRS review (so several activities in one
     * session don't count as several spaced reviews), plus one log row per activity so accuracy can
     * be tracked per recall dimension.
     */
    suspend fun recordPractice(wordId: String, rating: Rating, attempts: List<Pair<String, Rating>>, elapsedMs: Long): CardEntity {
        val now = now()
        val existing = dao.card(wordId)
        val scheduler = scheduler()
        val before = existing?.toDomain() ?: scheduler.newCard(now)
        val after = scheduler.review(before, rating, now)
        val wasReview = existing?.phase == CardPhase.Review.value
        val entity = CardEntity(
            wordId = wordId,
            phase = after.phase.value,
            step = after.step,
            stability = after.stability,
            difficulty = after.difficulty,
            dueAt = after.due.toEpochMilli(),
            lastReviewAt = after.lastReview?.toEpochMilli(),
            reps = (existing?.reps ?: 0) + 1,
            lapses = (existing?.lapses ?: 0) + if (wasReview && rating == Rating.Again) 1 else 0,
        )
        val per = if (attempts.isEmpty()) 0 else elapsedMs / attempts.size
        val logs = attempts.map { (type, r) ->
            ReviewLogEntity(wordId = wordId, rating = r.value, exerciseType = type, elapsedMs = per, reviewedAt = now.toEpochMilli())
        }
        dao.savePractice(entity, logs)
        sync().cardsChanged(listOf(entity))
        sync().logsAdded(logs)
        return entity
    }

    /** "Mark as learning": puts the word in the deck, due now, without counting a review. */
    suspend fun addToDeck(wordId: String) {
        val card = FsrsScheduler().newCard(now())
        val entity = CardEntity(wordId, card.phase.value, card.step, null, null, card.due.toEpochMilli(), null, 0, 0)
        dao.insertCardIfAbsent(entity)
        dao.card(wordId)?.takeIf { it == entity }?.let { sync().cardsChanged(listOf(it)) }
    }

    fun observeCards(): Flow<List<CardEntity>> = dao.observeCards()
    fun observeWeakIds(limit: Int = 50): Flow<List<String>> = dao.observeWeakIds(limit)
    fun observeLogStats(since: Instant) = dao.observeLogStats(since.toEpochMilli())

    suspend fun completeLesson(lessonId: String, scorePercent: Int) {
        val best = maxOf(scorePercent, dao.lessonProgress(lessonId)?.bestScorePercent ?: 0)
        val row = LessonProgressEntity(lessonId, now().toEpochMilli(), best)
        dao.saveLessonProgress(row)
        sync().lessonChanged(row)
    }

    fun observeCardIds(): Flow<List<String>> = dao.observeCardIds()
    suspend fun logsSince(since: Instant): List<ReviewLogEntity> = dao.logsSince(since.toEpochMilli())
    suspend fun existingCardIds(ids: List<String>): Set<String> =
        ids.chunked(900).flatMap { dao.existingIds(it) }.toSet()

    fun observeLessonProgress(): Flow<List<LessonProgressEntity>> = dao.observeLessonProgress()
    fun observeDueCount(at: Instant): Flow<Int> = dao.observeDueCount(at.toEpochMilli())
    fun observeNextDue(at: Instant): Flow<Long?> = dao.observeNextDue(at.toEpochMilli())
    fun observeLearnedCount(): Flow<Int> = dao.observeLearnedCount()
    fun observeCardCount(): Flow<Int> = dao.observeCardCount()
    fun observeActivitySince(since: Instant): Flow<List<Long>> = dao.observeActivitySince(since.toEpochMilli())
}

fun CardEntity.toDomain(): SrsCard = SrsCard(
    phase = CardPhase.of(phase),
    step = step,
    stability = stability,
    difficulty = difficulty,
    due = Instant.ofEpochMilli(dueAt),
    lastReview = lastReviewAt?.let(Instant::ofEpochMilli),
)
