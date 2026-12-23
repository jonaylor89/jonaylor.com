package com.theglobe.feature.lidarr

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ManageSearch
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.theglobe.core.designsystem.GlobeCard
import com.theglobe.core.designsystem.GlobeColors
import com.theglobe.core.designsystem.GlobeLoadingState
import com.theglobe.core.designsystem.GlobePosterImage
import com.theglobe.core.designsystem.StatusPill
import com.theglobe.core.domain.ArrFilterEngine
import com.theglobe.core.domain.GlobeFormatters
import com.theglobe.core.domain.GlobeRepository
import com.theglobe.core.model.AddMediaRequest
import com.theglobe.core.model.ArrLibraryItem
import com.theglobe.core.model.LidarrAlbum
import com.theglobe.core.model.ReleaseItem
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

data class LidarrDetailUiState(
    val item: ArrLibraryItem? = null,
    val albums: ImmutableList<LidarrAlbum> = persistentListOf(),
    val releases: ImmutableList<ReleaseItem> = persistentListOf(),
    val isSearchingReleases: Boolean = false,
    val showReleaseSheet: Boolean = false,
    val statusBanner: String? = null,
)

class LidarrViewModel(private val repository: GlobeRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(ArrServiceUiState(serviceType = ServiceType.LIDARR))
    val uiState: StateFlow<ArrServiceUiState> = _uiState.asStateFlow()

    private val _detailState = MutableStateFlow(LidarrDetailUiState())
    val detailState: StateFlow<LidarrDetailUiState> = _detailState.asStateFlow()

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
                val lidarr = all.filter { it.type == ServiceType.LIDARR }
                _uiState.update { it.copy(instances = lidarr.toImmutableList()) }
                lidarr.firstOrNull()?.let { loadManagement(it.id) }
            }
        }
        viewModelScope.launch {
            repository.observeLibrary(ServiceType.LIDARR).collect { items ->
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
            repository.refreshLibrary(ServiceType.LIDARR)
                .onFailure { e -> _uiState.update { it.copy(errorMessage = e.userMessage, isLoading = false) } }
                .onSuccess { _uiState.update { it.copy(isLoading = false, errorMessage = null) } }
            _uiState.update {
                it.copy(
                    wantedMissing = repository.getArrWanted(ServiceType.LIDARR, false).getOrNull().orEmpty().toImmutableList(),
                    wantedCutoff = repository.getArrWanted(ServiceType.LIDARR, true).getOrNull().orEmpty().toImmutableList(),
                    history = repository.getArrHistory(ServiceType.LIDARR).getOrNull().orEmpty().toImmutableList(),
                    blocklist = repository.getArrBlocklist(ServiceType.LIDARR).getOrNull().orEmpty().toImmutableList(),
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
                            b.status, b.health.toImmutableList(), b.diskSpace.toImmutableList(),
                            b.profiles.toImmutableList(), b.rootFolders.toImmutableList(), b.tags.toImmutableList(),
                            b.importLists.toImmutableList(), b.tasks.toImmutableList(), b.backups.toImmutableList(),
                            b.logs.toImmutableList(),
                        ),
                    )
                }
            }
        }
    }

    fun selectTab(tab: ArrSectionTab) = _uiState.update { it.copy(activeTab = tab) }
    fun selectInstance(id: String?) { filterParams.update { it.copy(instanceId = id) }; _uiState.update { it.copy(selectedInstanceId = id) } }
    fun updateSearch(q: String) { filterParams.update { it.copy(query = q) }; _uiState.update { it.copy(searchQuery = q) } }
    fun selectFilter(f: ArrFilter) { filterParams.update { it.copy(filter = f) }; _uiState.update { it.copy(filter = f) } }
    fun selectSort(s: ArrSort) { filterParams.update { it.copy(sort = s) }; _uiState.update { it.copy(sort = s) } }
    fun toggleGridView() = _uiState.update { it.copy(isGridView = !it.isGridView) }
    fun toggleWantedCutoff(c: Boolean) = _uiState.update { it.copy(showCutoffUnmet = c) }
    fun toggleSelect(id: String) = _uiState.update { s ->
        val next = if (id in s.selectedIds) s.selectedIds - id else s.selectedIds + id
        s.copy(selectedIds = next.toImmutableSet())
    }
    fun clearSelection() = _uiState.update { it.copy(selectedIds = persistentSetOf()) }
    fun bulkMonitor(m: Boolean) { viewModelScope.launch { repository.bulkSetMonitored(rawItems.value.filter { it.compositeId in _uiState.value.selectedIds }, m); clearSelection() } }
    fun bulkSearch() { viewModelScope.launch { rawItems.value.filter { it.compositeId in _uiState.value.selectedIds }.forEach { repository.triggerAutomaticSearch(it) }; clearSelection() } }
    fun bulkDelete() { viewModelScope.launch { rawItems.value.filter { it.compositeId in _uiState.value.selectedIds }.forEach { repository.deleteArrItem(it, false) }; clearSelection() } }
    fun updateLookupQuery(q: String) = _uiState.update { it.copy(lookupQuery = q) }
    fun executeLookup() {
        val q = _uiState.value.lookupQuery
        if (q.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLookingUp = true) }
            val r = repository.lookupArrMedia(ServiceType.LIDARR, q).getOrNull().orEmpty()
            _uiState.update { it.copy(isLookingUp = false, lookupResults = r.toImmutableList()) }
        }
    }
    fun addMedia(instId: String, req: AddMediaRequest) { viewModelScope.launch { repository.addArrMedia(instId, req) } }
    fun runTask(task: String) { val id = _uiState.value.instances.firstOrNull()?.id ?: return; viewModelScope.launch { repository.runSystemTask(id, task) } }
    fun restartService() { val id = _uiState.value.instances.firstOrNull()?.id ?: return; viewModelScope.launch { repository.restartArr(id) } }

    fun loadDetail(compositeId: String) {
        viewModelScope.launch {
            repository.observeLibraryItem(compositeId).collect { item ->
                if (item != null) {
                    val albums = repository.getLidarrDetail(item.instanceId, item.remoteId).getOrNull().orEmpty()
                    _detailState.update { it.copy(item = item, albums = albums.toImmutableList()) }
                }
            }
        }
    }

    fun toggleDetailMonitored() { _detailState.value.item?.let { viewModelScope.launch { repository.toggleMonitored(it) } } }
    fun triggerAutoSearch() {
        val item = _detailState.value.item ?: return
        viewModelScope.launch { repository.triggerAutomaticSearch(item); _detailState.update { it.copy(statusBanner = "Searching releases for ${item.title}") } }
    }
    fun openInteractiveSearch() {
        val item = _detailState.value.item ?: return
        viewModelScope.launch {
            _detailState.update { it.copy(showReleaseSheet = true, isSearchingReleases = true) }
            val r = repository.interactiveSearch(item).getOrNull().orEmpty()
            _detailState.update { it.copy(isSearchingReleases = false, releases = r.toImmutableList()) }
        }
    }
    fun dismissInteractiveSearch() = _detailState.update { it.copy(showReleaseSheet = false) }
    fun grabRelease(rel: ReleaseItem, ov: Boolean) {
        val item = _detailState.value.item ?: return
        viewModelScope.launch { repository.grabRelease(item.instanceId, rel, ov); _detailState.update { it.copy(showReleaseSheet = false, statusBanner = "Grabbed ${rel.title}") } }
    }
    fun deleteArtist(onBack: () -> Unit) {
        val item = _detailState.value.item ?: return
        viewModelScope.launch { repository.deleteArrItem(item, false); onBack() }
    }
}

