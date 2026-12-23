package com.theglobe.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.theglobe.core.model.ArrLibraryItem
import com.theglobe.core.model.DiskSpaceInfo
import com.theglobe.core.model.HealthIssue
import com.theglobe.core.model.HistoryEvent
import com.theglobe.core.model.MediaSession
import com.theglobe.core.model.QueueItemStatus
import com.theglobe.core.model.ServiceType
import com.theglobe.core.model.UnifiedQueueItem

@Entity(
    tableName = "library_items",
    indices = [
        Index(value = ["serviceType", "sortTitle"]),
        Index(value = ["instanceId"]),
    ],
)
data class LibraryItemEntity(
    @PrimaryKey val compositeId: String,
    val instanceId: String,
    val serviceType: String,
    val remoteId: Int,
    val title: String,
    val sortTitle: String,
    val year: Int,
    val status: String,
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
    val tagsCsv: String,
    val genresCsv: String,
    val rating: Double,
    val runtimeMinutes: Int,
    val itemCount: Int,
    val availableCount: Int,
    val addedEpochMs: Long,
    val nextAiringIso: String,
    val externalId: String,
    val imdbId: String = "",
    val tmdbId: Int = 0,
    val trailerUrl: String = "",
    val certification: String,
    val fileInfoSummary: String,
)

@Entity(
    tableName = "queue_items",
    indices = [Index(value = ["serviceType"]), Index(value = ["instanceId"])],
)
data class QueueItemEntity(
    @PrimaryKey val id: String,
    val instanceId: String,
    val instanceName: String,
    val serviceType: String,
    val title: String,
    val subtitle: String,
    val status: String,
    val protocol: String,
    val sizeBytes: Long,
    val remainingBytes: Long,
    val progress: Float,
    val downloadSpeedBytesPerSec: Long,
    val uploadSpeedBytesPerSec: Long,
    val etaSeconds: Long,
    val category: String,
    val priority: String,
    val indexer: String,
    val quality: String,
    val errorMessage: String,
    val seeders: Int,
    val peers: Int,
    val ratio: Double,
    val savePath: String,
    val tagsCsv: String,
    val canBlocklist: Boolean,
)

@Entity(tableName = "health_issues")
data class HealthIssueEntity(
    @PrimaryKey val id: String,
    val instanceId: String,
    val serviceType: String,
    val source: String,
    val type: String,
    val message: String,
    val wikiUrl: String,
)

@Entity(tableName = "disk_space")
data class DiskSpaceEntity(
    @PrimaryKey val compositeId: String,
    val instanceId: String,
    val path: String,
    val label: String,
    val freeSpaceBytes: Long,
    val totalSpaceBytes: Long,
)

@Entity(tableName = "history_events", indices = [Index(value = ["dateIso"])])
data class HistoryEventEntity(
    @PrimaryKey val compositeId: String,
    val id: Int,
    val instanceId: String,
    val serviceType: String,
    val eventType: String,
    val sourceTitle: String,
    val mediaTitle: String,
    val quality: String,
    val dateIso: String,
    val downloadClient: String,
    val indexer: String,
)

@Entity(tableName = "media_sessions")
data class MediaSessionEntity(
    @PrimaryKey val id: String,
    val instanceId: String,
    val serviceType: String,
    val userName: String,
    val title: String,
    val subtitle: String,
    val mediaType: String,
    val clientName: String,
    val deviceName: String,
    val isTranscoding: Boolean,
    val streamSummary: String,
    val progress: Float,
    val isPaused: Boolean,
    val posterUrl: String,
)

@Entity(tableName = "sync_metadata")
data class SyncMetadataEntity(
    @PrimaryKey val cacheKey: String,
    val lastSyncedEpochMs: Long,
    val itemCount: Int,
)

// --- Mappers ---

