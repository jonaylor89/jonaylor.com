package com.theglobe.core.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.theglobe.core.designsystem.DiskUsageBar
import com.theglobe.core.designsystem.GlobeCard
import com.theglobe.core.designsystem.GlobeColors
import com.theglobe.core.designsystem.GlobeEmptyState
import com.theglobe.core.designsystem.GlobeErrorState
import com.theglobe.core.designsystem.GlobeLoadingState
import com.theglobe.core.designsystem.GlobePosterImage
import com.theglobe.core.designsystem.ServiceBadge
import com.theglobe.core.designsystem.StatusPill
import com.theglobe.core.model.AddMediaLookupResult
import com.theglobe.core.model.AddMediaRequest
import com.theglobe.core.model.ArrLibraryItem
import com.theglobe.core.model.BlocklistItem
import com.theglobe.core.model.DiskSpaceInfo
import com.theglobe.core.model.HealthIssue
import com.theglobe.core.model.HistoryEvent
import com.theglobe.core.model.ImportListItem
import com.theglobe.core.model.LogEntry
import com.theglobe.core.model.MediaTag
import com.theglobe.core.model.QualityProfile
import com.theglobe.core.model.ReleaseItem
import com.theglobe.core.model.RootFolder
import com.theglobe.core.model.ServiceInstance
import com.theglobe.core.model.ServiceType
import com.theglobe.core.model.SystemBackupInfo
import com.theglobe.core.model.SystemStatus
import com.theglobe.core.model.SystemTaskInfo
import com.theglobe.core.model.WantedItem
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf

enum class ArrSectionTab(val label: String) {
    LIBRARY("Library"),
    WANTED("Wanted"),
    HISTORY("History"),
    BLOCKLIST("Blocklist"),
    MANAGE("Manage"),
}

enum class ArrFilter(val label: String) {
    ALL("All"),
    MONITORED("Monitored"),
    MISSING("Missing"),
    DOWNLOADED("On Disk"),
    UNMONITORED("Unmonitored"),
}

enum class ArrSort(val label: String) {
    TITLE("Title A–Z"),
    YEAR_DESC("Newest Year"),
    RATING_DESC("Highest Rated"),
    SIZE_DESC("Largest Size"),
    ADDED_DESC("Recently Added"),
}

@Immutable
data class ArrManagementUiModel(
    val status: SystemStatus? = null,
    val health: ImmutableList<HealthIssue> = persistentListOf(),
    val diskSpace: ImmutableList<DiskSpaceInfo> = persistentListOf(),
    val profiles: ImmutableList<QualityProfile> = persistentListOf(),
    val rootFolders: ImmutableList<RootFolder> = persistentListOf(),
    val tags: ImmutableList<MediaTag> = persistentListOf(),
    val importLists: ImmutableList<ImportListItem> = persistentListOf(),
    val tasks: ImmutableList<SystemTaskInfo> = persistentListOf(),
    val backups: ImmutableList<SystemBackupInfo> = persistentListOf(),
    val logs: ImmutableList<LogEntry> = persistentListOf(),
)

