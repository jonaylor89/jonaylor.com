package com.theglobe.core.network.clients

import com.theglobe.core.model.AddMediaLookupResult
import com.theglobe.core.model.AddMediaRequest
import com.theglobe.core.model.ArrLibraryItem
import com.theglobe.core.model.BlocklistItem
import com.theglobe.core.model.ConnectionTestResult
import com.theglobe.core.model.DiskSpaceInfo
import com.theglobe.core.model.EditMediaRequest
import com.theglobe.core.model.GlobeError
import com.theglobe.core.model.GlobeResult
import com.theglobe.core.model.HealthIssue
import com.theglobe.core.model.HistoryEvent
import com.theglobe.core.model.ImportListItem
import com.theglobe.core.model.LidarrAlbum
import com.theglobe.core.model.LogEntry
import com.theglobe.core.model.ManualImportCandidate
import com.theglobe.core.model.MediaFileDetail
import com.theglobe.core.model.MediaTag
import com.theglobe.core.model.QualityProfile
import com.theglobe.core.model.QueueItemStatus
import com.theglobe.core.model.ReleaseItem
import com.theglobe.core.model.RootFolder
import com.theglobe.core.model.ServiceInstance
import com.theglobe.core.model.ServiceSecrets
import com.theglobe.core.model.ServiceType
import com.theglobe.core.model.SonarrEpisode
import com.theglobe.core.model.SonarrSeason
import com.theglobe.core.model.SystemBackupInfo
import com.theglobe.core.model.SystemStatus
import com.theglobe.core.model.SystemTaskInfo
import com.theglobe.core.model.UnifiedQueueItem
import com.theglobe.core.model.WantedItem
import com.theglobe.core.network.GlobeHttpClient
import com.theglobe.core.network.GlobeJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.URLEncoder

/**
 * Typed OpenAPI-modeled client for Sonarr v3, Radarr v3, and Lidarr v1.
 * Speaks real upstream REST endpoints with full read-modify-write PUTs,
 * media file inspection, manual import, and image URL resolution.
 */
