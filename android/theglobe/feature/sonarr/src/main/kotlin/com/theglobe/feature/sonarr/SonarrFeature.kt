package com.theglobe.feature.sonarr

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ManageSearch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.theglobe.core.designsystem.CinemaBackdropImage
import com.theglobe.core.designsystem.GlobeCard
import com.theglobe.core.designsystem.GlobeColors
import com.theglobe.core.designsystem.GlobeLoadingState
import com.theglobe.core.designsystem.GlobePosterImage
import com.theglobe.core.designsystem.MediaSpecChip
import com.theglobe.core.designsystem.RatingPill
import com.theglobe.core.designsystem.StatusPill
import com.theglobe.core.domain.ArrFilterEngine
import com.theglobe.core.domain.GlobeFormatters
import com.theglobe.core.domain.GlobeRepository
import com.theglobe.core.model.AddMediaRequest
import com.theglobe.core.model.ArrLibraryItem
import com.theglobe.core.model.EditMediaRequest
import com.theglobe.core.model.QualityProfile
import com.theglobe.core.model.ReleaseItem
import com.theglobe.core.model.RootFolder
import com.theglobe.core.model.ServiceType
import com.theglobe.core.model.SonarrEpisode
import com.theglobe.core.model.SonarrSeason
import com.theglobe.core.ui.ArrFilter
import com.theglobe.core.ui.ArrManagementUiModel
import com.theglobe.core.ui.ArrSectionTab
import com.theglobe.core.ui.ArrServiceHubScreen
import com.theglobe.core.ui.ArrServiceUiState
import com.theglobe.core.ui.ArrSort
import com.theglobe.core.ui.InteractiveReleaseBottomSheet
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

data class SonarrDetailUiState(
    val item: ArrLibraryItem? = null,
    val seasons: ImmutableList<SonarrSeason> = persistentListOf(),
    val episodes: ImmutableList<SonarrEpisode> = persistentListOf(),
    val profiles: ImmutableList<QualityProfile> = persistentListOf(),
    val rootFolders: ImmutableList<RootFolder> = persistentListOf(),
    val releases: ImmutableList<ReleaseItem> = persistentListOf(),
    val isLoadingDetail: Boolean = false,
    val isSearchingReleases: Boolean = false,
    val releaseSheetTitle: String? = null,
    val statusBanner: String? = null,
)

