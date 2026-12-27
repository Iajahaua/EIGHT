package com.bynge.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

@Database(
    entities = [
        WatchlistEntity::class,
        PlaybackHistoryEntity::class,
        TopTenEntity::class,
        DownloadAuthContextEntity::class,
        ReminderEntity::class
    ],
    version = 9,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun watchlistDao(): WatchlistDao
    abstract fun playbackHistoryDao(): PlaybackHistoryDao
    abstract fun topTenDao(): TopTenDao
    abstract fun downloadAuthContextDao(): DownloadAuthContextDao
    abstract fun reminderDao(): ReminderDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        val MIGRATION_6_7: Migration = AppMigrations.MIGRATION_6_7
        val MIGRATION_7_8: Migration = AppMigrations.MIGRATION_7_8
        val MIGRATION_8_9: Migration = AppMigrations.MIGRATION_8_9

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "euthopiar_database"
                )
                .addMigrations(*AppMigrations.ALL_MIGRATIONS)
                // Only legacy pre-schema databases (v1-v5, for which no exported Room schema JSON exists)
                // fall back to destructive recreation; v6+ upgrades always migrate non-destructively.
                .fallbackToDestructiveMigrationFrom(1, 2, 3, 4, 5)
                .build()
                .also { instance = it }
            }
        }
    }
}
