package com.theglobe.core.domain

import com.theglobe.core.database.DashboardDao
import com.theglobe.core.database.LibraryDao
import com.theglobe.core.database.QueueDao
import com.theglobe.core.database.SyncMetadataEntity
import com.theglobe.core.database.toDomain
import com.theglobe.core.database.toEntity
import com.theglobe.core.datastore.SecretVault
import com.theglobe.core.datastore.SettingsStore
import com.theglobe.core.model.AddMediaLookupResult
import com.theglobe.core.model.AddMediaRequest
import com.theglobe.core.model.AppSettings
import com.theglobe.core.model.ArrLibraryItem
import com.theglobe.core.model.BazarrHistoryItem
import com.theglobe.core.model.BazarrMissingSubtitle
import com.theglobe.core.model.BlocklistItem
import com.theglobe.core.model.ConnectionTestResult
import com.theglobe.core.model.DiskSpaceInfo
import com.theglobe.core.model.DownloadClientSummary
import com.theglobe.core.model.DownloadHistoryItem
import com.theglobe.core.model.EditMediaRequest
import com.theglobe.core.model.GlobalSearchResult
import com.theglobe.core.model.GlobeError
import com.theglobe.core.model.GlobeResult
import com.theglobe.core.model.HealthIssue
import com.theglobe.core.model.HistoryEvent
import com.theglobe.core.model.ImportListItem
import com.theglobe.core.model.LidarrAlbum
import com.theglobe.core.model.LogEntry
import com.theglobe.core.model.ManualImportCandidate
import com.theglobe.core.model.MediaFileDetail
import com.theglobe.core.model.MediaRecentlyAddedItem
import com.theglobe.core.model.MediaSession
import com.theglobe.core.model.MediaTag
import com.theglobe.core.model.ProwlarrAppSync
import com.theglobe.core.model.ProwlarrIndexer
import com.theglobe.core.model.ProwlarrIndexerStat
import com.theglobe.core.model.ProwlarrSearchResult
import com.theglobe.core.model.QualityProfile
import com.theglobe.core.model.ReleaseItem
import com.theglobe.core.model.RootFolder
import com.theglobe.core.model.SeerrDiscoverItem
import com.theglobe.core.model.SeerrGenre
import com.theglobe.core.model.SeerrMediaDetail
import com.theglobe.core.model.SeerrRequestItem
import com.theglobe.core.model.ServiceCategory
import com.theglobe.core.model.ServiceInstance
import com.theglobe.core.model.ServiceSecrets
import com.theglobe.core.model.ServiceType
import com.theglobe.core.model.SonarrEpisode
import com.theglobe.core.model.SonarrSeason
import com.theglobe.core.model.SpeedSample
import com.theglobe.core.model.SystemBackupInfo
import com.theglobe.core.model.SystemStatus
import com.theglobe.core.model.SystemTaskInfo
import com.theglobe.core.model.UnifiedQueueItem
import com.theglobe.core.model.WantedItem
import com.theglobe.core.network.clients.ArrApiClient
import com.theglobe.core.network.clients.BazarrApiClient
import com.theglobe.core.network.clients.DiscoverFeedKind
import com.theglobe.core.network.clients.DownloadClientsApiClient
import com.theglobe.core.network.clients.MediaServerApiClient
import com.theglobe.core.network.clients.MediaServerOverview
import com.theglobe.core.network.clients.ProwlarrApiClient
import com.theglobe.core.network.clients.SeerrApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class ArrManagementBundle(
    val status: SystemStatus?,
    val health: List<HealthIssue>,
    val diskSpace: List<DiskSpaceInfo>,
    val profiles: List<QualityProfile>,
    val rootFolders: List<RootFolder>,
    val tags: List<MediaTag>,
    val importLists: List<ImportListItem>,
    val tasks: List<SystemTaskInfo>,
    val backups: List<SystemBackupInfo>,
    val logs: List<LogEntry>,
)

data class ProwlarrBundle(
    val indexers: List<ProwlarrIndexer>,
    val stats: List<ProwlarrIndexerStat>,
    val apps: List<ProwlarrAppSync>,
    val health: List<HealthIssue>,
    val history: List<HistoryEvent>,
)

data class ActivitySnapshot(
    val queueItems: List<UnifiedQueueItem>,
    val clientSummaries: List<DownloadClientSummary>,
    val totalDownloadSpeed: Long,
    val totalUploadSpeed: Long,
)

data class DiscoverBundle(
    val seerrConfigured: Boolean = false,
    val seerrInitialized: Boolean = true,
    val trending: List<SeerrDiscoverItem> = emptyList(),
    val popularMovies: List<SeerrDiscoverItem> = emptyList(),
    val popularTv: List<SeerrDiscoverItem> = emptyList(),
    val upcomingMovies: List<SeerrDiscoverItem> = emptyList(),
    val upcomingTv: List<SeerrDiscoverItem> = emptyList(),
    val genres: List<SeerrGenre> = emptyList(),
    val requests: List<SeerrRequestItem> = emptyList(),
    val recentlyAdded: List<MediaRecentlyAddedItem> = emptyList(),
    val error: String? = null,
)

