package com.theglobe.core.model

import kotlinx.serialization.Serializable

@Serializable
data class ProwlarrIndexer(
    val id: Int,
    val instanceId: String,
    val name: String,
    val protocol: String, // torrent, usenet
    val privacy: String, // public, private, semiPrivate
    val enabled: Boolean,
    val priority: Int,
    val appProfileId: Int,
    val statusHealthy: Boolean = true,
    val failureMessage: String = "",
    val categories: List<String> = emptyList(),
)

@Serializable
data class ProwlarrSearchResult(
    val guid: String,
    val indexerId: Int,
    val indexerName: String,
    val title: String,
    val sizeBytes: Long,
    val protocol: String,
    val seeders: Int? = null,
    val leechers: Int? = null,
    val categories: List<String> = emptyList(),
    val publishDateIso: String = "",
    val downloadUrl: String = "",
    val magnetUrl: String = "",
)

@Serializable
data class ProwlarrIndexerStat(
    val indexerId: Int,
    val indexerName: String,
    val numberOfQueries: Int,
    val numberOfGrabs: Int,
    val numberOfFailedQueries: Int,
    val averageResponseTimeMs: Int,
)

@Serializable
data class ProwlarrAppSync(
    val id: Int,
    val name: String,
    val implementation: String,
    val syncLevel: String,
    val lastSyncStatus: String,
)

@Serializable
data class BazarrMissingSubtitle(
    val id: String,
    val instanceId: String,
    val mediaType: String, // series, movie
    val title: String,
    val subtitle: String,
    val missingLanguages: List<String>,
    val parentId: Int,
    val itemId: Int,
)

@Serializable
data class BazarrHistoryItem(
    val id: Int,
    val title: String,
    val language: String,
    val provider: String,
    val score: String,
    val timestampIso: String,
    val action: String,
)
