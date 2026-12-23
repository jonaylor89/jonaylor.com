package com.theglobe.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ArrMediaKind {
    SERIES,
    MOVIE,
    ARTIST,
}

@Serializable
data class ArrLibraryItem(
    val compositeId: String, // "$instanceId:$remoteId"
    val instanceId: String,
    val serviceType: ServiceType,
    val remoteId: Int,
    val title: String,
    val sortTitle: String,
    val year: Int,
    val status: String, // continuing, ended, released, announced, missing
    val overview: String,
    val networkOrStudio: String,
    val posterUrl: String,
    val backdropUrl: String,
    val monitored: Boolean,
    val hasFile: Boolean,
    val sizeOnDiskBytes: Long,
    val qualityProfileId: Int,
    val qualityProfileName: String,
    val rootFolderPath: String,
    val path: String,
    val tags: List<Int> = emptyList(),
    val genres: List<String> = emptyList(),
    val rating: Double = 0.0,
    val runtimeMinutes: Int = 0,
    val itemCount: Int = 0, // episodes or albums
    val availableCount: Int = 0, // downloaded episodes or tracks
    val addedEpochMs: Long = 0L,
    val nextAiringIso: String = "",
    val externalId: String = "", // tvdbId / tmdbId / foreignArtistId
    val imdbId: String = "",
    val tmdbId: Int = 0,
    val trailerUrl: String = "",
    val certification: String = "",
    val fileInfoSummary: String = "",
)

@Serializable
data class MediaFileDetail(
    val fileId: Int = 0,
    val relativePath: String = "",
    val sizeBytes: Long = 0L,
    val quality: String = "",
    val videoCodec: String = "",
    val videoResolution: String = "",
    val hdrFormat: String = "",
    val audioCodec: String = "",
    val audioChannels: String = "",
    val audioLanguages: String = "",
    val subtitleLanguages: String = "",
    val releaseGroup: String = "",
    val customFormatScore: Int = 0,
    val customFormats: List<String> = emptyList(),
)

@Serializable
data class SonarrSeason(
    val seasonNumber: Int,
    val monitored: Boolean,
    val episodeCount: Int,
    val episodeFileCount: Int,
    val totalEpisodeCount: Int,
    val sizeOnDiskBytes: Long,
)

@Serializable
data class SonarrEpisode(
    val id: Int,
    val seriesId: Int,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val title: String,
    val airDateUtc: String,
    val overview: String,
    val monitored: Boolean,
    val hasFile: Boolean,
    val episodeFileId: Int = 0,
    val quality: String = "",
    val sizeBytes: Long = 0L,
    val filePath: String = "",
    val mediaInfo: MediaFileDetail? = null,
)

@Serializable
data class LidarrAlbum(
    val id: Int,
    val artistId: Int,
    val title: String,
    val releaseDate: String,
    val albumType: String,
    val monitored: Boolean,
    val trackCount: Int,
    val trackFileCount: Int,
    val sizeOnDiskBytes: Long,
    val coverUrl: String = "",
)

@Serializable
data class ReleaseItem(
    val guid: String,
    val indexerId: Int,
    val indexerName: String,
    val title: String,
    val quality: String,
    val sizeBytes: Long,
    val ageDays: Int,
    val protocol: String, // torrent, usenet
    val seeders: Int? = null,
    val leechers: Int? = null,
    val customFormatScore: Int = 0,
    val languages: List<String> = emptyList(),
    val rejections: List<String> = emptyList(),
    val approved: Boolean = rejections.isEmpty(),
    val downloadUrl: String = "",
    val infoUrl: String = "",
)

@Serializable
data class ManualImportCandidate(
    val id: Int,
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val qualityName: String,
    val matchedTitle: String,
    val matchedSeriesOrMovieId: Int,
    val episodeIds: List<Int> = emptyList(),
    val rejections: List<String> = emptyList(),
    val downloadId: String = "",
)

