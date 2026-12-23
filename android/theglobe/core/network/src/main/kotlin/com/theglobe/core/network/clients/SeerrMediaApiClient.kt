package com.theglobe.core.network.clients

import com.theglobe.core.model.ConnectionTestResult
import com.theglobe.core.model.GlobeError
import com.theglobe.core.model.GlobeResult
import com.theglobe.core.model.MediaLibraryStat
import com.theglobe.core.model.MediaRecentlyAddedItem
import com.theglobe.core.model.MediaSession
import com.theglobe.core.model.MediaUserStat
import com.theglobe.core.model.MediaWatchHistory
import com.theglobe.core.model.SeerrCastMember
import com.theglobe.core.model.SeerrDiscoverItem
import com.theglobe.core.model.SeerrGenre
import com.theglobe.core.model.SeerrMediaDetail
import com.theglobe.core.model.SeerrRequestItem
import com.theglobe.core.model.SeerrRequestStatus
import com.theglobe.core.model.SeerrSeasonSummary
import com.theglobe.core.model.ServiceInstance
import com.theglobe.core.model.ServiceSecrets
import com.theglobe.core.model.ServiceType
import com.theglobe.core.network.GlobeHttpClient
import com.theglobe.core.network.GlobeJson
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

enum class DiscoverFeedKind(val path: String, val label: String) {
    TRENDING("/api/v1/discover/trending", "Trending Now"),
    POPULAR_MOVIES("/api/v1/discover/movies", "Popular Movies"),
    POPULAR_TV("/api/v1/discover/tv", "Popular Series"),
    UPCOMING_MOVIES("/api/v1/discover/movies/upcoming", "Upcoming Movies"),
    UPCOMING_TV("/api/v1/discover/tv/upcoming", "Upcoming Series"),
}

class SeerrApiClient(private val http: GlobeHttpClient) {
    private val json = GlobeJson.instance
    private val summaryCache = ConcurrentHashMap<String, Triple<String, Int, String>>() // key -> (title, year, posterUrl)

