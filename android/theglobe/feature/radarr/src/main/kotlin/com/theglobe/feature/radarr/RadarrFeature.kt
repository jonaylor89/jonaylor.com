package com.theglobe.feature.radarr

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
import androidx.compose.material.icons.rounded.PlayArrow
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
import com.theglobe.core.model.HistoryEvent
import com.theglobe.core.model.MediaFileDetail
import com.theglobe.core.model.QualityProfile
import com.theglobe.core.model.ReleaseItem
import com.theglobe.core.model.RootFolder
import com.theglobe.core.model.ServiceType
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
import org.koin.androidx.compose.koinViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

data class RadarrDetailUiState(
    val item: ArrLibraryItem? = null,
    val fileDetail: MediaFileDetail? = null,
    val profiles: ImmutableList<QualityProfile> = persistentListOf(),
    val rootFolders: ImmutableList<RootFolder> = persistentListOf(),
    val history: ImmutableList<HistoryEvent> = persistentListOf(),
    val releases: ImmutableList<ReleaseItem> = persistentListOf(),
    val isSearchingReleases: Boolean = false,
    val showReleaseSheet: Boolean = false,
    val statusBanner: String? = null,
)

class RadarrViewModel(
    private val repository: GlobeRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ArrServiceUiState(serviceType = ServiceType.RADARR))
    val uiState: StateFlow<ArrServiceUiState> = _uiState.asStateFlow()

    private val _detailState = MutableStateFlow(RadarrDetailUiState())
    val detailState: StateFlow<RadarrDetailUiState> = _detailState.asStateFlow()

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
                val radarr = all.filter { it.type == ServiceType.RADARR }
                _uiState.update { it.copy(instances = radarr.toImmutableList()) }
                radarr.firstOrNull()?.let { loadManagement(it.id) }
            }
        }
        viewModelScope.launch {
            repository.observeLibrary(ServiceType.RADARR).collect { items ->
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
            repository.refreshLibrary(ServiceType.RADARR)
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.userMessage, isLoading = false) } }
                .onSuccess { _uiState.update { it.copy(isLoading = false, errorMessage = null) } }
            val missing = repository.getArrWanted(ServiceType.RADARR, false).getOrNull().orEmpty()
            val cutoff = repository.getArrWanted(ServiceType.RADARR, true).getOrNull().orEmpty()
            val history = repository.getArrHistory(ServiceType.RADARR).getOrNull().orEmpty()
            val blocklist = repository.getArrBlocklist(ServiceType.RADARR).getOrNull().orEmpty()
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
        val targets = rawItems.value.filter { it.compositeId in _uiState.value.selectedIds }
        viewModelScope.launch { repository.bulkSetMonitored(targets, monitored); clearSelection() }
    }

    fun bulkSearch() {
        val targets = rawItems.value.filter { it.compositeId in _uiState.value.selectedIds }
        viewModelScope.launch { targets.forEach { repository.triggerAutomaticSearch(it) }; clearSelection() }
    }

    fun bulkDelete() {
        val targets = rawItems.value.filter { it.compositeId in _uiState.value.selectedIds }
        viewModelScope.launch { targets.forEach { repository.deleteArrItem(it, false) }; clearSelection() }
    }

    fun updateLookupQuery(q: String) = _uiState.update { it.copy(lookupQuery = q) }
    fun executeLookup() {
        val q = _uiState.value.lookupQuery
        if (q.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLookingUp = true) }
            val res = repository.lookupArrMedia(ServiceType.RADARR, q).getOrNull().orEmpty()
            _uiState.update { it.copy(isLookingUp = false, lookupResults = res.toImmutableList()) }
        }
    }

    fun addMedia(instanceId: String, req: AddMediaRequest) {
        viewModelScope.launch { repository.addArrMedia(instanceId, req) }
    }

    fun runTask(taskName: String) {
        val id = _uiState.value.selectedInstanceId ?: _uiState.value.instances.firstOrNull()?.id ?: return
        viewModelScope.launch { repository.runSystemTask(id, taskName) }
    }

    fun restartService() {
        val id = _uiState.value.selectedInstanceId ?: _uiState.value.instances.firstOrNull()?.id ?: return
        viewModelScope.launch { repository.restartArr(id) }
    }

    fun loadDetail(compositeId: String) {
        viewModelScope.launch {
            repository.observeLibraryItem(compositeId).collect { item ->
                if (item != null) {
                    val fileDetail = repository.getMovieFileDetail(item.instanceId, item.remoteId).getOrNull()
                    val mgmt = repository.getArrManagement(item.instanceId).getOrNull()
                    val history = repository.getArrHistory(ServiceType.RADARR).getOrNull().orEmpty().take(6)
                    _detailState.update {
                        it.copy(
                            item = item,
                            fileDetail = fileDetail,
                            profiles = mgmt?.profiles.orEmpty().toImmutableList(),
                            rootFolders = mgmt?.rootFolders.orEmpty().toImmutableList(),
                            history = history.toImmutableList(),
                        )
                    }
                }
            }
        }
    }

    fun toggleDetailMonitored() {
        val item = _detailState.value.item ?: return
        viewModelScope.launch {
            repository.toggleMonitored(item)
            _detailState.update { it.copy(statusBanner = if (!item.monitored) "Movie monitored" else "Movie unmonitored") }
        }
    }

    fun editMovie(qualityProfileId: Int, rootFolderPath: String, monitored: Boolean, moveFiles: Boolean) {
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

    fun deleteMovieFileOnly() {
        val item = _detailState.value.item ?: return
        val fileId = _detailState.value.fileDetail?.fileId ?: return
        if (fileId <= 0) return
        viewModelScope.launch {
            repository.deleteMediaFile(item.instanceId, fileId)
                .onSuccess {
                    _detailState.update { it.copy(fileDetail = null, statusBanner = "Deleted movie file from disk") }
                    repository.refreshLibrary(ServiceType.RADARR)
                }
                .onFailure { e -> _detailState.update { it.copy(statusBanner = e.userMessage) } }
        }
    }

    fun triggerAutomaticSearch() {
        val item = _detailState.value.item ?: return
        viewModelScope.launch {
            repository.triggerAutomaticSearch(item)
            _detailState.update { it.copy(statusBanner = "Automatic search triggered for ${item.title}") }
        }
    }

    fun triggerRename() {
        val item = _detailState.value.item ?: return
        viewModelScope.launch {
            repository.triggerRename(item)
            _detailState.update { it.copy(statusBanner = "Rename queued for ${item.title}") }
        }
    }

    fun openInteractiveSearch() {
        val item = _detailState.value.item ?: return
        viewModelScope.launch {
            _detailState.update { it.copy(showReleaseSheet = true, isSearchingReleases = true, releases = persistentListOf()) }
            val list = repository.interactiveSearch(item).getOrNull().orEmpty()
            _detailState.update { it.copy(isSearchingReleases = false, releases = list.toImmutableList()) }
        }
    }

    fun dismissInteractiveSearch() = _detailState.update { it.copy(showReleaseSheet = false) }

    fun grabRelease(release: ReleaseItem, overrideRejections: Boolean) {
        val item = _detailState.value.item ?: return
        viewModelScope.launch {
            repository.grabRelease(item.instanceId, release, overrideRejections)
            _detailState.update { it.copy(showReleaseSheet = false, statusBanner = "Grabbed ${release.quality} from ${release.indexerName}") }
        }
    }

    fun deleteMovie(deleteFiles: Boolean, onDeleted: () -> Unit) {
        val item = _detailState.value.item ?: return
        viewModelScope.launch { repository.deleteArrItem(item, deleteFiles); onDeleted() }
    }
}

