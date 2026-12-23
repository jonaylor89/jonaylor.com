package com.theglobe.core.network.clients

import com.theglobe.core.model.ConnectionTestResult
import com.theglobe.core.model.DownloadClientSummary
import com.theglobe.core.model.DownloadHistoryItem
import com.theglobe.core.model.GlobeError
import com.theglobe.core.model.GlobeResult
import com.theglobe.core.model.QueueItemStatus
import com.theglobe.core.model.ServiceInstance
import com.theglobe.core.model.ServiceSecrets
import com.theglobe.core.model.ServiceType
import com.theglobe.core.model.TorrentFileInfo
import com.theglobe.core.model.TorrentTrackerInfo
import com.theglobe.core.model.UnifiedQueueItem
import com.theglobe.core.network.GlobeHttpClient
import com.theglobe.core.network.GlobeJson
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.FormBody
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Unified real-protocol client for all five download clients:
 * Transmission (JSON-RPC w/ 409 handshake & real integer IDs),
 * qBittorrent (WebUI v2 w/ cookie login & form-encoded mutations),
 * SABnzbd (REST API), NZBGet (JSON-RPC), and Deluge (Web JSON-RPC w/ cookie login).
 */
class DownloadClientsApiClient(private val http: GlobeHttpClient) {
    private val json = GlobeJson.instance
    private val authenticatedCookies = ConcurrentHashMap<String, Boolean>()

    private suspend fun ensureSessionAuth(instance: ServiceInstance, secrets: ServiceSecrets) {
        if (authenticatedCookies[instance.id] == true) return
        when (instance.type) {
            ServiceType.QBITTORRENT -> {
                if (secrets.username.isNotBlank() || secrets.password.isNotBlank()) {
                    val form = FormBody.Builder()
                        .add("username", secrets.username)
                        .add("password", secrets.password)
                        .build()
                    val res = http.executeRaw(instance, secrets, "/api/v2/auth/login", method = "POST", formBody = form)
                    if (res.isSuccess) authenticatedCookies[instance.id] = true
                }
            }
            ServiceType.DELUGE -> {
                if (secrets.password.isNotBlank()) {
                    val body = buildJsonObject {
                        put("method", "auth.login")
                        put("params", buildJsonArray { add(JsonPrimitive(secrets.password)) })
                        put("id", 1)
                    }.toString()
                    val res = http.executeRaw(instance, secrets, "/json", method = "POST", jsonBody = body)
                    if (res.isSuccess) authenticatedCookies[instance.id] = true
                }
            }
            else -> Unit
        }
    }

    suspend fun testConnection(instance: ServiceInstance, secrets: ServiceSecrets): ConnectionTestResult {
        val started = System.currentTimeMillis()
        ensureSessionAuth(instance, secrets)
        val res = when (instance.type) {
            ServiceType.TRANSMISSION -> http.executeRaw(
                instance,
                secrets,
                "/transmission/rpc",
                method = "POST",
                jsonBody = """{"method":"session-get"}""",
            )
            ServiceType.QBITTORRENT -> http.executeRaw(instance, secrets, "/api/v2/app/version")
            ServiceType.SABNZBD -> http.executeRaw(instance, secrets, "/api?mode=version&output=json&apikey=${secrets.apiKey}")
            ServiceType.NZBGET -> http.executeRaw(
                instance,
                secrets,
                "/jsonrpc",
                method = "POST",
                jsonBody = """{"method":"version","params":[],"id":1}""",
            )
            ServiceType.DELUGE -> http.executeRaw(
                instance,
                secrets,
                "/json",
                method = "POST",
                jsonBody = """{"method":"daemon.info","params":[],"id":1}""",
            )
            else -> return ConnectionTestResult(false, instance.activeRoute, error = GlobeError.Validation("Service", "Not a download client"))
        }
        return when (res) {
            is GlobeResult.Success -> {
                val version = extractVersion(res.data.second)
                ConnectionTestResult(
                    success = true,
                    routeUsed = res.data.first,
                    detectedVersion = version,
                    appName = instance.type.displayName,
                    latencyMs = (System.currentTimeMillis() - started).coerceAtLeast(1L),
                )
            }
            is GlobeResult.Failure -> ConnectionTestResult(false, instance.activeRoute, error = res.error)
        }
    }