class ArrApiClient(
    private val http: GlobeHttpClient,
) {
    private val json = GlobeJson.instance

    private fun apiPrefix(type: ServiceType): String = when (type) {
        ServiceType.SONARR, ServiceType.RADARR -> "/api/v3"
        ServiceType.LIDARR -> "/api/v1"
        else -> "/api/v3"
    }

    private fun resourcePath(type: ServiceType): String = when (type) {
        ServiceType.SONARR -> "series"
        ServiceType.RADARR -> "movie"
        ServiceType.LIDARR -> "artist"
        else -> "series"
    }

    private fun resolveImageUrl(
        images: List<ArrImageDto>,
        coverType: String,
        instance: ServiceInstance,
        secrets: ServiceSecrets,
    ): String {
        val candidate = images.firstOrNull { it.coverType.equals(coverType, true) }
            ?: images.firstOrNull()
            ?: return ""
        val remote = candidate.remoteUrl.trim()
        if (remote.startsWith("http://", true) || remote.startsWith("https://", true)) {
            return remote
        }
        val rel = candidate.url.trim()
        if (rel.startsWith("http://", true) || rel.startsWith("https://", true)) {
            return rel
        }
        if (rel.startsWith("/")) {
            val base = http.activeBaseUrl(instance)
            if (base.isNotBlank()) {
                val sep = if (rel.contains("?")) "&" else "?"
                val keyPart = if (secrets.apiKey.isNotBlank()) "${sep}apikey=${URLEncoder.encode(secrets.apiKey, "UTF-8")}" else ""
                return "$base$rel$keyPart"
            }
        }
        return ""
    }

    suspend fun testConnection(instance: ServiceInstance, secrets: ServiceSecrets): ConnectionTestResult {
        val started = System.currentTimeMillis()
        val path = "${apiPrefix(instance.type)}/system/status"
        return when (val res = http.executeRaw(instance, secrets, path)) {
            is GlobeResult.Success -> {
                val (route, body) = res.data
                runCatching {
                    val dto = json.decodeFromString<ArrStatusDto>(body)
                    ConnectionTestResult(
                        success = true,
                        routeUsed = route,
                        detectedVersion = dto.version,
                        appName = dto.appName.ifBlank { instance.type.displayName },
                        latencyMs = (System.currentTimeMillis() - started).coerceAtLeast(1L),
                    )
                }.getOrElse { e ->
                    ConnectionTestResult(
                        success = false,
                        routeUsed = route,
                        error = GlobeError.SerializationDrift(path, e.message ?: "Invalid status JSON"),
                    )
                }
            }
            is GlobeResult.Failure -> ConnectionTestResult(
                success = false,
                routeUsed = instance.activeRoute,
                error = res.error,
            )
        }
    }

    suspend fun getSystemStatus(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<SystemStatus> =
        getDecoded<ArrStatusDto>(instance, secrets, "${apiPrefix(instance.type)}/system/status").map { dto ->
            SystemStatus(
                instanceId = instance.id,
                serviceType = instance.type,
                appName = dto.appName.ifBlank { instance.type.displayName },
                version = dto.version,
                branch = dto.branch,
                osName = dto.osName,
                startTimeIso = dto.startTime,
                isProduction = dto.isProduction,
            )
        }

    suspend fun getLibrary(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<ArrLibraryItem>> {
        val profiles = getQualityProfiles(instance, secrets).getOrNull().orEmpty().associateBy { it.id }
        return when (instance.type) {
            ServiceType.SONARR -> getDecoded<List<SonarrSeriesDto>>(instance, secrets, "/api/v3/series").map { list ->
                list.map { dto ->
                    val poster = resolveImageUrl(dto.images, "poster", instance, secrets)
                    val fanart = resolveImageUrl(dto.images, "fanart", instance, secrets)
                    ArrLibraryItem(
                        compositeId = "${instance.id}:${dto.id}",
                        instanceId = instance.id,
                        serviceType = ServiceType.SONARR,
                        remoteId = dto.id,
                        title = dto.title,
                        sortTitle = dto.sortTitle.ifBlank { dto.title.lowercase() },
                        year = dto.year,
                        status = dto.status,
                        overview = dto.overview,
                        networkOrStudio = dto.network,
                        posterUrl = poster,
                        backdropUrl = fanart.ifBlank { poster },
                        monitored = dto.monitored,
                        hasFile = (dto.statistics?.episodeFileCount ?: 0) > 0,
                        sizeOnDiskBytes = dto.statistics?.sizeOnDisk ?: 0L,
                        qualityProfileId = dto.qualityProfileId,
                        qualityProfileName = profiles[dto.qualityProfileId]?.name ?: "Profile #${dto.qualityProfileId}",
                        rootFolderPath = dto.rootFolderPath,
                        path = dto.path,
                        tags = dto.tags,
                        genres = dto.genres,
                        rating = dto.ratings?.value ?: 0.0,
                        runtimeMinutes = dto.runtime,
                        itemCount = dto.statistics?.episodeCount ?: 0,
                        availableCount = dto.statistics?.episodeFileCount ?: 0,
                        addedEpochMs = dto.addedEpochMs,
                        nextAiringIso = dto.nextAiring,
                        externalId = dto.tvdbId.toString(),
                        imdbId = dto.imdbId,
                        tmdbId = dto.tmdbId,
                        certification = dto.certification,
                        fileInfoSummary = "${dto.statistics?.seasonCount ?: dto.seasons.size} seasons · ${dto.statistics?.episodeFileCount ?: 0}/${dto.statistics?.episodeCount ?: 0} episodes",
                    )
                }
            }

            ServiceType.RADARR -> getDecoded<List<RadarrMovieDto>>(instance, secrets, "/api/v3/movie").map { list ->
                list.map { dto ->
                    val poster = resolveImageUrl(dto.images, "poster", instance, secrets)
                    val fanart = resolveImageUrl(dto.images, "fanart", instance, secrets)
                    val trailer = dto.youTubeTrailerId.takeIf { it.isNotBlank() }?.let { "https://www.youtube.com/watch?v=$it" }.orEmpty()
                    ArrLibraryItem(
                        compositeId = "${instance.id}:${dto.id}",
                        instanceId = instance.id,
                        serviceType = ServiceType.RADARR,
                        remoteId = dto.id,
                        title = dto.title,
                        sortTitle = dto.sortTitle.ifBlank { dto.title.lowercase() },
                        year = dto.year,
                        status = dto.status,
                        overview = dto.overview,
                        networkOrStudio = dto.studio,
                        posterUrl = poster,
                        backdropUrl = fanart.ifBlank { poster },
                        monitored = dto.monitored,
                        hasFile = dto.hasFile,
                        sizeOnDiskBytes = dto.sizeOnDisk,
                        qualityProfileId = dto.qualityProfileId,
                        qualityProfileName = profiles[dto.qualityProfileId]?.name ?: "Profile #${dto.qualityProfileId}",
                        rootFolderPath = dto.rootFolderPath,
                        path = dto.path,
                        tags = dto.tags,
                        genres = dto.genres,
                        rating = dto.ratings?.tmdb?.value ?: dto.ratings?.imdb?.value ?: 0.0,
                        runtimeMinutes = dto.runtime,
                        itemCount = 1,
                        availableCount = if (dto.hasFile) 1 else 0,
                        addedEpochMs = dto.addedEpochMs,
                        nextAiringIso = dto.digitalRelease.ifBlank { dto.physicalRelease },
                        externalId = dto.tmdbId.toString(),
                        imdbId = dto.imdbId,
                        tmdbId = dto.tmdbId,
                        trailerUrl = trailer,
                        certification = dto.certification,
                        fileInfoSummary = dto.movieFile?.let { f ->
                            listOfNotNull(
                                f.quality?.quality?.name,
                                f.mediaInfo?.videoCodec,
                                f.mediaInfo?.videoDynamicRangeType?.takeIf { it.isNotBlank() },
                                f.mediaInfo?.audioCodec,
                                f.releaseGroup.takeIf { it.isNotBlank() },
                            ).filter { it.isNotBlank() }.joinToString(" · ")
                        }.orEmpty(),
                    )
                }
            }

            ServiceType.LIDARR -> getDecoded<List<LidarrArtistDto>>(instance, secrets, "/api/v1/artist").map { list ->
                list.map { dto ->
                    val poster = resolveImageUrl(dto.images, "poster", instance, secrets)
                        .ifBlank { resolveImageUrl(dto.images, "banner", instance, secrets) }
                    val fanart = resolveImageUrl(dto.images, "fanart", instance, secrets)
                    ArrLibraryItem(
                        compositeId = "${instance.id}:${dto.id}",
                        instanceId = instance.id,
                        serviceType = ServiceType.LIDARR,
                        remoteId = dto.id,
                        title = dto.artistName,
                        sortTitle = dto.sortName.ifBlank { dto.artistName.lowercase() },
                        year = dto.year,
                        status = dto.status,
                        overview = dto.overview,
                        networkOrStudio = dto.artistType.ifBlank { "Artist" },
                        posterUrl = poster,
                        backdropUrl = fanart.ifBlank { poster },
                        monitored = dto.monitored,
                        hasFile = (dto.statistics?.trackFileCount ?: 0) > 0,
                        sizeOnDiskBytes = dto.statistics?.sizeOnDisk ?: 0L,
                        qualityProfileId = dto.qualityProfileId,
                        qualityProfileName = profiles[dto.qualityProfileId]?.name ?: "Profile #${dto.qualityProfileId}",
                        rootFolderPath = dto.rootFolderPath,
                        path = dto.path,
                        tags = dto.tags,
                        genres = dto.genres,
                        rating = dto.ratings?.value ?: 0.0,
                        itemCount = dto.statistics?.albumCount ?: 0,
                        availableCount = dto.statistics?.trackFileCount ?: 0,
                        addedEpochMs = dto.addedEpochMs,
                        externalId = dto.foreignArtistId,
                        fileInfoSummary = "${dto.statistics?.albumCount ?: 0} albums · ${dto.statistics?.trackFileCount ?: 0}/${dto.statistics?.totalTrackCount ?: 0} tracks",
                    )
                }
            }

            else -> GlobeResult.Success(emptyList())
        }
    }

    suspend fun getMovieFileDetail(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        movieId: Int,
    ): GlobeResult<MediaFileDetail?> =
        getDecoded<RadarrMovieDto>(instance, secrets, "/api/v3/movie/$movieId").map { dto ->
            dto.movieFile?.toMediaFileDetail()
        }

    suspend fun getSonarrEpisodes(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        seriesId: Int,
    ): GlobeResult<Pair<List<SonarrSeason>, List<SonarrEpisode>>> {
        val seriesRes = getDecoded<SonarrSeriesDto>(instance, secrets, "/api/v3/series/$seriesId")
        val episodesRes = getDecoded<List<SonarrEpisodeDto>>(instance, secrets, "/api/v3/episode?seriesId=$seriesId&includeEpisodeFile=true")
        val episodes = episodesRes.getOrNull().orEmpty().map { e ->
            val ef = e.episodeFile
            SonarrEpisode(
                id = e.id,
                seriesId = e.seriesId,
                seasonNumber = e.seasonNumber,
                episodeNumber = e.episodeNumber,
                title = e.title,
                airDateUtc = e.airDateUtc.ifBlank { e.airDate },
                overview = e.overview,
                monitored = e.monitored,
                hasFile = e.hasFile,
                episodeFileId = ef?.id ?: e.episodeFileId,
                quality = ef?.quality?.quality?.name.orEmpty(),
                sizeBytes = ef?.size ?: 0L,
                filePath = ef?.relativePath.orEmpty(),
                mediaInfo = ef?.toMediaFileDetail(),
            )
        }
        val seasons = seriesRes.getOrNull()?.seasons.orEmpty().map { s ->
            SonarrSeason(
                seasonNumber = s.seasonNumber,
                monitored = s.monitored,
                episodeCount = s.statistics?.episodeCount ?: episodes.count { it.seasonNumber == s.seasonNumber },
                episodeFileCount = s.statistics?.episodeFileCount ?: episodes.count { it.seasonNumber == s.seasonNumber && it.hasFile },
                totalEpisodeCount = s.statistics?.totalEpisodeCount ?: episodes.count { it.seasonNumber == s.seasonNumber },
                sizeOnDiskBytes = s.statistics?.sizeOnDisk ?: 0L,
            )
        }
        return if (episodesRes is GlobeResult.Failure && seriesRes is GlobeResult.Failure) {
            episodesRes
        } else {
            GlobeResult.Success(seasons to episodes)
        }
    }

    suspend fun getLidarrAlbums(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        artistId: Int,
    ): GlobeResult<List<LidarrAlbum>> =
        getDecoded<List<LidarrAlbumDto>>(instance, secrets, "/api/v1/album?artistId=$artistId").map { list ->
            list.map { a ->
                LidarrAlbum(
                    id = a.id,
                    artistId = a.artistId,
                    title = a.title,
                    releaseDate = a.releaseDate,
                    albumType = a.albumType,
                    monitored = a.monitored,
                    trackCount = a.statistics?.totalTrackCount ?: 0,
                    trackFileCount = a.statistics?.trackFileCount ?: 0,
                    sizeOnDiskBytes = a.statistics?.sizeOnDisk ?: 0L,
                    coverUrl = resolveImageUrl(a.images, "cover", instance, secrets),
                )
            }
        }

    /**
     * Real read-modify-write PUT for Sonarr/Radarr/Lidarr (upstream rejects partial PUT payloads).
     */
    suspend fun toggleMonitored(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        remoteId: Int,
        monitored: Boolean,
    ): GlobeResult<Unit> {
        val endpoint = "${apiPrefix(instance.type)}/${resourcePath(instance.type)}/$remoteId"
        val currentRaw = http.executeRaw(instance, secrets, endpoint)
        if (currentRaw is GlobeResult.Failure) return currentRaw
        val updatedJson = runCatching {
            val obj = json.parseToJsonElement((currentRaw as GlobeResult.Success).data.second).jsonObject
            JsonObject(obj + ("monitored" to JsonPrimitive(monitored))).toString()
        }.getOrElse { e ->
            return GlobeResult.Failure(GlobeError.SerializationDrift(endpoint, e.message.orEmpty()))
        }
        return http.executeRaw(instance, secrets, endpoint, method = "PUT", jsonBody = updatedJson).map { Unit }
    }

    suspend fun setSeasonMonitored(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        seriesId: Int,
        seasonNumber: Int,
        monitored: Boolean,
    ): GlobeResult<Unit> {
        val endpoint = "/api/v3/series/$seriesId"
        val currentRaw = http.executeRaw(instance, secrets, endpoint)
        if (currentRaw is GlobeResult.Failure) return currentRaw
        val updatedJson = runCatching {
            val obj = json.parseToJsonElement((currentRaw as GlobeResult.Success).data.second).jsonObject
            val updatedSeasons = obj["seasons"]?.jsonArray?.map { el ->
                val sObj = el.jsonObject
                if (sObj["seasonNumber"]?.jsonPrimitive?.intOrNull == seasonNumber) {
                    JsonObject(sObj + ("monitored" to JsonPrimitive(monitored)))
                } else {
                    sObj
                }
            }.orEmpty()
            JsonObject(obj + ("seasons" to JsonArray(updatedSeasons))).toString()
        }.getOrElse { e ->
            return GlobeResult.Failure(GlobeError.SerializationDrift(endpoint, e.message.orEmpty()))
        }
        return http.executeRaw(instance, secrets, endpoint, method = "PUT", jsonBody = updatedJson).map { Unit }
    }

    suspend fun setEpisodesMonitored(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        episodeIds: List<Int>,
        monitored: Boolean,
    ): GlobeResult<Unit> {
        val body = buildJsonObject {
            put("episodeIds", buildJsonArray { episodeIds.forEach { add(JsonPrimitive(it)) } })
            put("monitored", monitored)
        }.toString()
        return http.executeRaw(instance, secrets, "/api/v3/episode/monitor", method = "PUT", jsonBody = body).map { Unit }
    }

    suspend fun editMedia(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        request: EditMediaRequest,
    ): GlobeResult<Unit> {
        val endpoint = "${apiPrefix(instance.type)}/${resourcePath(instance.type)}/${request.remoteId}"
        val currentRaw = http.executeRaw(instance, secrets, endpoint)
        if (currentRaw is GlobeResult.Failure) return currentRaw
        val updatedJson = runCatching {
            val obj = json.parseToJsonElement((currentRaw as GlobeResult.Success).data.second).jsonObject
            val patches = mutableMapOf<String, JsonElement>(
                "qualityProfileId" to JsonPrimitive(request.qualityProfileId),
                "monitored" to JsonPrimitive(request.monitored),
                "tags" to buildJsonArray { request.tags.forEach { add(JsonPrimitive(it)) } },
            )
            if (request.rootFolderPath.isNotBlank()) patches["rootFolderPath"] = JsonPrimitive(request.rootFolderPath)
            if (request.path.isNotBlank()) patches["path"] = JsonPrimitive(request.path)
            JsonObject(obj + patches).toString()
        }.getOrElse { e ->
            return GlobeResult.Failure(GlobeError.SerializationDrift(endpoint, e.message.orEmpty()))
        }
        val moveParam = if (request.moveFiles) "?moveFiles=true" else ""
        return http.executeRaw(instance, secrets, "$endpoint$moveParam", method = "PUT", jsonBody = updatedJson).map { Unit }
    }

    suspend fun deleteMediaFile(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        fileId: Int,
    ): GlobeResult<Unit> {
        val fileResource = when (instance.type) {
            ServiceType.SONARR -> "episodefile"
            ServiceType.RADARR -> "moviefile"
            ServiceType.LIDARR -> "trackfile"
            else -> return GlobeResult.Success(Unit)
        }
        return http.executeRaw(
            instance,
            secrets,
            "${apiPrefix(instance.type)}/$fileResource/$fileId",
            method = "DELETE",
        ).map { Unit }
    }

    suspend fun triggerCommand(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        name: String,
        params: Map<String, Any> = emptyMap(),
    ): GlobeResult<Unit> {
        val payload = buildJsonObject {
            put("name", name)
            params.forEach { (k, v) ->
                when (v) {
                    is Int -> put(k, v)
                    is Boolean -> put(k, v)
                    is String -> put(k, v)
                    is List<*> -> put(k, buildJsonArray {
                        v.forEach { elem ->
                            when (elem) {
                                is Int -> add(JsonPrimitive(elem))
                                is String -> add(JsonPrimitive(elem))
                            }
                        }
                    })
                }
            }
        }.toString()
        return http.executeRaw(instance, secrets, "${apiPrefix(instance.type)}/command", method = "POST", jsonBody = payload)
            .map { Unit }
    }

    suspend fun deleteItem(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        remoteId: Int,
        deleteFiles: Boolean,
    ): GlobeResult<Unit> =
        http.executeRaw(
            instance,
            secrets,
            "${apiPrefix(instance.type)}/${resourcePath(instance.type)}/$remoteId?deleteFiles=$deleteFiles",
            method = "DELETE",
        ).map { Unit }

    suspend fun interactiveSearch(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        remoteId: Int,
        episodeId: Int? = null,
    ): GlobeResult<List<ReleaseItem>> {
        val query = when (instance.type) {
            ServiceType.SONARR -> if (episodeId != null) "episodeId=$episodeId" else "seriesId=$remoteId"
            ServiceType.RADARR -> "movieId=$remoteId"
            ServiceType.LIDARR -> "artistId=$remoteId"
            else -> "id=$remoteId"
        }
        return getDecoded<List<ArrReleaseDto>>(instance, secrets, "${apiPrefix(instance.type)}/release?$query").map { list ->
            list.map { r ->
                ReleaseItem(
                    guid = r.guid,
                    indexerId = r.indexerId,
                    indexerName = r.indexer,
                    title = r.title,
                    quality = r.quality?.quality?.name ?: "Unknown",
                    sizeBytes = r.size,
                    ageDays = r.age,
                    protocol = r.protocol,
                    seeders = r.seeders,
                    leechers = r.leechers,
                    customFormatScore = r.customFormatScore,
                    languages = r.languages.map { it.name }.filter { it.isNotBlank() },
                    rejections = r.rejections,
                    approved = r.approved && r.rejections.isEmpty(),
                    downloadUrl = r.downloadUrl,
                    infoUrl = r.infoUrl,
                )
            }
        }
    }

    suspend fun grabRelease(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        release: ReleaseItem,
        overrideRejections: Boolean = true,
    ): GlobeResult<Unit> {
        val payload = buildJsonObject {
            put("guid", release.guid)
            put("indexerId", release.indexerId)
            put("shouldOverride", overrideRejections)
        }.toString()
        return http.executeRaw(instance, secrets, "${apiPrefix(instance.type)}/release", method = "POST", jsonBody = payload)
            .map { Unit }
    }

    suspend fun getManualImport(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        downloadId: String = "",
        folder: String = "",
    ): GlobeResult<List<ManualImportCandidate>> {
        val params = buildList {
            if (downloadId.isNotBlank()) add("downloadId=${URLEncoder.encode(downloadId, "UTF-8")}")
            if (folder.isNotBlank()) add("folder=${URLEncoder.encode(folder, "UTF-8")}")
            add("filterExistingFiles=true")
        }.joinToString("&")
        val path = "${apiPrefix(instance.type)}/manualimport?$params"
        return getDecoded<List<ArrManualImportDto>>(instance, secrets, path).map { list ->
            list.map { m ->
                ManualImportCandidate(
                    id = m.id,
                    path = m.path,
                    name = m.name.ifBlank { m.relativePath },
                    sizeBytes = m.size,
                    qualityName = m.quality?.quality?.name.orEmpty(),
                    matchedTitle = m.series?.title?.ifBlank { m.movie?.title.orEmpty() }
                        ?: m.movie?.title.orEmpty(),
                    matchedSeriesOrMovieId = m.series?.id ?: m.movie?.id ?: 0,
                    episodeIds = m.episodes.map { it.id },
                    rejections = m.rejections.map { it.reason }.filter { it.isNotBlank() },
                    downloadId = m.downloadId,
                )
            }
        }
    }

    suspend fun executeManualImport(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        candidates: List<ManualImportCandidate>,
    ): GlobeResult<Unit> {
        val filesArr = buildJsonArray {
            candidates.forEach { c ->
                add(
                    buildJsonObject {
                        put("path", c.path)
                        if (instance.type == ServiceType.SONARR) {
                            put("seriesId", c.matchedSeriesOrMovieId)
                            put("episodeIds", buildJsonArray { c.episodeIds.forEach { add(JsonPrimitive(it)) } })
                        } else if (instance.type == ServiceType.RADARR) {
                            put("movieId", c.matchedSeriesOrMovieId)
                        }
                        if (c.downloadId.isNotBlank()) put("downloadId", c.downloadId)
                    },
                )
            }
        }
        val payload = buildJsonObject {
            put("name", "ManualImport")
            put("importMode", "auto")
            put("files", filesArr)
        }.toString()
        return http.executeRaw(instance, secrets, "${apiPrefix(instance.type)}/command", method = "POST", jsonBody = payload)
            .map { Unit }
    }

    suspend fun lookupMedia(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        term: String,
    ): GlobeResult<List<AddMediaLookupResult>> {
        val encoded = URLEncoder.encode(term, "UTF-8")
        val path = when (instance.type) {
            ServiceType.SONARR -> "/api/v3/series/lookup?term=$encoded"
            ServiceType.RADARR -> "/api/v3/movie/lookup?term=$encoded"
            ServiceType.LIDARR -> "/api/v1/artist/lookup?term=$encoded"
            else -> return GlobeResult.Success(emptyList())
        }
        return getDecoded<List<ArrLookupDto>>(instance, secrets, path).map { list ->
            list.map { dto ->
                val poster = resolveImageUrl(dto.images, "poster", instance, secrets).ifBlank { dto.remotePoster }
                AddMediaLookupResult(
                    externalId = dto.tvdbId?.toString() ?: dto.tmdbId?.toString() ?: dto.foreignArtistId,
                    title = dto.title.ifBlank { dto.artistName },
                    year = dto.year,
                    overview = dto.overview,
                    posterUrl = poster,
                    networkOrStudio = dto.network.ifBlank { dto.studio },
                    status = dto.status,
                    alreadyInLibrary = dto.id > 0,
                )
            }
        }
    }

    /**
     * Fetches the real upstream lookup JSON object for the requested external ID,
     * merges qualityProfileId, rootFolderPath, monitored, tags, and addOptions, and POSTs it.
     */
    suspend fun addMedia(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        request: AddMediaRequest,
    ): GlobeResult<Unit> {
        val lookupTerm = when (instance.type) {
            ServiceType.SONARR -> if (request.externalId.all { it.isDigit() }) "tvdb:${request.externalId}" else request.title
            ServiceType.RADARR -> if (request.externalId.all { it.isDigit() }) "tmdb:${request.externalId}" else request.title
            ServiceType.LIDARR -> if (request.externalId.isNotBlank()) "lidarr:${request.externalId}" else request.title
            else -> request.title
        }
        val lookupPath = "${apiPrefix(instance.type)}/${resourcePath(instance.type)}/lookup?term=${URLEncoder.encode(lookupTerm, "UTF-8")}"
        val lookupRaw = http.executeRaw(instance, secrets, lookupPath)
        val baseObj: JsonObject = when (lookupRaw) {
            is GlobeResult.Success -> runCatching {
                val arr = json.parseToJsonElement(lookupRaw.data.second).jsonArray
                arr.firstOrNull()?.jsonObject ?: buildJsonObject { put("title", request.title) }
            }.getOrDefault(buildJsonObject { put("title", request.title) })
            is GlobeResult.Failure -> return lookupRaw
        }

        val addOptions = when (instance.type) {
            ServiceType.SONARR -> buildJsonObject {
                put("monitor", request.monitorMode.ifBlank { "all" })
                put("searchForMissingEpisodes", request.searchOnAdd)
            }
            ServiceType.RADARR -> buildJsonObject {
                put("monitor", if (request.monitorMode == "none") "none" else "movieOnly")
                put("searchForMovie", request.searchOnAdd)
            }
            ServiceType.LIDARR -> buildJsonObject {
                put("monitor", request.monitorMode.ifBlank { "all" })
                put("searchForMissingAlbums", request.searchOnAdd)
            }
            else -> buildJsonObject { }
        }

        val merged = JsonObject(
            baseObj + mapOf(
                "qualityProfileId" to JsonPrimitive(request.qualityProfileId),
                "rootFolderPath" to JsonPrimitive(request.rootFolderPath),
                "monitored" to JsonPrimitive(request.monitorMode != "none"),
                "tags" to buildJsonArray { request.tags.forEach { add(JsonPrimitive(it)) } },
                "addOptions" to addOptions,
            ),
        ).toString()

        return http.executeRaw(
            instance,
            secrets,
            "${apiPrefix(instance.type)}/${resourcePath(instance.type)}",
            method = "POST",
            jsonBody = merged,
        ).map { Unit }
    }

    suspend fun getQueue(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<UnifiedQueueItem>> =
        getDecoded<ArrPagedDto<ArrQueueRecordDto>>(
            instance,
            secrets,
            "${apiPrefix(instance.type)}/queue?page=1&pageSize=100",
        ).map { page ->
            page.records.map { q ->
                val progress = if (q.size > 0L) ((q.size - q.sizeleft).toDouble() / q.size.toDouble()).toFloat().coerceIn(0f, 1f) else 0f
                val status = when {
                    q.trackedDownloadStatus.equals("error", true) -> QueueItemStatus.FAILED
                    q.trackedDownloadStatus.equals("warning", true) -> QueueItemStatus.WARNING
                    q.trackedDownloadState.equals("importing", true) -> QueueItemStatus.IMPORTING
                    q.status.equals("paused", true) -> QueueItemStatus.PAUSED
                    q.status.equals("queued", true) -> QueueItemStatus.QUEUED
                    else -> QueueItemStatus.DOWNLOADING
                }
                UnifiedQueueItem(
                    id = "${instance.id}:q:${q.id}",
                    instanceId = instance.id,
                    instanceName = instance.name,
                    serviceType = instance.type,
                    title = q.title,
                    subtitle = q.downloadClient,
                    status = status,
                    protocol = q.protocol,
                    sizeBytes = q.size,
                    remainingBytes = q.sizeleft,
                    progress = progress,
                    indexer = q.indexer,
                    quality = q.quality?.quality?.name.orEmpty(),
                    errorMessage = q.errorMessage.ifBlank { q.statusMessages.flatMap { it.messages }.joinToString("; ") },
                    savePath = q.downloadId,
                    canBlocklist = true,
                )
            }
        }

    suspend fun removeQueueItem(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        queueId: String,
        blocklist: Boolean,
        removeFromClient: Boolean = true,
    ): GlobeResult<Unit> {
        val numericId = queueId.substringAfterLast(':')
        return http.executeRaw(
            instance,
            secrets,
            "${apiPrefix(instance.type)}/queue/$numericId?removeFromClient=$removeFromClient&blocklist=$blocklist",
            method = "DELETE",
        ).map { Unit }
    }

    suspend fun getWanted(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        cutoffUnmet: Boolean,
    ): GlobeResult<List<WantedItem>> {
        val endpoint = if (cutoffUnmet) "wanted/cutoff" else "wanted/missing"
        return getDecoded<ArrPagedDto<ArrWantedDto>>(
            instance,
            secrets,
            "${apiPrefix(instance.type)}/$endpoint?page=1&pageSize=100",
        ).map { page ->
            page.records.map { w ->
                WantedItem(
                    id = w.id,
                    instanceId = instance.id,
                    serviceType = instance.type,
                    parentId = w.seriesId ?: w.artistId ?: w.id,
                    title = w.seriesTitle.ifBlank { w.title },
                    subtitle = if (w.seasonNumber != null && w.episodeNumber != null) {
                        "S%02dE%02d · %s".format(w.seasonNumber, w.episodeNumber, w.title)
                    } else {
                        w.releaseDate.ifBlank { w.airDateUtc }
                    },
                    airDateIso = w.airDateUtc.ifBlank { w.releaseDate },
                    isCutoffUnmet = cutoffUnmet,
                    qualityCurrent = w.quality?.quality?.name.orEmpty(),
                )
            }
        }
    }

    suspend fun getHistory(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<HistoryEvent>> =
        getDecoded<ArrPagedDto<ArrHistoryDto>>(
            instance,
            secrets,
            "${apiPrefix(instance.type)}/history?page=1&pageSize=50",
        ).map { page ->
            page.records.map { h ->
                HistoryEvent(
                    id = h.id,
                    instanceId = instance.id,
                    serviceType = instance.type,
                    eventType = h.eventType,
                    sourceTitle = h.sourceTitle,
                    mediaTitle = h.mediaTitle.ifBlank { h.sourceTitle },
                    quality = h.quality?.quality?.name.orEmpty(),
                    dateIso = h.date,
                    downloadClient = h.data["downloadClient"].orEmpty(),
                    indexer = h.data["indexer"].orEmpty(),
                )
            }
        }

    suspend fun getBlocklist(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<BlocklistItem>> =
        getDecoded<ArrPagedDto<ArrBlocklistDto>>(
            instance,
            secrets,
            "${apiPrefix(instance.type)}/blocklist?page=1&pageSize=50",
        ).map { page ->
            page.records.map { b ->
                BlocklistItem(
                    id = b.id,
                    instanceId = instance.id,
                    serviceType = instance.type,
                    sourceTitle = b.sourceTitle,
                    mediaTitle = b.mediaTitle.ifBlank { b.sourceTitle },
                    quality = b.quality?.quality?.name.orEmpty(),
                    protocol = b.protocol,
                    indexer = b.indexer,
                    dateIso = b.date,
                    message = b.message,
                )
            }
        }

    suspend fun getQualityProfiles(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<QualityProfile>> =
        getDecoded<List<ArrQualityProfileDto>>(instance, secrets, "${apiPrefix(instance.type)}/qualityprofile").map { list ->
            list.map { QualityProfile(it.id, it.name, it.upgradeAllowed, it.cutoffName) }
        }

    suspend fun getRootFolders(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<RootFolder>> =
        getDecoded<List<ArrRootFolderDto>>(instance, secrets, "${apiPrefix(instance.type)}/rootfolder").map { list ->
            list.map { RootFolder(it.id, it.path, it.freeSpace, it.accessible) }
        }

    suspend fun getTags(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<MediaTag>> =
        getDecoded<List<ArrTagDto>>(instance, secrets, "${apiPrefix(instance.type)}/tag").map { list ->
            list.map { MediaTag(it.id, it.label) }
        }

    suspend fun getImportLists(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<ImportListItem>> =
        getDecoded<List<ArrImportListDto>>(instance, secrets, "${apiPrefix(instance.type)}/importlist").map { list ->
            list.map { ImportListItem(it.id, it.name, it.implementation, it.enabled, it.enableAuto) }
        }

    suspend fun getHealth(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<HealthIssue>> =
        getDecoded<List<ArrHealthDto>>(instance, secrets, "${apiPrefix(instance.type)}/health").map { list ->
            list.mapIndexed { idx, h ->
                HealthIssue(
                    id = "${instance.id}:health:$idx:${h.source}",
                    instanceId = instance.id,
                    serviceType = instance.type,
                    source = h.source,
                    type = h.type,
                    message = h.message,
                    wikiUrl = h.wikiUrl,
                )
            }
        }

    suspend fun getDiskSpace(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<DiskSpaceInfo>> =
        getDecoded<List<ArrDiskSpaceDto>>(instance, secrets, "${apiPrefix(instance.type)}/diskspace").map { list ->
            list.map {
                DiskSpaceInfo(
                    instanceId = instance.id,
                    path = it.path,
                    label = it.label.ifBlank { it.path },
                    freeSpaceBytes = it.freeSpace,
                    totalSpaceBytes = it.totalSpace,
                )
            }
        }

    suspend fun getTasks(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<SystemTaskInfo>> =
        getDecoded<List<ArrTaskDto>>(instance, secrets, "${apiPrefix(instance.type)}/system/task").map { list ->
            list.map {
                SystemTaskInfo(it.id, it.name, it.taskName, it.interval, it.lastExecution, it.nextExecution, it.lastDuration)
            }
        }

    suspend fun getBackups(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<SystemBackupInfo>> =
        getDecoded<List<ArrBackupDto>>(instance, secrets, "${apiPrefix(instance.type)}/system/backup").map { list ->
            list.map { SystemBackupInfo(it.id, it.name, it.path, it.type, it.size, it.time) }
        }

    suspend fun getLogs(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<LogEntry>> =
        getDecoded<ArrPagedDto<ArrLogDto>>(instance, secrets, "${apiPrefix(instance.type)}/log?page=1&pageSize=50").map { page ->
            page.records.map { LogEntry(it.id, it.time, it.level, it.logger, it.message) }
        }

    suspend fun restartSystem(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<Unit> =
        http.executeRaw(instance, secrets, "${apiPrefix(instance.type)}/system/restart", method = "POST").map { Unit }

    private suspend inline fun <reified T> getDecoded(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        path: String,
    ): GlobeResult<T> = when (val raw = http.executeRaw(instance, secrets, path)) {
        is GlobeResult.Success -> runCatching {
            GlobeResult.Success(json.decodeFromString<T>(raw.data.second))
        }.getOrElse { e ->
            GlobeResult.Failure(GlobeError.SerializationDrift(path, e.message ?: "Decode error"))
        }
        is GlobeResult.Failure -> raw
    }
}

// --- Lenient OpenAPI DTOs ---

@Serializable
private data class ArrStatusDto(
    val appName: String = "",
    val version: String = "",
    val branch: String = "main",
    val osName: String = "Linux",
    val startTime: String = "",
    val isProduction: Boolean = true,
)

@Serializable
private data class ArrImageDto(
    val coverType: String = "",
    val url: String = "",
    val remoteUrl: String = "",
)

@Serializable
private data class ArrRatingDto(val value: Double = 0.0)

@Serializable
private data class RadarrRatingsDto(
    val tmdb: ArrRatingDto? = null,
    val imdb: ArrRatingDto? = null,
)

@Serializable
private data class SonarrStatsDto(
    val seasonCount: Int = 0,
    val episodeFileCount: Int = 0,
    val episodeCount: Int = 0,
    val totalEpisodeCount: Int = 0,
    val sizeOnDisk: Long = 0L,
)

@Serializable
private data class SonarrSeasonDto(
    val seasonNumber: Int = 0,
    val monitored: Boolean = true,
    val statistics: SonarrStatsDto? = null,
)

@Serializable
private data class SonarrSeriesDto(
    val id: Int = 0,
    val title: String = "",
    val sortTitle: String = "",
    val year: Int = 0,
    val status: String = "",
    val overview: String = "",
    val network: String = "",
    val images: List<ArrImageDto> = emptyList(),
    val seasons: List<SonarrSeasonDto> = emptyList(),
    val monitored: Boolean = true,
    val qualityProfileId: Int = 1,
    val rootFolderPath: String = "",
    val path: String = "",
    val tags: List<Int> = emptyList(),
    val genres: List<String> = emptyList(),
    val ratings: ArrRatingDto? = null,
    val runtime: Int = 0,
    val statistics: SonarrStatsDto? = null,
    val addedEpochMs: Long = 0L,
    val nextAiring: String = "",
    val tvdbId: Int = 0,
    val tmdbId: Int = 0,
    val imdbId: String = "",
    val certification: String = "",
)

@Serializable
private data class ArrQualityInnerDto(val name: String = "")

@Serializable
private data class ArrQualityWrapperDto(val quality: ArrQualityInnerDto? = null)

@Serializable
private data class ArrCustomFormatDto(val id: Int = 0, val name: String = "")

@Serializable
private data class ArrMediaInfoDto(
    val videoCodec: String = "",
    val resolution: String = "",
    val videoDynamicRange: String = "",
    val videoDynamicRangeType: String = "",
    val audioCodec: String = "",
    val audioChannels: Double = 0.0,
    val audioLanguages: String = "",
    val subtitles: String = "",
)

@Serializable
private data class ArrFileDto(
    val id: Int = 0,
    val size: Long = 0L,
    val relativePath: String = "",
    val releaseGroup: String = "",
    val quality: ArrQualityWrapperDto? = null,
    val mediaInfo: ArrMediaInfoDto? = null,
    val customFormatScore: Int = 0,
    val customFormats: List<ArrCustomFormatDto> = emptyList(),
) {
    fun toMediaFileDetail(): MediaFileDetail = MediaFileDetail(
        fileId = id,
        relativePath = relativePath,
        sizeBytes = size,
        quality = quality?.quality?.name.orEmpty(),
        videoCodec = mediaInfo?.videoCodec.orEmpty(),
        videoResolution = mediaInfo?.resolution.orEmpty(),
        hdrFormat = mediaInfo?.videoDynamicRangeType?.ifBlank { mediaInfo.videoDynamicRange }.orEmpty(),
        audioCodec = mediaInfo?.audioCodec.orEmpty(),
        audioChannels = mediaInfo?.audioChannels?.takeIf { it > 0 }?.toString().orEmpty(),
        audioLanguages = mediaInfo?.audioLanguages.orEmpty(),
        subtitleLanguages = mediaInfo?.subtitles.orEmpty(),
        releaseGroup = releaseGroup,
        customFormatScore = customFormatScore,
        customFormats = customFormats.map { it.name }.filter { it.isNotBlank() },
    )
}

@Serializable
private data class SonarrEpisodeDto(
    val id: Int = 0,
    val seriesId: Int = 0,
    val seasonNumber: Int = 0,
    val episodeNumber: Int = 0,
    val title: String = "",
    val airDate: String = "",
    val airDateUtc: String = "",
    val overview: String = "",
    val monitored: Boolean = true,
    val hasFile: Boolean = false,
    val episodeFileId: Int = 0,
    val episodeFile: ArrFileDto? = null,
)

@Serializable
private data class RadarrMovieDto(
    val id: Int = 0,
    val title: String = "",
    val sortTitle: String = "",
    val year: Int = 0,
    val status: String = "",
    val overview: String = "",
    val studio: String = "",
    val images: List<ArrImageDto> = emptyList(),
    val monitored: Boolean = true,
    val hasFile: Boolean = false,
    val sizeOnDisk: Long = 0L,
    val qualityProfileId: Int = 1,
    val rootFolderPath: String = "",
    val path: String = "",
    val tags: List<Int> = emptyList(),
    val genres: List<String> = emptyList(),
    val ratings: RadarrRatingsDto? = null,
    val runtime: Int = 0,
    val addedEpochMs: Long = 0L,
    val digitalRelease: String = "",
    val physicalRelease: String = "",
    val tmdbId: Int = 0,
    val imdbId: String = "",
    val youTubeTrailerId: String = "",
    val certification: String = "",
    val movieFile: ArrFileDto? = null,
)

@Serializable
private data class LidarrStatsDto(
    val albumCount: Int = 0,
    val trackFileCount: Int = 0,
    val totalTrackCount: Int = 0,
    val sizeOnDisk: Long = 0L,
)

@Serializable
private data class LidarrArtistDto(
    val id: Int = 0,
    val artistName: String = "",
    val sortName: String = "",
    val year: Int = 0,
    val status: String = "",
    val overview: String = "",
    val artistType: String = "",
    val images: List<ArrImageDto> = emptyList(),
    val monitored: Boolean = true,
    val qualityProfileId: Int = 1,
    val rootFolderPath: String = "",
    val path: String = "",
    val tags: List<Int> = emptyList(),
    val genres: List<String> = emptyList(),
    val ratings: ArrRatingDto? = null,
    val statistics: LidarrStatsDto? = null,
    val addedEpochMs: Long = 0L,
    val foreignArtistId: String = "",
)

@Serializable
private data class LidarrAlbumDto(
    val id: Int = 0,
    val artistId: Int = 0,
    val title: String = "",
    val releaseDate: String = "",
    val albumType: String = "Album",
    val monitored: Boolean = true,
    val statistics: LidarrStatsDto? = null,
    val images: List<ArrImageDto> = emptyList(),
)

@Serializable
private data class ArrLanguageDto(val name: String = "")

@Serializable
private data class ArrReleaseDto(
    val guid: String = "",
    val indexerId: Int = 0,
    val indexer: String = "",
    val title: String = "",
    val quality: ArrQualityWrapperDto? = null,
    val size: Long = 0L,
    val age: Int = 0,
    val protocol: String = "torrent",
    val seeders: Int? = null,
    val leechers: Int? = null,
    val customFormatScore: Int = 0,
    val languages: List<ArrLanguageDto> = emptyList(),
    val rejections: List<String> = emptyList(),
    val approved: Boolean = true,
    val downloadUrl: String = "",
    val infoUrl: String = "",
)

@Serializable
private data class ArrManualImportRefDto(val id: Int = 0, val title: String = "")

@Serializable
private data class ArrManualImportRejectionDto(val reason: String = "")

@Serializable
private data class ArrManualImportDto(
    val id: Int = 0,
    val path: String = "",
    val relativePath: String = "",
    val name: String = "",
    val size: Long = 0L,
    val quality: ArrQualityWrapperDto? = null,
    val series: ArrManualImportRefDto? = null,
    val movie: ArrManualImportRefDto? = null,
    val episodes: List<ArrManualImportRefDto> = emptyList(),
    val rejections: List<ArrManualImportRejectionDto> = emptyList(),
    val downloadId: String = "",
)

@Serializable
private data class ArrLookupDto(
    val id: Int = 0,
    val title: String = "",
    val artistName: String = "",
    val year: Int = 0,
    val overview: String = "",
    val network: String = "",
    val studio: String = "",
    val status: String = "",
    val tvdbId: Int? = null,
    val tmdbId: Int? = null,
    val foreignArtistId: String = "",
    val remotePoster: String = "",
    val images: List<ArrImageDto> = emptyList(),
)

@Serializable
private data class ArrPagedDto<T>(
    val page: Int = 1,
    val totalRecords: Int = 0,
    val records: List<T> = emptyList(),
)

@Serializable
private data class ArrStatusMessageDto(val messages: List<String> = emptyList())

@Serializable
private data class ArrQueueRecordDto(
    val id: Int = 0,
    val title: String = "",
    val size: Long = 0L,
    val sizeleft: Long = 0L,
    val status: String = "",
    val trackedDownloadStatus: String = "ok",
    val trackedDownloadState: String = "",
    val protocol: String = "torrent",
    val downloadClient: String = "",
    val downloadId: String = "",
    val indexer: String = "",
    val quality: ArrQualityWrapperDto? = null,
    val errorMessage: String = "",
    val statusMessages: List<ArrStatusMessageDto> = emptyList(),
)

@Serializable
private data class ArrWantedDto(
    val id: Int = 0,
    val seriesId: Int? = null,
    val artistId: Int? = null,
    val seriesTitle: String = "",
    val title: String = "",
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val airDateUtc: String = "",
    val releaseDate: String = "",
    val quality: ArrQualityWrapperDto? = null,
)

@Serializable
private data class ArrHistoryDto(
    val id: Int = 0,
    val eventType: String = "",
    val sourceTitle: String = "",
    val mediaTitle: String = "",
    val date: String = "",
    val quality: ArrQualityWrapperDto? = null,
    val data: Map<String, String> = emptyMap(),
)

@Serializable
private data class ArrBlocklistDto(
    val id: Int = 0,
    val sourceTitle: String = "",
    val mediaTitle: String = "",
    val protocol: String = "torrent",
    val indexer: String = "",
    val date: String = "",
    val message: String = "",
    val quality: ArrQualityWrapperDto? = null,
)

@Serializable
private data class ArrQualityProfileDto(
    val id: Int = 0,
    val name: String = "",
    val upgradeAllowed: Boolean = true,
    val cutoffName: String = "",
)

@Serializable
private data class ArrRootFolderDto(
    val id: Int = 0,
    val path: String = "",
    val freeSpace: Long = 0L,
    val accessible: Boolean = true,
)

@Serializable
private data class ArrTagDto(val id: Int = 0, val label: String = "")

@Serializable
private data class ArrImportListDto(
    val id: Int = 0,
    val name: String = "",
    val implementation: String = "",
    val enabled: Boolean = true,
    val enableAuto: Boolean = true,
)

@Serializable
private data class ArrHealthDto(
    val source: String = "",
    val type: String = "warning",
    val message: String = "",
    val wikiUrl: String = "",
)

@Serializable
private data class ArrDiskSpaceDto(
    val path: String = "",
    val label: String = "",
    val freeSpace: Long = 0L,
    val totalSpace: Long = 0L,
)

@Serializable
private data class ArrTaskDto(
    val id: Int = 0,
    val name: String = "",
    val taskName: String = "",
    val interval: Int = 0,
    val lastExecution: String = "",
    val nextExecution: String = "",
    val lastDuration: String = "",
)

@Serializable
private data class ArrBackupDto(
    val id: Int = 0,
    val name: String = "",
    val path: String = "",
    val type: String = "",
    val size: Long = 0L,
    val time: String = "",
)

@Serializable
private data class ArrLogDto(
    val id: Int = 0,
    val time: String = "",
    val level: String = "Info",
    val logger: String = "",
    val message: String = "",
)