fun ArrLibraryItem.toEntity(): LibraryItemEntity = LibraryItemEntity(
    compositeId = compositeId,
    instanceId = instanceId,
    serviceType = serviceType.name,
    remoteId = remoteId,
    title = title,
    sortTitle = sortTitle,
    year = year,
    status = status,
    overview = overview,
    networkOrStudio = networkOrStudio,
    posterUrl = posterUrl,
    backdropUrl = backdropUrl,
    monitored = monitored,
    hasFile = hasFile,
    sizeOnDiskBytes = sizeOnDiskBytes,
    qualityProfileId = qualityProfileId,
    qualityProfileName = qualityProfileName,
    rootFolderPath = rootFolderPath,
    path = path,
    tagsCsv = tags.joinToString(","),
    genresCsv = genres.joinToString("|"),
    rating = rating,
    runtimeMinutes = runtimeMinutes,
    itemCount = itemCount,
    availableCount = availableCount,
    addedEpochMs = addedEpochMs,
    nextAiringIso = nextAiringIso,
    externalId = externalId,
    imdbId = imdbId,
    tmdbId = tmdbId,
    trailerUrl = trailerUrl,
    certification = certification,
    fileInfoSummary = fileInfoSummary,
)

fun LibraryItemEntity.toDomain(): ArrLibraryItem = ArrLibraryItem(
    compositeId = compositeId,
    instanceId = instanceId,
    serviceType = ServiceType.entries.firstOrNull { it.name == serviceType } ?: ServiceType.SONARR,
    remoteId = remoteId,
    title = title,
    sortTitle = sortTitle,
    year = year,
    status = status,
    overview = overview,
    networkOrStudio = networkOrStudio,
    posterUrl = posterUrl,
    backdropUrl = backdropUrl,
    monitored = monitored,
    hasFile = hasFile,
    sizeOnDiskBytes = sizeOnDiskBytes,
    qualityProfileId = qualityProfileId,
    qualityProfileName = qualityProfileName,
    rootFolderPath = rootFolderPath,
    path = path,
    tags = tagsCsv.split(",").mapNotNull { it.trim().toIntOrNull() },
    genres = genresCsv.split("|").filter { it.isNotBlank() },
    rating = rating,
    runtimeMinutes = runtimeMinutes,
    itemCount = itemCount,
    availableCount = availableCount,
    addedEpochMs = addedEpochMs,
    nextAiringIso = nextAiringIso,
    externalId = externalId,
    imdbId = imdbId,
    tmdbId = tmdbId,
    trailerUrl = trailerUrl,
    certification = certification,
    fileInfoSummary = fileInfoSummary,
)

fun UnifiedQueueItem.toEntity(): QueueItemEntity = QueueItemEntity(
    id = id,
    instanceId = instanceId,
    instanceName = instanceName,
    serviceType = serviceType.name,
    title = title,
    subtitle = subtitle,
    status = status.name,
    protocol = protocol,
    sizeBytes = sizeBytes,
    remainingBytes = remainingBytes,
    progress = progress,
    downloadSpeedBytesPerSec = downloadSpeedBytesPerSec,
    uploadSpeedBytesPerSec = uploadSpeedBytesPerSec,
    etaSeconds = etaSeconds,
    category = category,
    priority = priority,
    indexer = indexer,
    quality = quality,
    errorMessage = errorMessage,
    seeders = seeders,
    peers = peers,
    ratio = ratio,
    savePath = savePath,
    tagsCsv = tags.joinToString("|"),
    canBlocklist = canBlocklist,
)

