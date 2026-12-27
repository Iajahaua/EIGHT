package com.bynge.universe

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.json.JSONArray

@Serializable
data class UniverseEntry(
    val id: String,
    val title: String,
    val seasonLabel: String? = null,
    val releaseDate: String = "",
    val displayDate: String = "",
    val year: Int = 0,
    val format: String = "movie",
    val continuity: String = "mainline",
    val phase: String = "",
    val phaseSubtitle: String? = null,
    val tmdbId: Int? = null,
    val mediaType: String? = null,
    val note: String? = null
)

@Serializable
data class UniverseMeta(
    val id: String,
    val name: String,
    val shortName: String,
    val region: String = "Global",
    val span: String = "",
    val tagline: String = "",
    val description: String = "",
    val mainlineLabel: String = "Mainline",
    val legacyLabel: String? = null,
    val alternateLabel: String? = null,
    val featuredTmdbId: Int = 0,
    val featuredMediaType: String = "movie",
    val entries: List<UniverseEntry> = emptyList()
)

object UniverseRepository {
    @Volatile
    private var cachedUniverses: List<UniverseMeta>? = null

    /**
     * Parses `bynge/universe_catalog.json` via Android's built-in `org.json` so R8 release
     * minification can never strip serializer metadata and silently leave the screen empty.
     */
    suspend fun loadCatalog(context: Context): List<UniverseMeta> = withContext(Dispatchers.IO) {
        cachedUniverses?.let { return@withContext it }
        val loaded = try {
            val raw = context.assets.open("bynge/universe_catalog.json").bufferedReader().use { it.readText() }
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val u = arr.optJSONObject(i) ?: continue
                    val entriesArr = u.optJSONArray("entries")
                    val entries = if (entriesArr != null) {
                        buildList(entriesArr.length()) {
                            for (j in 0 until entriesArr.length()) {
                                val e = entriesArr.optJSONObject(j) ?: continue
                                val tmdbRaw = if (e.has("tmdbId") && !e.isNull("tmdbId")) e.optInt("tmdbId", 0) else 0
                                add(
                                    UniverseEntry(
                                        id = e.optString("id"),
                                        title = e.optString("title"),
                                        seasonLabel = e.optString("seasonLabel").takeIf { it.isNotBlank() && !e.isNull("seasonLabel") },
                                        releaseDate = e.optString("releaseDate"),
                                        displayDate = e.optString("displayDate"),
                                        year = e.optInt("year", 0),
                                        format = e.optString("format", "movie"),
                                        continuity = e.optString("continuity", "mainline"),
                                        phase = e.optString("phase"),
                                        phaseSubtitle = e.optString("phaseSubtitle").takeIf { it.isNotBlank() && !e.isNull("phaseSubtitle") },
                                        tmdbId = tmdbRaw.takeIf { it > 0 },
                                        mediaType = e.optString("mediaType").takeIf { it.isNotBlank() && !e.isNull("mediaType") },
                                        note = e.optString("note").takeIf { it.isNotBlank() && !e.isNull("note") }
                                    )
                                )
                            }
                        }
                    } else emptyList()

                    add(
                        UniverseMeta(
                            id = u.optString("id"),
                            name = u.optString("name"),
                            shortName = u.optString("shortName"),
                            region = u.optString("region", "Global"),
                            span = u.optString("span"),
                            tagline = u.optString("tagline"),
                            description = u.optString("description"),
                            mainlineLabel = u.optString("mainlineLabel", "Mainline"),
                            legacyLabel = u.optString("legacyLabel").takeIf { it.isNotBlank() && !eNullCheck(u, "legacyLabel") },
                            alternateLabel = u.optString("alternateLabel").takeIf { it.isNotBlank() && !u.isNull("alternateLabel") },
                            featuredTmdbId = u.optInt("featuredTmdbId", 0),
                            featuredMediaType = u.optString("featuredMediaType", "movie"),
                            entries = entries
                        )
                    )
                }
            }
        } catch (t: Throwable) {
            android.util.Log.e("UniverseRepository", "Failed to load universe_catalog.json", t)
            emptyList()
        }
        if (loaded.isNotEmpty()) {
            cachedUniverses = loaded
        }
        loaded
    }

    private fun eNullCheck(obj: org.json.JSONObject, key: String): Boolean = obj.isNull(key)
}
