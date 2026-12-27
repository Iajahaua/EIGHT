package com.bynge.core.subtitle.external

import com.bynge.core.BuildConfig

import com.bynge.core.model.SubtitleTrack
import com.bynge.core.network.DohDns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

@Serializable
data class SubDlResponse(
    val status: Boolean = false,
    val subtitles: List<SubDlSubtitleItem> = emptyList()
)

@Serializable
data class SubDlSubtitleItem(
    val release_name: String = "",
    val name: String = "",
    val lang: String = "",
    val author: String = "",
    val url: String = "",
    val hearing_impaired: Boolean = false
)

class SubDlClient(
    private val apiKey: String = DEFAULT_API_KEY,
    private val httpClient: OkHttpClient = DohDns.createOkHttpClient()
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun searchSubtitles(
        tmdbId: String? = null,
        imdbId: String? = null,
        type: String = "movie", // "movie" or "tv"
        season: Int? = null,
        episode: Int? = null,
        language: String = "en"
    ): Result<List<SubtitleTrack>> = withContext(Dispatchers.IO) {
        try {
            val urlBuilder = StringBuilder("https://api.subdl.com/api/v1/subtitles?api_key=$apiKey")
            if (!tmdbId.isNullOrBlank()) urlBuilder.append("&tmdb_id=$tmdbId")
            if (!imdbId.isNullOrBlank()) urlBuilder.append("&imdb_id=$imdbId")
            urlBuilder.append("&type=$type")
            if (season != null && season > 0) urlBuilder.append("&season_number=$season")
            if (episode != null && episode > 0) urlBuilder.append("&episode_number=$episode")
            val cleanLang = language.trim().lowercase()
            if (cleanLang.isNotBlank() && cleanLang != "all") {
                urlBuilder.append("&languages=$cleanLang")
            }

            val request = Request.Builder()
                .url(urlBuilder.toString())
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException("SubDL HTTP ${response.code}"))
                }
                val body = response.body?.string() ?: ""
                val parsed = json.decodeFromString<SubDlResponse>(body)
                val tracks = parsed.subtitles.take(16).mapNotNull { sub ->
                    if (sub.url.isBlank()) return@mapNotNull null
                    val fullUrl = if (sub.url.startsWith("http")) sub.url else "https://dl.subdl.com${sub.url}"
                    val codeLabel = sub.lang.ifBlank { cleanLang.takeIf { it.isNotBlank() && it != "all" } ?: "EN" }.uppercase()
                    val releaseTitle = sub.release_name.ifBlank { sub.name }.trim()
                    val label = if (releaseTitle.isNotBlank()) {
                        "$codeLabel · ${releaseTitle.take(26)}"
                    } else {
                        "$codeLabel (SubDL)"
                    }
                    SubtitleTrack(
                        url = fullUrl,
                        language = label
                    )
                }
                Result.success(tracks)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        val DEFAULT_API_KEY: String = BuildConfig.SUBDL_API_KEY

        @Volatile
        private var instance: SubDlClient? = null

        fun getInstance(): SubDlClient {
            return instance ?: synchronized(this) {
                instance ?: SubDlClient().also { instance = it }
            }
        }
    }
}
