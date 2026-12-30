package com.movir.tv.player

import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class SubtitleTrack(
    val id: String,
    val url: String,
    val language: String,
    val label: String,
    val mimeType: String,
    val source: String
)

object SubtitleRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val PREFERRED_LANG_ORDER = listOf("ms", "may", "msa", "en", "eng", "id", "ind")

    suspend fun fetchExternalSubtitles(
        tmdbId: Int,
        mediaType: String,
        season: Int = 1,
        episode: Int = 1
    ): List<SubtitleTrack> = withContext(Dispatchers.IO) {
        if (tmdbId <= 0) return@withContext emptyList()
        val apiUrl = if (mediaType == "tv") {
            "https://sub.wyzie.ru/search?id=$tmdbId&season=$season&episode=$episode"
        } else {
            "https://sub.wyzie.ru/search?id=$tmdbId"
        }

        runCatching {
            val req = Request.Builder()
                .url(apiUrl)
                .header("User-Agent", "MovirTV/1.0")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val body = resp.body?.string().orEmpty()
                parseWyzieJson(body)
            }
        }.getOrDefault(emptyList())
    }

    internal fun parseWyzieJson(json: String): List<SubtitleTrack> {
        if (json.isBlank()) return emptyList()
        val root = runCatching { JsonParser.parseString(json) }.getOrNull() ?: return emptyList()
        if (!root.isJsonArray) return emptyList()

        val tracks = mutableListOf<SubtitleTrack>()
        root.asJsonArray.forEachIndexed { idx, el ->
            if (!el.isJsonObject) return@forEachIndexed
            val obj = el.asJsonObject
            val url = obj.get("url")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
            if (url.isBlank()) return@forEachIndexed

            val lang = obj.get("language")?.takeIf { !it.isJsonNull }?.asString?.trim()?.lowercase()
                ?: "und"
            val display = obj.get("display")?.takeIf { !it.isJsonNull }?.asString?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: lang.uppercase()
            val format = obj.get("format")?.takeIf { !it.isJsonNull }?.asString?.trim()?.lowercase()
                ?: ""

            val mimeType = when {
                format == "srt" || url.lowercase().contains(".srt") -> "application/x-subrip"
                else -> "text/vtt"
            }

            tracks.add(
                SubtitleTrack(
                    id = "wyzie_${idx}_$lang",
                    url = url,
                    language = normalizeLanguageCode(lang),
                    label = "$display (Wyzie)",
                    mimeType = mimeType,
                    source = "Wyzie"
                )
            )
        }

        return sortPreferred(tracks.distinctBy { it.url })
    }

    fun fromSniffedUrl(url: String, index: Int): SubtitleTrack {
        val lower = url.lowercase()
        val lang = when {
            lower.contains("malay") || lower.contains(".ms.") || lower.contains("_ms.") || lower.contains("/ms/") -> "ms"
            lower.contains("indo") || lower.contains(".id.") || lower.contains("_id.") || lower.contains("/id/") -> "id"
            lower.contains("eng") || lower.contains(".en.") || lower.contains("_en.") || lower.contains("/en/") -> "en"
            else -> "und"
        }
        val langName = when (lang) {
            "ms" -> "Malay"
            "id" -> "Indonesian"
            "en" -> "English"
            else -> "Stream Track #$index"
        }
        return SubtitleTrack(
            id = "sniffed_$index",
            url = url,
            language = lang,
            label = "$langName (Server)",
            mimeType = AdShield.inferSubtitleMimeType(url),
            source = "Server"
        )
    }

    fun mergeTracks(sniffed: List<SubtitleTrack>, external: List<SubtitleTrack>): List<SubtitleTrack> {
        return sortPreferred((sniffed + external).distinctBy { it.url })
    }

    private fun normalizeLanguageCode(code: String): String = when (code.lowercase()) {
        "may", "msa", "malay" -> "ms"
        "eng", "english" -> "en"
        "ind", "indonesian" -> "id"
        else -> code.lowercase()
    }

    private fun sortPreferred(tracks: List<SubtitleTrack>): List<SubtitleTrack> {
        return tracks.sortedBy { track ->
            val idx = PREFERRED_LANG_ORDER.indexOf(track.language.lowercase())
            if (idx >= 0) idx else PREFERRED_LANG_ORDER.size
        }
    }
}