@Composable
fun RadarrRoute(
    onOpenDetail: (String) -> Unit,
    embedded: Boolean = false,
    viewModel: RadarrViewModel = koinViewModel(),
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
fun RadarrDetailRoute(
    compositeId: String,
    onBack: () -> Unit,
    viewModel: RadarrViewModel = koinViewModel(),
) {
    LaunchedEffect(compositeId) { viewModel.loadDetail(compositeId) }
    val state by viewModel.detailState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var deleteFiles by remember { mutableStateOf(false) }
    val item = state.item

    if (item == null) {
        GlobeLoadingState("Loading movie…")
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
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
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit movie", tint = Color.White, modifier = Modifier.padding(10.dp).size(20.dp))
                        }
                        Surface(onClick = viewModel::toggleDetailMonitored, shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
                            Icon(
                                if (item.monitored) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = "Toggle monitored",
                                tint = if (item.monitored) GlobeColors.accentFor(ServiceType.RADARR) else Color.White,
                                modifier = Modifier.padding(10.dp).size(20.dp),
                            )
                        }
                        Surface(onClick = { showDeleteDialog = true }, shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete movie", tint = GlobeColors.Error, modifier = Modifier.padding(10.dp).size(20.dp))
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
                        serviceType = ServiceType.RADARR,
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
                                item.runtimeMinutes.takeIf { it > 0 }?.let { "${it}m" },
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (item.rating > 0) RatingPill(item.rating)
                            StatusPill(if (item.hasFile) "Downloaded" else "Missing", if (item.hasFile) GlobeColors.Success else GlobeColors.Warning)
                            if (item.sizeOnDiskBytes > 0) StatusPill(GlobeFormatters.formatBytes(item.sizeOnDiskBytes), GlobeColors.accentFor(ServiceType.RADARR))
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

        item(key = "movie-card") {
            GlobeCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item.genres.forEach { MediaSpecChip(it) }
                    MediaSpecChip(item.qualityProfileName, highlight = true)
                }
                Spacer(Modifier.height(10.dp))
                Text(item.overview, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = viewModel::triggerAutomaticSearch, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Auto Search")
                    }
                    OutlinedButton(onClick = viewModel::openInteractiveSearch, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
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
                    if (item.trailerUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.trailerUrl))) } },
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Trailer")
                        }
                    }
                    if (item.imdbId.isNotBlank()) {
                        OutlinedButton(
                            onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.imdb.com/title/${item.imdbId}/"))) } },
                            shape = RoundedCornerShape(12.dp),
                        ) { Text("IMDb") }
                    }
                }
            }
        }

        // Deep MediaInfo & Custom Formats Inspector
        item(key = "file-info") {
            GlobeCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("MediaInfo & File", style = MaterialTheme.typography.titleMedium)
                    if (state.fileDetail != null && state.fileDetail!!.fileId > 0) {
                        IconButton(onClick = viewModel::deleteMovieFileOnly) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete file only", tint = GlobeColors.Error)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                val mi = state.fileDetail
                if (mi == null) {
                    Text(item.fileInfoSummary.ifBlank { "No file downloaded yet." }, style = MaterialTheme.typography.bodyMedium)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        MediaSpecChip(mi.quality, highlight = true)
                        MediaSpecChip(mi.videoResolution)
                        MediaSpecChip(mi.videoCodec)
                        MediaSpecChip(mi.hdrFormat, highlight = true)
                        MediaSpecChip(mi.audioCodec)
                        if (mi.audioChannels.isNotBlank()) MediaSpecChip("${mi.audioChannels}ch")
                        MediaSpecChip(mi.releaseGroup)
                        if (mi.customFormatScore != 0) MediaSpecChip("CF ${if (mi.customFormatScore > 0) "+${mi.customFormatScore}" else mi.customFormatScore}", highlight = true)
                    }
                    if (mi.customFormats.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text("Custom Formats: ${mi.customFormats.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = GlobeColors.GoldPrimary)
                    }
                    if (mi.subtitleLanguages.isNotBlank()) {
                        Text("Subtitles: ${mi.subtitleLanguages}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(mi.relativePath.ifBlank { item.path }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        if (state.history.isNotEmpty()) {
            item(key = "hist-hdr") { Text("Recent History", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp)) }
            items(state.history, key = { "mh-${it.id}" }) { ev ->
                GlobeCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Text(ev.sourceTitle, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${ev.eventType} · ${ev.quality} · ${GlobeFormatters.formatShortDateTime(ev.dateIso)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    if (state.showReleaseSheet) {
        InteractiveReleaseBottomSheet(
            title = item.title,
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
                    viewModel.editMovie(selectedProfile, selectedRoot, monitored, moveFiles)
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
                    Text("Remove this movie from Radarr.")
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = deleteFiles, onCheckedChange = { deleteFiles = it })
                        Text("Delete movie folder (${GlobeFormatters.formatBytes(item.sizeOnDiskBytes)})")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDeleteDialog = false; viewModel.deleteMovie(deleteFiles, onBack) }) {
                    Text("Delete", color = GlobeColors.Error)
                }
            },
            dismissButton = { TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") } },
        )
    }
}

val radarrModule = module {
    viewModel { RadarrViewModel(get()) }
}