    suspend fun getQueueAndSummary(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
    ): GlobeResult<Pair<DownloadClientSummary, List<UnifiedQueueItem>>> {
        ensureSessionAuth(instance, secrets)
        val (path, method, body) = when (instance.type) {
            ServiceType.TRANSMISSION -> Triple(
                "/transmission/rpc",
                "POST",
                """{"method":"torrent-get","arguments":{"fields":["id","name","status","totalSize","leftUntilDone","percentDone","rateDownload","rateUpload","eta","uploadRatio","downloadDir","labels","errorString","peersSendingToUs","peersGettingFromUs"]}}""",
            )
            ServiceType.QBITTORRENT -> Triple("/api/v2/torrents/info", "GET", null)
            ServiceType.SABNZBD -> Triple("/api?mode=queue&output=json&apikey=${secrets.apiKey}", "GET", null)
            ServiceType.NZBGET -> Triple("/jsonrpc", "POST", """{"method":"listgroups","params":[0],"id":2}""")
            ServiceType.DELUGE -> Triple(
                "/json",
                "POST",
                """{"method":"web.update_ui","params":[["name","state","total_size","progress","download_payload_rate","upload_payload_rate","eta","ratio","save_path","label","total_remaining","num_seeds","num_peers"],{}],"id":2}""",
            )
            else -> return GlobeResult.Success(emptySummary(instance) to emptyList())
        }
        return when (val raw = http.executeRaw(instance, secrets, path, method = method, jsonBody = body)) {
            is GlobeResult.Success -> runCatching {
                parseDownloadQueue(instance, secrets, raw.data.second)
            }.fold(
                onSuccess = { GlobeResult.Success(it) },
                onFailure = { e -> GlobeResult.Failure(GlobeError.SerializationDrift(path, e.message.orEmpty())) },
            )
            is GlobeResult.Failure -> raw
        }
    }

    suspend fun getHistory(instance: ServiceInstance, secrets: ServiceSecrets): GlobeResult<List<DownloadHistoryItem>> {
        ensureSessionAuth(instance, secrets)
        return when (instance.type) {
            ServiceType.SABNZBD -> {
                val path = "/api?mode=history&limit=50&output=json&apikey=${secrets.apiKey}"
                when (val raw = http.executeRaw(instance, secrets, path)) {
                    is GlobeResult.Success -> runCatching {
                        val dto = json.decodeFromString<SabHistoryEnvelopeDto>(raw.data.second)
                        GlobeResult.Success(
                            dto.history.slots.map { s ->
                                DownloadHistoryItem(
                                    id = "${instance.id}:dh:${s.nzoId}",
                                    instanceId = instance.id,
                                    serviceType = ServiceType.SABNZBD,
                                    title = s.name,
                                    category = s.category,
                                    sizeBytes = s.bytes,
                                    status = s.status,
                                    completedAtIso = s.completed.toString(),
                                    postProcessMessage = s.failMessage.ifBlank { s.actionLine },
                                )
                            },
                        )
                    }.getOrElse { GlobeResult.Failure(GlobeError.SerializationDrift(path, it.message.orEmpty())) }
                    is GlobeResult.Failure -> raw
                }
            }

            ServiceType.NZBGET -> {
                val path = "/jsonrpc"
                when (val raw = http.executeRaw(instance, secrets, path, method = "POST", jsonBody = """{"method":"history","params":[false],"id":3}""")) {
                    is GlobeResult.Success -> runCatching {
                        val dto = json.decodeFromString<NzbGetHistoryEnvelopeDto>(raw.data.second)
                        GlobeResult.Success(
                            dto.result.map { h ->
                                DownloadHistoryItem(
                                    id = "${instance.id}:dh:${h.nzbId}",
                                    instanceId = instance.id,
                                    serviceType = ServiceType.NZBGET,
                                    title = h.name,
                                    category = h.category,
                                    sizeBytes = h.fileSizeMb * 1024L * 1024L,
                                    status = h.status,
                                    completedAtIso = h.historyTime.toString(),
                                    postProcessMessage = h.status,
                                )
                            },
                        )
                    }.getOrElse { GlobeResult.Failure(GlobeError.SerializationDrift(path, it.message.orEmpty())) }
                    is GlobeResult.Failure -> raw
                }
            }

            else -> GlobeResult.Success(emptyList())
        }
    }

