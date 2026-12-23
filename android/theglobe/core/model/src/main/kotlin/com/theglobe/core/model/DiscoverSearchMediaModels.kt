package com.theglobe.core.model

import kotlinx.serialization.Serializable

@Serializable
data class GlobalSearchResult(
    val id: String,
    val sourceService: ServiceType,
    val instanceId: String,
    val instanceName: String,
    val title: String,
    val subtitle: String,
    val year: Int,
    val posterUrl: String,
    val inLibrary: Boolean,
    val externalId: String = "",
    val mediaType: String = "", // movie, tv, artist
    val extraBadge: String = "",
)

@Serializable
enum class SeerrRequestStatus {
    PENDING,
    APPROVED,
    AVAILABLE,
    PROCESSING,
    DECLINED,
    NOT_REQUESTED,
}

@Serializable
data class SeerrGenre(
    val id: Int,
    val name: String,
    val mediaType: String = "movie", // movie or tv
)

@Serializable
data class SeerrCastMember(
    val id: Int,
    val name: String,
    val character: String,
    val profileUrl: String,
)

@Serializable
data class SeerrSeasonSummary(
    val seasonNumber: Int,
    val name: String,
    val episodeCount: Int,
    val airDate: String = "",
    val posterUrl: String = "",
)

@Serializable
data class SeerrDiscoverItem(
    val tmdbId: Int,
    val mediaType: String, // movie, tv
    val title: String,
    val year: Int,
    val overview: String,
    val posterUrl: String,
    val backdropUrl: String = "",
    val rating: Double,
    val genreIds: List<Int> = emptyList(),
    val requestStatus: SeerrRequestStatus,
    val requestId: Int? = null,
    val requestedBy: String = "",
)

@Serializable
data class SeerrMediaDetail(
    val tmdbId: Int,
    val mediaType: String, // movie, tv
    val title: String,
    val tagline: String = "",
    val year: Int = 0,
    val releaseDate: String = "",
    val runtimeMinutes: Int = 0,
    val status: String = "",
    val overview: String = "",
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val rating: Double = 0.0,
    val voteCount: Int = 0,
    val certification: String = "",
    val imdbId: String = "",
    val trailerUrl: String = "",
    val genres: List<String> = emptyList(),
    val cast: List<SeerrCastMember> = emptyList(),
    val directorOrCreator: String = "",
    val networkOrStudio: String = "",
    val seasons: List<SeerrSeasonSummary> = emptyList(),
    val recommendations: List<SeerrDiscoverItem> = emptyList(),
    val similar: List<SeerrDiscoverItem> = emptyList(),
    val requestStatus: SeerrRequestStatus = SeerrRequestStatus.NOT_REQUESTED,
    val requestId: Int? = null,
    val requestedBy: String = "",
)

@Serializable
data class SeerrRequestItem(
    val id: Int,
    val instanceId: String,
    val tmdbId: Int,
    val mediaType: String,
    val title: String,
    val year: Int,
    val posterUrl: String,
    val backdropUrl: String = "",
    val requestedBy: String,
    val requestedAtIso: String,
    val status: SeerrRequestStatus,
    val is4k: Boolean = false,
)

@Serializable
data class MediaSession(
    val id: String,
    val instanceId: String,
    val serviceType: ServiceType,
    val userName: String,
    val title: String,
    val subtitle: String,
    val mediaType: String, // movie, episode, track
    val clientName: String,
    val deviceName: String,
    val isTranscoding: Boolean,
    val streamSummary: String, // e.g. "Direct Play · 4K HEVC · 24.5 Mbps"
    val progress: Float,
    val isPaused: Boolean,
    val posterUrl: String,
)

@Serializable
data class MediaRecentlyAddedItem(
    val id: String,
    val instanceId: String,
    val serviceType: ServiceType,
    val title: String,
    val subtitle: String,
    val year: Int,
    val mediaType: String, // movie, series, episode, album
    val posterUrl: String,
    val backdropUrl: String = "",
    val rating: Double = 0.0,
)

@Serializable
data class MediaWatchHistory(
    val id: String,
    val instanceId: String,
    val serviceType: ServiceType,
    val userName: String,
    val title: String,
    val subtitle: String,
    val watchedAtIso: String,
    val durationMinutes: Int,
    val percentComplete: Int,
    val player: String,
)

@Serializable
data class MediaUserStat(
    val userName: String,
    val totalPlays: Int,
    val totalDurationHours: Double,
    val lastSeenIso: String,
)

@Serializable
data class MediaLibraryStat(
    val libraryName: String,
    val mediaType: String,
    val itemCount: Int,
    val childCount: Int = 0, // episodes or tracks
)
