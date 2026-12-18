package app.mamenglish.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v1 → v2: phoneme progress for the Sounds module. Additive only, so existing vocabulary cards,
 * review logs and lesson progress are untouched. The SQL matches Room's generated schema exactly
 * (checked in CI by scripts/check_room_migration.py against app/schemas/.../2.json).
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_1_2_SQL.forEach(db::execSQL)
    }
}

internal val MIGRATION_1_2_SQL = listOf(
    "CREATE TABLE IF NOT EXISTS `phoneme_progress` (`symbol` TEXT NOT NULL, `attempts` INTEGER NOT NULL, `correct` INTEGER NOT NULL, `recentBits` INTEGER NOT NULL, `recentCount` INTEGER NOT NULL, `lastPracticedAt` INTEGER, `masteredAt` INTEGER, `phase` INTEGER NOT NULL, `step` INTEGER, `stability` REAL, `difficulty` REAL, `dueAt` INTEGER, `lastReviewAt` INTEGER, PRIMARY KEY(`symbol`))",
    "CREATE TABLE IF NOT EXISTS `phoneme_session` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `startedAt` INTEGER NOT NULL, `finishedAt` INTEGER NOT NULL, `mode` TEXT NOT NULL, `total` INTEGER NOT NULL, `correct` INTEGER NOT NULL)",
    "CREATE INDEX IF NOT EXISTS `index_phoneme_session_finishedAt` ON `phoneme_session` (`finishedAt`)",
    "CREATE TABLE IF NOT EXISTS `phoneme_attempt` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, `symbol` TEXT NOT NULL, `exerciseType` TEXT NOT NULL, `correct` INTEGER NOT NULL, `at` INTEGER NOT NULL)",
    "CREATE INDEX IF NOT EXISTS `index_phoneme_attempt_symbol` ON `phoneme_attempt` (`symbol`)",
)
