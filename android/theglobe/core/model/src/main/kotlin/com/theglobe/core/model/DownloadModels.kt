package com.theglobe.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class QueueItemStatus {
    DOWNLOADING,
    SEEDING,
    PAUSED,
    QUEUED,
    CHECKING,
    POST_PROCESSING,
    IMPORTING,
    WARNING,
    FAILED,
    COMPLETED,
}

@Serializable
data class UnifiedQueueItem(
    val id: String,
    val instanceId: String,
    val instanceName: String,
    val serviceType: ServiceType,
    val title: String,
    val subtitle: String = "",
    val status: QueueItemStatus,
    val protocol: String = "torrent", // torrent, usenet
    val sizeBytes: Long,
    val remainingBytes: Long,
    val progress: Float, // 0f..1f
    val downloadSpeedBytesPerSec: Long = 0L,
    val uploadSpeedBytesPerSec: Long = 0L,
    val etaSeconds: Long = -1L,
    val category: String = "",
    val priority: String = "Normal",
    val indexer: String = "",
    val quality: String = "",
    val errorMessage: String = "",
    val seeders: Int = 0,
    val peers: Int = 0,
    val ratio: Double = 0.0,
    val savePath: String = "",
    val tags: List<String> = emptyList(),
    val canBlocklist: Boolean = false,
)

@Serializable
data class DownloadClientSummary(
    val instanceId: String,
    val instanceName: String,
    val serviceType: ServiceType,
    val downloadSpeedBytesPerSec: Long,
    val uploadSpeedBytesPerSec: Long,
    val isPaused: Boolean,
    val speedLimitBytesPerSec: Long = 0L,
    val activeCount: Int,
    val pausedCount: Int,
    val freeSpaceBytes: Long = 0L,
    val version: String = "",
)

@Serializable
data class SpeedSample(
    val timestampMs: Long,
    val downloadBytesPerSec: Long,
    val uploadBytesPerSec: Long,
)

@Serializable
data class TorrentFileInfo(
    val index: Int,
    val name: String,
    val sizeBytes: Long,
    val progress: Float,
    val priority: String,
)

@Serializable
data class TorrentTrackerInfo(
    val url: String,
    val status: String,
    val seeders: Int,
    val peers: Int,
    val message: String = "",
)

@Serializable
data class DownloadHistoryItem(
    val id: String,
    val instanceId: String,
    val serviceType: ServiceType,
    val title: String,
    val category: String,
    val sizeBytes: Long,
    val status: String,
    val completedAtIso: String,
    val postProcessMessage: String = "",
)
