package app.mamenglish.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Per-phoneme exercise record and its spaced-repetition card (FSRS fields as in [CardEntity]). */
@Entity(tableName = "phoneme_progress")
data class PhonemeProgressEntity(
    @PrimaryKey val symbol: String,
    val attempts: Int,
    val correct: Int,
    val recentBits: Int,
    val recentCount: Int,
    val lastPracticedAt: Long?,
    val masteredAt: Long?,
    val phase: Int,
    val step: Int?,
    val stability: Double?,
    val difficulty: Double?,
    val dueAt: Long?,
    val lastReviewAt: Long?,
)

/** One completed listening-drill session (exercise history; also counts towards the streak). */
@Entity(tableName = "phoneme_session", indices = [Index("finishedAt")])
data class PhonemeSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val finishedAt: Long,
    val mode: String,
    val total: Int,
    val correct: Int,
)

/** Individual answers, for per-exercise-type accuracy and future model tuning. */
@Entity(tableName = "phoneme_attempt", indices = [Index("symbol")])
data class PhonemeAttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val symbol: String,
    val exerciseType: String,
    val correct: Boolean,
    val at: Long,
)

data class TypeAccuracy(val exerciseType: String, val total: Int, val correct: Int)

@Dao
abstract class PhonicsDao {
    @Query("SELECT * FROM phoneme_progress")
    abstract fun observeProgress(): Flow<List<PhonemeProgressEntity>>

    @Query("SELECT * FROM phoneme_progress")
    abstract suspend fun progress(): List<PhonemeProgressEntity>

    @Query("SELECT * FROM phoneme_session ORDER BY finishedAt DESC LIMIT :limit")
    abstract fun observeSessions(limit: Int): Flow<List<PhonemeSessionEntity>>

    @Query("SELECT exerciseType, COUNT(*) AS total, SUM(correct) AS correct FROM phoneme_attempt GROUP BY exerciseType")
    abstract fun observeTypeAccuracy(): Flow<List<TypeAccuracy>>

    @Upsert
    abstract suspend fun upsert(rows: List<PhonemeProgressEntity>)

    @Insert
    abstract suspend fun insertSession(s: PhonemeSessionEntity): Long

    @Insert
    abstract suspend fun insertAttempts(a: List<PhonemeAttemptEntity>)

    @Query("SELECT * FROM phoneme_session")
    abstract suspend fun allSessions(): List<PhonemeSessionEntity>

    @Insert
    abstract suspend fun insertSessions(s: List<PhonemeSessionEntity>)

    @Transaction
    open suspend fun saveSession(session: PhonemeSessionEntity, attempts: List<PhonemeAttemptEntity>, progress: List<PhonemeProgressEntity>) {
        val id = insertSession(session)
        insertAttempts(attempts.map { it.copy(sessionId = id) })
        upsert(progress)
    }
}