@Serializable
data class EditMediaRequest(
    val remoteId: Int,
    val qualityProfileId: Int,
    val rootFolderPath: String,
    val path: String,
    val monitored: Boolean,
    val tags: List<Int>,
    val moveFiles: Boolean = false,
)

@Serializable
data class QualityProfile(
    val id: Int,
    val name: String,
    val upgradeAllowed: Boolean = true,
    val cutoffName: String = "",
)

@Serializable
data class RootFolder(
    val id: Int,
    val path: String,
    val freeSpaceBytes: Long,
    val accessible: Boolean = true,
)

@Serializable
data class MediaTag(
    val id: Int,
    val label: String,
)

@Serializable
data class ImportListItem(
    val id: Int,
    val name: String,
    val implementation: String,
    val enabled: Boolean,
    val enableAuto: Boolean,
)

@Serializable
data class WantedItem(
    val id: Int,
    val instanceId: String,
    val serviceType: ServiceType,
    val parentId: Int,
    val title: String,
    val subtitle: String,
    val airDateIso: String,
    val isCutoffUnmet: Boolean,
    val qualityCurrent: String = "",
)

@Serializable
data class HistoryEvent(
    val id: Int,
    val instanceId: String,
    val serviceType: ServiceType,
    val eventType: String, // grabbed, downloadFolderImported, downloadFailed, episodeFileDeleted, renamed
    val sourceTitle: String,
    val mediaTitle: String,
    val quality: String,
    val dateIso: String,
    val downloadClient: String = "",
    val indexer: String = "",
)

@Serializable
data class BlocklistItem(
    val id: Int,
    val instanceId: String,
    val serviceType: ServiceType,
    val sourceTitle: String,
    val mediaTitle: String,
    val quality: String,
    val protocol: String,
    val indexer: String,
    val dateIso: String,
    val message: String,
)

@Serializable
data class SystemStatus(
    val instanceId: String,
    val serviceType: ServiceType,
    val appName: String,
    val version: String,
    val branch: String,
    val osName: String,
    val startTimeIso: String,
    val isProduction: Boolean = true,
)

@Serializable
data class HealthIssue(
    val id: String,
    val instanceId: String,
    val serviceType: ServiceType,
    val source: String,
    val type: String, // warning, error
    val message: String,
    val wikiUrl: String = "",
)

@Serializable
data class DiskSpaceInfo(
    val instanceId: String,
    val path: String,
    val label: String,
    val freeSpaceBytes: Long,
    val totalSpaceBytes: Long,
) {
    val usedSpaceBytes: Long get() = (totalSpaceBytes - freeSpaceBytes).coerceAtLeast(0L)
    val usedFraction: Float
        get() = if (totalSpaceBytes > 0L) (usedSpaceBytes.toDouble() / totalSpaceBytes.toDouble()).toFloat() else 0f
}

@Serializable
data class SystemTaskInfo(
    val id: Int,
    val name: String,
    val taskName: String,
    val intervalMinutes: Int,
    val lastExecutionIso: String,
    val nextExecutionIso: String,
    val lastDuration: String,
)

@Serializable
data class SystemBackupInfo(
    val id: Int,
    val name: String,
    val path: String,
    val type: String,
    val sizeBytes: Long,
    val timeIso: String,
)

@Serializable
data class LogEntry(
    val id: Int,
    val timeIso: String,
    val level: String,
    val logger: String,
    val message: String,
)

@Serializable
data class AddMediaLookupResult(
    val externalId: String,
    val title: String,
    val year: Int,
    val overview: String,
    val posterUrl: String,
    val networkOrStudio: String,
    val status: String,
    val alreadyInLibrary: Boolean = false,
)

@Serializable
data class AddMediaRequest(
    val externalId: String,
    val title: String,
    val qualityProfileId: Int,
    val rootFolderPath: String,
    val monitorMode: String, // all, future, missing, existing, firstSeason, latestSeason, none
    val tags: List<Int>,
    val searchOnAdd: Boolean,
)
