package com.theglobe.core.network.clients

import com.theglobe.core.model.BazarrHistoryItem
import com.theglobe.core.model.BazarrMissingSubtitle
import com.theglobe.core.model.ConnectionTestResult
import com.theglobe.core.model.GlobeError
import com.theglobe.core.model.GlobeResult
import com.theglobe.core.model.HealthIssue
import com.theglobe.core.model.HistoryEvent
import com.theglobe.core.model.ProwlarrAppSync
import com.theglobe.core.model.ProwlarrIndexer
import com.theglobe.core.model.ProwlarrIndexerStat
import com.theglobe.core.model.ProwlarrSearchResult
import com.theglobe.core.model.ServiceInstance
import com.theglobe.core.model.ServiceSecrets
import com.theglobe.core.model.ServiceType
import com.theglobe.core.network.GlobeHttpClient
import com.theglobe.core.network.GlobeJson
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.net.URLEncoder

class ProwlarrApiClient(private val http: GlobeHttpClient) {
    private val json = GlobeJson.instance

    suspend fun testConnection(instance: ServiceInstance, secrets: ServiceSecrets): ConnectionTestResult {
        val started = System.currentTimeMillis()
        return when (val res = http.executeRaw(instance, secrets, "/api/v1/system/status")) {
            is GlobeResult.Success -> runCatching {
                val dto = json.decodeFromString<SimpleStatusDto>(res.data.second)
                ConnectionTestResult(
                    success = true,
                    routeUsed = res.data.first,
                    detectedVersion = dto.version,
                    appName = dto.appName.ifBlank { "Prowlarr" },
                    latencyMs = (System.currentTimeMillis() - started).coerceAtLeast(1L),
                )
            }.getOrElse {
                ConnectionTestResult(false, res.data.first, error = GlobeError.SerializationDrift("/api/v1/system/status", it.message.orEmpty()))
            }
            is GlobeResult.Failure -> ConnectionTestResult(false, instance.activeRoute, error = res.error)
        }
    }

    suspend fun getIndexers(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<ProwlarrIndexer>> =
        decode(http.executeRaw(instance, secrets, "/api/v1/indexer"), "/api/v1/indexer") { raw ->
            json.decodeFromString<List<ProwlarrIndexerDto>>(raw).map { dto ->
                ProwlarrIndexer(
                    id = dto.id,
                    instanceId = instance.id,
                    name = dto.name,
                    protocol = dto.protocol,
                    privacy = dto.privacy,
                    enabled = dto.enable,
                    priority = dto.priority,
                    appProfileId = dto.appProfileId,
                    statusHealthy = dto.statusHealthy,
                    failureMessage = dto.failureMessage,
                    categories = dto.capabilities?.categories?.map { it.name }.orEmpty().ifEmpty { dto.categories },
                )
            }
        }

    suspend fun setIndexerEnabled(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        indexerId: Int,
        enabled: Boolean,
    ): GlobeResult<Unit> {
        val endpoint = "/api/v1/indexer/$indexerId"
        val current = http.executeRaw(instance, secrets, endpoint)
        if (current is GlobeResult.Failure) return current
        val updated = runCatching {
            val obj = json.parseToJsonElement((current as GlobeResult.Success).data.second).jsonObject
            JsonObject(obj + ("enable" to JsonPrimitive(enabled))).toString()
        }.getOrElse { return GlobeResult.Failure(GlobeError.SerializationDrift(endpoint, it.message.orEmpty())) }
        return http.executeRaw(instance, secrets, endpoint, method = "PUT", jsonBody = updated).map { Unit }
    }

    suspend fun testIndexer(instance: ServiceInstance, secrets: ServiceSecrets, indexerId: Int): GlobeResult<Unit> {
        val current = http.executeRaw(instance, secrets, "/api/v1/indexer/$indexerId")
        if (current is GlobeResult.Failure) return current
        return http.executeRaw(
            instance,
            secrets,
            "/api/v1/indexer/test",
            method = "POST",
            jsonBody = (current as GlobeResult.Success).data.second,
        ).map { Unit }
    }

    suspend fun search(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        query: String,
        category: String = "",
    ): GlobeResult<List<ProwlarrSearchResult>> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val catParam = if (category.isNotBlank()) "&categories=${URLEncoder.encode(category, "UTF-8")}" else ""
        val path = "/api/v1/search?query=$encoded$catParam"
        return decode(http.executeRaw(instance, secrets, path), path) { raw ->
            json.decodeFromString<List<ProwlarrSearchDto>>(raw).map { s ->
                ProwlarrSearchResult(
                    guid = s.guid,
                    indexerId = s.indexerId,
                    indexerName = s.indexer,
                    title = s.title,
                    sizeBytes = s.size,
                    protocol = s.protocol,
                    seeders = s.seeders,
                    leechers = s.leechers,
                    categories = s.categories.map { it.name },
                    publishDateIso = s.publishDate,
                    downloadUrl = s.downloadUrl,
                    magnetUrl = s.magnetUrl,
                )
            }
        }
    }