    private fun tmdbImage(path: String?, size: String): String {
        val clean = path?.trim().orEmpty()
        if (clean.isBlank()) return ""
        if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) return clean
        return "https://image.tmdb.org/t/p/$size$clean"
    }

    suspend fun testConnection(instance: ServiceInstance, secrets: ServiceSecrets): ConnectionTestResult {
        val started = System.currentTimeMillis()
        return when (val res = http.executeRaw(instance, secrets, "/api/v1/status")) {
            is GlobeResult.Success -> runCatching {
                val dto = json.decodeFromString<SeerrStatusDto>(res.data.second)
                ConnectionTestResult(true, res.data.first, dto.version, "Seerr", (System.currentTimeMillis() - started).coerceAtLeast(1L))
            }.getOrElse { ConnectionTestResult(false, res.data.first, error = GlobeError.SerializationDrift("/api/v1/status", it.message.orEmpty())) }
            is GlobeResult.Failure -> ConnectionTestResult(false, instance.activeRoute, error = res.error)
        }
    }

    suspend fun isInitialized(instance: ServiceInstance, secrets: ServiceSecrets): Boolean {
        val raw = http.executeRaw(instance, secrets, "/api/v1/settings/public").getOrNull()?.second ?: return true
        return runCatching { json.decodeFromString<SeerrPublicSettingsDto>(raw).initialized }.getOrDefault(true)
    }

    suspend fun getDiscoverFeed(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        kind: DiscoverFeedKind,
        page: Int = 1,
    ): GlobeResult<List<SeerrDiscoverItem>> = fetchDiscoverPath(instance, secrets, "${kind.path}?page=$page", defaultMediaType = when (kind) {
        DiscoverFeedKind.POPULAR_MOVIES, DiscoverFeedKind.UPCOMING_MOVIES -> "movie"
        DiscoverFeedKind.POPULAR_TV, DiscoverFeedKind.UPCOMING_TV -> "tv"
        else -> ""
    })

    suspend fun getDiscoverByGenre(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        mediaType: String,
        genreId: Int,
        page: Int = 1,
    ): GlobeResult<List<SeerrDiscoverItem>> {
        val path = if (mediaType == "tv") {
            "/api/v1/discover/tv/genre/$genreId?page=$page"
        } else {
            "/api/v1/discover/movies/genre/$genreId?page=$page"
        }
        return fetchDiscoverPath(instance, secrets, path, defaultMediaType = mediaType)
    }

    suspend fun getDiscover(instance: ServiceInstance, secrets: ServiceSecrets, query: String = ""): GlobeResult<List<SeerrDiscoverItem>> {
        val path = if (query.isBlank()) {
            "/api/v1/discover/trending?page=1"
        } else {
            "/api/v1/search?query=${URLEncoder.encode(query, "UTF-8")}&page=1"
        }
        return fetchDiscoverPath(instance, secrets, path, defaultMediaType = "")
    }

    private suspend fun fetchDiscoverPath(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        path: String,
        defaultMediaType: String,
    ): GlobeResult<List<SeerrDiscoverItem>> = when (val res = http.executeRaw(instance, secrets, path)) {
        is GlobeResult.Success -> runCatching {
            val dto = json.decodeFromString<SeerrDiscoverEnvelopeDto>(res.data.second)
            val items = dto.results
                .filter { it.mediaType != "person" && (it.title.isNotBlank() || it.name.isNotBlank()) }
                .map { it.toDomain(defaultMediaType) }
            GlobeResult.Success(items)
        }.getOrElse { GlobeResult.Failure(GlobeError.SerializationDrift(path, it.message.orEmpty())) }
        is GlobeResult.Failure -> res
    }

    suspend fun getGenres(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<SeerrGenre>> = coroutineScope {
        val mJob = async {
            http.executeRaw(instance, secrets, "/api/v1/genres/movie").getOrNull()?.second?.let { raw ->
                runCatching { json.decodeFromString<List<SeerrGenreDto>>(raw).map { SeerrGenre(it.id, it.name, "movie") } }.getOrDefault(emptyList())
            }.orEmpty()
        }
        val tJob = async {
            http.executeRaw(instance, secrets, "/api/v1/genres/tv").getOrNull()?.second?.let { raw ->
                runCatching { json.decodeFromString<List<SeerrGenreDto>>(raw).map { SeerrGenre(it.id, it.name, "tv") } }.getOrDefault(emptyList())
            }.orEmpty()
        }
        GlobeResult.Success((mJob.await() + tJob.await()).distinctBy { it.name })
    }

    suspend fun getMediaDetail(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        mediaType: String,
        tmdbId: Int,
    ): GlobeResult<SeerrMediaDetail> = coroutineScope {
        val typeSeg = if (mediaType == "tv") "tv" else "movie"
        val detailPath = "/api/v1/$typeSeg/$tmdbId"
        val detailJob = async { http.executeRaw(instance, secrets, detailPath) }
        val recJob = async { fetchDiscoverPath(instance, secrets, "/api/v1/$typeSeg/$tmdbId/recommendations?page=1", typeSeg).getOrNull().orEmpty() }
        val simJob = async { fetchDiscoverPath(instance, secrets, "/api/v1/$typeSeg/$tmdbId/similar?page=1", typeSeg).getOrNull().orEmpty() }

        when (val res = detailJob.await()) {
            is GlobeResult.Success -> runCatching {
                val d = json.decodeFromString<SeerrDetailDto>(res.data.second)
                val dateStr = d.releaseDate.ifBlank { d.firstAirDate }
                val year = dateStr.take(4).toIntOrNull() ?: 0
                val trailerKey = d.relatedVideos.firstOrNull {
                    it.site.equals("YouTube", true) && it.type.equals("Trailer", true) && it.key.isNotBlank()
                }?.key ?: d.relatedVideos.firstOrNull { it.site.equals("YouTube", true) && it.key.isNotBlank() }?.key
                val trailerUrl = trailerKey?.let { "https://www.youtube.com/watch?v=$it" }.orEmpty()
                val directorOrCreator = d.createdBy.firstOrNull()?.name
                    ?: d.credits?.crew?.firstOrNull { it.job.equals("Director", true) }?.name
                    ?: ""
                val studioOrNetwork = d.networks.firstOrNull()?.name
                    ?: d.productionCompanies.firstOrNull()?.name
                    ?: ""
                val (reqStatus, reqId, reqBy) = mapMediaInfoStatus(d.mediaInfo)
                val cert = d.releases?.results?.firstOrNull { it.iso3166 == "US" }
                    ?.releaseDates?.firstOrNull { it.certification.isNotBlank() }?.certification
                    ?: d.contentRatings?.results?.firstOrNull { it.iso3166 == "US" }?.rating
                    ?: ""

                GlobeResult.Success(
                    SeerrMediaDetail(
                        tmdbId = d.id.takeIf { it > 0 } ?: tmdbId,
                        mediaType = typeSeg,
                        title = d.title.ifBlank { d.name },
                        tagline = d.tagline,
                        year = year,
                        releaseDate = dateStr,
                        runtimeMinutes = d.runtime.takeIf { it > 0 } ?: d.episodeRunTime.firstOrNull() ?: 0,
                        status = d.status,
                        overview = d.overview,
                        posterUrl = tmdbImage(d.posterPath, "w500"),
                        backdropUrl = tmdbImage(d.backdropPath, "w1280").ifBlank { tmdbImage(d.posterPath, "w780") },
                        rating = d.voteAverage,
                        voteCount = d.voteCount,
                        certification = cert,
                        imdbId = d.externalIds?.imdbId.orEmpty().ifBlank { d.imdbId },
                        trailerUrl = trailerUrl,
                        genres = d.genres.map { it.name }.filter { it.isNotBlank() },
                        cast = d.credits?.cast.orEmpty().take(16).map { c ->
                            SeerrCastMember(
                                id = c.id,
                                name = c.name,
                                character = c.character,
                                profileUrl = tmdbImage(c.profilePath, "w185"),
                            )
                        },
                        directorOrCreator = directorOrCreator,
                        networkOrStudio = studioOrNetwork,
                        seasons = d.seasons.filter { it.seasonNumber > 0 }.map { s ->
                            SeerrSeasonSummary(
                                seasonNumber = s.seasonNumber,
                                name = s.name.ifBlank { "Season ${s.seasonNumber}" },
                                episodeCount = s.episodeCount,
                                airDate = s.airDate,
                                posterUrl = tmdbImage(s.posterPath, "w342"),
                            )
                        },
                        recommendations = recJob.await().take(12),
                        similar = simJob.await().take(12),
                        requestStatus = reqStatus,
                        requestId = reqId,
                        requestedBy = reqBy,
                    ),
                )
            }.getOrElse { GlobeResult.Failure(GlobeError.SerializationDrift(detailPath, it.message.orEmpty())) }
            is GlobeResult.Failure -> res
        }
    }

    suspend fun getRequests(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<SeerrRequestItem>> = coroutineScope {
        when (val res = http.executeRaw(instance, secrets, "/api/v1/request?take=40&sort=added")) {
            is GlobeResult.Success -> runCatching {
                val dto = json.decodeFromString<SeerrRequestEnvelopeDto>(res.data.second)
                val hydrated = dto.results.map { r ->
                    async {
                        val mType = r.type.ifBlank { r.media?.mediaType.orEmpty() }.ifBlank { "movie" }
                        val tmdbId = r.media?.tmdbId ?: 0
                        val cacheKey = "$mType:$tmdbId"
                        val (title, year, poster) = summaryCache[cacheKey] ?: if (tmdbId > 0) {
                            val dRes = http.executeRaw(instance, secrets, "/api/v1/$mType/$tmdbId").getOrNull()?.second
                            val parsed = dRes?.let { runCatching { json.decodeFromString<SeerrDetailDto>(it) }.getOrNull() }
                            val t = parsed?.title?.ifBlank { parsed.name }.orEmpty().ifBlank { "TMDB #$tmdbId" }
                            val y = (parsed?.releaseDate?.ifBlank { parsed.firstAirDate }.orEmpty()).take(4).toIntOrNull() ?: 0
                            val p = tmdbImage(parsed?.posterPath, "w342")
                            Triple(t, y, p).also { summaryCache[cacheKey] = it }
                        } else {
                            Triple("Request #${r.id}", 0, "")
                        }
                        val status = when (r.status) {
                            1 -> SeerrRequestStatus.PENDING
                            2 -> if (r.media?.status == 5) SeerrRequestStatus.AVAILABLE else SeerrRequestStatus.APPROVED
                            3 -> SeerrRequestStatus.DECLINED
                            else -> SeerrRequestStatus.PROCESSING
                        }
                        SeerrRequestItem(
                            id = r.id,
                            instanceId = instance.id,
                            tmdbId = tmdbId,
                            mediaType = mType,
                            title = title,
                            year = year,
                            posterUrl = poster,
                            requestedBy = r.requestedBy?.displayName?.ifBlank { r.requestedBy.email }.orEmpty().ifBlank { "User" },
                            requestedAtIso = r.createdAt,
                            status = status,
                            is4k = r.is4k,
                        )
                    }
                }.awaitAll()
                GlobeResult.Success(hydrated)
            }.getOrElse { GlobeResult.Failure(GlobeError.SerializationDrift("/api/v1/request", it.message.orEmpty())) }
            is GlobeResult.Failure -> res
        }
    }

    suspend fun createRequest(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        tmdbId: Int,
        mediaType: String,
        is4k: Boolean = false,
        seasons: List<Int>? = null,
    ): GlobeResult<Unit> {
        val payload = buildJsonObject {
            put("mediaId", tmdbId)
            put("mediaType", mediaType)
            put("is4k", is4k)
            if (mediaType == "tv") {
                if (seasons.isNullOrEmpty()) {
                    put("seasons", "all")
                } else {
                    put("seasons", buildJsonArray { seasons.forEach { add(JsonPrimitive(it)) } })
                }
            }
        }.toString()
        return http.executeRaw(instance, secrets, "/api/v1/request", method = "POST", jsonBody = payload).map { Unit }
    }

    suspend fun approveOrDecline(instance: ServiceInstance, secrets: ServiceSecrets, requestId: Int, approve: Boolean): GlobeResult<Unit> {
        val action = if (approve) "approve" else "decline"
        return http.executeRaw(instance, secrets, "/api/v1/request/$requestId/$action", method = "POST").map { Unit }
    }

    private fun SeerrDiscoverDto.toDomain(defaultType: String): SeerrDiscoverItem {
        val resolvedType = mediaType.ifBlank { defaultType }.ifBlank { if (name.isNotBlank() && title.isBlank()) "tv" else "movie" }
        val (status, reqId, reqBy) = mapMediaInfoStatus(mediaInfo)
        return SeerrDiscoverItem(
            tmdbId = id,
            mediaType = resolvedType,
            title = title.ifBlank { name },
            year = releaseDate.take(4).toIntOrNull() ?: firstAirDate.take(4).toIntOrNull() ?: 0,
            overview = overview,
            posterUrl = tmdbImage(posterPath, "w500"),
            backdropUrl = tmdbImage(backdropPath, "w1280").ifBlank { tmdbImage(posterPath, "w780") },
            rating = voteAverage,
            genreIds = genreIds,
            requestStatus = status,
            requestId = reqId,
            requestedBy = reqBy,
        )
    }

    private fun mapMediaInfoStatus(info: SeerrMediaInfoDto?): Triple<SeerrRequestStatus, Int?, String> {
        if (info == null) return Triple(SeerrRequestStatus.NOT_REQUESTED, null, "")
        val firstReq = info.requests.firstOrNull()
        val status = when (info.status) {
            5 -> SeerrRequestStatus.AVAILABLE
            4 -> SeerrRequestStatus.AVAILABLE
            3 -> SeerrRequestStatus.PROCESSING
            2 -> SeerrRequestStatus.PENDING
            else -> when (firstReq?.status) {
                1 -> SeerrRequestStatus.PENDING
                2 -> SeerrRequestStatus.APPROVED
                3 -> SeerrRequestStatus.DECLINED
                else -> SeerrRequestStatus.NOT_REQUESTED
            }
        }
        return Triple(status, firstReq?.id, firstReq?.requestedBy?.displayName.orEmpty())
    }
}

class MediaServerApiClient(private val http: GlobeHttpClient) {
    private val json = GlobeJson.instance

    suspend fun testConnection(instance: ServiceInstance, secrets: ServiceSecrets): ConnectionTestResult {
        val started = System.currentTimeMillis()
        val path = when (instance.type) {
            ServiceType.JELLYFIN -> "/System/Info/Public"
            ServiceType.PLEX -> "/identity"
            ServiceType.TAUTULLI -> "/api/v2?cmd=get_server_info&apikey=${secrets.apiKey}"
            else -> "/System/Info/Public"
        }
        return when (val res = http.executeRaw(instance, secrets, path)) {
            is GlobeResult.Success -> runCatching {
                val dto = json.decodeFromString<MediaInfoDto>(res.data.second)
                ConnectionTestResult(
                    success = true,
                    routeUsed = res.data.first,
                    detectedVersion = dto.resolvedVersion(),
                    appName = dto.resolvedName(instance.type.displayName),
                    latencyMs = (System.currentTimeMillis() - started).coerceAtLeast(1L),
                )
            }.getOrElse { ConnectionTestResult(false, res.data.first, error = GlobeError.SerializationDrift(path, it.message.orEmpty())) }
            is GlobeResult.Failure -> ConnectionTestResult(false, instance.activeRoute, error = res.error)
        }
    }

    suspend fun getOverview(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<MediaServerOverview> = when (instance.type) {
        ServiceType.JELLYFIN -> fetchJellyfinOverview(instance, secrets)
        ServiceType.PLEX -> fetchPlexOverview(instance, secrets)
        ServiceType.TAUTULLI -> fetchTautulliOverview(instance, secrets)
        else -> GlobeResult.Success(MediaServerOverview())
    }

    private suspend fun fetchJellyfinOverview(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
    ): GlobeResult<MediaServerOverview> = coroutineScope {
        val sessionsJob = async { http.executeRaw(instance, secrets, "/Sessions") }
        val countsJob = async { http.executeRaw(instance, secrets, "/Items/Counts") }
        val usersJob = async { http.executeRaw(instance, secrets, "/Users") }

        val sessionsRes = sessionsJob.await()
        if (sessionsRes is GlobeResult.Failure) return@coroutineScope sessionsRes

        val base = http.activeBaseUrl(instance)
        val keyQ = if (secrets.apiKey.isNotBlank()) "&api_key=${URLEncoder.encode(secrets.apiKey, "UTF-8")}" else ""
        fun jfImage(itemId: String, kind: String = "Primary", width: Int = 400): String =
            if (itemId.isNotBlank() && base.isNotBlank()) "$base/Items/$itemId/Images/$kind?maxWidth=$width$keyQ" else ""

        val jfSessions = runCatching {
            json.decodeFromString<List<JellyfinSessionDto>>((sessionsRes as GlobeResult.Success).data.second)
                .filter { it.nowPlayingItem != null }
                .map { s ->
                    val item = s.nowPlayingItem!!
                    val runtime = item.runTimeTicks.coerceAtLeast(1L)
                    val pos = s.playState?.positionTicks ?: 0L
                    val isTranscoding = s.transcodingInfo != null
                    val artId = item.seriesId.ifBlank { item.id }
                    MediaSession(
                        id = s.id.ifBlank { "${instance.id}:${s.userName}:${item.name}" },
                        instanceId = instance.id,
                        serviceType = ServiceType.JELLYFIN,
                        userName = s.userName.ifBlank { "User" },
                        title = item.seriesName.ifBlank { item.name },
                        subtitle = if (item.seriesName.isNotBlank()) item.name else listOfNotNull(item.productionYear?.toString(), item.type).joinToString(" · "),
                        mediaType = item.type.lowercase(),
                        clientName = s.client,
                        deviceName = s.deviceName,
                        isTranscoding = isTranscoding,
                        streamSummary = if (isTranscoding) {
                            "Transcode · ${s.transcodingInfo?.videoCodec.orEmpty().uppercase()}"
                        } else {
                            "Direct Play · ${item.type}"
                        },
                        progress = (pos.toDouble() / runtime.toDouble()).toFloat().coerceIn(0f, 1f),
                        isPaused = s.playState?.isPaused ?: false,
                        posterUrl = jfImage(artId, "Primary", 360),
                    )
                }
        }.getOrDefault(emptyList())

        val counts = countsJob.await().getOrNull()?.second?.let { cRaw ->
            runCatching { json.decodeFromString<JellyfinCountsDto>(cRaw) }.getOrNull()
        }
        val libStats = if (counts != null) {
            listOf(
                MediaLibraryStat("Movies", "movies", counts.movieCount),
                MediaLibraryStat("TV Shows", "tvshows", counts.seriesCount, counts.episodeCount),
                MediaLibraryStat("Music", "music", counts.artistCount, counts.songCount),
            )
        } else {
            emptyList()
        }

        val users = usersJob.await().getOrNull()?.second?.let { uRaw ->
            runCatching { json.decodeFromString<List<JellyfinUserDto>>(uRaw) }.getOrNull()
        }.orEmpty()

        val primaryUserId = users.firstOrNull()?.id.orEmpty()
        val recentlyAdded = if (primaryUserId.isNotBlank()) {
            http.executeRaw(instance, secrets, "/Users/$primaryUserId/Items/Latest?Limit=18&Fields=Overview,CommunityRating,ProductionYear")
                .getOrNull()?.second?.let { lRaw ->
                    runCatching {
                        json.decodeFromString<List<JellyfinLatestItemDto>>(lRaw).map { item ->
                            val artId = item.seriesId.ifBlank { item.id }
                            MediaRecentlyAddedItem(
                                id = "${instance.id}:jf:${item.id}",
                                instanceId = instance.id,
                                serviceType = ServiceType.JELLYFIN,
                                title = item.seriesName.ifBlank { item.name },
                                subtitle = if (item.seriesName.isNotBlank()) item.name else item.type,
                                year = item.productionYear ?: 0,
                                mediaType = item.type.lowercase(),
                                posterUrl = jfImage(artId, "Primary", 420),
                                backdropUrl = jfImage(artId, "Backdrop", 960),
                                rating = item.communityRating ?: 0.0,
                            )
                        }
                    }.getOrDefault(emptyList())
                }.orEmpty()
        } else {
            emptyList()
        }

        val watchHistory = if (primaryUserId.isNotBlank()) {
            http.executeRaw(
                instance,
                secrets,
                "/Users/$primaryUserId/Items?Recursive=true&Filters=IsPlayed&IncludeItemTypes=Movie,Episode&SortBy=DatePlayed&SortOrder=Descending&Limit=20",
            ).getOrNull()?.second?.let { hRaw ->
                runCatching {
                    val userName = users.firstOrNull()?.name.orEmpty().ifBlank { "User" }
                    json.decodeFromString<JellyfinItemsEnvelopeDto>(hRaw).items.map { item ->
                        MediaWatchHistory(
                            id = "${instance.id}:jfh:${item.id}",
                            instanceId = instance.id,
                            serviceType = ServiceType.JELLYFIN,
                            userName = userName,
                            title = item.seriesName.ifBlank { item.name },
                            subtitle = if (item.seriesName.isNotBlank()) item.name else item.productionYear?.toString().orEmpty(),
                            watchedAtIso = item.userData?.lastPlayedDate.orEmpty(),
                            durationMinutes = ((item.runTimeTicks / 10_000_000L) / 60L).toInt().coerceAtLeast(0),
                            percentComplete = if (item.userData?.played == true) 100 else 0,
                            player = "Jellyfin",
                        )
                    }
                }.getOrDefault(emptyList())
            }.orEmpty()
        } else {
            emptyList()
        }

        val userStats = users.map { u ->
            MediaUserStat(
                userName = u.name,
                totalPlays = if (u.id == primaryUserId) watchHistory.size else 0,
                totalDurationHours = if (u.id == primaryUserId) watchHistory.sumOf { it.durationMinutes } / 60.0 else 0.0,
                lastSeenIso = u.lastActivityDate.ifBlank { u.lastLoginDate },
            )
        }

        GlobeResult.Success(
            MediaServerOverview(
                sessions = jfSessions,
                history = watchHistory,
                userStats = userStats,
                libraryStats = libStats,
                recentlyAdded = recentlyAdded,
            ),
        )
    }

    private suspend fun fetchPlexOverview(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
    ): GlobeResult<MediaServerOverview> = coroutineScope {
        val sessJob = async { http.executeRaw(instance, secrets, "/status/sessions") }
        val recentJob = async { http.executeRaw(instance, secrets, "/library/recentlyAdded") }
        val base = http.activeBaseUrl(instance)
        val tokenQ = if (secrets.apiKey.isNotBlank()) "?X-Plex-Token=${URLEncoder.encode(secrets.apiKey, "UTF-8")}" else ""

        val sessions = sessJob.await().getOrNull()?.second?.let { raw ->
            runCatching {
                json.decodeFromString<PlexContainerEnvelopeDto>(raw).mediaContainer?.metadata.orEmpty().map { m ->
                    val dur = m.duration.coerceAtLeast(1L)
                    MediaSession(
                        id = "${instance.id}:plex:${m.ratingKey}",
                        instanceId = instance.id,
                        serviceType = ServiceType.PLEX,
                        userName = m.user?.title.orEmpty().ifBlank { "Plex User" },
                        title = m.grandparentTitle.ifBlank { m.title },
                        subtitle = if (m.grandparentTitle.isNotBlank()) m.title else m.year.toString(),
                        mediaType = m.type,
                        clientName = m.player?.product.orEmpty().ifBlank { "Plex" },
                        deviceName = m.player?.device.orEmpty(),
                        isTranscoding = m.transcodeSession != null,
                        streamSummary = if (m.transcodeSession != null) "Transcode" else "Direct Play",
                        progress = (m.viewOffset.toDouble() / dur.toDouble()).toFloat().coerceIn(0f, 1f),
                        isPaused = m.player?.state.equals("paused", true),
                        posterUrl = if (m.thumb.isNotBlank() && base.isNotBlank()) "$base${m.thumb}$tokenQ" else "",
                    )
                }
            }.getOrDefault(emptyList())
        }.orEmpty()

        val recent = recentJob.await().getOrNull()?.second?.let { raw ->
            runCatching {
                json.decodeFromString<PlexContainerEnvelopeDto>(raw).mediaContainer?.metadata.orEmpty().take(15).map { m ->
                    MediaRecentlyAddedItem(
                        id = "${instance.id}:plexr:${m.ratingKey}",
                        instanceId = instance.id,
                        serviceType = ServiceType.PLEX,
                        title = m.grandparentTitle.ifBlank { m.title },
                        subtitle = if (m.grandparentTitle.isNotBlank()) m.title else m.type,
                        year = m.year,
                        mediaType = m.type,
                        posterUrl = if (m.thumb.isNotBlank() && base.isNotBlank()) "$base${m.thumb}$tokenQ" else "",
                        rating = m.rating,
                    )
                }
            }.getOrDefault(emptyList())
        }.orEmpty()

        GlobeResult.Success(MediaServerOverview(sessions = sessions, recentlyAdded = recent))
    }

    private suspend fun fetchTautulliOverview(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
    ): GlobeResult<MediaServerOverview> = coroutineScope {
        val actRes = http.executeRaw(instance, secrets, "/api/v2?cmd=get_activity&apikey=${secrets.apiKey}")
        if (actRes is GlobeResult.Failure) return@coroutineScope actRes
        val sessions = runCatching {
            val dto = json.decodeFromString<TautulliActivityEnvelopeDto>((actRes as GlobeResult.Success).data.second)
            dto.response.data.sessions.map { s ->
                MediaSession(
                    id = "${instance.id}:taut:${s.sessionKey}",
                    instanceId = instance.id,
                    serviceType = ServiceType.TAUTULLI,
                    userName = s.friendlyName.ifBlank { s.user },
                    title = s.grandparentTitle.ifBlank { s.title },
                    subtitle = if (s.grandparentTitle.isNotBlank()) s.title else s.year,
                    mediaType = s.mediaType,
                    clientName = s.product,
                    deviceName = s.player,
                    isTranscoding = s.transcodeDecision.equals("transcode", true),
                    streamSummary = "${s.transcodeDecision} · ${s.videoResolution}",
                    progress = ((s.progressPercent.toFloatOrNull() ?: 0f) / 100f).coerceIn(0f, 1f),
                    isPaused = s.state.equals("paused", true),
                    posterUrl = "",
                )
            }
        }.getOrDefault(emptyList())
        GlobeResult.Success(MediaServerOverview(sessions = sessions))
    }
}

data class MediaServerOverview(
    val sessions: List<MediaSession> = emptyList(),
    val history: List<MediaWatchHistory> = emptyList(),
    val userStats: List<MediaUserStat> = emptyList(),
    val libraryStats: List<MediaLibraryStat> = emptyList(),
    val recentlyAdded: List<MediaRecentlyAddedItem> = emptyList(),
)

// --- Seerr DTOs ---

@Serializable
private data class SeerrStatusDto(val version: String = "")

@Serializable
private data class SeerrPublicSettingsDto(val initialized: Boolean = true)

@Serializable
private data class SeerrGenreDto(val id: Int = 0, val name: String = "")

@Serializable
private data class SeerrUserDto(val displayName: String = "", val email: String = "")

@Serializable
private data class SeerrInlineRequestDto(
    val id: Int = 0,
    val status: Int = 1,
    val requestedBy: SeerrUserDto? = null,
)

@Serializable
private data class SeerrMediaInfoDto(
    val tmdbId: Int = 0,
    val mediaType: String = "",
    val status: Int = 1,
    val requests: List<SeerrInlineRequestDto> = emptyList(),
)

@Serializable
private data class SeerrDiscoverDto(
    val id: Int = 0,
    val mediaType: String = "",
    val title: String = "",
    val name: String = "",
    val releaseDate: String = "",
    val firstAirDate: String = "",
    val overview: String = "",
    val posterPath: String = "",
    val backdropPath: String = "",
    val voteAverage: Double = 0.0,
    val genreIds: List<Int> = emptyList(),
    val mediaInfo: SeerrMediaInfoDto? = null,
)

@Serializable
private data class SeerrDiscoverEnvelopeDto(val results: List<SeerrDiscoverDto> = emptyList())

@Serializable
private data class SeerrVideoDto(val site: String = "", val key: String = "", val type: String = "")

@Serializable
private data class SeerrCastDto(val id: Int = 0, val name: String = "", val character: String = "", val profilePath: String = "")

@Serializable
private data class SeerrCrewDto(val name: String = "", val job: String = "")

@Serializable
private data class SeerrCreditsDto(val cast: List<SeerrCastDto> = emptyList(), val crew: List<SeerrCrewDto> = emptyList())

@Serializable
private data class SeerrNamedDto(val name: String = "")

@Serializable
private data class SeerrExternalIdsDto(val imdbId: String = "")

@Serializable
private data class SeerrSeasonDto(
    val seasonNumber: Int = 0,
    val name: String = "",
    val episodeCount: Int = 0,
    val airDate: String = "",
    val posterPath: String = "",
)

@Serializable
private data class SeerrReleaseDateItemDto(val certification: String = "")

@Serializable
private data class SeerrReleaseResultDto(
    @SerialName("iso_3166_1") val iso3166: String = "",
    @SerialName("release_dates") val releaseDates: List<SeerrReleaseDateItemDto> = emptyList(),
)

@Serializable
private data class SeerrReleasesDto(val results: List<SeerrReleaseResultDto> = emptyList())

@Serializable
private data class SeerrContentRatingDto(@SerialName("iso_3166_1") val iso3166: String = "", val rating: String = "")

@Serializable
private data class SeerrContentRatingsDto(val results: List<SeerrContentRatingDto> = emptyList())

@Serializable
private data class SeerrDetailDto(
    val id: Int = 0,
    val title: String = "",
    val name: String = "",
    val tagline: String = "",
    val releaseDate: String = "",
    val firstAirDate: String = "",
    val runtime: Int = 0,
    val episodeRunTime: List<Int> = emptyList(),
    val status: String = "",
    val overview: String = "",
    val posterPath: String = "",
    val backdropPath: String = "",
    val voteAverage: Double = 0.0,
    val voteCount: Int = 0,
    val imdbId: String = "",
    val externalIds: SeerrExternalIdsDto? = null,
    val genres: List<SeerrGenreDto> = emptyList(),
    val credits: SeerrCreditsDto? = null,
    val createdBy: List<SeerrNamedDto> = emptyList(),
    val networks: List<SeerrNamedDto> = emptyList(),
    val productionCompanies: List<SeerrNamedDto> = emptyList(),
    val relatedVideos: List<SeerrVideoDto> = emptyList(),
    val seasons: List<SeerrSeasonDto> = emptyList(),
    val releases: SeerrReleasesDto? = null,
    val contentRatings: SeerrContentRatingsDto? = null,
    val mediaInfo: SeerrMediaInfoDto? = null,
)

@Serializable
private data class SeerrRequestDto(
    val id: Int = 0,
    val status: Int = 1,
    val type: String = "",
    val is4k: Boolean = false,
    val createdAt: String = "",
    val media: SeerrMediaInfoDto? = null,
    val requestedBy: SeerrUserDto? = null,
)

@Serializable
private data class SeerrRequestEnvelopeDto(val results: List<SeerrRequestDto> = emptyList())

// --- Media Server DTOs ---

@Serializable
private data class MediaInfoDto(
    val version: String = "",
    @SerialName("Version") val jfVersion: String = "",
    val serverVersion: String = "",
    val appName: String = "",
    @SerialName("ServerName") val jfServerName: String = "",
    val serverName: String = "",
) {
    fun resolvedVersion(): String = jfVersion.ifBlank { version }.ifBlank { serverVersion }.ifBlank { "Online" }
    fun resolvedName(fallback: String): String = jfServerName.ifBlank { serverName }.ifBlank { appName }.ifBlank { fallback }
}

@Serializable
private data class JellyfinNowPlayingItemDto(
    @SerialName("Id") val id: String = "",
    @SerialName("Name") val name: String = "",
    @SerialName("SeriesName") val seriesName: String = "",
    @SerialName("SeriesId") val seriesId: String = "",
    @SerialName("Type") val type: String = "",
    @SerialName("ProductionYear") val productionYear: Int? = null,
    @SerialName("RunTimeTicks") val runTimeTicks: Long = 0L,
)

@Serializable
private data class JellyfinPlayStateDto(
    @SerialName("PositionTicks") val positionTicks: Long = 0L,
    @SerialName("IsPaused") val isPaused: Boolean = false,
)

@Serializable
private data class JellyfinTranscodingDto(
    @SerialName("VideoCodec") val videoCodec: String = "",
)

@Serializable
private data class JellyfinSessionDto(
    @SerialName("Id") val id: String = "",
    @SerialName("UserName") val userName: String = "",
    @SerialName("Client") val client: String = "",
    @SerialName("DeviceName") val deviceName: String = "",
    @SerialName("NowPlayingItem") val nowPlayingItem: JellyfinNowPlayingItemDto? = null,
    @SerialName("PlayState") val playState: JellyfinPlayStateDto? = null,
    @SerialName("TranscodingInfo") val transcodingInfo: JellyfinTranscodingDto? = null,
)

@Serializable
private data class JellyfinCountsDto(
    @SerialName("MovieCount") val movieCount: Int = 0,
    @SerialName("SeriesCount") val seriesCount: Int = 0,
    @SerialName("EpisodeCount") val episodeCount: Int = 0,
    @SerialName("ArtistCount") val artistCount: Int = 0,
    @SerialName("SongCount") val songCount: Int = 0,
)

@Serializable
private data class JellyfinUserDto(
    @SerialName("Id") val id: String = "",
    @SerialName("Name") val name: String = "",
    @SerialName("LastActivityDate") val lastActivityDate: String = "",
    @SerialName("LastLoginDate") val lastLoginDate: String = "",
)

@Serializable
private data class JellyfinUserDataDto(
    @SerialName("Played") val played: Boolean = false,
    @SerialName("LastPlayedDate") val lastPlayedDate: String = "",
)

@Serializable
private data class JellyfinLatestItemDto(
    @SerialName("Id") val id: String = "",
    @SerialName("Name") val name: String = "",
    @SerialName("SeriesName") val seriesName: String = "",
    @SerialName("SeriesId") val seriesId: String = "",
    @SerialName("Type") val type: String = "",
    @SerialName("ProductionYear") val productionYear: Int? = null,
    @SerialName("CommunityRating") val communityRating: Double? = null,
    @SerialName("RunTimeTicks") val runTimeTicks: Long = 0L,
    @SerialName("UserData") val userData: JellyfinUserDataDto? = null,
)

@Serializable
private data class JellyfinItemsEnvelopeDto(
    @SerialName("Items") val items: List<JellyfinLatestItemDto> = emptyList(),
)

@Serializable
private data class PlexUserDto(val title: String = "")

@Serializable
private data class PlexPlayerDto(val product: String = "", val device: String = "", val state: String = "")

@Serializable
private data class PlexMetadataDto(
    val ratingKey: String = "",
    val title: String = "",
    val grandparentTitle: String = "",
    val type: String = "movie",
    val year: Int = 0,
    val thumb: String = "",
    val duration: Long = 0L,
    val viewOffset: Long = 0L,
    val rating: Double = 0.0,
    @SerialName("User") val user: PlexUserDto? = null,
    @SerialName("Player") val player: PlexPlayerDto? = null,
    @SerialName("TranscodeSession") val transcodeSession: kotlinx.serialization.json.JsonElement? = null,
)

@Serializable
private data class PlexMediaContainerDto(
    @SerialName("Metadata") val metadata: List<PlexMetadataDto> = emptyList(),
)

@Serializable
private data class PlexContainerEnvelopeDto(
    @SerialName("MediaContainer") val mediaContainer: PlexMediaContainerDto? = null,
)

@Serializable
private data class TautulliSessionDto(
    @SerialName("session_key") val sessionKey: String = "",
    val user: String = "",
    @SerialName("friendly_name") val friendlyName: String = "",
    val title: String = "",
    @SerialName("grandparent_title") val grandparentTitle: String = "",
    val year: String = "",
    @SerialName("media_type") val mediaType: String = "",
    val product: String = "",
    val player: String = "",
    val state: String = "",
    @SerialName("progress_percent") val progressPercent: String = "0",
    @SerialName("transcode_decision") val transcodeDecision: String = "",
    @SerialName("video_resolution") val videoResolution: String = "",
)

@Serializable
private data class TautulliActivityDataDto(val sessions: List<TautulliSessionDto> = emptyList())

@Serializable
private data class TautulliActivityRespDto(val data: TautulliActivityDataDto = TautulliActivityDataDto())

@Serializable
private data class TautulliActivityEnvelopeDto(val response: TautulliActivityRespDto = TautulliActivityRespDto())
