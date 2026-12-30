package com.movir.tv.data

import com.google.gson.annotations.SerializedName
import java.io.Serializable

data class TmdbPagedResponse(
    val page: Int = 1,
    val results: List<MediaItem> = emptyList(),
    @SerializedName("total_pages") val totalPages: Int = 1
)

data class MediaItem(
    val id: Int,
    val title: String? = null,
    val name: String? = null,
    val overview: String? = null,
    @SerializedName("poster_path") val posterPath: String? = null,
    @SerializedName("backdrop_path") val backdropPath: String? = null,
    @SerializedName("vote_average") val voteAverage: Double = 0.0,
    @SerializedName("release_date") val releaseDate: String? = null,
    @SerializedName("first_air_date") val firstAirDate: String? = null,
    @SerializedName("media_type") val mediaType: String? = null,
    @SerializedName("genre_ids") val genreIds: List<Int>? = null,
    val genres: List<Genre>? = null,
    @SerializedName("number_of_seasons") val numberOfSeasons: Int? = null,
    val seasons: List<SeasonInfo>? = null,
    val progressPercent: Int = 0,
    val resumeBadge: String? = null,
    val rankNumber: Int = 0
) : Serializable {
    val displayTitle: String
        get() = title?.takeIf { it.isNotBlank() } ?: name?.takeIf { it.isNotBlank() } ?: "Untitled"

    val resolvedType: String
        get() = when {
            mediaType == "tv" -> "tv"
            mediaType == "movie" -> "movie"
            !name.isNullOrBlank() && title.isNullOrBlank() -> "tv"
            numberOfSeasons != null -> "tv"
            else -> "movie"
        }

    val year: String
        get() = (releaseDate ?: firstAirDate ?: "").take(4)

    val posterUrl: String?
        get() = posterPath?.let { "https://image.tmdb.org/t/p/w500$it" }

    val backdropUrl: String?
        get() = backdropPath?.let { "https://image.tmdb.org/t/p/w780$it" } ?: posterUrl
}

data class Genre(
    val id: Int,
    val name: String
) : Serializable

data class SeasonInfo(
    @SerializedName("season_number") val seasonNumber: Int,
    val name: String,
    @SerializedName("episode_count") val episodeCount: Int
) : Serializable

data class SeasonDetailsResponse(
    val episodes: List<EpisodeItem> = emptyList()
)

data class EpisodeItem(
    val id: Int,
    val name: String,
    val overview: String? = null,
    @SerializedName("episode_number") val episodeNumber: Int,
    @SerializedName("season_number") val seasonNumber: Int,
    @SerializedName("still_path") val stillPath: String? = null,
    val runtime: Int? = null
) : Serializable {
    val stillUrl: String?
        get() = stillPath?.let { "https://image.tmdb.org/t/p/w500$it" }
}

data class CategoryRow(
    val id: String,
    val title: String,
    val items: List<MediaItem>
)

data class WatchHistoryEntry(
    val tmdbId: Int,
    val mediaType: String,
    val title: String,
    val posterPath: String?,
    val backdropPath: String?,
    val season: Int = 1,
    val episode: Int = 1,
    val resumeSec: Int = 0,
    val serverId: String = "vidy",
    val updatedAt: Long = System.currentTimeMillis()
)