fun QueueItemEntity.toDomain(): UnifiedQueueItem = UnifiedQueueItem(
    id = id,
    instanceId = instanceId,
    instanceName = instanceName,
    serviceType = ServiceType.entries.firstOrNull { it.name == serviceType } ?: ServiceType.TRANSMISSION,
    title = title,
    subtitle = subtitle,
    status = QueueItemStatus.entries.firstOrNull { it.name == status } ?: QueueItemStatus.QUEUED,
    protocol = protocol,
    sizeBytes = sizeBytes,
    remainingBytes = remainingBytes,
    progress = progress,
    downloadSpeedBytesPerSec = downloadSpeedBytesPerSec,
    uploadSpeedBytesPerSec = uploadSpeedBytesPerSec,
    etaSeconds = etaSeconds,
    category = category,
    priority = priority,
    indexer = indexer,
    quality = quality,
    errorMessage = errorMessage,
    seeders = seeders,
    peers = peers,
    ratio = ratio,
    savePath = savePath,
    tags = tagsCsv.split("|").filter { it.isNotBlank() },
    canBlocklist = canBlocklist,
)

fun HealthIssue.toEntity(): HealthIssueEntity = HealthIssueEntity(
    id = id,
    instanceId = instanceId,
    serviceType = serviceType.name,
    source = source,
    type = type,
    message = message,
    wikiUrl = wikiUrl,
)

fun HealthIssueEntity.toDomain(): HealthIssue = HealthIssue(
    id = id,
    instanceId = instanceId,
    serviceType = ServiceType.entries.firstOrNull { it.name == serviceType } ?: ServiceType.SONARR,
    source = source,
    type = type,
    message = message,
    wikiUrl = wikiUrl,
)

fun DiskSpaceInfo.toEntity(): DiskSpaceEntity = DiskSpaceEntity(
    compositeId = "$instanceId:$path",
    instanceId = instanceId,
    path = path,
    label = label,
    freeSpaceBytes = freeSpaceBytes,
    totalSpaceBytes = totalSpaceBytes,
)

fun DiskSpaceEntity.toDomain(): DiskSpaceInfo = DiskSpaceInfo(
    instanceId = instanceId,
    path = path,
    label = label,
    freeSpaceBytes = freeSpaceBytes,
    totalSpaceBytes = totalSpaceBytes,
)

fun HistoryEvent.toEntity(): HistoryEventEntity = HistoryEventEntity(
    compositeId = "$instanceId:$id",
    id = id,
    instanceId = instanceId,
    serviceType = serviceType.name,
    eventType = eventType,
    sourceTitle = sourceTitle,
    mediaTitle = mediaTitle,
    quality = quality,
    dateIso = dateIso,
    downloadClient = downloadClient,
    indexer = indexer,
)

fun HistoryEventEntity.toDomain(): HistoryEvent = HistoryEvent(
    id = id,
    instanceId = instanceId,
    serviceType = ServiceType.entries.firstOrNull { it.name == serviceType } ?: ServiceType.SONARR,
    eventType = eventType,
    sourceTitle = sourceTitle,
    mediaTitle = mediaTitle,
    quality = quality,
    dateIso = dateIso,
    downloadClient = downloadClient,
    indexer = indexer,
)

fun MediaSession.toEntity(): MediaSessionEntity = MediaSessionEntity(
    id = id,
    instanceId = instanceId,
    serviceType = serviceType.name,
    userName = userName,
    title = title,
    subtitle = subtitle,
    mediaType = mediaType,
    clientName = clientName,
    deviceName = deviceName,
    isTranscoding = isTranscoding,
    streamSummary = streamSummary,
    progress = progress,
    isPaused = isPaused,
    posterUrl = posterUrl,
)

fun MediaSessionEntity.toDomain(): MediaSession = MediaSession(
    id = id,
    instanceId = instanceId,
    serviceType = ServiceType.entries.firstOrNull { it.name == serviceType } ?: ServiceType.JELLYFIN,
    userName = userName,
    title = title,
    subtitle = subtitle,
    mediaType = mediaType,
    clientName = clientName,
    deviceName = deviceName,
    isTranscoding = isTranscoding,
    streamSummary = streamSummary,
    progress = progress,
    isPaused = isPaused,
    posterUrl = posterUrl,
)