    suspend fun getTorrentDetails(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        itemId: String,
    ): GlobeResult<Pair<List<TorrentFileInfo>, List<TorrentTrackerInfo>>> {
        ensureSessionAuth(instance, secrets)
        val rawId = itemId.substringAfterLast(':')
        return when (instance.type) {
            ServiceType.TRANSMISSION -> {
                val numId = rawId.toIntOrNull()
                    ?: return GlobeResult.Failure(GlobeError.Validation("Torrent ID", "Invalid Transmission torrent ID"))
                val body = """{"method":"torrent-get","arguments":{"ids":[$numId],"fields":["id","files","fileStats","trackerStats"]}}"""
                when (val raw = http.executeRaw(instance, secrets, "/transmission/rpc", method = "POST", jsonBody = body)) {
                    is GlobeResult.Success -> runCatching {
                        val dto = json.decodeFromString<TransmissionDetailResponseDto>(raw.data.second)
                        val t = dto.arguments.torrents.firstOrNull()
                        val files = t?.files.orEmpty().mapIndexed { idx, f ->
                            val st = t?.fileStats?.getOrNull(idx)
                            val pct = if (f.length > 0L) (f.bytesCompleted.toDouble() / f.length.toDouble()).toFloat().coerceIn(0f, 1f) else 1f
                            TorrentFileInfo(
                                index = idx,
                                name = f.name,
                                sizeBytes = f.length,
                                progress = pct,
                                priority = when (st?.priority) {
                                    1 -> "High"
                                    -1 -> "Low"
                                    else -> if (st?.wanted == false) "Skipped" else "Normal"
                                },
                            )
                        }
                        val trackers = t?.trackerStats.orEmpty().map { tr ->
                            TorrentTrackerInfo(
                                url = tr.announce,
                                status = if (tr.lastAnnounceSucceeded) "Working" else "Announcing",
                                seeders = tr.seederCount.coerceAtLeast(0),
                                peers = tr.leecherCount.coerceAtLeast(0),
                                message = tr.lastAnnounceResult,
                            )
                        }
                        GlobeResult.Success(files to trackers)
                    }.getOrElse { GlobeResult.Failure(GlobeError.SerializationDrift("/transmission/rpc", it.message.orEmpty())) }
                    is GlobeResult.Failure -> raw
                }
            }

            ServiceType.QBITTORRENT -> {
                val enc = URLEncoder.encode(rawId, "UTF-8")
                val filesRaw = http.executeRaw(instance, secrets, "/api/v2/torrents/files?hash=$enc")
                val trackersRaw = http.executeRaw(instance, secrets, "/api/v2/torrents/trackers?hash=$enc")
                val files: List<TorrentFileInfo> = (filesRaw as? GlobeResult.Success)?.data?.second?.let { raw ->
                    runCatching {
                        json.decodeFromString<List<QbitFileDto>>(raw).mapIndexed { idx, it ->
                            TorrentFileInfo(
                                index = idx,
                                name = it.name,
                                sizeBytes = it.size,
                                progress = it.progress.toFloat().coerceIn(0f, 1f),
                                priority = if (it.priority == 0) "Skipped" else "Normal",
                            )
                        }
                    }.getOrDefault(emptyList())
                }.orEmpty()
                val trackers: List<TorrentTrackerInfo> = (trackersRaw as? GlobeResult.Success)?.data?.second?.let { raw ->
                    runCatching {
                        json.decodeFromString<List<QbitTrackerDto>>(raw).map {
                            TorrentTrackerInfo(
                                url = it.url,
                                status = "Status ${it.status}",
                                seeders = it.numSeeds.coerceAtLeast(0),
                                peers = it.numPeers.coerceAtLeast(0),
                                message = it.msg,
                            )
                        }
                    }.getOrDefault(emptyList())
                }.orEmpty()
                GlobeResult.Success(files to trackers)
            }

            else -> GlobeResult.Success(emptyList<TorrentFileInfo>() to emptyList())
        }
    }

    suspend fun pauseOrResumeItem(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        itemId: String,
        pause: Boolean,
    ): GlobeResult<Unit> {
        ensureSessionAuth(instance, secrets)
        val rawId = itemId.substringAfterLast(':')
        val isAll = rawId == "all"
        return when (instance.type) {
            ServiceType.TRANSMISSION -> {
                val rpcMethod = if (pause) "torrent-stop" else "torrent-start"
                val body = if (isAll) {
                    """{"method":"$rpcMethod"}"""
                } else {
                    val intId = rawId.toIntOrNull()
                    val idsJson = if (intId != null) "[$intId]" else "[\"$rawId\"]"
                    """{"method":"$rpcMethod","arguments":{"ids":$idsJson}}"""
                }
                http.executeRaw(instance, secrets, "/transmission/rpc", method = "POST", jsonBody = body).map { Unit }
            }

            ServiceType.QBITTORRENT -> {
                val form = FormBody.Builder().add("hashes", rawId).build()
                val primary = if (pause) "/api/v2/torrents/stop" else "/api/v2/torrents/start"
                val fallback = if (pause) "/api/v2/torrents/pause" else "/api/v2/torrents/resume"
                val res = http.executeRaw(instance, secrets, primary, method = "POST", formBody = form)
                if (res.isSuccess) res.map { Unit } else http.executeRaw(instance, secrets, fallback, method = "POST", formBody = form).map { Unit }
            }

            ServiceType.SABNZBD -> {
                val path = if (isAll) {
                    "/api?mode=${if (pause) "pause" else "resume"}&output=json&apikey=${secrets.apiKey}"
                } else {
                    "/api?mode=queue&name=${if (pause) "pause" else "resume"}&value=${URLEncoder.encode(rawId, "UTF-8")}&output=json&apikey=${secrets.apiKey}"
                }
                http.executeRaw(instance, secrets, path).map { Unit }
            }

            ServiceType.NZBGET -> {
                val body = if (isAll) {
                    """{"method":"${if (pause) "pausedownload" else "resumedownload"}","params":[],"id":10}"""
                } else {
                    val intId = rawId.toIntOrNull() ?: 0
                    """{"method":"editqueue","params":["${if (pause) "GroupPause" else "GroupResume"}","",[$intId]],"id":10}"""
                }
                http.executeRaw(instance, secrets, "/jsonrpc", method = "POST", jsonBody = body).map { Unit }
            }

            ServiceType.DELUGE -> {
                val rpc = if (pause) "core.pause_torrent" else "core.resume_torrent"
                val body = if (isAll) {
                    """{"method":"${if (pause) "core.pause_all_torrents" else "core.resume_all_torrents"}","params":[],"id":10}"""
                } else {
                    """{"method":"$rpc","params":[["$rawId"]],"id":10}"""
                }
                http.executeRaw(instance, secrets, "/json", method = "POST", jsonBody = body).map { Unit }
            }

            else -> GlobeResult.Success(Unit)
        }
    }

