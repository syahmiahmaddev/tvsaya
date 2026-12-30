package com.movir.tv.data

import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object TmdbClient {
    private const val API_KEY = "3e20e76d6d210b6cb128d17d233b64dc"
    private val BASE_URLS = listOf(
        "https://api.themoviedb.org/3",
        "https://api.tmdb.org/3"
    )

    private val gson = Gson()
    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    data class CategorySpec(
        val id: String,
        val title: String,
        val paths: List<String>,
        val forcedType: String? = null
    )

    val homeCategories = listOf(
        CategorySpec("trending", "Trending Now", listOf("/trending/all/day")),
        CategorySpec("popular_movies", "Popular Movies", listOf("/movie/popular"), "movie"),
        CategorySpec("popular_tv", "Popular TV Shows", listOf("/tv/popular"), "tv"),
        CategorySpec(
            "anime",
            "Anime",
            listOf(
                "/discover/tv?sort_by=popularity.desc&with_genres=16&with_original_language=ja",
                "/discover/movie?sort_by=popularity.desc&with_genres=16&with_original_language=ja"
            )
        ),
        CategorySpec(
            "action",
            "Action & Adventure",
            listOf(
                "/discover/movie?sort_by=popularity.desc&with_genres=28",
                "/discover/tv?sort_by=popularity.desc&with_genres=10759"
            )
        ),
        CategorySpec(
            "scifi",
            "Sci-Fi & Fantasy",
            listOf(
                "/discover/movie?sort_by=popularity.desc&with_genres=878",
                "/discover/tv?sort_by=popularity.desc&with_genres=10765"
            )
        ),
        CategorySpec(
            "horror",
            "Horror",
            listOf("/discover/movie?sort_by=popularity.desc&with_genres=27&without_genres=35,10751,10749,16&vote_count.gte=30"),
            "movie"
        ),
        CategorySpec(
            "comedy",
            "Comedy",
            listOf(
                "/discover/movie?sort_by=popularity.desc&with_genres=35",
                "/discover/tv?sort_by=popularity.desc&with_genres=35"
            )
        ),
        CategorySpec(
            "top_rated",
            "Top Rated",
            listOf(
                "/discover/movie?sort_by=vote_average.desc&vote_count.gte=1200",
                "/discover/tv?sort_by=vote_average.desc&vote_count.gte=600"
            )
        )
    )

    private suspend fun getJson(path: String): String = withContext(Dispatchers.IO) {
        val sep = if (path.contains("?")) "&" else "?"
        var lastError: Exception? = null

        for (base in BASE_URLS) {
            val url = "$base$path${sep}api_key=$API_KEY"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .build()
            try {
                http.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string()
                        if (!body.isNullOrBlank()) return@withContext body
                    } else {
                        lastError = IOException("HTTP ${resp.code} from $base")
                    }
                }
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IOException("All TMDB mirrors failed for $path")
    }

    suspend fun fetchCategory(spec: CategorySpec): CategoryRow = coroutineScope {
        val lists = spec.paths.mapIndexed { idx, p ->
            async {
                runCatching {
                    val body = getJson(p)
                    val parsed = gson.fromJson(body, TmdbPagedResponse::class.java)
                    val inferredType = spec.forcedType ?: when {
                        p.contains("/tv") -> "tv"
                        p.contains("/movie") -> "movie"
                        else -> null
                    }
                    parsed.results.map { item ->
                        if (item.mediaType == null && inferredType != null) {
                            item.copy(mediaType = inferredType)
                        } else {
                            item
                        }
                    }
                }.getOrDefault(emptyList())
            }
        }.awaitAll()

        val merged = lists.flatten()
            .filter { !it.posterPath.isNullOrBlank() }
            .distinctBy { "${it.resolvedType}:${it.id}" }
            .take(24)

        CategoryRow(spec.id, spec.title, merged)
    }

    suspend fun fetchAllHomeCategories(): List<CategoryRow> = coroutineScope {
        homeCategories.map { spec ->
            async { fetchCategory(spec) }
        }.awaitAll().filter { it.items.isNotEmpty() }
    }

    suspend fun searchMulti(query: String): List<MediaItem> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val encoded = withContext(Dispatchers.IO) { URLEncoder.encode(trimmed, "UTF-8") }
        val body = getJson("/search/multi?query=$encoded&include_adult=false")
        val parsed = gson.fromJson(body, TmdbPagedResponse::class.java)
        return parsed.results.filter {
            (it.mediaType == "movie" || it.mediaType == "tv") && !it.posterPath.isNullOrBlank()
        }
    }

    suspend fun getDetails(tmdbId: Int, mediaType: String): MediaItem {
        val type = if (mediaType == "tv") "tv" else "movie"
        val body = getJson("/$type/$tmdbId")
        return gson.fromJson(body, MediaItem::class.java).copy(mediaType = type)
    }

    suspend fun getSeasonEpisodes(tvId: Int, seasonNumber: Int): List<EpisodeItem> {
        val body = getJson("/tv/$tvId/season/$seasonNumber")
        return gson.fromJson(body, SeasonDetailsResponse::class.java).episodes
    }

    suspend fun getRecommendations(tmdbId: Int, mediaType: String): List<MediaItem> {
        val type = if (mediaType == "tv") "tv" else "movie"
        val body = getJson("/$type/$tmdbId/recommendations")
        val parsed = gson.fromJson(body, TmdbPagedResponse::class.java)
        return parsed.results
            .filter { !it.posterPath.isNullOrBlank() }
            .map { if (it.mediaType == null) it.copy(mediaType = type) else it }
            .take(15)
    }
}