@Composable
fun LidarrRoute(onOpenDetail: (String) -> Unit, viewModel: LidarrViewModel = koinViewModel()) {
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
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LidarrDetailRoute(compositeId: String, onBack: () -> Unit, viewModel: LidarrViewModel = koinViewModel()) {
    LaunchedEffect(compositeId) { viewModel.loadDetail(compositeId) }
    val state by viewModel.detailState.collectAsStateWithLifecycle()
    val item = state.item
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(item?.title ?: "Artist", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
            actions = {
                if (item != null) {
                    IconButton(onClick = viewModel::toggleDetailMonitored) {
                        Icon(if (item.monitored) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, contentDescription = "Toggle monitored")
                    }
                    IconButton(onClick = { viewModel.deleteArtist(onBack) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete artist", tint = GlobeColors.Error)
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
        if (item == null) {
            GlobeLoadingState("Loading artist…")
        } else {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                state.statusBanner?.let { b ->
                    item(key = "banner") { GlobeCard(accentBorder = GlobeColors.Success) { Text(b, color = GlobeColors.Success) } }
                }
                item(key = "artist-hdr") {
                    GlobeCard {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            GlobePosterImage(item.posterUrl, item.title, ServiceType.LIDARR, Modifier.size(88.dp), cornerRadius = 10.dp)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(item.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text(item.fileInfoSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                StatusPill(GlobeFormatters.formatBytes(item.sizeOnDiskBytes), GlobeColors.accentFor(ServiceType.LIDARR))
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = viewModel::triggerAutoSearch, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Auto Search")
                            }
                            OutlinedButton(onClick = viewModel::openInteractiveSearch, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.ManageSearch, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Interactive")
                            }
                        }
                    }
                }
                item(key = "alb-hdr") { Text("Discography (${state.albums.size})", style = MaterialTheme.typography.titleMedium) }
                items(state.albums, key = { "alb-${it.id}" }) { alb ->
                    GlobeCard {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(alb.title, style = MaterialTheme.typography.titleSmall)
                                Text("${alb.releaseDate} · ${alb.trackFileCount}/${alb.trackCount} tracks · ${GlobeFormatters.formatBytes(alb.sizeOnDiskBytes)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusPill(alb.albumType, GlobeColors.accentFor(ServiceType.LIDARR))
                        }
                    }
                }
            }
        }
    }
    if (state.showReleaseSheet && item != null) {
        InteractiveReleaseBottomSheet(
            title = item.title,
            releases = state.releases,
            isLoading = state.isSearchingReleases,
            formatBytes = GlobeFormatters::formatBytes,
            onGrab = viewModel::grabRelease,
            onDismiss = viewModel::dismissInteractiveSearch,
        )
    }
}

val lidarrModule = module {
    viewModel { LidarrViewModel(get()) }
}
