package com.theglobe.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import com.theglobe.core.designsystem.CinemaPosterCard
import com.theglobe.core.designsystem.DiskUsageBar
import com.theglobe.core.designsystem.GlobeCard
import com.theglobe.core.designsystem.GlobeColors
import com.theglobe.core.designsystem.GlobeEmptyState
import com.theglobe.core.designsystem.GlobeErrorState
import com.theglobe.core.designsystem.GlobeLoadingState
import com.theglobe.core.designsystem.GlobePosterImage
import com.theglobe.core.designsystem.MediaSpecChip
import com.theglobe.core.designsystem.SectionHeader
import com.theglobe.core.designsystem.ServiceBadge
import com.theglobe.core.designsystem.SpeedSparklineChart
import com.theglobe.core.designsystem.StatusPill
import com.theglobe.core.domain.AdaptivePoller
import com.theglobe.core.domain.GlobeFormatters
import com.theglobe.core.domain.GlobeRepository
import com.theglobe.core.model.DashboardWidgetConfig
import com.theglobe.core.model.DashboardWidgetType
import com.theglobe.core.model.DiskSpaceInfo
import com.theglobe.core.model.HealthIssue
import com.theglobe.core.model.HistoryEvent
import com.theglobe.core.model.MediaRecentlyAddedItem
import com.theglobe.core.model.MediaSession
import com.theglobe.core.model.SeerrDiscoverItem
import com.theglobe.core.model.ServiceInstance
import com.theglobe.core.model.ServiceType
import com.theglobe.core.model.SpeedSample
import com.theglobe.core.model.UnifiedQueueItem
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

@Immutable
data class DashboardUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val widgets: ImmutableList<DashboardWidgetConfig> = persistentListOf(),
    val instances: ImmutableList<ServiceInstance> = persistentListOf(),
    val queueItems: ImmutableList<UnifiedQueueItem> = persistentListOf(),
    val speedHistory: ImmutableList<SpeedSample> = persistentListOf(),
    val totalDownloadSpeed: Long = 0L,
    val totalUploadSpeed: Long = 0L,
    val mediaSessions: ImmutableList<MediaSession> = persistentListOf(),
    val recentlyAdded: ImmutableList<MediaRecentlyAddedItem> = persistentListOf(),
    val trending: ImmutableList<SeerrDiscoverItem> = persistentListOf(),
    val diskSpaces: ImmutableList<DiskSpaceInfo> = persistentListOf(),
    val healthIssues: ImmutableList<HealthIssue> = persistentListOf(),
    val recentHistory: ImmutableList<HistoryEvent> = persistentListOf(),
)

class DashboardViewModel(
    private val repository: GlobeRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(DashboardUiState())
    val state: StateFlow<DashboardUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                repository.settingsFlow,
                repository.activeInstancesFlow,
                repository.observeUnifiedQueue(),
                repository.speedHistory,
                repository.observeMediaSessions(),
            ) { settings, instances, queue, speeds, sessions ->
                DashboardCoreSlice(settings.dashboardWidgets, instances, queue, speeds, sessions)
            }.combine(
                combine(
                    repository.recentlyAdded,
                    repository.trendingDiscover,
                    repository.observeDiskSpace(),
                    repository.observeHealthIssues(),
                    repository.observeRecentHistory(),
                ) { recent, trending, disks, health, history ->
                    DashboardAuxSlice(recent, trending, disks, health, history)
                },
            ) { core, aux ->
                _state.value.copy(
                    isLoading = false,
                    widgets = core.widgets.sortedBy { it.order }.toImmutableList(),
                    instances = core.instances.toImmutableList(),
                    queueItems = core.queue.toImmutableList(),
                    speedHistory = core.speeds.toImmutableList(),
                    totalDownloadSpeed = core.speeds.lastOrNull()?.downloadBytesPerSec ?: 0L,
                    totalUploadSpeed = core.speeds.lastOrNull()?.uploadBytesPerSec ?: 0L,
                    mediaSessions = core.sessions.toImmutableList(),
                    recentlyAdded = aux.recentlyAdded.take(10).toImmutableList(),
                    trending = aux.trending.take(10).toImmutableList(),
                    diskSpaces = aux.disks.toImmutableList(),
                    healthIssues = aux.health.toImmutableList(),
                    recentHistory = aux.history.take(5).toImmutableList(),
                )
            }.collect { next ->
                _state.value = next
            }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(isRefreshing = true, errorMessage = null) }
            runCatching { repository.refreshDashboardAndQueues() }
                .onFailure { e -> _state.update { it.copy(errorMessage = e.message ?: "Refresh failed") } }
            _state.update { it.copy(isRefreshing = false, isLoading = false) }
        }
    }

    fun pollLiveWidgets() {
        viewModelScope.launch {
            runCatching {
                repository.refreshActivity()
                repository.getMediaOverview()
            }
        }
    }

    fun toggleWidget(type: DashboardWidgetType, visible: Boolean) {
        viewModelScope.launch {
            val updated = _state.value.widgets.map {
                if (it.type == type) it.copy(visible = visible) else it
            }
            repository.settingsStore.updateDashboardWidgets(updated)
        }
    }

    fun moveWidget(type: DashboardWidgetType, delta: Int) {
        viewModelScope.launch {
            val list = _state.value.widgets.toMutableList()
            val idx = list.indexOfFirst { it.type == type }
            val target = (idx + delta).coerceIn(0, list.lastIndex)
            if (idx >= 0 && idx != target) {
                val item = list.removeAt(idx)
                list.add(target, item)
                val reindexed = list.mapIndexed { i, cfg -> cfg.copy(order = i) }
                repository.settingsStore.updateDashboardWidgets(reindexed)
            }
        }
    }

    private data class DashboardCoreSlice(
        val widgets: List<DashboardWidgetConfig>,
        val instances: List<ServiceInstance>,
        val queue: List<UnifiedQueueItem>,
        val speeds: List<SpeedSample>,
        val sessions: List<MediaSession>,
    )

    private data class DashboardAuxSlice(
        val recentlyAdded: List<MediaRecentlyAddedItem>,
        val trending: List<SeerrDiscoverItem>,
        val disks: List<DiskSpaceInfo>,
        val health: List<HealthIssue>,
        val history: List<HistoryEvent>,
    )
}