class SonarrViewModel(
    private val repository: GlobeRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ArrServiceUiState(serviceType = ServiceType.SONARR))
    val uiState: StateFlow<ArrServiceUiState> = _uiState.asStateFlow()

    private val _detailState = MutableStateFlow(SonarrDetailUiState())
    val detailState: StateFlow<SonarrDetailUiState> = _detailState.asStateFlow()

    private val rawItems = MutableStateFlow<List<ArrLibraryItem>>(emptyList())
    private val filterParams = MutableStateFlow(FilterParams())

    private data class FilterParams(
        val instanceId: String? = null,
        val query: String = "",
        val filter: ArrFilter = ArrFilter.ALL,
        val sort: ArrSort = ArrSort.TITLE,
    )

    init {
        viewModelScope.launch {
            repository.activeInstancesFlow.collect { all ->
                val sonarr = all.filter { it.type == ServiceType.SONARR }
                _uiState.update { it.copy(instances = sonarr.toImmutableList()) }
                sonarr.firstOrNull()?.let { loadManagement(it.id) }
            }
        }
        viewModelScope.launch {
            repository.observeLibrary(ServiceType.SONARR).collect { items ->
                rawItems.value = items
            }
        }
        viewModelScope.launch {
            combine(rawItems, filterParams) { items, p ->
                val filtered = ArrFilterEngine.apply(
                    items = items,
                    instanceId = p.instanceId,
                    query = p.query,
                    filter = ArrFilterEngine.FilterMode.valueOf(p.filter.name),
                    sort = ArrFilterEngine.SortMode.valueOf(p.sort.name),
                ).toImmutableList()
                items.size to filtered
            }.flowOn(Dispatchers.Default).collect { (total, filtered) ->
                _uiState.update {
                    it.copy(
                        isLoading = if (total > 0) false else it.isLoading,
                        totalLibraryCount = total,
                        items = filtered,
                    )
                }
            }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val res = repository.refreshLibrary(ServiceType.SONARR)
            res.onFailure { err -> _uiState.update { it.copy(errorMessage = err.userMessage, isLoading = false) } }
            res.onSuccess { _uiState.update { it.copy(isLoading = false, errorMessage = null) } }
            loadAuxTabs()
        }
    }

    private fun loadAuxTabs() {
        viewModelScope.launch {
            val missing = repository.getArrWanted(ServiceType.SONARR, cutoffUnmet = false).getOrNull().orEmpty()
            val cutoff = repository.getArrWanted(ServiceType.SONARR, cutoffUnmet = true).getOrNull().orEmpty()
            val history = repository.getArrHistory(ServiceType.SONARR).getOrNull().orEmpty()
            val blocklist = repository.getArrBlocklist(ServiceType.SONARR).getOrNull().orEmpty()
            _uiState.update {
                it.copy(
                    wantedMissing = missing.toImmutableList(),
                    wantedCutoff = cutoff.toImmutableList(),
                    history = history.toImmutableList(),
                    blocklist = blocklist.toImmutableList(),
                )
            }
        }
    }

    private fun loadManagement(instanceId: String) {
        viewModelScope.launch {
            repository.getArrManagement(instanceId).onSuccess { b ->
                _uiState.update {
                    it.copy(
                        management = ArrManagementUiModel(
                            status = b.status,
                            health = b.health.toImmutableList(),
                            diskSpace = b.diskSpace.toImmutableList(),
                            profiles = b.profiles.toImmutableList(),
                            rootFolders = b.rootFolders.toImmutableList(),
                            tags = b.tags.toImmutableList(),
                            importLists = b.importLists.toImmutableList(),
                            tasks = b.tasks.toImmutableList(),
                            backups = b.backups.toImmutableList(),
                            logs = b.logs.toImmutableList(),
                        ),
                    )
                }
            }
        }
    }

    fun selectTab(tab: ArrSectionTab) = _uiState.update { it.copy(activeTab = tab) }
    fun selectInstance(id: String?) {
        filterParams.update { it.copy(instanceId = id) }
        _uiState.update { it.copy(selectedInstanceId = id) }
        if (id != null) loadManagement(id)
    }

    fun updateSearch(q: String) {
        filterParams.update { it.copy(query = q) }
        _uiState.update { it.copy(searchQuery = q) }
    }

    fun selectFilter(f: ArrFilter) {
        filterParams.update { it.copy(filter = f) }
        _uiState.update { it.copy(filter = f) }
    }

    fun selectSort(s: ArrSort) {
        filterParams.update { it.copy(sort = s) }
        _uiState.update { it.copy(sort = s) }
    }

    fun toggleGridView() = _uiState.update { it.copy(isGridView = !it.isGridView) }
    fun toggleWantedCutoff(cutoff: Boolean) = _uiState.update { it.copy(showCutoffUnmet = cutoff) }

    fun toggleSelect(compositeId: String) = _uiState.update { s ->
        val next = if (compositeId in s.selectedIds) s.selectedIds - compositeId else s.selectedIds + compositeId
        s.copy(selectedIds = next.toImmutableSet())
    }

    fun clearSelection() = _uiState.update { it.copy(selectedIds = persistentSetOf()) }

    fun bulkMonitor(monitored: Boolean) {
        val ids = _uiState.value.selectedIds
        val targets = rawItems.value.filter { it.compositeId in ids }
        viewModelScope.launch {
            repository.bulkSetMonitored(targets, monitored)
            clearSelection()
        }
    }

    fun bulkSearch() {
        val ids = _uiState.value.selectedIds
        val targets = rawItems.value.filter { it.compositeId in ids }
        viewModelScope.launch {
            targets.forEach { repository.triggerAutomaticSearch(it) }
            clearSelection()
        }
    }

    fun bulkDelete() {
        val ids = _uiState.value.selectedIds
        val targets = rawItems.value.filter { it.compositeId in ids }
        viewModelScope.launch {
            targets.forEach { repository.deleteArrItem(it, deleteFiles = false) }
            clearSelection()
        }
    }

    fun updateLookupQuery(q: String) = _uiState.update { it.copy(lookupQuery = q) }

    fun executeLookup() {
        val q = _uiState.value.lookupQuery
        if (q.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLookingUp = true) }
            val res = repository.lookupArrMedia(ServiceType.SONARR, q).getOrNull().orEmpty()
            _uiState.update { it.copy(isLookingUp = false, lookupResults = res.toImmutableList()) }
        }
    }

    fun addMedia(instanceId: String, req: AddMediaRequest) {
        viewModelScope.launch { repository.addArrMedia(instanceId, req) }
    }

    fun runTask(taskName: String) {
        val instId = _uiState.value.selectedInstanceId ?: _uiState.value.instances.firstOrNull()?.id ?: return
        viewModelScope.launch { repository.runSystemTask(instId, taskName) }
    }

    fun restartService() {
        val instId = _uiState.value.selectedInstanceId ?: _uiState.value.instances.firstOrNull()?.id ?: return
        viewModelScope.launch { repository.restartArr(instId) }
    }

    // --- Detail actions ---

    fun loadDetail(compositeId: String) {
        viewModelScope.launch {
            _detailState.update { it.copy(isLoadingDetail = true, statusBanner = null) }
            repository.observeLibraryItem(compositeId).collect { item ->
                if (item != null) {
                    _detailState.update { it.copy(item = item) }
                    refreshEpisodesAndMeta(item)
                }
            }
        }
    }

    private suspend fun refreshEpisodesAndMeta(item: ArrLibraryItem) {
        val detail = withContext(Dispatchers.IO) { repository.getSonarrDetail(item.instanceId, item.remoteId) }
        val mgmt = repository.getArrManagement(item.instanceId).getOrNull()
        detail.onSuccess { (seasons, episodes) ->
            _detailState.update {
                it.copy(
                    seasons = seasons.toImmutableList(),
                    episodes = episodes.toImmutableList(),
                    profiles = mgmt?.profiles.orEmpty().toImmutableList(),
                    rootFolders = mgmt?.rootFolders.orEmpty().toImmutableList(),
                    isLoadingDetail = false,
                )
            }
        }.onFailure {
            _detailState.update { it.copy(isLoadingDetail = false) }
        }
    }

    fun toggleDetailMonitored() {
        val item = _detailState.value.item ?: return
        viewModelScope.launch {
            repository.toggleMonitored(item)
            _detailState.update { it.copy(statusBanner = if (!item.monitored) "Series monitored" else "Series unmonitored") }
        }
    }

    fun editSeries(qualityProfileId: Int, rootFolderPath: String, monitored: Boolean, moveFiles: Boolean) {
        val item = _detailState.value.item ?: return
        viewModelScope.launch {
            val req = EditMediaRequest(
                remoteId = item.remoteId,
                qualityProfileId = qualityProfileId,
                rootFolderPath = rootFolderPath,
                path = item.path,
                monitored = monitored,
                tags = item.tags,
                moveFiles = moveFiles,
            )
            repository.editArrMedia(item, req)
                .onSuccess { _detailState.update { it.copy(statusBanner = "Updated ${item.title}") } }
                .onFailure { e -> _detailState.update { it.copy(statusBanner = e.userMessage) } }
        }
    }

    fun toggleSeasonMonitored(season: SonarrSeason) {
        val item = _detailState.value.item ?: return
        viewModelScope.launch {
            repository.setSeasonMonitored(item.instanceId, item.remoteId, season.seasonNumber, !season.monitored)
                .onSuccess {
                    _detailState.update { it.copy(statusBanner = "Season ${season.seasonNumber} ${if (!season.monitored) "monitored" else "unmonitored"}") }
                    refreshEpisodesAndMeta(item)
                }
        }
    }

    fun searchSeason(seasonNumber: Int) {
        val item = _detailState.value.item ?: return
        viewModelScope.launch {
            repository.triggerSeasonSearch(item.instanceId, item.remoteId, seasonNumber)
            _detailState.update { it.copy(statusBanner = "Season $seasonNumber search queued") }
        }
    }

    fun toggleEpisodeMonitored(ep: SonarrEpisode) {
        val item = _detailState.value.item ?: return
        viewModelScope.launch {
            repository.setEpisodeMonitored(item.instanceId, ep.id, !ep.monitored)
                .onSuccess { refreshEpisodesAndMeta(item) }
        }
    }

    fun deleteEpisodeFile(ep: SonarrEpisode) {
        val item = _detailState.value.item ?: return
        if (ep.episodeFileId <= 0) return
        viewModelScope.launch {
            repository.deleteMediaFile(item.instanceId, ep.episodeFileId)
                .onSuccess {
                    _detailState.update { it.copy(statusBanner = "Deleted file for S%02dE%02d".format(ep.seasonNumber, ep.episodeNumber)) }
                    refreshEpisodesAndMeta(item)
                }
                .onFailure { e -> _detailState.update { it.copy(statusBanner = e.userMessage) } }
        }
    }

    fun triggerAutomaticSearch() {
        val item = _detailState.value.item ?: return
        viewModelScope.launch {
            repository.triggerAutomaticSearch(item)
            _detailState.update { it.copy(statusBanner = "Automatic search queued for ${item.title}") }
        }
    }

    fun triggerRename() {
        val item = _detailState.value.item ?: return
        viewModelScope.launch {
            repository.triggerRename(item)
            _detailState.update { it.copy(statusBanner = "Rename files queued for ${item.title}") }
        }
    }

    fun openInteractiveSearch(title: String, episodeId: Int? = null) {
        val item = _detailState.value.item ?: return
        viewModelScope.launch {
            _detailState.update { it.copy(releaseSheetTitle = title, isSearchingReleases = true, releases = persistentListOf()) }
            val list = repository.interactiveSearch(item, episodeId).getOrNull().orEmpty()
            _detailState.update { it.copy(isSearchingReleases = false, releases = list.toImmutableList()) }
        }
    }

    fun dismissInteractiveSearch() = _detailState.update { it.copy(releaseSheetTitle = null) }

    fun grabRelease(release: ReleaseItem, overrideRejections: Boolean) {
        val item = _detailState.value.item ?: return
        viewModelScope.launch {
            repository.grabRelease(item.instanceId, release, overrideRejections)
            _detailState.update { it.copy(releaseSheetTitle = null, statusBanner = "Grabbed ${release.quality} from ${release.indexerName}") }
        }
    }

    fun deleteSeries(deleteFiles: Boolean, onDeleted: () -> Unit) {
        val item = _detailState.value.item ?: return
        viewModelScope.launch {
            repository.deleteArrItem(item, deleteFiles)
            onDeleted()
        }
    }
}

