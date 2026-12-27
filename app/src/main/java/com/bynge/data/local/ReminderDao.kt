package com.bynge.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders WHERE profileId = :profileId ORDER BY CASE WHEN releaseDateIso IS NULL OR releaseDateIso = '' THEN 1 ELSE 0 END ASC, releaseDateIso ASC, createdAtMs DESC")
    fun observeForProfile(profileId: String): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE profileId = :profileId ORDER BY createdAtMs DESC")
    suspend fun getForProfile(profileId: String): List<ReminderEntity>

    @Query("SELECT * FROM reminders ORDER BY createdAtMs DESC")
    suspend fun getAll(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ReminderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ReminderEntity)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE reminders SET releaseDateIso = COALESCE(:releaseDateIso, releaseDateIso), nextEpisodeLabel = COALESCE(:nextEpisodeLabel, nextEpisodeLabel), lastCheckedMs = :checkedAtMs WHERE id = :id")
    suspend fun updateAirDate(
        id: String,
        releaseDateIso: String?,
        nextEpisodeLabel: String?,
        checkedAtMs: Long
    )
}