@Composable
fun DashboardRoute(
    onOpenActivity: () -> Unit,
    onOpenDiscover: () -> Unit,
    onOpenDiscoverDetail: (String, Int) -> Unit,
    onOpenService: (ServiceType) -> Unit,
    onOpenSettings: () -> Unit,
    embedded: Boolean = false,
    viewModel: DashboardViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            AdaptivePoller.ticker(activeIntervalMs = 5_000L, idleIntervalMs = 15_000L) {
                state.queueItems.isNotEmpty() || state.mediaSessions.isNotEmpty()
            }.collect { tick ->
                if (tick > 0) viewModel.pollLiveWidgets()
            }
        }
    }

    DashboardScreen(
        state = state,
        onRefresh = viewModel::refresh,
        onToggleWidget = viewModel::toggleWidget,
        onMoveWidget = viewModel::moveWidget,
        onOpenActivity = onOpenActivity,
        onOpenDiscover = onOpenDiscover,
        onOpenDiscoverDetail = onOpenDiscoverDetail,
        onOpenService = onOpenService,
        onOpenSettings = onOpenSettings,
        embedded = embedded,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    state: DashboardUiState,
    onRefresh: () -> Unit,
    onToggleWidget: (DashboardWidgetType, Boolean) -> Unit,
    onMoveWidget: (DashboardWidgetType, Int) -> Unit,
    onOpenActivity: () -> Unit,
    onOpenDiscover: () -> Unit,
    onOpenDiscoverDetail: (String, Int) -> Unit,
    onOpenService: (ServiceType) -> Unit,
    onOpenSettings: () -> Unit,
    embedded: Boolean = false,
) {
    var showCustomizeSheet by remember { mutableStateOf(false) }
    val isWide = LocalConfiguration.current.screenWidthDp >= 700

    Column(modifier = Modifier.fillMaxSize()) {
        if (!embedded) {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Home", fontWeight = FontWeight.Bold)
                        StatusPill("${state.instances.size} ONLINE", GlobeColors.Success)
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh dashboard")
                    }
                    IconButton(onClick = { showCustomizeSheet = true }) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Customize dashboard widgets")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh server overview")
                }
                IconButton(onClick = { showCustomizeSheet = true }) {
                    Icon(Icons.Rounded.Tune, contentDescription = "Customize widgets")
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                state.isLoading && state.instances.isEmpty() -> GlobeLoadingState("Connecting to your stack…")
                state.errorMessage != null && state.instances.isEmpty() -> GlobeErrorState(state.errorMessage, onRetry = onRefresh)
                state.instances.isEmpty() -> GlobeEmptyState(
                    title = "No Services Connected",
                    subtitle = "Add Sonarr, Radarr, Jellyfin, Seerr, or Transmission in Settings to bring your command center online.",
                    actionLabel = "Add Services",
                    onAction = onOpenSettings,
                )
                else -> {
                    val visibleWidgets = state.widgets.filter { it.visible }
                    if (isWide) {
                        val rows = visibleWidgets.chunked(2)
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(rows, key = { pair -> pair.joinToString("-") { it.type.name } }) { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    pair.forEach { widget ->
                                        Column(modifier = Modifier.weight(1f)) {
                                            DashboardWidgetRenderer(
                                                type = widget.type,
                                                state = state,
                                                onOpenActivity = onOpenActivity,
                                                onOpenDiscover = onOpenDiscover,
                                                onOpenDiscoverDetail = onOpenDiscoverDetail,
                                                onOpenService = onOpenService,
                                            )
                                        }
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(visibleWidgets, key = { it.type.name }) { widget ->
                                DashboardWidgetRenderer(
                                    type = widget.type,
                                    state = state,
                                    onOpenActivity = onOpenActivity,
                                    onOpenDiscover = onOpenDiscover,
                                    onOpenDiscoverDetail = onOpenDiscoverDetail,
                                    onOpenService = onOpenService,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomizeSheet) {
        ModalBottomSheet(onDismissRequest = { showCustomizeSheet = false }) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Customize Home Widgets", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Toggle visibility and reorder cards on your Home view.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.widgets.forEachIndexed { idx, w ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(w.type.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onMoveWidget(w.type, -1) }, enabled = idx > 0) {
                            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move up")
                        }
                        IconButton(onClick = { onMoveWidget(w.type, 1) }, enabled = idx < state.widgets.lastIndex) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move down")
                        }
                        Switch(checked = w.visible, onCheckedChange = { onToggleWidget(w.type, it) })
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun DashboardWidgetRenderer(
    type: DashboardWidgetType,
    state: DashboardUiState,
    onOpenActivity: () -> Unit,
    onOpenDiscover: () -> Unit,
    onOpenDiscoverDetail: (String, Int) -> Unit,
    onOpenService: (ServiceType) -> Unit,
) {
    when (type) {
        DashboardWidgetType.NOW_PLAYING -> NowPlayingWidget(state.mediaSessions) { onOpenService(ServiceType.JELLYFIN) }
        DashboardWidgetType.ACTIVITY_QUEUE -> ActivityQueueWidget(state, onOpenActivity)
        DashboardWidgetType.RECENTLY_ADDED -> RecentlyAddedWidget(state.recentlyAdded) { onOpenService(ServiceType.JELLYFIN) }
        DashboardWidgetType.DISCOVER_TRENDING -> DiscoverTrendingWidget(state.trending, onOpenDiscover, onOpenDiscoverDetail)
        DashboardWidgetType.DISK_SPACE -> DiskSpaceWidget(state.diskSpaces)
        DashboardWidgetType.RECENT_DOWNLOADS -> RecentHistoryWidget(state.recentHistory)
        DashboardWidgetType.HEALTH_WARNINGS -> HealthWarningsWidget(state.healthIssues)
        DashboardWidgetType.SERVER_STATUS -> ServerStatusWidget(state.instances, onOpenService)
    }
}

@Composable
private fun NowPlayingWidget(
    sessions: ImmutableList<MediaSession>,
    onOpenMedia: () -> Unit,
) {
    GlobeCard(onClick = onOpenMedia) {
        SectionHeader(
            title = "Now Playing",
            eyebrow = if (sessions.isEmpty()) "STANDBY" else "${sessions.size} ACTIVE STREAM${if (sessions.size == 1) "" else "S"}",
            actionLabel = "Media",
            onAction = onOpenMedia,
        )
        Spacer(Modifier.height(10.dp))
        if (sessions.isEmpty()) {
            Text("No active streams on your media server.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            sessions.forEach { s ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlobePosterImage(
                        url = s.posterUrl,
                        title = s.title,
                        serviceType = s.serviceType,
                        modifier = Modifier.size(width = 48.dp, height = 72.dp),
                        cornerRadius = 10.dp,
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = GlobeColors.CyanSecondary, modifier = Modifier.size(16.dp))
                            Text(s.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(
                            "${s.userName} · ${s.subtitle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        MediaSpecChip(s.streamSummary, highlight = !s.isTranscoding)
                        LinearProgressIndicator(
                            progress = { s.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)),
                            color = GlobeColors.CyanSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityQueueWidget(
    state: DashboardUiState,
    onOpenActivity: () -> Unit,
) {
    GlobeCard(onClick = onOpenActivity) {
        SectionHeader(
            title = "Activity & Speeds",
            eyebrow = "${state.queueItems.size} IN QUEUE",
            actionLabel = "Queue",
            onAction = onOpenActivity,
        )
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.ArrowDownward, contentDescription = null, tint = GlobeColors.CyanSecondary, modifier = Modifier.size(16.dp))
                Text(
                    GlobeFormatters.formatSpeed(state.totalDownloadSpeed),
                    style = MaterialTheme.typography.titleMedium,
                    color = GlobeColors.CyanSecondary,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.ArrowUpward, contentDescription = null, tint = GlobeColors.EmeraldTertiary, modifier = Modifier.size(16.dp))
                Text(
                    GlobeFormatters.formatSpeed(state.totalUploadSpeed),
                    style = MaterialTheme.typography.titleMedium,
                    color = GlobeColors.EmeraldTertiary,
                )
            }
        }
        if (state.speedHistory.size >= 2) {
            Spacer(Modifier.height(10.dp))
            SpeedSparklineChart(samples = state.speedHistory)
        }
        if (state.queueItems.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            state.queueItems.take(3).forEach { q ->
                Column(modifier = Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(q.title, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        Text("${(q.progress * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = GlobeColors.CyanSecondary)
                    }
                    LinearProgressIndicator(
                        progress = { q.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)),
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentlyAddedWidget(
    items: ImmutableList<MediaRecentlyAddedItem>,
    onOpenMedia: () -> Unit,
) {
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(
            title = "Recently Added",
            eyebrow = "JELLYFIN LIBRARY",
            actionLabel = "Media",
            onAction = onOpenMedia,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items, key = { it.id }) { item ->
                CinemaPosterCard(
                    title = item.title,
                    subtitle = item.year.takeIf { it > 0 }?.toString().orEmpty(),
                    posterUrl = item.posterUrl,
                    serviceType = item.serviceType,
                    rating = item.rating,
                    width = 112.dp,
                    onClick = onOpenMedia,
                )
            }
        }
    }
}

@Composable
private fun DiscoverTrendingWidget(
    items: ImmutableList<SeerrDiscoverItem>,
    onOpenDiscover: () -> Unit,
    onOpenDetail: (String, Int) -> Unit,
) {
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(
            title = "Trending on Discover",
            eyebrow = "SEERR",
            actionLabel = "Explore",
            onAction = onOpenDiscover,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items, key = { "dash-tr-${it.mediaType}-${it.tmdbId}" }) { item ->
                CinemaPosterCard(
                    title = item.title,
                    subtitle = item.year.takeIf { it > 0 }?.toString().orEmpty(),
                    posterUrl = item.posterUrl,
                    serviceType = ServiceType.SEERR,
                    rating = item.rating,
                    width = 112.dp,
                    onClick = { onOpenDetail(item.mediaType, item.tmdbId) },
                )
            }
        }
    }
}

@Composable
private fun DiskSpaceWidget(disks: ImmutableList<DiskSpaceInfo>) {
    GlobeCard {
        SectionHeader(title = "Storage", eyebrow = "DISK CAPACITY")
        Spacer(Modifier.height(10.dp))
        if (disks.isEmpty()) {
            Text("No storage telemetry reported yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                disks.distinctBy { it.path }.take(4).forEach { d ->
                    DiskUsageBar(
                        label = d.label.ifBlank { d.path },
                        freeFormatted = GlobeFormatters.formatBytes(d.freeSpaceBytes),
                        totalFormatted = GlobeFormatters.formatBytes(d.totalSpaceBytes),
                        usedFraction = d.usedFraction,
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentHistoryWidget(history: ImmutableList<HistoryEvent>) {
    GlobeCard {
        SectionHeader(title = "Recent Downloads", eyebrow = "HISTORY")
        Spacer(Modifier.height(8.dp))
        if (history.isEmpty()) {
            Text("No recent grab or import events.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            history.forEach { h ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(h.mediaTitle, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${h.eventType} · ${h.quality}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    ServiceBadge(h.serviceType)
                }
            }
        }
    }
}

@Composable
private fun HealthWarningsWidget(issues: ImmutableList<HealthIssue>) {
    GlobeCard(accentBorder = if (issues.isNotEmpty()) GlobeColors.Warning else null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                imageVector = if (issues.isEmpty()) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                contentDescription = null,
                tint = if (issues.isEmpty()) GlobeColors.Success else GlobeColors.Warning,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = if (issues.isEmpty()) "All Services Healthy" else "Health Warnings (${issues.size})",
                style = MaterialTheme.typography.titleMedium,
            )
        }
        if (issues.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            issues.take(4).forEach { issue ->
                Column(modifier = Modifier.padding(vertical = 3.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        ServiceBadge(issue.serviceType)
                        Text(issue.source, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(issue.message, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun ServerStatusWidget(
    instances: ImmutableList<ServiceInstance>,
    onOpenService: (ServiceType) -> Unit,
) {
    GlobeCard {
        SectionHeader(title = "Stack Status", eyebrow = "${instances.size} CONNECTED")
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            instances.forEach { inst ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        ServiceBadge(inst.type, label = inst.name)
                        if (inst.detectedVersion.isNotBlank()) {
                            Text("v${inst.detectedVersion}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    StatusPill(inst.activeRoute.name, GlobeColors.Success)
                }
            }
        }
    }
}

val dashboardModule = module {
    viewModel { DashboardViewModel(get()) }
}