    suspend fun pauseOrResumeAll(instance: ServiceInstance, secrets: ServiceSecrets, pause: Boolean): GlobeResult<Unit> =
        pauseOrResumeItem(instance, secrets, "all", pause)

    suspend fun setSpeedLimit(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        bytesPerSec: Long,
    ): GlobeResult<Unit> {
        ensureSessionAuth(instance, secrets)
        val kbPerSec = (bytesPerSec / 1024L).coerceAtLeast(0L)
        return when (instance.type) {
            ServiceType.TRANSMISSION -> {
                val body = buildJsonObject {
                    put("method", "session-set")
                    put(
                        "arguments",
                        buildJsonObject {
                            put("speed-limit-down-enabled", kbPerSec > 0L)
                            if (kbPerSec > 0L) put("speed-limit-down", kbPerSec)
                        },
                    )
                }.toString()
                http.executeRaw(instance, secrets, "/transmission/rpc", method = "POST", jsonBody = body).map { Unit }
            }

            ServiceType.QBITTORRENT -> {
                val form = FormBody.Builder().add("limit", bytesPerSec.coerceAtLeast(0L).toString()).build()
                http.executeRaw(instance, secrets, "/api/v2/transfer/setDownloadLimit", method = "POST", formBody = form).map { Unit }
            }

            ServiceType.SABNZBD -> {
                val valStr = if (kbPerSec <= 0L) "0" else "${kbPerSec}K"
                http.executeRaw(instance, secrets, "/api?mode=config&name=speedlimit&value=$valStr&output=json&apikey=${secrets.apiKey}").map { Unit }
            }

            ServiceType.NZBGET -> {
                http.executeRaw(instance, secrets, "/jsonrpc", method = "POST", jsonBody = """{"method":"rate","params":[$kbPerSec],"id":11}""").map { Unit }
            }

            ServiceType.DELUGE -> {
                val body = buildJsonObject {
                    put("method", "core.set_config")
                    put("params", buildJsonArray { add(buildJsonObject { put("max_download_speed", if (kbPerSec <= 0L) -1 else kbPerSec) }) })
                    put("id", 11)
                }.toString()
                http.executeRaw(instance, secrets, "/json", method = "POST", jsonBody = body).map { Unit }
            }

            else -> GlobeResult.Success(Unit)
        }
    }

    suspend fun removeItem(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        itemId: String,
        deleteFiles: Boolean = false,
    ): GlobeResult<Unit> {
        ensureSessionAuth(instance, secrets)
        val rawId = itemId.substringAfterLast(':')
        return when (instance.type) {
            ServiceType.TRANSMISSION -> {
                val intId = rawId.toIntOrNull()
                val idsJson = if (intId != null) "[$intId]" else "[\"$rawId\"]"
                val body = """{"method":"torrent-remove","arguments":{"ids":$idsJson,"delete-local-data":$deleteFiles}}"""
                http.executeRaw(instance, secrets, "/transmission/rpc", method = "POST", jsonBody = body).map { Unit }
            }

            ServiceType.QBITTORRENT -> {
                val form = FormBody.Builder()
                    .add("hashes", rawId)
                    .add("deleteFiles", deleteFiles.toString())
                    .build()
                http.executeRaw(instance, secrets, "/api/v2/torrents/delete", method = "POST", formBody = form).map { Unit }
            }

            ServiceType.SABNZBD -> {
                val delFiles = if (deleteFiles) "&del_files=1" else ""
                http.executeRaw(instance, secrets, "/api?mode=queue&name=delete&value=${URLEncoder.encode(rawId, "UTF-8")}$delFiles&output=json&apikey=${secrets.apiKey}").map { Unit }
            }

            ServiceType.NZBGET -> {
                val intId = rawId.toIntOrNull() ?: 0
                http.executeRaw(instance, secrets, "/jsonrpc", method = "POST", jsonBody = """{"method":"editqueue","params":["GroupDelete","",[$intId]],"id":12}""").map { Unit }
            }

            ServiceType.DELUGE -> {
                val body = buildJsonObject {
                    put("method", "core.remove_torrent")
                    put("params", buildJsonArray { add(JsonPrimitive(rawId)); add(JsonPrimitive(deleteFiles)) })
                    put("id", 12)
                }.toString()
                http.executeRaw(instance, secrets, "/json", method = "POST", jsonBody = body).map { Unit }
            }

            else -> GlobeResult.Success(Unit)
        }
    }

