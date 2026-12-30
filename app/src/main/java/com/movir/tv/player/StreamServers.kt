package com.movir.tv.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class StreamServer(
    val id: String,
    val name: String,
    val tag: String,
    val priority: Int
) {
    fun buildUrl(tmdbId: Int, mediaType: String, season: Int = 1, episode: Int = 1, resumeSec: Int = 0): String {
        val isTv = mediaType == "tv"
        val validResume = if (resumeSec in 10..86400) resumeSec else 0
        return when (id) {
            "vidy" -> {
                val p = if (validResume > 0) "?progress=$validResume" else ""
                if (isTv) "https://www.vidy.st/tv/$tmdbId/$season/$episode$p"
                else "https://www.vidy.st/movie/$tmdbId$p"
            }
            "cld" -> {
                if (isTv) "https://flaxmovies.xyz/tv/$tmdbId/$season/$episode"
                else "https://flaxmovies.xyz/movie/$tmdbId"
            }
            "tet" -> {
                val s = if (validResume > 0) "?startAt=$validResume" else ""
                if (isTv) "https://vidlink.pro/tv/$tmdbId/$season/$episode$s"
                else "https://vidlink.pro/movie/$tmdbId$s"
            }
            "prime" -> {
                if (isTv) "https://embedmaster.link/d680vgv7dhiapy8k/tv/$tmdbId/$season/$episode"
                else "https://embedmaster.link/d680vgv7dhiapy8k/movie/$tmdbId"
            }
            "cinemaos" -> {
                if (isTv) "https://cinemaos.tech/player/$tmdbId/$season/$episode"
                else "https://cinemaos.tech/player/$tmdbId"
            }
            else -> "https://www.vidy.st/movie/$tmdbId"
        }
    }
}

data class ServerHealth(
    val server: StreamServer,
    val isHealthy: Boolean,
    val latencyMs: Long
)

object StreamServers {
    val ALL = listOf(
        StreamServer("vidy", "Vidy", "HD • Utama", 1),
        StreamServer("cld", "CLD", "Ads Free", 2),
        StreamServer("tet", "Tet", "Fast", 3),
        StreamServer("prime", "Prime", "Mirror", 4),
        StreamServer("cinemaos", "Cimo", "Dub/Alt", 5)
    )

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun getById(id: String): StreamServer = ALL.firstOrNull { it.id == id } ?: ALL.first()

    suspend fun probeAll(tmdbId: Int, mediaType: String, season: Int = 1, episode: Int = 1): List<ServerHealth> =
        coroutineScope {
            ALL.map { server ->
                async(Dispatchers.IO) {
                    val url = server.buildUrl(tmdbId, mediaType, season, episode, 0)
                    val start = System.currentTimeMillis()
                    val ok = runCatching {
                        val req = Request.Builder()
                            .url(url)
                            .header("User-Agent", "Mozilla/5.0 (Linux; Android 13; Android TV) AppleWebKit/537.36 Chrome/124.0.0.0 Safari/537.36")
                            .get()
                            .build()
                        probeClient.newCall(req).execute().use { resp ->
                            resp.code in 200..399
                        }
                    }.getOrDefault(false)
                    val latency = System.currentTimeMillis() - start
                    ServerHealth(server, ok, latency)
                }
            }.awaitAll().sortedWith(
                compareByDescending<ServerHealth> { it.isHealthy }.thenBy { it.server.priority }
            )
        }
}