@Immutable
data class ArrServiceUiState(
    val serviceType: ServiceType,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val activeTab: ArrSectionTab = ArrSectionTab.LIBRARY,
    val instances: ImmutableList<ServiceInstance> = persistentListOf(),
    val selectedInstanceId: String? = null, // null = All instances
    val items: ImmutableList<ArrLibraryItem> = persistentListOf(),
    val totalLibraryCount: Int = 0,
    val searchQuery: String = "",
    val filter: ArrFilter = ArrFilter.ALL,
    val sort: ArrSort = ArrSort.TITLE,
    val isGridView: Boolean = true,
    val selectedIds: ImmutableSet<String> = persistentSetOf(),
    val wantedMissing: ImmutableList<WantedItem> = persistentListOf(),
    val wantedCutoff: ImmutableList<WantedItem> = persistentListOf(),
    val showCutoffUnmet: Boolean = false,
    val history: ImmutableList<HistoryEvent> = persistentListOf(),
    val blocklist: ImmutableList<BlocklistItem> = persistentListOf(),
    val management: ArrManagementUiModel = ArrManagementUiModel(),
    val lookupQuery: String = "",
    val lookupResults: ImmutableList<AddMediaLookupResult> = persistentListOf(),
    val isLookingUp: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ArrServiceHubScreen(
    state: ArrServiceUiState,
    onSelectTab: (ArrSectionTab) -> Unit,
    onSelectInstance: (String?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectFilter: (ArrFilter) -> Unit,
    onSelectSort: (ArrSort) -> Unit,
    onToggleGridView: () -> Unit,
    onRefresh: () -> Unit,
    onOpenDetail: (ArrLibraryItem) -> Unit,
    onToggleSelectItem: (String) -> Unit,
    onClearSelection: () -> Unit,
    onBulkMonitor: (Boolean) -> Unit,
    onBulkSearch: () -> Unit,
    onBulkDelete: () -> Unit,
    onToggleWantedMode: (Boolean) -> Unit,
    onLookupQueryChange: (String) -> Unit,
    onExecuteLookup: () -> Unit,
    onAddMedia: (String, AddMediaRequest) -> Unit,
    onRunTask: (String) -> Unit,
    onRestartService: () -> Unit,
    formatBytes: (Long) -> String,
    formatDate: (String) -> String,
    embedded: Boolean = false,
) {
    var showSortMenu by remember { mutableStateOf(false) }
    var showAddSheet by remember { mutableStateOf(false) }
    val expanded = isExpandedLayout()
    val accent = GlobeColors.accentFor(state.serviceType)
    val inSelectionMode = state.selectedIds.isNotEmpty()

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (inSelectionMode) {
                TopAppBar(
                    title = { Text("${state.selectedIds.size} selected") },
                    navigationIcon = {
                        IconButton(onClick = onClearSelection) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear selection")
                        }
                    },
                    actions = {
                        IconButton(onClick = { onBulkMonitor(true) }) {
                            Icon(Icons.Rounded.Bookmark, contentDescription = "Monitor selected")
                        }
                        IconButton(onClick = { onBulkMonitor(false) }) {
                            Icon(Icons.Rounded.BookmarkBorder, contentDescription = "Unmonitor selected")
                        }
                        IconButton(onClick = onBulkSearch) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search selected")
                        }
                        IconButton(onClick = onBulkDelete) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete selected", tint = GlobeColors.Error)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    windowInsets = if (embedded) WindowInsets(0, 0, 0, 0) else TopAppBarDefaults.windowInsets,
                )
            } else {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(state.serviceType.displayName, fontWeight = FontWeight.Bold)
                            StatusPill("${state.totalLibraryCount}", accent)
                        }
                    },
                    actions = {
                        IconButton(onClick = onToggleGridView) {
                            Icon(
                                if (state.isGridView) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                                contentDescription = "Toggle grid or list view",
                            )
                        }
                        Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(Icons.Rounded.Sort, contentDescription = "Sort library")
                            }
                            DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                ArrSort.entries.forEach { sort ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                sort.label,
                                                fontWeight = if (sort == state.sort) FontWeight.Bold else FontWeight.Normal,
                                                color = if (sort == state.sort) accent else MaterialTheme.colorScheme.onSurface,
                                            )
                                        },
                                        onClick = {
                                            onSelectSort(sort)
                                            showSortMenu = false
                                        },
                                    )
                                }
                            }
                        }
                        IconButton(onClick = onRefresh) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                    windowInsets = if (embedded) WindowInsets(0, 0, 0, 0) else TopAppBarDefaults.windowInsets,
                )
            }

            // Multi-instance selector chips (e.g. All / Radarr 1080p / Radarr 4K)
            if (state.instances.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "all-inst") {
                        FilterChip(
                            selected = state.selectedInstanceId == null,
                            onClick = { onSelectInstance(null) },
                            label = { Text("All (${state.instances.size})") },
                        )
                    }
                    items(state.instances, key = { it.id }) { inst ->
                        FilterChip(
                            selected = state.selectedInstanceId == inst.id,
                            onClick = { onSelectInstance(inst.id) },
                            label = { Text(inst.name) },
                        )
                    }
                }
            }

            PrimaryScrollableTabRow(
                selectedTabIndex = state.activeTab.ordinal,
                edgePadding = 16.dp,
                containerColor = MaterialTheme.colorScheme.background,
            ) {
                ArrSectionTab.entries.forEach { tab ->
                    Tab(
                        selected = state.activeTab == tab,
                        onClick = { onSelectTab(tab) },
                        text = { Text(tab.label, maxLines = 1) },
                    )
                }
            }

            when (state.activeTab) {
                ArrSectionTab.LIBRARY -> ArrLibraryTabBody(
                    state = state,
                    expanded = expanded,
                    onSearchQueryChange = onSearchQueryChange,
                    onSelectFilter = onSelectFilter,
                    onOpenDetail = onOpenDetail,
                    onToggleSelectItem = onToggleSelectItem,
                    onRefresh = onRefresh,
                    formatBytes = formatBytes,
                )

                ArrSectionTab.WANTED -> ArrWantedTabBody(
                    state = state,
                    onToggleCutoff = onToggleWantedMode,
                    formatDate = formatDate,
                )

                ArrSectionTab.HISTORY -> ArrHistoryTabBody(state.history, formatDate)
                ArrSectionTab.BLOCKLIST -> ArrBlocklistTabBody(state.blocklist, formatDate)
                ArrSectionTab.MANAGE -> ArrManageTabBody(
                    management = state.management,
                    onRunTask = onRunTask,
                    onRestart = onRestartService,
                    formatBytes = formatBytes,
                    formatDate = formatDate,
                )
            }
        }

        if (state.activeTab == ArrSectionTab.LIBRARY && !inSelectionMode) {
            FloatingActionButton(
                onClick = { showAddSheet = true },
                containerColor = accent,
                contentColor = Color.Black,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add new ${state.serviceType.displayName} item")
            }
        }
    }

    if (showAddSheet) {
        AddMediaBottomSheet(
            serviceType = state.serviceType,
            instances = state.instances,
            profiles = state.management.profiles,
            rootFolders = state.management.rootFolders,
            tags = state.management.tags,
            query = state.lookupQuery,
            results = state.lookupResults,
            isLoading = state.isLookingUp,
            onQueryChange = onLookupQueryChange,
            onSearch = onExecuteLookup,
            onAdd = { instId, req ->
                onAddMedia(instId, req)
                showAddSheet = false
            },
            onDismiss = { showAddSheet = false },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArrLibraryTabBody(
    state: ArrServiceUiState,
    expanded: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onSelectFilter: (ArrFilter) -> Unit,
    onOpenDetail: (ArrLibraryItem) -> Unit,
    onToggleSelectItem: (String) -> Unit,
    onRefresh: () -> Unit,
    formatBytes: (Long) -> String,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text("Filter ${state.totalLibraryCount} titles…") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = if (state.searchQuery.isNotBlank()) {
                {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                }
            } else {
                null
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(ArrFilter.entries, key = { it.name }) { f ->
                FilterChip(
                    selected = state.filter == f,
                    onClick = { onSelectFilter(f) },
                    label = { Text(f.label) },
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        when {
            state.isLoading && state.items.isEmpty() -> GlobeLoadingState("Loading ${state.serviceType.displayName} library…")
            state.errorMessage != null && state.items.isEmpty() -> GlobeErrorState(state.errorMessage, onRetry = onRefresh)
            state.items.isEmpty() -> GlobeEmptyState(
                title = "No matching items",
                subtitle = "Try clearing your filter or tap + to add new media.",
                actionLabel = "Refresh",
                onAction = onRefresh,
            )
            state.isGridView -> {
                val columns = if (expanded) GridCells.Adaptive(minSize = 132.dp) else GridCells.Fixed(3)
                LazyVerticalGrid(
                    columns = columns,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        items = state.items,
                        key = { it.compositeId },
                        contentType = { "arr_poster_card" },
                    ) { item ->
                        val selected = item.compositeId in state.selectedIds
                        ArrPosterGridCard(
                            item = item,
                            selected = selected,
                            onClick = {
                                if (state.selectedIds.isNotEmpty()) onToggleSelectItem(item.compositeId)
                                else onOpenDetail(item)
                            },
                            onLongClick = { onToggleSelectItem(item.compositeId) },
                        )
                    }
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(
                        items = state.items,
                        key = { it.compositeId },
                        contentType = { "arr_list_row" },
                    ) { item ->
                        val selected = item.compositeId in state.selectedIds
                        ArrLibraryListRow(
                            item = item,
                            selected = selected,
                            formatBytes = formatBytes,
                            onClick = {
                                if (state.selectedIds.isNotEmpty()) onToggleSelectItem(item.compositeId)
                                else onOpenDetail(item)
                            },
                            onLongClick = { onToggleSelectItem(item.compositeId) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArrPosterGridCard(
    item: ArrLibraryItem,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val accent = GlobeColors.accentFor(item.serviceType)
    val badgeColor = when {
        item.hasFile && item.availableCount >= item.itemCount -> GlobeColors.Success
        item.monitored -> GlobeColors.Warning
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .then(
                if (selected) Modifier.border(2.dp, accent, RoundedCornerShape(10.dp)) else Modifier,
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f),
        ) {
            GlobePosterImage(
                url = item.posterUrl,
                title = item.title,
                serviceType = item.serviceType,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = 10.dp,
                targetWidthPx = 210,
                targetHeightPx = 315,
                enableCrossfade = false,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))),
            )
            // Top-right monitor dot or selection check
            if (selected) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = "Selected",
                    tint = accent,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .background(Color.Black.copy(alpha = 0.7f), CircleShape),
                )
            } else {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(badgeColor),
                )
            }
            Text(
                text = when (item.serviceType) {
                    ServiceType.SONARR -> "${item.availableCount}/${item.itemCount}"
                    ServiceType.RADARR -> if (item.hasFile) "Ready" else "Missing"
                    ServiceType.LIDARR -> "${item.itemCount} alb"
                    else -> ""
                },
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "${item.year} · ${item.networkOrStudio.ifBlank { item.status }}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArrLibraryListRow(
    item: ArrLibraryItem,
    selected: Boolean,
    formatBytes: (Long) -> String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val accent = GlobeColors.accentFor(item.serviceType)
    GlobeCard(
        accentBorder = if (selected) accent else null,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            GlobePosterImage(
                url = item.posterUrl,
                title = item.title,
                serviceType = item.serviceType,
                modifier = Modifier.size(width = 48.dp, height = 72.dp),
                cornerRadius = 8.dp,
                targetWidthPx = 128,
                targetHeightPx = 192,
                enableCrossfade = false,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${item.year} · ${item.networkOrStudio} · ${item.qualityProfileName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(
                        text = if (item.hasFile) formatBytes(item.sizeOnDiskBytes) else "Missing",
                        color = if (item.hasFile) GlobeColors.Success else GlobeColors.Warning,
                    )
                    StatusPill(
                        text = if (item.monitored) "Monitored" else "Unmonitored",
                        color = if (item.monitored) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ArrWantedTabBody(
    state: ArrServiceUiState,
    onToggleCutoff: (Boolean) -> Unit,
    formatDate: (String) -> String,
) {
    val list = if (state.showCutoffUnmet) state.wantedCutoff else state.wantedMissing
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = !state.showCutoffUnmet,
                onClick = { onToggleCutoff(false) },
                label = { Text("Missing (${state.wantedMissing.size})") },
            )
            FilterChip(
                selected = state.showCutoffUnmet,
                onClick = { onToggleCutoff(true) },
                label = { Text("Cutoff Unmet (${state.wantedCutoff.size})") },
            )
        }
        if (list.isEmpty()) {
            GlobeEmptyState("All Caught Up", "No missing or cutoff-unmet items in this view.")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(list, key = { "${it.instanceId}:${it.id}:${it.isCutoffUnmet}" }) { item ->
                    GlobeCard {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                StatusPill(item.qualityCurrent.ifBlank { "Missing" }, GlobeColors.Warning)
                                Text(formatDate(item.airDateIso), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArrHistoryTabBody(history: ImmutableList<HistoryEvent>, formatDate: (String) -> String) {
    if (history.isEmpty()) {
        GlobeEmptyState("No History Yet", "Grabs, imports, and renames will appear here.")
        return
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(history, key = { "${it.instanceId}:${it.id}" }) { ev ->
            GlobeCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(ev.mediaTitle, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.width(8.dp))
                    StatusPill(
                        text = ev.eventType.replace("downloadFolder", ""),
                        color = when {
                            ev.eventType.contains("Failed", true) -> GlobeColors.Error
                            ev.eventType.contains("Imported", true) -> GlobeColors.Success
                            else -> GlobeColors.Info
                        },
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(ev.sourceTitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(
                    "${ev.quality} · ${ev.indexer.ifBlank { ev.downloadClient }} · ${formatDate(ev.dateIso)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ArrBlocklistTabBody(blocklist: ImmutableList<BlocklistItem>, formatDate: (String) -> String) {
    if (blocklist.isEmpty()) {
        GlobeEmptyState("Blocklist Empty", "Failed or rejected releases you blocklist appear here.")
        return
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(blocklist, key = { "${it.instanceId}:${it.id}" }) { b ->
            GlobeCard(accentBorder = GlobeColors.Error) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(b.mediaTitle, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1)
                    StatusPill(b.protocol.uppercase(), GlobeColors.Error)
                }
                Spacer(Modifier.height(4.dp))
                Text(b.sourceTitle, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(
                    "${b.message} · ${b.indexer} · ${formatDate(b.dateIso)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = GlobeColors.Warning,
                )
            }
        }
    }
}

@Composable
private fun ArrManageTabBody(
    management: ArrManagementUiModel,
    onRunTask: (String) -> Unit,
    onRestart: () -> Unit,
    formatBytes: (Long) -> String,
    formatDate: (String) -> String,
    embedded: Boolean = false,
) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        management.status?.let { st ->
            item(key = "sys-status") {
                GlobeCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("${st.appName} v${st.version}", style = MaterialTheme.typography.titleMedium)
                            Text("${st.osName} · branch ${st.branch}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(onClick = onRestart) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Restart")
                        }
                    }
                }
            }
        }

        if (management.health.isNotEmpty()) {
            item(key = "sys-health") {
                GlobeCard(accentBorder = GlobeColors.Warning) {
                    Text("Health Checks", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    management.health.forEach { h ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 3.dp)) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = GlobeColors.Warning, modifier = Modifier.size(16.dp))
                            Text("${h.source}: ${h.message}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        if (management.diskSpace.isNotEmpty()) {
            item(key = "sys-disk") {
                GlobeCard {
                    Text("Disk Space", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        management.diskSpace.forEach { d ->
                            DiskUsageBar(d.label, formatBytes(d.freeSpaceBytes), formatBytes(d.totalSpaceBytes), d.usedFraction)
                        }
                    }
                }
            }
        }

        item(key = "sys-profiles-roots") {
            GlobeCard {
                Text("Quality Profiles, Root Folders & Tags", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                management.profiles.forEach { p ->
                    Text("• ${p.name} (cutoff: ${p.cutoffName.ifBlank { "Default" }})", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(6.dp))
                management.rootFolders.forEach { r ->
                    Text("• ${r.path} — ${formatBytes(r.freeSpaceBytes)} free", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (management.tags.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Tags: ${management.tags.joinToString(", ") { "#${it.label}" }}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                if (management.importLists.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Import Lists: ${management.importLists.joinToString(", ") { it.name }}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        if (management.tasks.isNotEmpty()) {
            item(key = "sys-tasks") {
                GlobeCard {
                    Text("Scheduled Tasks", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    management.tasks.forEach { task ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(task.name, style = MaterialTheme.typography.bodyMedium)
                                Text("Every ${task.intervalMinutes}m · Last: ${task.lastDuration}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onRunTask(task.taskName) }) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Run ${task.name}")
                            }
                        }
                    }
                }
            }
        }

        if (management.backups.isNotEmpty()) {
            item(key = "sys-backups") {
                GlobeCard {
                    Text("Backups", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    management.backups.forEach { b ->
                        Text("${b.name} (${formatBytes(b.sizeBytes)}) · ${formatDate(b.timeIso)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        if (management.logs.isNotEmpty()) {
            item(key = "sys-logs") {
                GlobeCard {
                    Text("Recent Logs", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    management.logs.forEach { log ->
                        Text("[${log.level}] ${log.logger}: ${log.message}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(3.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InteractiveReleaseBottomSheet(
    title: String,
    releases: ImmutableList<ReleaseItem>,
    isLoading: Boolean,
    formatBytes: (Long) -> String,
    onGrab: (ReleaseItem, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var protocolFilter by remember { mutableStateOf("all") }
    var showRejected by remember { mutableStateOf(true) }
    var sortBySeeders by remember { mutableStateOf(true) }

    val filtered = remember(releases, protocolFilter, showRejected, sortBySeeders) {
        releases
            .filter { protocolFilter == "all" || it.protocol.equals(protocolFilter, true) }
            .filter { showRejected || it.approved }
            .sortedWith(
                if (sortBySeeders) {
                    compareByDescending<ReleaseItem> { it.approved }
                        .thenByDescending { it.customFormatScore }
                        .thenByDescending { it.seeders ?: 0 }
                } else {
                    compareByDescending<ReleaseItem> { it.sizeBytes }
                },
            )
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            Text("Interactive Search · $title", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = protocolFilter == "all", onClick = { protocolFilter = "all" }, label = { Text("All") })
                FilterChip(selected = protocolFilter == "torrent", onClick = { protocolFilter = "torrent" }, label = { Text("Torrent") })
                FilterChip(selected = protocolFilter == "usenet", onClick = { protocolFilter = "usenet" }, label = { Text("Usenet") })
                FilterChip(selected = sortBySeeders, onClick = { sortBySeeders = !sortBySeeders }, label = { Text(if (sortBySeeders) "Score/Seeds" else "Size") })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = showRejected, onCheckedChange = { showRejected = it })
                Text("Show rejected releases (override enabled)", style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(6.dp))
            if (isLoading) {
                Box(Modifier.fillMaxWidth().height(200.dp)) { GlobeLoadingState("Searching indexers…") }
            } else {
                LazyColumn(
                    modifier = Modifier.height(420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(filtered, key = { it.guid }) { rel ->
                        GlobeCard(accentBorder = if (rel.approved) GlobeColors.Success else GlobeColors.Warning) {
                            Text(rel.title, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                StatusPill(rel.quality, GlobeColors.CyanSecondary)
                                StatusPill(formatBytes(rel.sizeBytes), MaterialTheme.colorScheme.onSurfaceVariant)
                                if (rel.seeders != null) {
                                    StatusPill("${rel.seeders}S / ${rel.leechers ?: 0}L", GlobeColors.Success)
                                } else {
                                    StatusPill("USENET", GlobeColors.GoldPrimary)
                                }
                                if (rel.customFormatScore != 0) {
                                    StatusPill("CF ${if (rel.customFormatScore > 0) "+" else ""}${rel.customFormatScore}", GlobeColors.Info)
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("${rel.indexerName} · ${rel.ageDays}d old", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (rel.rejections.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Rejected: ${rel.rejections.joinToString("; ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GlobeColors.Warning,
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                Button(onClick = { onGrab(rel, !rel.approved) }) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (rel.approved) "Grab" else "Grab (Override)")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddMediaBottomSheet(
    serviceType: ServiceType,
    instances: ImmutableList<ServiceInstance>,
    profiles: ImmutableList<QualityProfile>,
    rootFolders: ImmutableList<RootFolder>,
    tags: ImmutableList<MediaTag>,
    query: String,
    results: ImmutableList<AddMediaLookupResult>,
    isLoading: Boolean,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onAdd: (String, AddMediaRequest) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedInstanceId by remember { mutableStateOf(instances.firstOrNull()?.id.orEmpty()) }
    var selectedProfileId by remember { mutableStateOf(profiles.firstOrNull()?.id ?: 1) }
    var selectedRootPath by remember { mutableStateOf(rootFolders.firstOrNull()?.path ?: "/data/media") }
    var monitorMode by remember { mutableStateOf("all") }
    var searchOnAdd by remember { mutableStateOf(true) }
    var selectedTagIds by remember { mutableStateOf(setOf<Int>()) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Add to ${serviceType.displayName}", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Search title, TVDB, TMDB…") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = onSearch) {
                    Icon(Icons.Rounded.Search, contentDescription = "Lookup")
                }
            }

            if (profiles.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(profiles, key = { it.id }) { p ->
                        FilterChip(
                            selected = selectedProfileId == p.id,
                            onClick = { selectedProfileId = p.id },
                            label = { Text(p.name) },
                        )
                    }
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf("all", "future", "missing", "none"), key = { it }) { mode ->
                    FilterChip(
                        selected = monitorMode == mode,
                        onClick = { monitorMode = mode },
                        label = { Text("Monitor: $mode") },
                    )
                }
            }
            if (tags.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(tags, key = { it.id }) { t ->
                        FilterChip(
                            selected = t.id in selectedTagIds,
                            onClick = {
                                selectedTagIds = if (t.id in selectedTagIds) selectedTagIds - t.id else selectedTagIds + t.id
                            },
                            label = { Text("#${t.label}") },
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Search immediately on add", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = searchOnAdd, onCheckedChange = { searchOnAdd = it })
            }

            if (isLoading) {
                Box(Modifier.fillMaxWidth().height(160.dp)) { GlobeLoadingState("Searching metadata…") }
            } else {
                LazyColumn(
                    modifier = Modifier.height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(results, key = { it.externalId + it.title }) { res ->
                        GlobeCard {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                GlobePosterImage(
                                    url = res.posterUrl,
                                    title = res.title,
                                    serviceType = serviceType,
                                    modifier = Modifier.size(width = 44.dp, height = 64.dp),
                                    cornerRadius = 6.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${res.title} (${res.year})", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(res.overview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                TextButton(
                                    onClick = {
                                        onAdd(
                                            selectedInstanceId.ifBlank { instances.firstOrNull()?.id.orEmpty() },
                                            AddMediaRequest(
                                                externalId = res.externalId,
                                                title = res.title,
                                                qualityProfileId = selectedProfileId,
                                                rootFolderPath = selectedRootPath,
                                                monitorMode = monitorMode,
                                                tags = selectedTagIds.toList(),
                                                searchOnAdd = searchOnAdd,
                                            ),
                                        )
                                    },
                                ) {
                                    Text(if (res.alreadyInLibrary) "Added" else "Add")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