    suspend fun addDownload(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        uriOrMagnet: String,
        category: String = "",
    ): GlobeResult<Unit> {
        ensureSessionAuth(instance, secrets)
        return when (instance.type) {
            ServiceType.TRANSMISSION -> {
                val body = buildJsonObject {
                    put("method", "torrent-add")
                    put(
                        "arguments",
                        buildJsonObject {
                            put("filename", uriOrMagnet)
                            if (category.isNotBlank()) put("labels", buildJsonArray { add(JsonPrimitive(category)) })
                        },
                    )
                }.toString()
                http.executeRaw(instance, secrets, "/transmission/rpc", method = "POST", jsonBody = body).map { Unit }
            }

            ServiceType.QBITTORRENT -> {
                val fb = FormBody.Builder().add("urls", uriOrMagnet)
                if (category.isNotBlank()) fb.add("category", category)
                http.executeRaw(instance, secrets, "/api/v2/torrents/add", method = "POST", formBody = fb.build()).map { Unit }
            }

            ServiceType.SABNZBD -> {
                val catPart = if (category.isNotBlank()) "&cat=${URLEncoder.encode(category, "UTF-8")}" else ""
                http.executeRaw(
                    instance,
                    secrets,
                    "/api?mode=addurl&name=${URLEncoder.encode(uriOrMagnet, "UTF-8")}$catPart&output=json&apikey=${secrets.apiKey}",
                ).map { Unit }
            }

            ServiceType.NZBGET -> {
                val body = buildJsonObject {
                    put("method", "append")
                    put(
                        "params",
                        buildJsonArray {
                            add(JsonPrimitive(""))
                            add(JsonPrimitive(uriOrMagnet))
                            add(JsonPrimitive(category))
                            add(JsonPrimitive(0))
                            add(JsonPrimitive(false))
                            add(JsonPrimitive(false))
                            add(JsonPrimitive(""))
                            add(JsonPrimitive(0))
                            add(JsonPrimitive("SCORE"))
                        },
                    )
                    put("id", 13)
                }.toString()
                http.executeRaw(instance, secrets, "/jsonrpc", method = "POST", jsonBody = body).map { Unit }
            }

            ServiceType.DELUGE -> {
                val method = if (uriOrMagnet.startsWith("magnet:", true)) "core.add_torrent_magnet" else "core.add_torrent_url"
                val body = buildJsonObject {
                    put("method", method)
                    put("params", buildJsonArray { add(JsonPrimitive(uriOrMagnet)); add(buildJsonObject {}) })
                    put("id", 13)
                }.toString()
                http.executeRaw(instance, secrets, "/json", method = "POST", jsonBody = body).map { Unit }
            }

            else -> GlobeResult.Success(Unit)
        }
    }

    private fun extractVersion(raw: String): String {
        val trimmed = raw.trim().trim('"')
        if (!trimmed.startsWith("{")) return trimmed.take(32)
        return runCatching {
            val dto = json.decodeFromString<ClientVersionDto>(trimmed)
            dto.version.ifBlank { dto.arguments?.version.orEmpty() }.ifBlank { dto.result }
        }.getOrDefault("Unknown")
    }