@Composable
fun SonarrRoute(
    onOpenDetail: (String) -> Unit,
    embedded: Boolean = false,
    viewModel: SonarrViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ArrServiceHubScreen(
        state = state,
        onSelectTab = viewModel::selectTab,
        onSelectInstance = viewModel::selectInstance,
        onSearchQueryChange = viewModel::updateSearch,
        onSelectFilter = viewModel::selectFilter,
        onSelectSort = viewModel::selectSort,
        onToggleGridView = viewModel::toggleGridView,
        onRefresh = viewModel::refresh,
        onOpenDetail = { onOpenDetail(it.compositeId) },
        onToggleSelectItem = viewModel::toggleSelect,
        onClearSelection = viewModel::clearSelection,
        onBulkMonitor = viewModel::bulkMonitor,
        onBulkSearch = viewModel::bulkSearch,
        onBulkDelete = viewModel::bulkDelete,
        onToggleWantedMode = viewModel::toggleWantedCutoff,
        onLookupQueryChange = viewModel::updateLookupQuery,
        onExecuteLookup = viewModel::executeLookup,
        onAddMedia = viewModel::addMedia,
        onRunTask = viewModel::runTask,
        onRestartService = viewModel::restartService,
        formatBytes = GlobeFormatters::formatBytes,
        formatDate = GlobeFormatters::formatShortDateTime,
        embedded = embedded,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SonarrDetailRoute(
    compositeId: String,
    onBack: () -> Unit,
    viewModel: SonarrViewModel = koinViewModel(),
) {
    LaunchedEffect(compositeId) { viewModel.loadDetail(compositeId) }
    val state by viewModel.detailState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var deleteFiles by remember { mutableStateOf(false) }

    val item = state.item
    if (item == null) {
        GlobeLoadingState("Loading series…")
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Cinema Backdrop Hero Header
        item(key = "hero") {
            Box(modifier = Modifier.fillMaxWidth().height(280.dp)) {
                CinemaBackdropImage(
                    url = item.backdropUrl.ifBlank { item.posterUrl },
                    title = item.title,
                    modifier = Modifier.fillMaxSize(),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Surface(onClick = onBack, shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.padding(10.dp).size(20.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(onClick = { showEditDialog = true }, shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit series", tint = Color.White, modifier = Modifier.padding(10.dp).size(20.dp))
                        }
                        Surface(onClick = viewModel::toggleDetailMonitored, shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
                            Icon(
                                if (item.monitored) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = "Toggle monitored",
                                tint = if (item.monitored) GlobeColors.accentFor(ServiceType.SONARR) else Color.White,
                                modifier = Modifier.padding(10.dp).size(20.dp),
                            )
                        }
                        Surface(onClick = { showDeleteDialog = true }, shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete series", tint = GlobeColors.Error, modifier = Modifier.padding(10.dp).size(20.dp))
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    GlobePosterImage(
                        url = item.posterUrl,
                        title = item.title,
                        serviceType = ServiceType.SONARR,
                        modifier = Modifier.size(width = 96.dp, height = 144.dp),
                        cornerRadius = 12.dp,
                        enableCrossfade = true,
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(item.title, style = MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(
                                item.year.takeIf { it > 0 }?.toString(),
                                item.networkOrStudio.takeIf { it.isNotBlank() },
                                item.certification.takeIf { it.isNotBlank() },
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (item.rating > 0) RatingPill(item.rating)
                            StatusPill(item.status.uppercase(), GlobeColors.accentFor(ServiceType.SONARR))
                            if (item.sizeOnDiskBytes > 0) StatusPill(GlobeFormatters.formatBytes(item.sizeOnDiskBytes), GlobeColors.Success)
                        }
                    }
                }
            }
        }

        state.statusBanner?.let { banner ->
            item(key = "banner") {
                GlobeCard(modifier = Modifier.padding(horizontal = 16.dp), accentBorder = GlobeColors.Success) {
                    Text(banner, style = MaterialTheme.typography.labelLarge, color = GlobeColors.Success)
                }
            }
        }

        item(key = "overview-actions") {
            GlobeCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                if (item.genres.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        item.genres.forEach { MediaSpecChip(it) }
                        MediaSpecChip(item.qualityProfileName, highlight = true)
                    }
                    Spacer(Modifier.height(10.dp))
                }
                if (item.overview.isNotBlank()) {
                    Text(item.overview, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                }
                Text(item.path, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = viewModel::triggerAutomaticSearch, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Auto Search")
                    }
                    OutlinedButton(
                        onClick = { viewModel.openInteractiveSearch(item.title) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.ManageSearch, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Interactive")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = viewModel::triggerRename, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Rename")
                    }
                    if (item.imdbId.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.imdb.com/title/${item.imdbId}/"))) }
                            },
                            shape = RoundedCornerShape(12.dp),
                        ) { Text("IMDb") }
                    }
                }
            }
        }

        state.seasons.forEach { season ->
            item(key = "season-${season.seasonNumber}") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (season.seasonNumber == 0) "Specials" else "Season ${season.seasonNumber}",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            "${season.episodeFileCount}/${season.episodeCount} episodes · ${GlobeFormatters.formatBytes(season.sizeOnDiskBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row {
                        IconButton(onClick = { viewModel.toggleSeasonMonitored(season) }) {
                            Icon(
                                if (season.monitored) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = "Monitor season",
                                tint = if (season.monitored) GlobeColors.accentFor(ServiceType.SONARR) else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { viewModel.searchSeason(season.seasonNumber) }) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search season")
                        }
                    }
                }
            }
            val eps = state.episodes.filter { it.seasonNumber == season.seasonNumber }
            items(eps, key = { "ep-${it.id}" }) { ep ->
                GlobeCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                "E%02d · %s".format(ep.episodeNumber, ep.title),
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                if (ep.hasFile) "${ep.quality} · ${GlobeFormatters.formatBytes(ep.sizeBytes)}" else "Missing · ${GlobeFormatters.formatShortDate(ep.airDateUtc)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ep.hasFile) GlobeColors.Success else GlobeColors.Warning,
                            )
                            ep.mediaInfo?.let { mi ->
                                val specs = listOfNotNull(
                                    mi.videoCodec.takeIf { it.isNotBlank() },
                                    mi.hdrFormat.takeIf { it.isNotBlank() },
                                    mi.audioCodec.takeIf { it.isNotBlank() },
                                    mi.customFormatScore.takeIf { it != 0 }?.let { "CF ${if (it > 0) "+$it" else it}" },
                                )
                                if (specs.isNotEmpty()) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        specs.forEach { MediaSpecChip(it) }
                                    }
                                }
                            }
                        }
                        Row {
                            IconButton(onClick = { viewModel.toggleEpisodeMonitored(ep) }) {
                                Icon(
                                    if (ep.monitored) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    contentDescription = "Monitor episode",
                                    tint = if (ep.monitored) GlobeColors.accentFor(ServiceType.SONARR) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            if (ep.hasFile && ep.episodeFileId > 0) {
                                IconButton(onClick = { viewModel.deleteEpisodeFile(ep) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete episode file", tint = GlobeColors.Error, modifier = Modifier.size(20.dp))
                                }
                            }
                            IconButton(onClick = { viewModel.openInteractiveSearch("${item.title} S%02dE%02d".format(ep.seasonNumber, ep.episodeNumber), ep.id) }) {
                                Icon(Icons.Rounded.Search, contentDescription = "Interactive search episode", modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    state.releaseSheetTitle?.let { sheetTitle ->
        InteractiveReleaseBottomSheet(
            title = sheetTitle,
            releases = state.releases,
            isLoading = state.isSearchingReleases,
            formatBytes = GlobeFormatters::formatBytes,
            onGrab = viewModel::grabRelease,
            onDismiss = viewModel::dismissInteractiveSearch,
        )
    }

    if (showEditDialog) {
        var selectedProfile by remember(item) { mutableIntStateOf(item.qualityProfileId) }
        var selectedRoot by remember(item) { mutableStateOf(item.rootFolderPath) }
        var monitored by remember(item) { mutableStateOf(item.monitored) }
        var moveFiles by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit ${item.title}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Monitored")
                        Switch(checked = monitored, onCheckedChange = { monitored = it })
                    }
                    if (state.profiles.isNotEmpty()) {
                        Text("Quality Profile", style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.profiles.forEach { p ->
                                FilterChip(selected = selectedProfile == p.id, onClick = { selectedProfile = p.id }, label = { Text(p.name) })
                            }
                        }
                    }
                    if (state.rootFolders.isNotEmpty()) {
                        Text("Root Folder", style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.rootFolders.forEach { r ->
                                FilterChip(selected = selectedRoot == r.path, onClick = { selectedRoot = r.path }, label = { Text(r.path) })
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = moveFiles, onCheckedChange = { moveFiles = it })
                        Text("Move files if root folder changed", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showEditDialog = false
                    viewModel.editSeries(selectedProfile, selectedRoot, monitored, moveFiles)
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showEditDialog = false }) { Text("Cancel") } },
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete ${item.title}?") },
            text = {
                Column {
                    Text("This removes the series from Sonarr.")
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = deleteFiles, onCheckedChange = { deleteFiles = it })
                        Text("Also delete files on disk (${GlobeFormatters.formatBytes(item.sizeOnDiskBytes)})")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    viewModel.deleteSeries(deleteFiles, onBack)
                }) { Text("Delete", color = GlobeColors.Error) }
            },
            dismissButton = { TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") } },
        )
    }
}

val sonarrModule = module {
    viewModel { SonarrViewModel(get()) }
}
