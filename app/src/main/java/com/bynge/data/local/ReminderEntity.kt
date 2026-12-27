package com.bynge.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "reminders",
    indices = [
        Index(value = ["profileId", "releaseDateIso"])
    ]
)
data class ReminderEntity(
    @PrimaryKey val id: String,
    val profileId: String,
    val mediaId: String,
    val tmdbId: Long? = null,
    val mediaType: String,
    val title: String,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val releaseDateIso: String? = null,
    val nextEpisodeLabel: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val lastCheckedMs: Long = 0L
) {
    companion object {
        fun buildId(profileId: String, mediaType: String, mediaId: String): String =
            "${profileId.trim()}::${mediaType.trim().uppercase()}::${mediaId.trim()}"
    }
}