    suspend fun grabToClient(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        result: ProwlarrSearchResult,
        targetClientId: String,
    ): GlobeResult<Unit> {
        val body = buildJsonObject {
            put("guid", result.guid)
            put("indexerId", result.indexerId)
            targetClientId.toIntOrNull()?.let { put("downloadClientId", it) }
        }.toString()
        return http.executeRaw(instance, secrets, "/api/v1/search", method = "POST", jsonBody = body).map { Unit }
    }

    suspend fun getStats(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<ProwlarrIndexerStat>> =
        decode(http.executeRaw(instance, secrets, "/api/v1/indexerstats"), "/api/v1/indexerstats") { raw ->
            json.decodeFromString<ProwlarrStatsResponseDto>(raw).indexers.map {
                ProwlarrIndexerStat(
                    indexerId = it.indexerId,
                    indexerName = it.indexerName,
                    numberOfQueries = it.numberOfQueries,
                    numberOfGrabs = it.numberOfGrabs,
                    numberOfFailedQueries = it.numberOfFailedQueries,
                    averageResponseTimeMs = it.averageResponseTime,
                )
            }
        }

    suspend fun getApps(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<ProwlarrAppSync>> =
        decode(http.executeRaw(instance, secrets, "/api/v1/applications"), "/api/v1/applications") { raw ->
            json.decodeFromString<List<ProwlarrAppDto>>(raw).map {
                ProwlarrAppSync(it.id, it.name, it.implementation, it.syncLevel, it.lastSyncStatus)
            }
        }

    suspend fun getHealth(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<HealthIssue>> =
        decode(http.executeRaw(instance, secrets, "/api/v1/health"), "/api/v1/health") { raw ->
            json.decodeFromString<List<SimpleHealthDto>>(raw).mapIndexed { idx, h ->
                HealthIssue("${instance.id}:ph:$idx", instance.id, ServiceType.PROWLARR, h.source, h.type, h.message, h.wikiUrl)
            }
        }

    suspend fun getHistory(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<HistoryEvent>> =
        decode(http.executeRaw(instance, secrets, "/api/v1/history?page=1&pageSize=30"), "/api/v1/history") { raw ->
            json.decodeFromString<SimpleHistoryPageDto>(raw).records.map {
                HistoryEvent(it.id, instance.id, ServiceType.PROWLARR, it.eventType, it.sourceTitle, it.sourceTitle, "", it.date)
            }
        }
}

class BazarrApiClient(private val http: GlobeHttpClient) {
    private val json = GlobeJson.instance

    suspend fun testConnection(instance: ServiceInstance, secrets: ServiceSecrets): ConnectionTestResult {
        val started = System.currentTimeMillis()
        return when (val res = http.executeRaw(instance, secrets, "/api/system/status")) {
            is GlobeResult.Success -> runCatching {
                val dto = json.decodeFromString<BazarrStatusEnvelopeDto>(res.data.second)
                ConnectionTestResult(
                    success = true,
                    routeUsed = res.data.first,
                    detectedVersion = dto.data.bazarrVersion.ifBlank { dto.version },
                    appName = "Bazarr",
                    latencyMs = (System.currentTimeMillis() - started).coerceAtLeast(1L),
                )
            }.getOrElse {
                ConnectionTestResult(false, res.data.first, error = GlobeError.SerializationDrift("/api/system/status", it.message.orEmpty()))
            }
            is GlobeResult.Failure -> ConnectionTestResult(false, instance.activeRoute, error = res.error)
        }
    }

    suspend fun getMissingSubtitles(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<BazarrMissingSubtitle>> {
        val out = mutableListOf<BazarrMissingSubtitle>()
        var firstError: GlobeError? = null

        when (val epRes = http.executeRaw(instance, secrets, "/api/episodes/wanted?start=0&length=50")) {
            is GlobeResult.Success -> runCatching {
                json.decodeFromString<BazarrEpisodeWantedEnvelopeDto>(epRes.data.second).data.forEach { item ->
                    out += BazarrMissingSubtitle(
                        id = "${instance.id}:baz:ep:${item.sonarrEpisodeId}",
                        instanceId = instance.id,
                        mediaType = "episode",
                        title = item.seriesTitle.ifBlank { item.title },
                        subtitle = listOfNotNull(
                            item.episodeNumber.takeIf { it.isNotBlank() },
                            item.episodeTitle.takeIf { it.isNotBlank() },
                        ).joinToString(" · "),
                        missingLanguages = item.missingSubtitles.map { it.code2.ifBlank { it.name } }.filter { it.isNotBlank() },
                        parentId = item.sonarrSeriesId,
                        itemId = item.sonarrEpisodeId,
                    )
                }
            }
            is GlobeResult.Failure -> firstError = epRes.error
        }

        when (val mvRes = http.executeRaw(instance, secrets, "/api/movies/wanted?start=0&length=50")) {
            is GlobeResult.Success -> runCatching {
                json.decodeFromString<BazarrMovieWantedEnvelopeDto>(mvRes.data.second).data.forEach { item ->
                    out += BazarrMissingSubtitle(
                        id = "${instance.id}:baz:mv:${item.radarrId}",
                        instanceId = instance.id,
                        mediaType = "movie",
                        title = item.title,
                        subtitle = "Movie",
                        missingLanguages = item.missingSubtitles.map { it.code2.ifBlank { it.name } }.filter { it.isNotBlank() },
                        parentId = item.radarrId,
                        itemId = item.radarrId,
                    )
                }
            }
            is GlobeResult.Failure -> if (firstError == null) firstError = mvRes.error
        }

        return if (out.isEmpty() && firstError != null) GlobeResult.Failure(firstError) else GlobeResult.Success(out)
    }

    suspend fun searchSubtitle(instance: ServiceInstance, secrets: ServiceSecrets, item: BazarrMissingSubtitle): GlobeResult<Unit> {
        val lang = item.missingLanguages.firstOrNull()?.lowercase().orEmpty().ifBlank { "en" }
        val path = if (item.mediaType == "movie") {
            "/api/movies/subtitles?radarrid=${item.itemId}&language=$lang&hi=false&forced=false"
        } else {
            "/api/episodes/subtitles?seriesid=${item.parentId}&episodeid=${item.itemId}&language=$lang&hi=false&forced=false"
        }
        return http.executeRaw(instance, secrets, path, method = "PATCH").map { Unit }
    }

    suspend fun getHistory(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<BazarrHistoryItem>> {
        val out = mutableListOf<BazarrHistoryItem>()
        http.executeRaw(instance, secrets, "/api/episodes/history?start=0&length=25").onSuccess { (_, raw) ->
            runCatching {
                json.decodeFromString<BazarrHistoryEnvelopeDto>(raw).data.forEach { h ->
                    out += BazarrHistoryItem(
                        id = h.id,
                        title = listOfNotNull(h.seriesTitle.takeIf { it.isNotBlank() }, h.episodeTitle.takeIf { it.isNotBlank() })
                            .joinToString(" · ").ifBlank { h.title },
                        language = h.language?.name.orEmpty(),
                        provider = h.provider,
                        score = h.score,
                        timestampIso = h.timestamp,
                        action = h.description.ifBlank { h.action.toString() },
                    )
                }
            }
        }
        http.executeRaw(instance, secrets, "/api/movies/history?start=0&length=25").onSuccess { (_, raw) ->
            runCatching {
                json.decodeFromString<BazarrHistoryEnvelopeDto>(raw).data.forEach { h ->
                    out += BazarrHistoryItem(
                        id = h.id + 100_000,
                        title = h.title,
                        language = h.language?.name.orEmpty(),
                        provider = h.provider,
                        score = h.score,
                        timestampIso = h.timestamp,
                        action = h.description.ifBlank { h.action.toString() },
                    )
                }
            }
        }
        return GlobeResult.Success(out.sortedByDescending { it.timestampIso })
    }
}

private inline fun <T> decode(
    raw: GlobeResult<Pair<com.theglobe.core.model.ConnectionRoute, String>>,
    path: String,
    block: (String) -> T,
): GlobeResult<T> = when (raw) {
    is GlobeResult.Success -> runCatching { GlobeResult.Success(block(raw.data.second)) }
        .getOrElse { GlobeResult.Failure(GlobeError.SerializationDrift(path, it.message.orEmpty())) }
    is GlobeResult.Failure -> raw
}

@Serializable
private data class SimpleStatusDto(val appName: String = "", val version: String = "")

@Serializable
private data class SimpleHealthDto(val source: String = "", val type: String = "warning", val message: String = "", val wikiUrl: String = "")

@Serializable
private data class SimpleHistoryRecordDto(val id: Int = 0, val eventType: String = "", val sourceTitle: String = "", val date: String = "")

@Serializable
private data class SimpleHistoryPageDto(val records: List<SimpleHistoryRecordDto> = emptyList())

@Serializable
private data class ProwlarrCapCategoryDto(val name: String = "")

@Serializable
private data class ProwlarrCapabilitiesDto(val categories: List<ProwlarrCapCategoryDto> = emptyList())

@Serializable
private data class ProwlarrIndexerDto(
    val id: Int = 0,
    val name: String = "",
    val protocol: String = "torrent",
    val privacy: String = "private",
    val enable: Boolean = true,
    val priority: Int = 25,
    val appProfileId: Int = 1,
    val statusHealthy: Boolean = true,
    val failureMessage: String = "",
    val categories: List<String> = emptyList(),
    val capabilities: ProwlarrCapabilitiesDto? = null,
)

@Serializable
private data class ProwlarrCategoryDto(val name: String = "")

@Serializable
private data class ProwlarrSearchDto(
    val guid: String = "",
    val indexerId: Int = 0,
    val indexer: String = "",
    val title: String = "",
    val size: Long = 0L,
    val protocol: String = "torrent",
    val seeders: Int? = null,
    val leechers: Int? = null,
    val categories: List<ProwlarrCategoryDto> = emptyList(),
    val publishDate: String = "",
    val downloadUrl: String = "",
    val magnetUrl: String = "",
)

@Serializable
private data class ProwlarrStatDto(
    val indexerId: Int = 0,
    val indexerName: String = "",
    val numberOfQueries: Int = 0,
    val numberOfGrabs: Int = 0,
    val numberOfFailedQueries: Int = 0,
    val averageResponseTime: Int = 0,
)

@Serializable
private data class ProwlarrStatsResponseDto(val indexers: List<ProwlarrStatDto> = emptyList())

@Serializable
private data class ProwlarrAppDto(
    val id: Int = 0,
    val name: String = "",
    val implementation: String = "",
    val syncLevel: String = "fullSync",
    val lastSyncStatus: String = "OK",
)

@Serializable
private data class BazarrStatusInnerDto(
    @SerialName("bazarr_version") val bazarrVersion: String = "",
)

@Serializable
private data class BazarrStatusEnvelopeDto(
    val version: String = "",
    val data: BazarrStatusInnerDto = BazarrStatusInnerDto(),
)

@Serializable
private data class BazarrLangDto(
    val name: String = "",
    val code2: String = "",
)

@Serializable
private data class BazarrEpisodeWantedDto(
    val sonarrSeriesId: Int = 0,
    val sonarrEpisodeId: Int = 0,
    val seriesTitle: String = "",
    val title: String = "",
    val episodeTitle: String = "",
    @SerialName("episode_number") val episodeNumber: String = "",
    @SerialName("missing_subtitles") val missingSubtitles: List<BazarrLangDto> = emptyList(),
)

@Serializable
private data class BazarrEpisodeWantedEnvelopeDto(val data: List<BazarrEpisodeWantedDto> = emptyList())

@Serializable
private data class BazarrMovieWantedDto(
    val radarrId: Int = 0,
    val title: String = "",
    @SerialName("missing_subtitles") val missingSubtitles: List<BazarrLangDto> = emptyList(),
)

@Serializable
private data class BazarrMovieWantedEnvelopeDto(val data: List<BazarrMovieWantedDto> = emptyList())

@Serializable
private data class BazarrHistoryDto(
    val id: Int = 0,
    val title: String = "",
    val seriesTitle: String = "",
    val episodeTitle: String = "",
    val language: BazarrLangDto? = null,
    val provider: String = "",
    val score: String = "",
    val timestamp: String = "",
    val description: String = "",
    val action: Int = 0,
)

@Serializable
private data class BazarrHistoryEnvelopeDto(val data: List<BazarrHistoryDto> = emptyList())
