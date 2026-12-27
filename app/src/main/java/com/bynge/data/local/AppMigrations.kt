package com.bynge.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Room schema migrations for [AppDatabase].
 *
 * Schema history in `app/schemas/com.bynge.data.local.AppDatabase/`:
 * - v6 (`c7712174e95a22e0bd9803f677acda8d`): earliest exported schema.
 * - v7 (`b1c1e843a4d118ac1632edbe6c44d8a6`): adds `download_auth_context`.
 * - v8 (`05d95d5ec411e58942b2891295424783`): adds sync columns to `playback_history` and `watchlist`.
 * - v9: adds `reminders` table for Remind Me & live TMDB air-date tracking.
 */
object AppMigrations {
    val MIGRATION_6_7: Migration = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `download_auth_context` (
                    `downloadId` TEXT NOT NULL,
                    `headersJson` TEXT NOT NULL,
                    `scraperId` TEXT,
                    `mediaType` TEXT,
                    `videoId` TEXT,
                    `season` INTEGER,
                    `episode` INTEGER,
                    `updatedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`downloadId`)
                )
                """.trimIndent()
            )
        }
    }

    val MIGRATION_7_8: Migration = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `playback_history` ADD COLUMN `isDirty` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `playback_history` ADD COLUMN `isDeleted` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `playback_history` ADD COLUMN `clientUpdatedAtMs` INTEGER NOT NULL DEFAULT 0")

            db.execSQL("ALTER TABLE `watchlist` ADD COLUMN `isDirty` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `watchlist` ADD COLUMN `isDeleted` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `watchlist` ADD COLUMN `clientUpdatedAtMs` INTEGER NOT NULL DEFAULT 0")
        }
    }

    val MIGRATION_8_9: Migration = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `reminders` (
                    `id` TEXT NOT NULL,
                    `profileId` TEXT NOT NULL,
                    `mediaId` TEXT NOT NULL,
                    `tmdbId` INTEGER,
                    `mediaType` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `posterUrl` TEXT,
                    `backdropUrl` TEXT,
                    `releaseDateIso` TEXT,
                    `nextEpisodeLabel` TEXT,
                    `createdAtMs` INTEGER NOT NULL,
                    `lastCheckedMs` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_reminders_profileId_releaseDateIso` ON `reminders` (`profileId`, `releaseDateIso`)"
            )
        }
    }

    val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
}