class GlobeRepository(
    val settingsStore: SettingsStore,
    val secretVault: SecretVault,
    private val libraryDao: LibraryDao,
    private val queueDao: QueueDao,
    private val dashboardDao: DashboardDao,
    private val arrClient: ArrApiClient,
    private val prowlarrClient: ProwlarrApiClient,
    private val bazarrClient: BazarrApiClient,
    private val downloadClient: DownloadClientsApiClient,
    private val seerrClient: SeerrApiClient,
    private val mediaClient: MediaServerApiClient,
) {
    private val _speedHistory = MutableStateFlow<List<SpeedSample>>(emptyList())
    val speedHistory: StateFlow<List<SpeedSample>> = _speedHistory.asStateFlow()

    private val _clientSummaries = MutableStateFlow<List<DownloadClientSummary>>(emptyList())
    val clientSummaries: StateFlow<List<DownloadClientSummary>> = _clientSummaries.asStateFlow()

    private val _recentlyAdded = MutableStateFlow<List<MediaRecentlyAddedItem>>(emptyList())
    val recentlyAdded: StateFlow<List<MediaRecentlyAddedItem>> = _recentlyAdded.asStateFlow()

    private val _trendingDiscover = MutableStateFlow<List<SeerrDiscoverItem>>(emptyList())
    val trendingDiscover: StateFlow<List<SeerrDiscoverItem>> = _trendingDiscover.asStateFlow()

    val settingsFlow: Flow<AppSettings> = settingsStore.settingsFlow

    val activeInstancesFlow: Flow<List<ServiceInstance>> = combine(
        settingsStore.settingsFlow,
        settingsStore.instancesFlow,
    ) { settings, saved ->
        saved.filter { it.enabled && it.type !in settings.disabledServices }
    }

    suspend fun getActiveInstances(type: ServiceType? = null): List<ServiceInstance> {
        val all = activeInstancesFlow.first()
        return if (type == null) all else all.filter { it.type == type }
    }

    suspend fun getAllConfiguredInstances(): List<ServiceInstance> = settingsStore.instancesFlow.first()

    // --- Connection testing & instance CRUD ---

    suspend fun testConnection(instance: ServiceInstance, secrets: ServiceSecrets): ConnectionTestResult =
        when (instance.type) {
            ServiceType.SONARR, ServiceType.RADARR, ServiceType.LIDARR -> arrClient.testConnection(instance, secrets)
            ServiceType.PROWLARR -> prowlarrClient.testConnection(instance, secrets)
            ServiceType.BAZARR -> bazarrClient.testConnection(instance, secrets)
            ServiceType.SABNZBD, ServiceType.NZBGET, ServiceType.QBITTORRENT,
            ServiceType.TRANSMISSION, ServiceType.DELUGE,
            -> downloadClient.testConnection(instance, secrets)
            ServiceType.SEERR -> seerrClient.testConnection(instance, secrets)
            ServiceType.JELLYFIN, ServiceType.PLEX, ServiceType.TAUTULLI -> mediaClient.testConnection(instance, secrets)
        }

    suspend fun saveInstance(instance: ServiceInstance, secrets: ServiceSecrets) {
        secretVault.putSecrets(instance.id, secrets)
        settingsStore.upsertInstance(instance)
    }

    suspend fun getSecretsForInstance(instanceId: String): ServiceSecrets = secretVault.getSecrets(instanceId)

    suspend fun deleteInstance(instanceId: String) {
        settingsStore.removeInstance(instanceId)
        withContext(Dispatchers.IO) {
            libraryDao.deleteForInstance(instanceId)
        }
    }

    // --- Cache-First Library (Sonarr / Radarr / Lidarr) ---

    fun observeLibrary(serviceType: ServiceType): Flow<List<ArrLibraryItem>> =
        libraryDao.observeByServiceType(serviceType.name)
            .map { rows -> rows.map { it.toDomain() } }
            .flowOn(Dispatchers.Default)

    fun observeLibraryItem(compositeId: String): Flow<ArrLibraryItem?> =
        libraryDao.observeById(compositeId)
            .map { it?.toDomain() }
            .flowOn(Dispatchers.Default)

    suspend fun refreshLibrary(serviceType: ServiceType): GlobeResult<Int> = withContext(Dispatchers.IO) {
        val instances = getActiveInstances(serviceType)
        if (instances.isEmpty()) return@withContext GlobeResult.Success(0)
        var totalSynced = 0
        var firstError: GlobeError? = null

        coroutineScope {
            instances.map { instance ->
                async {
                    val secrets = secretVault.getSecrets(instance.id)
                    when (val res = arrClient.getLibrary(instance, secrets)) {
                        is GlobeResult.Success -> {
                            val entities = res.data.map { it.toEntity() }
                            libraryDao.syncInstanceDiff(instance.id, entities)
                            dashboardDao.upsertSyncMetadata(
                                SyncMetadataEntity("lib:${instance.id}", System.currentTimeMillis(), entities.size),
                            )
                            entities.size
                        }
                        is GlobeResult.Failure -> {
                            if (firstError == null) firstError = res.error
                            0
                        }
                    }
                }
            }.awaitAll().forEach { totalSynced += it }
        }

        if (totalSynced == 0 && firstError != null) {
            GlobeResult.Failure(firstError!!)
        } else {
            GlobeResult.Success(totalSynced)
        }
    }

    suspend fun getSonarrDetail(instanceId: String, seriesId: Int): GlobeResult<Pair<List<SonarrSeason>, List<SonarrEpisode>>> {
        val instance = findInstance(instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(instanceId))
        return arrClient.getSonarrEpisodes(instance, secretVault.getSecrets(instance.id), seriesId)
    }

    suspend fun getMovieFileDetail(instanceId: String, movieId: Int): GlobeResult<MediaFileDetail?> {
        val instance = findInstance(instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(instanceId))
        return arrClient.getMovieFileDetail(instance, secretVault.getSecrets(instance.id), movieId)
    }

    suspend fun getLidarrDetail(instanceId: String, artistId: Int): GlobeResult<List<LidarrAlbum>> {
        val instance = findInstance(instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(instanceId))
        return arrClient.getLidarrAlbums(instance, secretVault.getSecrets(instance.id), artistId)
    }

    suspend fun toggleMonitored(item: ArrLibraryItem): GlobeResult<Unit> {
        val instance = findInstance(item.instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(item.instanceId))
        val target = !item.monitored
        val result = arrClient.toggleMonitored(instance, secretVault.getSecrets(instance.id), item.remoteId, target)
        if (result.isSuccess) {
            withContext(Dispatchers.IO) {
                libraryDao.upsert(item.copy(monitored = target).toEntity())
            }
        }
        return result
    }

    suspend fun setSeasonMonitored(instanceId: String, seriesId: Int, seasonNumber: Int, monitored: Boolean): GlobeResult<Unit> {
        val instance = findInstance(instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(instanceId))
        return arrClient.setSeasonMonitored(instance, secretVault.getSecrets(instance.id), seriesId, seasonNumber, monitored)
    }

    suspend fun setEpisodeMonitored(instanceId: String, episodeId: Int, monitored: Boolean): GlobeResult<Unit> {
        val instance = findInstance(instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(instanceId))
        return arrClient.setEpisodesMonitored(instance, secretVault.getSecrets(instance.id), listOf(episodeId), monitored)
    }

    suspend fun triggerSeasonSearch(instanceId: String, seriesId: Int, seasonNumber: Int): GlobeResult<Unit> {
        val instance = findInstance(instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(instanceId))
        return arrClient.triggerCommand(
            instance,
            secretVault.getSecrets(instance.id),
            "SeasonSearch",
            mapOf("seriesId" to seriesId, "seasonNumber" to seasonNumber),
        )
    }

    suspend fun triggerEpisodeSearch(instanceId: String, episodeId: Int): GlobeResult<Unit> {
        val instance = findInstance(instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(instanceId))
        return arrClient.triggerCommand(
            instance,
            secretVault.getSecrets(instance.id),
            "EpisodeSearch",
            mapOf("episodeIds" to listOf(episodeId)),
        )
    }

    suspend fun deleteMediaFile(instanceId: String, fileId: Int): GlobeResult<Unit> {
        val instance = findInstance(instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(instanceId))
        return arrClient.deleteMediaFile(instance, secretVault.getSecrets(instance.id), fileId)
    }

    suspend fun editArrMedia(item: ArrLibraryItem, request: EditMediaRequest): GlobeResult<Unit> {
        val instance = findInstance(item.instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(item.instanceId))
        val res = arrClient.editMedia(instance, secretVault.getSecrets(instance.id), request)
        if (res.isSuccess) refreshLibrary(item.serviceType)
        return res
    }

    suspend fun bulkSetMonitored(items: List<ArrLibraryItem>, monitored: Boolean): GlobeResult<Int> {
        var updated = 0
        for (item in items) {
            val instance = findInstance(item.instanceId) ?: continue
            val res = arrClient.toggleMonitored(instance, secretVault.getSecrets(instance.id), item.remoteId, monitored)
            if (res.isSuccess) {
                updated++
                withContext(Dispatchers.IO) {
                    libraryDao.upsert(item.copy(monitored = monitored).toEntity())
                }
            }
        }
        return GlobeResult.Success(updated)
    }

    suspend fun bulkEditQualityProfile(items: List<ArrLibraryItem>, qualityProfileId: Int): GlobeResult<Int> {
        var updated = 0
        for (item in items) {
            val instance = findInstance(item.instanceId) ?: continue
            val req = EditMediaRequest(
                remoteId = item.remoteId,
                qualityProfileId = qualityProfileId,
                rootFolderPath = item.rootFolderPath,
                path = item.path,
                monitored = item.monitored,
                tags = item.tags,
            )
            val res = arrClient.editMedia(instance, secretVault.getSecrets(instance.id), req)
            if (res.isSuccess) updated++
        }
        items.firstOrNull()?.serviceType?.let { refreshLibrary(it) }
        return GlobeResult.Success(updated)
    }

    suspend fun triggerAutomaticSearch(item: ArrLibraryItem): GlobeResult<Unit> {
        val instance = findInstance(item.instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(item.instanceId))
        val (cmd, params) = when (item.serviceType) {
            ServiceType.SONARR -> "SeriesSearch" to mapOf("seriesId" to item.remoteId)
            ServiceType.RADARR -> "MoviesSearch" to mapOf("movieIds" to listOf(item.remoteId))
            ServiceType.LIDARR -> "ArtistSearch" to mapOf("artistId" to item.remoteId)
            else -> return GlobeResult.Success(Unit)
        }
        return arrClient.triggerCommand(instance, secretVault.getSecrets(instance.id), cmd, params)
    }

    suspend fun triggerRename(item: ArrLibraryItem): GlobeResult<Unit> {
        val instance = findInstance(item.instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(item.instanceId))
        val (cmd, params) = when (item.serviceType) {
            ServiceType.SONARR -> "RenameSeries" to mapOf("seriesIds" to listOf(item.remoteId))
            ServiceType.RADARR -> "RenameMovie" to mapOf("movieIds" to listOf(item.remoteId))
            ServiceType.LIDARR -> "RenameArtist" to mapOf("artistIds" to listOf(item.remoteId))
            else -> return GlobeResult.Success(Unit)
        }
        return arrClient.triggerCommand(instance, secretVault.getSecrets(instance.id), cmd, params)
    }

    suspend fun deleteArrItem(item: ArrLibraryItem, deleteFiles: Boolean): GlobeResult<Unit> {
        val instance = findInstance(item.instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(item.instanceId))
        val res = arrClient.deleteItem(instance, secretVault.getSecrets(instance.id), item.remoteId, deleteFiles)
        if (res.isSuccess) {
            withContext(Dispatchers.IO) {
                libraryDao.deleteByIds(listOf(item.compositeId))
            }
        }
        return res
    }

    suspend fun interactiveSearch(item: ArrLibraryItem, episodeId: Int? = null): GlobeResult<List<ReleaseItem>> {
        val instance = findInstance(item.instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(item.instanceId))
        return arrClient.interactiveSearch(instance, secretVault.getSecrets(instance.id), item.remoteId, episodeId)
    }

    suspend fun grabRelease(instanceId: String, release: ReleaseItem, overrideRejections: Boolean = true): GlobeResult<Unit> {
        val instance = findInstance(instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(instanceId))
        return arrClient.grabRelease(instance, secretVault.getSecrets(instance.id), release, overrideRejections)
    }

    suspend fun getManualImportCandidates(instanceId: String, downloadId: String = "", folder: String = ""): GlobeResult<List<ManualImportCandidate>> {
        val instance = findInstance(instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(instanceId))
        return arrClient.getManualImport(instance, secretVault.getSecrets(instance.id), downloadId, folder)
    }

    suspend fun executeManualImport(instanceId: String, candidates: List<ManualImportCandidate>): GlobeResult<Unit> {
        val instance = findInstance(instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(instanceId))
        val res = arrClient.executeManualImport(instance, secretVault.getSecrets(instance.id), candidates)
        if (res.isSuccess) refreshActivity()
        return res
    }

    suspend fun lookupArrMedia(serviceType: ServiceType, term: String): GlobeResult<List<AddMediaLookupResult>> {
        val instance = getActiveInstances(serviceType).firstOrNull()
            ?: return GlobeResult.Failure(GlobeError.NotFound(serviceType.displayName))
        return arrClient.lookupMedia(instance, secretVault.getSecrets(instance.id), term)
    }

    suspend fun addArrMedia(instanceId: String, request: AddMediaRequest): GlobeResult<Unit> {
        val instance = findInstance(instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(instanceId))
        val res = arrClient.addMedia(instance, secretVault.getSecrets(instance.id), request)
        if (res.isSuccess) refreshLibrary(instance.type)
        return res
    }

    suspend fun getArrWanted(serviceType: ServiceType, cutoffUnmet: Boolean): GlobeResult<List<WantedItem>> {
        val instances = getActiveInstances(serviceType)
        val out = mutableListOf<WantedItem>()
        for (inst in instances) {
            arrClient.getWanted(inst, secretVault.getSecrets(inst.id), cutoffUnmet).onSuccess { out += it }
        }
        return GlobeResult.Success(out)
    }

    suspend fun getArrHistory(serviceType: ServiceType): GlobeResult<List<HistoryEvent>> {
        val instances = getActiveInstances(serviceType)
        val out = mutableListOf<HistoryEvent>()
        for (inst in instances) {
            arrClient.getHistory(inst, secretVault.getSecrets(inst.id)).onSuccess { out += it }
        }
        return GlobeResult.Success(out.sortedByDescending { it.dateIso })
    }

    suspend fun getArrBlocklist(serviceType: ServiceType): GlobeResult<List<BlocklistItem>> {
        val instances = getActiveInstances(serviceType)
        val out = mutableListOf<BlocklistItem>()
        for (inst in instances) {
            arrClient.getBlocklist(inst, secretVault.getSecrets(inst.id)).onSuccess { out += it }
        }
        return GlobeResult.Success(out)
    }

    suspend fun getArrManagement(instanceId: String): GlobeResult<ArrManagementBundle> = coroutineScope {
        val inst = findInstance(instanceId) ?: return@coroutineScope GlobeResult.Failure(GlobeError.NotFound(instanceId))
        val sec = secretVault.getSecrets(inst.id)
        val statusD = async { arrClient.getSystemStatus(inst, sec).getOrNull() }
        val healthD = async { arrClient.getHealth(inst, sec).getOrNull().orEmpty() }
        val diskD = async { arrClient.getDiskSpace(inst, sec).getOrNull().orEmpty() }
        val profD = async { arrClient.getQualityProfiles(inst, sec).getOrNull().orEmpty() }
        val rootD = async { arrClient.getRootFolders(inst, sec).getOrNull().orEmpty() }
        val tagD = async { arrClient.getTags(inst, sec).getOrNull().orEmpty() }
        val listD = async { arrClient.getImportLists(inst, sec).getOrNull().orEmpty() }
        val taskD = async { arrClient.getTasks(inst, sec).getOrNull().orEmpty() }
        val bkpD = async { arrClient.getBackups(inst, sec).getOrNull().orEmpty() }
        val logD = async { arrClient.getLogs(inst, sec).getOrNull().orEmpty() }
        GlobeResult.Success(
            ArrManagementBundle(
                status = statusD.await(),
                health = healthD.await(),
                diskSpace = diskD.await(),
                profiles = profD.await(),
                rootFolders = rootD.await(),
                tags = tagD.await(),
                importLists = listD.await(),
                tasks = taskD.await(),
                backups = bkpD.await(),
                logs = logD.await(),
            ),
        )
    }

    suspend fun runSystemTask(instanceId: String, taskName: String): GlobeResult<Unit> {
        val inst = findInstance(instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(instanceId))
        return arrClient.triggerCommand(inst, secretVault.getSecrets(inst.id), taskName)
    }

    suspend fun restartArr(instanceId: String): GlobeResult<Unit> {
        val inst = findInstance(instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(instanceId))
        return arrClient.restartSystem(inst, secretVault.getSecrets(inst.id))
    }

    // --- Unified Activity & Download Clients ---

    fun observeUnifiedQueue(): Flow<List<UnifiedQueueItem>> =
        queueDao.observeAll().map { it.map { e -> e.toDomain() } }.flowOn(Dispatchers.Default)

    suspend fun refreshActivity(): GlobeResult<ActivitySnapshot> = withContext(Dispatchers.IO) {
        val instances = getActiveInstances()
        val summaries = mutableListOf<DownloadClientSummary>()
        val items = mutableListOf<UnifiedQueueItem>()

        coroutineScope {
            val dlJobs = instances.filter { it.type.category == ServiceCategory.DOWNLOAD_CLIENT }.map { inst ->
                async {
                    downloadClient.getQueueAndSummary(inst, secretVault.getSecrets(inst.id)).getOrNull()
                }
            }
            val arrJobs = instances.filter { it.type.category == ServiceCategory.ARR }.map { inst ->
                async {
                    arrClient.getQueue(inst, secretVault.getSecrets(inst.id)).getOrNull().orEmpty()
                }
            }
            dlJobs.awaitAll().filterNotNull().forEach { (sum, q) ->
                summaries += sum
                items += q
            }
            arrJobs.awaitAll().forEach { items += it }
        }

        queueDao.syncAllDiff(items.map { it.toEntity() })
        _clientSummaries.value = summaries

        val totalDl = summaries.sumOf { it.downloadSpeedBytesPerSec }
        val totalUl = summaries.sumOf { it.uploadSpeedBytesPerSec }
        appendSpeedSample(totalDl, totalUl)

        GlobeResult.Success(ActivitySnapshot(items, summaries, totalDl, totalUl))
    }

    suspend fun pauseOrResumeQueueItem(item: UnifiedQueueItem, pause: Boolean): GlobeResult<Unit> {
        val inst = findInstance(item.instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(item.instanceId))
        val res = downloadClient.pauseOrResumeItem(inst, secretVault.getSecrets(inst.id), item.id, pause)
        if (res.isSuccess) refreshActivity()
        return res
    }

    suspend fun pauseOrResumeClient(instanceId: String, pause: Boolean): GlobeResult<Unit> {
        val inst = findInstance(instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(instanceId))
        val res = downloadClient.pauseOrResumeAll(inst, secretVault.getSecrets(inst.id), pause)
        if (res.isSuccess) refreshActivity()
        return res
    }

    suspend fun setClientSpeedLimit(instanceId: String, bytesPerSec: Long): GlobeResult<Unit> {
        val inst = findInstance(instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(instanceId))
        return downloadClient.setSpeedLimit(inst, secretVault.getSecrets(inst.id), bytesPerSec)
    }

    suspend fun removeQueueItem(item: UnifiedQueueItem, blocklist: Boolean, deleteFiles: Boolean = false): GlobeResult<Unit> {
        val inst = findInstance(item.instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(item.instanceId))
        val res = if (inst.type.category == ServiceCategory.ARR) {
            arrClient.removeQueueItem(inst, secretVault.getSecrets(inst.id), item.id, blocklist)
        } else {
            downloadClient.removeItem(inst, secretVault.getSecrets(inst.id), item.id, deleteFiles)
        }
        if (res.isSuccess) refreshActivity()
        return res
    }

    suspend fun addDownloadToClient(instanceId: String, uriOrMagnet: String, category: String = ""): GlobeResult<Unit> {
        val inst = findInstance(instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(instanceId))
        val res = downloadClient.addDownload(inst, secretVault.getSecrets(inst.id), uriOrMagnet, category)
        if (res.isSuccess) refreshActivity()
        return res
    }

    suspend fun getDownloadHistory(instanceId: String): GlobeResult<List<DownloadHistoryItem>> {
        val inst = findInstance(instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound(instanceId))
        return downloadClient.getHistory(inst, secretVault.getSecrets(inst.id))
    }

    suspend fun getTorrentDetails(instanceId: String, itemId: String) =
        findInstance(instanceId)?.let { downloadClient.getTorrentDetails(it, secretVault.getSecrets(it.id), itemId) }
            ?: GlobeResult.Failure(GlobeError.NotFound(instanceId))

    // --- Flagship Discover (Seerr + Jellyfin Recently Added) ---

    suspend fun loadDiscoverBundle(): DiscoverBundle = coroutineScope {
        val seerrInst = getActiveInstances(ServiceType.SEERR).firstOrNull()
        val mediaJob = async { getMediaOverview().getOrNull()?.recentlyAdded.orEmpty() }

        if (seerrInst == null) {
            return@coroutineScope DiscoverBundle(
                seerrConfigured = false,
                recentlyAdded = mediaJob.await(),
            )
        }

        val sec = secretVault.getSecrets(seerrInst.id)
        val initialized = seerrClient.isInitialized(seerrInst, sec)
        if (!initialized) {
            return@coroutineScope DiscoverBundle(
                seerrConfigured = true,
                seerrInitialized = false,
                recentlyAdded = mediaJob.await(),
                error = "Complete Seerr's first-time setup at ${seerrInst.lanUrl.ifBlank { seerrInst.remoteUrl }} to unlock live TMDB discovery.",
            )
        }

        val trendingD = async { seerrClient.getDiscoverFeed(seerrInst, sec, DiscoverFeedKind.TRENDING) }
        val moviesD = async { seerrClient.getDiscoverFeed(seerrInst, sec, DiscoverFeedKind.POPULAR_MOVIES) }
        val tvD = async { seerrClient.getDiscoverFeed(seerrInst, sec, DiscoverFeedKind.POPULAR_TV) }
        val upMoviesD = async { seerrClient.getDiscoverFeed(seerrInst, sec, DiscoverFeedKind.UPCOMING_MOVIES) }
        val upTvD = async { seerrClient.getDiscoverFeed(seerrInst, sec, DiscoverFeedKind.UPCOMING_TV) }
        val genresD = async { seerrClient.getGenres(seerrInst, sec) }
        val reqsD = async { seerrClient.getRequests(seerrInst, sec) }

        val trendRes = trendingD.await()
        val trending = trendRes.getOrNull().orEmpty()
        _trendingDiscover.value = trending
        val recent = mediaJob.await()
        _recentlyAdded.value = recent

        DiscoverBundle(
            seerrConfigured = true,
            seerrInitialized = true,
            trending = trending,
            popularMovies = moviesD.await().getOrNull().orEmpty(),
            popularTv = tvD.await().getOrNull().orEmpty(),
            upcomingMovies = upMoviesD.await().getOrNull().orEmpty(),
            upcomingTv = upTvD.await().getOrNull().orEmpty(),
            genres = genresD.await().getOrNull().orEmpty(),
            requests = reqsD.await().getOrNull().orEmpty(),
            recentlyAdded = recent,
            error = (trendRes as? GlobeResult.Failure)?.error?.userMessage,
        )
    }

    suspend fun loadDiscoverByGenre(mediaType: String, genreId: Int): GlobeResult<List<SeerrDiscoverItem>> {
        val inst = getActiveInstances(ServiceType.SEERR).firstOrNull()
            ?: return GlobeResult.Failure(GlobeError.NotFound("Seerr"))
        return seerrClient.getDiscoverByGenre(inst, secretVault.getSecrets(inst.id), mediaType, genreId)
    }

    suspend fun searchDiscover(query: String): GlobeResult<List<SeerrDiscoverItem>> {
        val inst = getActiveInstances(ServiceType.SEERR).firstOrNull()
            ?: return GlobeResult.Failure(GlobeError.NotFound("Seerr"))
        return seerrClient.getDiscover(inst, secretVault.getSecrets(inst.id), query)
    }

    suspend fun getSeerrMediaDetail(mediaType: String, tmdbId: Int): GlobeResult<SeerrMediaDetail> {
        val inst = getActiveInstances(ServiceType.SEERR).firstOrNull()
            ?: return GlobeResult.Failure(GlobeError.NotFound("Seerr"))
        return seerrClient.getMediaDetail(inst, secretVault.getSecrets(inst.id), mediaType, tmdbId)
    }

    suspend fun getSeerrData(query: String = ""): GlobeResult<Pair<List<SeerrDiscoverItem>, List<SeerrRequestItem>>> = coroutineScope {
        val inst = getActiveInstances(ServiceType.SEERR).firstOrNull()
            ?: return@coroutineScope GlobeResult.Failure(GlobeError.NotFound("Seerr"))
        val sec = secretVault.getSecrets(inst.id)
        val discover = async { seerrClient.getDiscover(inst, sec, query).getOrNull().orEmpty() }
        val requests = async { seerrClient.getRequests(inst, sec).getOrNull().orEmpty() }
        GlobeResult.Success(discover.await() to requests.await())
    }

    suspend fun requestSeerrMedia(
        tmdbId: Int,
        mediaType: String,
        is4k: Boolean = false,
        seasons: List<Int>? = null,
    ): GlobeResult<Unit> {
        val inst = getActiveInstances(ServiceType.SEERR).firstOrNull() ?: return GlobeResult.Failure(GlobeError.NotFound("Seerr"))
        return seerrClient.createRequest(inst, secretVault.getSecrets(inst.id), tmdbId, mediaType, is4k, seasons)
    }

    suspend fun handleSeerrRequest(requestId: Int, approve: Boolean): GlobeResult<Unit> {
        val inst = getActiveInstances(ServiceType.SEERR).firstOrNull() ?: return GlobeResult.Failure(GlobeError.NotFound("Seerr"))
        return seerrClient.approveOrDecline(inst, secretVault.getSecrets(inst.id), requestId, approve)
    }

    // --- Global Search ---

    suspend fun globalSearch(query: String): List<GlobalSearchResult> = coroutineScope {
        val q = query.trim()
        if (q.isBlank()) return@coroutineScope emptyList()
        val instances = getActiveInstances()
        val results = mutableListOf<GlobalSearchResult>()

        val localMatches = withContext(Dispatchers.IO) { libraryDao.searchLocal(q) }
        localMatches.forEach { entity ->
            val domain = entity.toDomain()
            results += GlobalSearchResult(
                id = "local:${domain.compositeId}",
                sourceService = domain.serviceType,
                instanceId = domain.instanceId,
                instanceName = domain.serviceType.displayName,
                title = domain.title,
                subtitle = "${domain.year} · ${domain.networkOrStudio}",
                year = domain.year,
                posterUrl = domain.posterUrl,
                inLibrary = true,
                externalId = domain.externalId,
                mediaType = when (domain.serviceType) {
                    ServiceType.RADARR -> "movie"
                    ServiceType.SONARR -> "tv"
                    else -> "artist"
                },
                extraBadge = if (domain.hasFile) "In Library" else "Monitored",
            )
        }

        val remoteJobs = instances.map { inst ->
            async {
                val sec = secretVault.getSecrets(inst.id)
                when (inst.type) {
                    ServiceType.SONARR, ServiceType.RADARR, ServiceType.LIDARR ->
                        arrClient.lookupMedia(inst, sec, q).getOrNull().orEmpty().take(5).map { r ->
                            GlobalSearchResult(
                                id = "lookup:${inst.id}:${r.externalId}",
                                sourceService = inst.type,
                                instanceId = inst.id,
                                instanceName = inst.name,
                                title = r.title,
                                subtitle = "${r.year} · ${r.networkOrStudio}",
                                year = r.year,
                                posterUrl = r.posterUrl,
                                inLibrary = r.alreadyInLibrary,
                                externalId = r.externalId,
                                mediaType = when (inst.type) {
                                    ServiceType.RADARR -> "movie"
                                    ServiceType.SONARR -> "tv"
                                    else -> "artist"
                                },
                                extraBadge = "Add to ${inst.name}",
                            )
                        }
                    ServiceType.PROWLARR ->
                        prowlarrClient.search(inst, sec, q).getOrNull().orEmpty().take(6).map { r ->
                            GlobalSearchResult(
                                id = "prowlarr:${r.guid}",
                                sourceService = ServiceType.PROWLARR,
                                instanceId = inst.id,
                                instanceName = inst.name,
                                title = r.title,
                                subtitle = "${r.indexerName} · ${GlobeFormatters.formatBytes(r.sizeBytes)}",
                                year = 0,
                                posterUrl = "",
                                inLibrary = false,
                                extraBadge = r.seeders?.let { "${it}S" } ?: r.protocol.uppercase(),
                            )
                        }
                    ServiceType.SEERR ->
                        seerrClient.getDiscover(inst, sec, q).getOrNull().orEmpty().take(8).map { r ->
                            GlobalSearchResult(
                                id = "seerr:${r.mediaType}:${r.tmdbId}",
                                sourceService = ServiceType.SEERR,
                                instanceId = inst.id,
                                instanceName = inst.name,
                                title = r.title,
                                subtitle = buildString {
                                    if (r.year > 0) append("${r.year} · ")
                                    append(r.mediaType.uppercase())
                                    if (r.rating > 0) append(" · ★ ${"%.1f".format(r.rating)}")
                                },
                                year = r.year,
                                posterUrl = r.posterUrl,
                                inLibrary = r.requestStatus.name == "AVAILABLE",
                                externalId = r.tmdbId.toString(),
                                mediaType = r.mediaType,
                                extraBadge = r.requestStatus.name,
                            )
                        }
                    else -> emptyList()
                }
            }
        }
        results += remoteJobs.awaitAll().flatten()
        results.distinctBy { "${it.sourceService}:${it.title.lowercase()}" }
    }

    // --- Prowlarr ---

    suspend fun getProwlarrBundle(): GlobeResult<ProwlarrBundle> = coroutineScope {
        val inst = getActiveInstances(ServiceType.PROWLARR).firstOrNull()
            ?: return@coroutineScope GlobeResult.Failure(GlobeError.NotFound("Prowlarr"))
        val sec = secretVault.getSecrets(inst.id)
        val idxD = async { prowlarrClient.getIndexers(inst, sec).getOrNull().orEmpty() }
        val statD = async { prowlarrClient.getStats(inst, sec).getOrNull().orEmpty() }
        val appD = async { prowlarrClient.getApps(inst, sec).getOrNull().orEmpty() }
        val hlthD = async { prowlarrClient.getHealth(inst, sec).getOrNull().orEmpty() }
        val histD = async { prowlarrClient.getHistory(inst, sec).getOrNull().orEmpty() }
        GlobeResult.Success(ProwlarrBundle(idxD.await(), statD.await(), appD.await(), hlthD.await(), histD.await()))
    }

    suspend fun toggleProwlarrIndexer(indexerId: Int, enabled: Boolean): GlobeResult<Unit> {
        val inst = getActiveInstances(ServiceType.PROWLARR).firstOrNull() ?: return GlobeResult.Failure(GlobeError.NotFound("Prowlarr"))
        return prowlarrClient.setIndexerEnabled(inst, secretVault.getSecrets(inst.id), indexerId, enabled)
    }

    suspend fun testProwlarrIndexer(indexerId: Int): GlobeResult<Unit> {
        val inst = getActiveInstances(ServiceType.PROWLARR).firstOrNull() ?: return GlobeResult.Failure(GlobeError.NotFound("Prowlarr"))
        return prowlarrClient.testIndexer(inst, secretVault.getSecrets(inst.id), indexerId)
    }

    suspend fun searchProwlarr(query: String, category: String = ""): GlobeResult<List<ProwlarrSearchResult>> {
        val inst = getActiveInstances(ServiceType.PROWLARR).firstOrNull() ?: return GlobeResult.Failure(GlobeError.NotFound("Prowlarr"))
        return prowlarrClient.search(inst, secretVault.getSecrets(inst.id), query, category)
    }

    suspend fun grabProwlarrResult(result: ProwlarrSearchResult, clientInstanceId: String): GlobeResult<Unit> {
        val inst = getActiveInstances(ServiceType.PROWLARR).firstOrNull() ?: return GlobeResult.Failure(GlobeError.NotFound("Prowlarr"))
        return prowlarrClient.grabToClient(inst, secretVault.getSecrets(inst.id), result, clientInstanceId)
    }

    // --- Bazarr (optional) ---

    suspend fun getBazarrData(): GlobeResult<Pair<List<BazarrMissingSubtitle>, List<BazarrHistoryItem>>> = coroutineScope {
        val inst = getActiveInstances(ServiceType.BAZARR).firstOrNull()
            ?: return@coroutineScope GlobeResult.Failure(GlobeError.NotFound("Bazarr"))
        val sec = secretVault.getSecrets(inst.id)
        val missing = async { bazarrClient.getMissingSubtitles(inst, sec).getOrNull().orEmpty() }
        val hist = async { bazarrClient.getHistory(inst, sec).getOrNull().orEmpty() }
        GlobeResult.Success(missing.await() to hist.await())
    }

    suspend fun searchBazarrSubtitle(item: BazarrMissingSubtitle): GlobeResult<Unit> {
        val inst = findInstance(item.instanceId) ?: return GlobeResult.Failure(GlobeError.NotFound("Bazarr"))
        return bazarrClient.searchSubtitle(inst, secretVault.getSecrets(inst.id), item)
    }

    // --- Media Servers (Jellyfin / Plex / Tautulli) ---

    suspend fun getMediaOverview(): GlobeResult<MediaServerOverview> {
        val inst = getActiveInstances().firstOrNull { it.type.category == ServiceCategory.MEDIA_SERVER }
            ?: return GlobeResult.Failure(GlobeError.NotFound("Media Server"))
        val res = mediaClient.getOverview(inst, secretVault.getSecrets(inst.id))
        if (res is GlobeResult.Success) {
            _recentlyAdded.value = res.data.recentlyAdded
            withContext(Dispatchers.IO) {
                dashboardDao.replaceMediaSessions(res.data.sessions.map { it.toEntity() })
            }
        }
        return res
    }

    // --- Dashboard Cache & Sync ---

    fun observeHealthIssues(): Flow<List<HealthIssue>> =
        dashboardDao.observeHealthIssues().map { it.map { e -> e.toDomain() } }.flowOn(Dispatchers.Default)

    fun observeDiskSpace(): Flow<List<DiskSpaceInfo>> =
        dashboardDao.observeDiskSpace().map { it.map { e -> e.toDomain() } }.flowOn(Dispatchers.Default)

    fun observeRecentHistory(): Flow<List<HistoryEvent>> =
        dashboardDao.observeRecentHistory().map { it.map { e -> e.toDomain() } }.flowOn(Dispatchers.Default)

    fun observeMediaSessions(): Flow<List<MediaSession>> =
        dashboardDao.observeMediaSessions().map { it.map { e -> e.toDomain() } }.flowOn(Dispatchers.Default)

    suspend fun refreshDashboardAndQueues() = withContext(Dispatchers.IO) {
        val instances = getActiveInstances()
        coroutineScope {
            val queueJob = async { refreshActivity() }
            val mediaJob = async { getMediaOverview() }
            val discoverJob = async {
                val seerrInst = instances.firstOrNull { it.type == ServiceType.SEERR }
                if (seerrInst != null) {
                    seerrClient.getDiscoverFeed(seerrInst, secretVault.getSecrets(seerrInst.id), DiscoverFeedKind.TRENDING)
                        .onSuccess { _trendingDiscover.value = it }
                }
            }

            val healthJob = async {
                val allHealth = mutableListOf<HealthIssue>()
                val allDisks = mutableListOf<DiskSpaceInfo>()
                val allHistory = mutableListOf<HistoryEvent>()
                instances.filter { it.type.category == ServiceCategory.ARR }.forEach { inst ->
                    val sec = secretVault.getSecrets(inst.id)
                    arrClient.getHealth(inst, sec).onSuccess { allHealth += it }
                    if (allDisks.isEmpty()) arrClient.getDiskSpace(inst, sec).onSuccess { allDisks += it }
                    arrClient.getHistory(inst, sec).onSuccess { allHistory += it.take(10) }
                }
                instances.filter { it.type == ServiceType.PROWLARR }.forEach { inst ->
                    prowlarrClient.getHealth(inst, secretVault.getSecrets(inst.id)).onSuccess { allHealth += it }
                }
                dashboardDao.replaceHealthIssues(allHealth.map { it.toEntity() })
                if (allDisks.isNotEmpty()) dashboardDao.replaceDiskSpace(allDisks.map { it.toEntity() })
                if (allHistory.isNotEmpty()) dashboardDao.upsertHistory(allHistory.map { it.toEntity() })
            }

            queueJob.await()
            mediaJob.await()
            discoverJob.await()
            healthJob.await()
        }
    }

    private suspend fun findInstance(instanceId: String): ServiceInstance? =
        getActiveInstances().firstOrNull { it.id == instanceId }

    private fun appendSpeedSample(dl: Long, ul: Long) {
        val current = _speedHistory.value
        val next = (current + SpeedSample(System.currentTimeMillis(), dl, ul)).takeLast(30)
        _speedHistory.value = next
    }
}
