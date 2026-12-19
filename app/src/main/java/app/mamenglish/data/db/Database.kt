package app.mamenglish.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** SRS state of one vocabulary item. Mirrors [app.mamenglish.domain.srs.SrsCard] plus counters. */
@Entity(tableName = "card", indices = [Index("dueAt")])
data class CardEntity(
    @PrimaryKey val wordId: String,
    val phase: Int,
    val step: Int?,
    val stability: Double?,
    val difficulty: Double?,
    val dueAt: Long,
    val lastReviewAt: Long?,
    val reps: Int,
    val lapses: Int,
)

/** Append-only review history; kept so FSRS parameters can be optimised per user later. */
@Entity(tableName = "review_log", indices = [Index("wordId"), Index("reviewedAt")])
data class ReviewLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val wordId: String,
    val rating: Int,
    val exerciseType: String,
    val elapsedMs: Long,
    val reviewedAt: Long,
)

@Entity(tableName = "lesson_progress")
data class LessonProgressEntity(
    @PrimaryKey val lessonId: String,
    val completedAt: Long,
    val bestScorePercent: Int,
)

/** Review counts per exercise type ("dimension"); good = rated Hard or better. */
data class LogStat(val exerciseType: String, val total: Int, val good: Int)

@Dao
abstract class StudyDao {
    @Query("SELECT * FROM card WHERE wordId = :wordId")
    abstract suspend fun card(wordId: String): CardEntity?

    @Query("SELECT * FROM card WHERE wordId IN (:ids)")
    abstract suspend fun cards(ids: List<String>): List<CardEntity>

    @Query("SELECT * FROM card WHERE dueAt <= :now ORDER BY dueAt LIMIT :limit")
    abstract suspend fun dueCards(now: Long, limit: Int): List<CardEntity>

    @Query("SELECT COUNT(*) FROM card WHERE dueAt <= :now")
    abstract fun observeDueCount(now: Long): Flow<Int>

    /** Cards that survived at least one day-scale interval count as "learned". */
    @Query("SELECT COUNT(*) FROM card WHERE phase = 2")
    abstract fun observeLearnedCount(): Flow<Int>

    @Query("SELECT wordId FROM card")
    abstract fun observeCardIds(): Flow<List<String>>

    @Query("SELECT wordId FROM card WHERE wordId IN (:ids)")
    abstract suspend fun existingIds(ids: List<String>): List<String>

    @Query("SELECT COUNT(*) FROM card")
    abstract fun observeCardCount(): Flow<Int>

    @Query("SELECT MIN(dueAt) FROM card WHERE dueAt > :now")
    abstract fun observeNextDue(now: Long): Flow<Long?>

    @Upsert
    abstract suspend fun upsertCard(card: CardEntity)

    @Insert
    abstract suspend fun insertLog(log: ReviewLogEntity)

    @Transaction
    open suspend fun saveReview(card: CardEntity, log: ReviewLogEntity) {
        upsertCard(card)
        insertLog(log)
    }

    /** Study activity for streaks: vocabulary reviews plus completed listening drills. */
    @Query("SELECT reviewedAt FROM review_log WHERE reviewedAt >= :since UNION ALL SELECT finishedAt FROM phoneme_session WHERE finishedAt >= :since")
    abstract fun observeActivitySince(since: Long): Flow<List<Long>>

    @Query("SELECT * FROM card")
    abstract fun observeCards(): Flow<List<CardEntity>>

    /** Frequently forgotten or hard words first. */
    @Query("SELECT wordId FROM card WHERE lapses > 0 OR difficulty >= 7 ORDER BY lapses DESC, difficulty DESC LIMIT :limit")
    abstract fun observeWeakIds(limit: Int): Flow<List<String>>

    @Query("SELECT exerciseType, COUNT(*) AS total, SUM(rating > 1) AS good FROM review_log WHERE reviewedAt >= :since GROUP BY exerciseType")
    abstract fun observeLogStats(since: Long): Flow<List<LogStat>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertCardIfAbsent(card: CardEntity)

    @Transaction
    open suspend fun savePractice(card: CardEntity, logs: List<ReviewLogEntity>) {
        upsertCard(card)
        logs.forEach { insertLog(it) }
    }

    @Query("SELECT * FROM lesson_progress")
    abstract fun observeLessonProgress(): Flow<List<LessonProgressEntity>>

    @Query("SELECT * FROM lesson_progress WHERE lessonId = :lessonId")
    abstract suspend fun lessonProgress(lessonId: String): LessonProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun saveLessonProgress(p: LessonProgressEntity)

    // --- Cloud sync: bulk reads and merges -------------------------------------------------

    @Query("SELECT * FROM card")
    abstract suspend fun allCards(): List<CardEntity>

    @Upsert
    abstract suspend fun upsertCards(cards: List<CardEntity>)

    @Query("SELECT * FROM review_log")
    abstract suspend fun allLogs(): List<ReviewLogEntity>

    @Query("SELECT * FROM review_log WHERE reviewedAt >= :since")
    abstract suspend fun logsSince(since: Long): List<ReviewLogEntity>

    @Insert
    abstract suspend fun insertLogs(logs: List<ReviewLogEntity>)

    @Query("SELECT * FROM lesson_progress")
    abstract suspend fun allLessonProgress(): List<LessonProgressEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun saveLessonProgress(rows: List<LessonProgressEntity>)
}

@Database(
    entities = [
        CardEntity::class, ReviewLogEntity::class, LessonProgressEntity::class,
        PhonemeProgressEntity::class, PhonemeSessionEntity::class, PhonemeAttemptEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun studyDao(): StudyDao
    abstract fun phonicsDao(): PhonicsDao
}