    private suspend fun parseDownloadQueue(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        raw: String,
    ): Pair<DownloadClientSummary, List<UnifiedQueueItem>> = when (instance.type) {
        ServiceType.TRANSMISSION -> {
            val dto = json.decodeFromString<TransmissionResponseDto>(raw)
            val items = dto.arguments.torrents.map { t ->
                val status = when (t.status) {
                    0 -> QueueItemStatus.PAUSED
                    1, 2 -> QueueItemStatus.CHECKING
                    3 -> QueueItemStatus.QUEUED
                    4 -> QueueItemStatus.DOWNLOADING
                    5, 6 -> QueueItemStatus.SEEDING
                    else -> QueueItemStatus.QUEUED
                }
                UnifiedQueueItem(
                    id = "${instance.id}:tr:${t.id}",
                    instanceId = instance.id,
                    instanceName = instance.name,
                    serviceType = ServiceType.TRANSMISSION,
                    title = t.name,
                    subtitle = t.labels.firstOrNull().orEmpty().ifBlank { "Transmission" },
                    status = if (t.errorString.isNotBlank()) QueueItemStatus.FAILED else status,
                    protocol = "torrent",
                    sizeBytes = t.totalSize,
                    remainingBytes = t.leftUntilDone,
                    progress = t.percentDone.toFloat().coerceIn(0f, 1f),
                    downloadSpeedBytesPerSec = t.rateDownload,
                    uploadSpeedBytesPerSec = t.rateUpload,
                    etaSeconds = t.eta,
                    category = t.labels.firstOrNull().orEmpty(),
                    errorMessage = t.errorString,
                    seeders = t.peersSendingToUs,
                    peers = t.peersGettingFromUs,
                    ratio = t.uploadRatio,
                    savePath = t.downloadDir,
                    tags = t.labels,
                )
            }
            val session = http.executeRaw(
                instance,
                secrets,
                "/transmission/rpc",
                method = "POST",
                jsonBody = """{"method":"session-get","arguments":{"fields":["speed-limit-down","speed-limit-down-enabled","download-dir-free-space","version"]}}""",
            ).getOrNull()?.second?.let { sRaw ->
                runCatching { json.decodeFromString<TransmissionSessionResponseDto>(sRaw).arguments }.getOrNull()
            }
            val speedLimit = if (session?.speedLimitDownEnabled == true) session.speedLimitDown * 1024L else 0L
            val freeSpace = session?.downloadDirFreeSpace ?: 0L
            buildSummary(instance, items, speedLimit, freeSpace, session?.version.orEmpty()) to items
        }

        ServiceType.QBITTORRENT -> {
            val list = json.decodeFromString<List<QbitTorrentDto>>(raw)
            val items = list.map { q ->
                val status = when {
                    q.state.contains("paused", true) || q.state.contains("stopped", true) -> QueueItemStatus.PAUSED
                    q.state.contains("UP", true) || q.state.contains("seed", true) -> QueueItemStatus.SEEDING
                    q.state.contains("check", true) -> QueueItemStatus.CHECKING
                    q.state.contains("error", true) -> QueueItemStatus.FAILED
                    q.state.contains("queued", true) -> QueueItemStatus.QUEUED
                    else -> QueueItemStatus.DOWNLOADING
                }
                UnifiedQueueItem(
                    id = "${instance.id}:qb:${q.hash}",
                    instanceId = instance.id,
                    instanceName = instance.name,
                    serviceType = ServiceType.QBITTORRENT,
                    title = q.name,
                    subtitle = q.category.ifBlank { "qBittorrent" },
                    status = status,
                    protocol = "torrent",
                    sizeBytes = q.size,
                    remainingBytes = q.amountLeft,
                    progress = q.progress.toFloat().coerceIn(0f, 1f),
                    downloadSpeedBytesPerSec = q.dlspeed,
                    uploadSpeedBytesPerSec = q.upspeed,
                    etaSeconds = q.eta,
                    category = q.category,
                    seeders = q.numSeeds,
                    peers = q.numLeechs,
                    ratio = q.ratio,
                    savePath = q.savePath,
                    tags = q.tags.split(",").map { it.trim() }.filter { it.isNotBlank() },
                )
            }
            buildSummary(instance, items) to items
        }

        ServiceType.SABNZBD -> {
            val dto = json.decodeFromString<SabQueueEnvelopeDto>(raw)
            val q = dto.queue
            val items = q.slots.map { s ->
                val status = when (s.status.lowercase()) {
                    "paused" -> QueueItemStatus.PAUSED
                    "downloading" -> QueueItemStatus.DOWNLOADING
                    "verifying", "repairing", "extracting" -> QueueItemStatus.POST_PROCESSING
                    "failed" -> QueueItemStatus.FAILED
                    else -> QueueItemStatus.QUEUED
                }
                val sizeBytes = (s.mb.toDoubleOrNull() ?: 0.0).times(1024 * 1024).toLong()
                val leftBytes = (s.mbleft.toDoubleOrNull() ?: 0.0).times(1024 * 1024).toLong()
                val pct = (s.percentage.toFloatOrNull() ?: 0f) / 100f
                UnifiedQueueItem(
                    id = "${instance.id}:sab:${s.nzoId}",
                    instanceId = instance.id,
                    instanceName = instance.name,
                    serviceType = ServiceType.SABNZBD,
                    title = s.filename,
                    subtitle = s.cat,
                    status = status,
                    protocol = "usenet",
                    sizeBytes = sizeBytes,
                    remainingBytes = leftBytes,
                    progress = pct.coerceIn(0f, 1f),
                    downloadSpeedBytesPerSec = if (status == QueueItemStatus.DOWNLOADING) ((q.kbpersec.toDoubleOrNull() ?: 0.0) * 1024).toLong() else 0L,
                    category = s.cat,
                    priority = s.priority,
                )
            }
            val summary = DownloadClientSummary(
                instanceId = instance.id,
                instanceName = instance.name,
                serviceType = ServiceType.SABNZBD,
                downloadSpeedBytesPerSec = ((q.kbpersec.toDoubleOrNull() ?: 0.0) * 1024).toLong(),
                uploadSpeedBytesPerSec = 0L,
                isPaused = q.paused,
                speedLimitBytesPerSec = q.speedlimitAbs.toLongOrNull() ?: 0L,
                activeCount = items.count { it.status == QueueItemStatus.DOWNLOADING },
                pausedCount = items.count { it.status == QueueItemStatus.PAUSED },
                freeSpaceBytes = ((q.diskspace1.toDoubleOrNull() ?: 0.0) * 1024 * 1024 * 1024).toLong(),
                version = q.version,
            )
            summary to items
        }

        ServiceType.NZBGET -> {
            val dto = json.decodeFromString<NzbGetGroupsEnvelopeDto>(raw)
            val items = dto.result.map { g ->
                val size = g.fileSizeMb * 1024L * 1024L
                val rem = g.remainingSizeMb * 1024L * 1024L
                val progress = if (size > 0L) ((size - rem).toDouble() / size.toDouble()).toFloat().coerceIn(0f, 1f) else 0f
                val status = when {
                    g.status.contains("PAUSED", true) -> QueueItemStatus.PAUSED
                    g.status.contains("DOWNLOADING", true) -> QueueItemStatus.DOWNLOADING
                    g.status.contains("PP_", true) -> QueueItemStatus.POST_PROCESSING
                    else -> QueueItemStatus.QUEUED
                }
                UnifiedQueueItem(
                    id = "${instance.id}:nzb:${g.nzbId}",
                    instanceId = instance.id,
                    instanceName = instance.name,
                    serviceType = ServiceType.NZBGET,
                    title = g.nzbName,
                    subtitle = g.category,
                    status = status,
                    protocol = "usenet",
                    sizeBytes = size,
                    remainingBytes = rem,
                    progress = progress,
                    category = g.category,
                )
            }
            buildSummary(instance, items) to items
        }

        ServiceType.DELUGE -> {
            val root = json.parseToJsonElement(raw).jsonObject
            val torrentsMap = root["result"]?.jsonObject?.get("torrents")?.jsonObject ?: JsonObject(emptyMap())
            val items = torrentsMap.entries.map { (hash, value) ->
                val o = value.jsonObject
                val stateStr = o["state"]?.jsonPrimitive?.content.orEmpty()
                val status = when {
                    stateStr.equals("Paused", true) -> QueueItemStatus.PAUSED
                    stateStr.equals("Seeding", true) -> QueueItemStatus.SEEDING
                    stateStr.equals("Checking", true) -> QueueItemStatus.CHECKING
                    stateStr.equals("Error", true) -> QueueItemStatus.FAILED
                    stateStr.equals("Queued", true) -> QueueItemStatus.QUEUED
                    else -> QueueItemStatus.DOWNLOADING
                }
                UnifiedQueueItem(
                    id = "${instance.id}:del:$hash",
                    instanceId = instance.id,
                    instanceName = instance.name,
                    serviceType = ServiceType.DELUGE,
                    title = o["name"]?.jsonPrimitive?.content.orEmpty(),
                    subtitle = o["label"]?.jsonPrimitive?.content.orEmpty().ifBlank { "Deluge" },
                    status = status,
                    protocol = "torrent",
                    sizeBytes = o["total_size"]?.jsonPrimitive?.longOrNull ?: 0L,
                    remainingBytes = o["total_remaining"]?.jsonPrimitive?.longOrNull ?: 0L,
                    progress = ((o["progress"]?.jsonPrimitive?.doubleOrNull ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f),
                    downloadSpeedBytesPerSec = o["download_payload_rate"]?.jsonPrimitive?.longOrNull ?: 0L,
                    uploadSpeedBytesPerSec = o["upload_payload_rate"]?.jsonPrimitive?.longOrNull ?: 0L,
                    etaSeconds = o["eta"]?.jsonPrimitive?.longOrNull ?: -1L,
                    ratio = o["ratio"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                    savePath = o["save_path"]?.jsonPrimitive?.content.orEmpty(),
                    category = o["label"]?.jsonPrimitive?.content.orEmpty(),
                )
            }
            buildSummary(instance, items) to items
        }

        else -> emptySummary(instance) to emptyList()
    }

    private fun buildSummary(
        instance: ServiceInstance,
        items: List<UnifiedQueueItem>,
        speedLimit: Long = 0L,
        freeSpace: Long = 0L,
        version: String = "",
    ): DownloadClientSummary = DownloadClientSummary(
        instanceId = instance.id,
        instanceName = instance.name,
        serviceType = instance.type,
        downloadSpeedBytesPerSec = items.sumOf { it.downloadSpeedBytesPerSec },
        uploadSpeedBytesPerSec = items.sumOf { it.uploadSpeedBytesPerSec },
        isPaused = items.isNotEmpty() && items.all { it.status == QueueItemStatus.PAUSED },
        speedLimitBytesPerSec = speedLimit,
        activeCount = items.count { it.status == QueueItemStatus.DOWNLOADING || it.status == QueueItemStatus.SEEDING },
        pausedCount = items.count { it.status == QueueItemStatus.PAUSED },
        freeSpaceBytes = freeSpace,
        version = version.ifBlank { instance.detectedVersion },
    )

    private fun emptySummary(instance: ServiceInstance) = DownloadClientSummary(
        instanceId = instance.id,
        instanceName = instance.name,
        serviceType = instance.type,
        downloadSpeedBytesPerSec = 0L,
        uploadSpeedBytesPerSec = 0L,
        isPaused = false,
        activeCount = 0,
        pausedCount = 0,
    )
}

@Serializable
private data class ClientVersionArgsDto(val version: String = "")

@Serializable
private data class ClientVersionDto(
    val version: String = "",
    val result: String = "",
    val arguments: ClientVersionArgsDto? = null,
)

@Serializable
private data class TransmissionTorrentDto(
    val id: Int = 0,
    val name: String = "",
    val status: Int = 0,
    val totalSize: Long = 0L,
    val leftUntilDone: Long = 0L,
    val percentDone: Double = 0.0,
    val rateDownload: Long = 0L,
    val rateUpload: Long = 0L,
    val eta: Long = -1L,
    val uploadRatio: Double = 0.0,
    val downloadDir: String = "",
    val labels: List<String> = emptyList(),
    val errorString: String = "",
    val peersSendingToUs: Int = 0,
    val peersGettingFromUs: Int = 0,
)

@Serializable
private data class TransmissionArgsDto(
    val torrents: List<TransmissionTorrentDto> = emptyList(),
)

@Serializable
private data class TransmissionResponseDto(
    val result: String = "success",
    val arguments: TransmissionArgsDto = TransmissionArgsDto(),
)

@Serializable
private data class TransmissionSessionArgsDto(
    val version: String = "",
    @SerialName("speed-limit-down") val speedLimitDown: Long = 0L,
    @SerialName("speed-limit-down-enabled") val speedLimitDownEnabled: Boolean = false,
    @SerialName("download-dir-free-space") val downloadDirFreeSpace: Long = 0L,
)

@Serializable
private data class TransmissionSessionResponseDto(
    val arguments: TransmissionSessionArgsDto = TransmissionSessionArgsDto(),
)

@Serializable
private data class TransmissionFileDto(val name: String = "", val length: Long = 0L, val bytesCompleted: Long = 0L)

@Serializable
private data class TransmissionFileStatDto(val priority: Int = 0, val wanted: Boolean = true)

@Serializable
private data class TransmissionTrackerStatDto(
    val announce: String = "",
    val lastAnnounceResult: String = "",
    val lastAnnounceSucceeded: Boolean = true,
    val seederCount: Int = 0,
    val leecherCount: Int = 0,
)

@Serializable
private data class TransmissionDetailTorrentDto(
    val id: Int = 0,
    val files: List<TransmissionFileDto> = emptyList(),
    val fileStats: List<TransmissionFileStatDto> = emptyList(),
    val trackerStats: List<TransmissionTrackerStatDto> = emptyList(),
)

@Serializable
private data class TransmissionDetailArgsDto(val torrents: List<TransmissionDetailTorrentDto> = emptyList())

@Serializable
private data class TransmissionDetailResponseDto(val arguments: TransmissionDetailArgsDto = TransmissionDetailArgsDto())

@Serializable
private data class QbitTorrentDto(
    val hash: String = "",
    val name: String = "",
    val state: String = "downloading",
    val size: Long = 0L,
    @SerialName("amount_left") val amountLeft: Long = 0L,
    val progress: Double = 0.0,
    val dlspeed: Long = 0L,
    val upspeed: Long = 0L,
    val eta: Long = -1L,
    val category: String = "",
    val tags: String = "",
    @SerialName("num_seeds") val numSeeds: Int = 0,
    @SerialName("num_leechs") val numLeechs: Int = 0,
    val ratio: Double = 0.0,
    @SerialName("save_path") val savePath: String = "",
)

@Serializable
private data class QbitFileDto(val name: String = "", val size: Long = 0L, val progress: Double = 0.0, val priority: Int = 1)

@Serializable
private data class QbitTrackerDto(
    val url: String = "",
    val status: Int = 0,
    val msg: String = "",
    @SerialName("num_seeds") val numSeeds: Int = 0,
    @SerialName("num_peers") val numPeers: Int = 0,
)

@Serializable
private data class SabSlotDto(
    @SerialName("nzo_id") val nzoId: String = "",
    val filename: String = "",
    val status: String = "Queued",
    val mb: String = "0",
    val mbleft: String = "0",
    val percentage: String = "0",
    val cat: String = "",
    val priority: String = "Normal",
)

@Serializable
private data class SabQueueDto(
    val paused: Boolean = false,
    val kbpersec: String = "0",
    @SerialName("speedlimit_abs") val speedlimitAbs: String = "0",
    val diskspace1: String = "0",
    val version: String = "",
    val slots: List<SabSlotDto> = emptyList(),
)

@Serializable
private data class SabQueueEnvelopeDto(val queue: SabQueueDto = SabQueueDto())

@Serializable
private data class SabHistorySlotDto(
    @SerialName("nzo_id") val nzoId: String = "",
    val name: String = "",
    val category: String = "",
    val bytes: Long = 0L,
    val status: String = "",
    val completed: Long = 0L,
    @SerialName("fail_message") val failMessage: String = "",
    @SerialName("action_line") val actionLine: String = "",
)

@Serializable
private data class SabHistoryInnerDto(val slots: List<SabHistorySlotDto> = emptyList())

@Serializable
private data class SabHistoryEnvelopeDto(val history: SabHistoryInnerDto = SabHistoryInnerDto())

@Serializable
private data class NzbGetGroupDto(
    @SerialName("NZBID") val nzbId: Int = 0,
    @SerialName("NZBName") val nzbName: String = "",
    @SerialName("Category") val category: String = "",
    @SerialName("Status") val status: String = "",
    @SerialName("FileSizeMB") val fileSizeMb: Long = 0L,
    @SerialName("RemainingSizeMB") val remainingSizeMb: Long = 0L,
)

@Serializable
private data class NzbGetGroupsEnvelopeDto(val result: List<NzbGetGroupDto> = emptyList())

@Serializable
private data class NzbGetHistoryDto(
    @SerialName("NZBID") val nzbId: Int = 0,
    @SerialName("Name") val name: String = "",
    @SerialName("Category") val category: String = "",
    @SerialName("Status") val status: String = "",
    @SerialName("FileSizeMB") val fileSizeMb: Long = 0L,
    @SerialName("HistoryTime") val historyTime: Long = 0L,
)

@Serializable
private data class NzbGetHistoryEnvelopeDto(val result: List<NzbGetHistoryDto> = emptyList())
