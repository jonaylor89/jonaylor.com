package com.theglobe.feature.activity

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
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import com.theglobe.core.designsystem.GlobeCard
import com.theglobe.core.designsystem.GlobeColors
import com.theglobe.core.designsystem.GlobeEmptyState
import com.theglobe.core.designsystem.ServiceBadge
import com.theglobe.core.designsystem.SpeedSparklineChart
import com.theglobe.core.designsystem.StatusPill
import com.theglobe.core.domain.AdaptivePoller
import com.theglobe.core.domain.GlobeFormatters
import com.theglobe.core.domain.GlobeRepository
import com.theglobe.core.model.DownloadClientSummary
import com.theglobe.core.model.ManualImportCandidate
import com.theglobe.core.model.QueueItemStatus
import com.theglobe.core.model.ServiceCategory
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
data class ActivityUiState(
    val queueItems: ImmutableList<UnifiedQueueItem> = persistentListOf(),
    val clientSummaries: ImmutableList<DownloadClientSummary> = persistentListOf(),
    val speedHistory: ImmutableList<SpeedSample> = persistentListOf(),
    val selectedInstanceFilter: String? = null,
    val totalDownloadSpeed: Long = 0L,
    val totalUploadSpeed: Long = 0L,
    val isRefreshing: Boolean = false,
    val manualImportInstanceId: String? = null,
    val manualImportCandidates: ImmutableList<ManualImportCandidate> = persistentListOf(),
    val isLoadingManualImport: Boolean = false,
    val banner: String? = null,
)

class ActivityViewModel(private val repository: GlobeRepository) : ViewModel() {
    private val _state = MutableStateFlow(ActivityUiState())
    val state: StateFlow<ActivityUiState> = _state.asStateFlow()
    private val selectedFilter = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            combine(
                repository.observeUnifiedQueue(),
                repository.clientSummaries,
                repository.speedHistory,
                selectedFilter,
            ) { queue, summaries, speeds, filter ->
                val filtered = if (filter == null) queue else queue.filter { it.instanceId == filter }
                _state.value.copy(
                    queueItems = filtered.toImmutableList(),
                    clientSummaries = summaries.toImmutableList(),
                    speedHistory = speeds.toImmutableList(),
                    selectedInstanceFilter = filter,
                    totalDownloadSpeed = speeds.lastOrNull()?.downloadBytesPerSec ?: 0L,
                    totalUploadSpeed = speeds.lastOrNull()?.uploadBytesPerSec ?: 0L,
                )
            }.collect { _state.value = it }
        }
        refresh()
    }

    fun refresh(isPull: Boolean = false) {
        viewModelScope.launch {
            if (isPull) _state.update { it.copy(isRefreshing = true) }
            repository.refreshActivity()
            if (isPull) _state.update { it.copy(isRefreshing = false) }
        }
    }

    fun selectFilter(instanceId: String?) {
        selectedFilter.value = instanceId
    }

    fun togglePauseItem(item: UnifiedQueueItem) {
        val pause = item.status != QueueItemStatus.PAUSED
        viewModelScope.launch {
            repository.pauseOrResumeQueueItem(item, pause)
            _state.update { it.copy(banner = "${if (pause) "Paused" else "Resumed"} ${item.title.take(36)}") }
        }
    }

    fun pauseOrResumeAll(pause: Boolean) {
        val clients = _state.value.clientSummaries
        viewModelScope.launch {
            clients.forEach { repository.pauseOrResumeClient(it.instanceId, pause) }
            _state.update { it.copy(banner = if (pause) "All download clients paused" else "All download clients resumed") }
        }
    }

    fun setSpeedLimit(bytesPerSec: Long) {
        val clients = _state.value.clientSummaries
        viewModelScope.launch {
            clients.forEach { repository.setClientSpeedLimit(it.instanceId, bytesPerSec) }
            val label = if (bytesPerSec <= 0L) "Unlimited" else GlobeFormatters.formatSpeed(bytesPerSec)
            _state.update { it.copy(banner = "Speed limit set to $label") }
        }
    }

    fun removeItem(item: UnifiedQueueItem, blocklist: Boolean, deleteFiles: Boolean) {
        viewModelScope.launch {
            repository.removeQueueItem(item, blocklist, deleteFiles)
            _state.update { it.copy(banner = if (blocklist) "Removed & blocklisted" else "Removed from queue") }
        }
    }

    fun addDownload(uri: String, category: String) {
        val target = _state.value.selectedInstanceFilter
            ?: _state.value.clientSummaries.firstOrNull()?.instanceId
            ?: return
        viewModelScope.launch {
            repository.addDownloadToClient(target, uri, category)
                .onSuccess { _state.update { it.copy(banner = "Added download to queue") } }
                .onFailure { e -> _state.update { it.copy(banner = e.userMessage) } }
        }
    }

    fun openManualImport(item: UnifiedQueueItem) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    manualImportInstanceId = item.instanceId,
                    manualImportCandidates = persistentListOf(),
                    isLoadingManualImport = true,
                )
            }
            repository.getManualImportCandidates(item.instanceId, downloadId = item.savePath)
                .onSuccess { list ->
                    _state.update { it.copy(manualImportCandidates = list.toImmutableList(), isLoadingManualImport = false) }
                }
                .onFailure { e ->
                    _state.update { it.copy(isLoadingManualImport = false, banner = e.userMessage) }
                }
        }
    }

    fun executeManualImport(candidates: List<ManualImportCandidate>) {
        val instId = _state.value.manualImportInstanceId ?: return
        viewModelScope.launch {
            repository.executeManualImport(instId, candidates)
                .onSuccess {
                    _state.update { it.copy(manualImportInstanceId = null, banner = "Manual import queued for ${candidates.size} file(s)") }
                }
                .onFailure { e ->
                    _state.update { it.copy(manualImportInstanceId = null, banner = e.userMessage) }
                }
        }
    }

    fun closeManualImport() = _state.update { it.copy(manualImportInstanceId = null, manualImportCandidates = persistentListOf()) }
}

@Composable
fun ActivityRoute(
    onOpenDownloads: () -> Unit,
    embedded: Boolean = false,
    viewModel: ActivityViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            AdaptivePoller.ticker(activeIntervalMs = 2_500L, idleIntervalMs = 10_000L) {
                state.queueItems.any { it.status == QueueItemStatus.DOWNLOADING }
            }.collect { tick ->
                if (tick > 0) viewModel.refresh()
            }
        }
    }

    ActivityScreen(
        state = state,
        onRefresh = { viewModel.refresh(isPull = true) },
        onSelectFilter = viewModel::selectFilter,
        onTogglePauseItem = viewModel::togglePauseItem,
        onPauseAll = { viewModel.pauseOrResumeAll(true) },
        onResumeAll = { viewModel.pauseOrResumeAll(false) },
        onSetSpeedLimit = viewModel::setSpeedLimit,
        onRemoveItem = viewModel::removeItem,
        onAddDownload = viewModel::addDownload,
        onOpenManualImport = viewModel::openManualImport,
        onConfirmManualImport = viewModel::executeManualImport,
        onDismissManualImport = viewModel::closeManualImport,
        onOpenDownloads = onOpenDownloads,
        embedded = embedded,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityScreen(
    state: ActivityUiState,
    onRefresh: () -> Unit,
    onSelectFilter: (String?) -> Unit,
    onTogglePauseItem: (UnifiedQueueItem) -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onSetSpeedLimit: (Long) -> Unit,
    onRemoveItem: (UnifiedQueueItem, Boolean, Boolean) -> Unit,
    onAddDownload: (String, String) -> Unit,
    onOpenManualImport: (UnifiedQueueItem) -> Unit = {},
    onConfirmManualImport: (List<ManualImportCandidate>) -> Unit = {},
    onDismissManualImport: () -> Unit = {},
    onOpenDownloads: () -> Unit,
    embedded: Boolean = false,
) {
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var itemToRemove by remember { mutableStateOf<UnifiedQueueItem?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        if (!embedded) {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Activity", fontWeight = FontWeight.Bold)
                        StatusPill("${state.queueItems.size}", GlobeColors.CyanSecondary)
                    }
                },
                actions = {
                    IconButton(onClick = { showAddDialog = true }) { Icon(Icons.Rounded.AddLink, contentDescription = "Add magnet or NZB URL") }
                    IconButton(onClick = { showSpeedDialog = true }) { Icon(Icons.Rounded.Speed, contentDescription = "Speed limit") }
                    IconButton(onClick = onRefresh) { Icon(Icons.Rounded.Refresh, contentDescription = "Refresh queue") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill("${state.queueItems.size} IN QUEUE", GlobeColors.CyanSecondary)
                Row {
                    IconButton(onClick = { showAddDialog = true }) { Icon(Icons.Rounded.AddLink, contentDescription = "Add magnet or NZB URL") }
                    IconButton(onClick = { showSpeedDialog = true }) { Icon(Icons.Rounded.Speed, contentDescription = "Speed limit") }
                    IconButton(onClick = onRefresh) { Icon(Icons.Rounded.Refresh, contentDescription = "Refresh queue") }
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                state.banner?.let { b ->
                    item(key = "banner") {
                        GlobeCard(accentBorder = GlobeColors.GoldPrimary) {
                            Text(b, style = MaterialTheme.typography.labelLarge, color = GlobeColors.GoldPrimary)
                        }
                    }
                }

                item(key = "speed-hero") {
                    GlobeCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = null, tint = GlobeColors.CyanSecondary, modifier = Modifier.size(18.dp))
                                    Text(
                                        GlobeFormatters.formatSpeed(state.totalDownloadSpeed),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = GlobeColors.CyanSecondary,
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = null, tint = GlobeColors.EmeraldTertiary, modifier = Modifier.size(18.dp))
                                    Text(
                                        GlobeFormatters.formatSpeed(state.totalUploadSpeed),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = GlobeColors.EmeraldTertiary,
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(onClick = onPauseAll) { Icon(Icons.Rounded.Pause, contentDescription = "Pause all") }
                                IconButton(onClick = onResumeAll) { Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume all") }
                            }
                        }
                        if (state.speedHistory.size >= 2) {
                            Spacer(Modifier.height(10.dp))
                            SpeedSparklineChart(samples = state.speedHistory)
                        }
                    }
                }

                if (state.clientSummaries.isNotEmpty()) {
                    item(key = "client-filters") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item(key = "all") {
                                FilterChip(
                                    selected = state.selectedInstanceFilter == null,
                                    onClick = { onSelectFilter(null) },
                                    label = { Text("All (${state.queueItems.size})") },
                                )
                            }
                            items(state.clientSummaries, key = { it.instanceId }) { c ->
                                FilterChip(
                                    selected = state.selectedInstanceFilter == c.instanceId,
                                    onClick = { onSelectFilter(c.instanceId) },
                                    label = { Text("${c.instanceName} · ${GlobeFormatters.formatSpeed(c.downloadSpeedBytesPerSec)}") },
                                )
                            }
                            item(key = "clients-detail") {
                                OutlinedButton(onClick = onOpenDownloads) { Text("Clients") }
                            }
                        }
                    }
                }

                if (state.queueItems.isEmpty()) {
                    item(key = "empty") {
                        GlobeEmptyState(
                            title = "Queue is Clear",
                            subtitle = "Active downloads from Transmission, qBittorrent, SABnzbd, and your *arr queues appear here in real time.",
                        )
                    }
                } else {
                    items(state.queueItems, key = { it.id }) { item ->
                        QueueItemCard(
                            item = item,
                            onTogglePause = { onTogglePauseItem(item) },
                            onManualImport = { onOpenManualImport(item) },
                            onRemove = { itemToRemove = item },
                        )
                    }
                }
            }
        }
    }

    if (showSpeedDialog) {
        var mbps by remember { mutableStateOf("25") }
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text("Download Speed Limit") },
            text = {
                OutlinedTextField(
                    value = mbps,
                    onValueChange = { mbps = it.filter { c -> c.isDigit() } },
                    label = { Text("Limit in MB/s (0 = Unlimited)") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(onClick = {
                    val bytes = (mbps.toLongOrNull() ?: 0L) * 1024L * 1024L
                    onSetSpeedLimit(bytes)
                    showSpeedDialog = false
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { showSpeedDialog = false }) { Text("Cancel") } },
        )
    }

    if (showAddDialog) {
        var uri by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Magnet or NZB URL") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = uri, onValueChange = { uri = it }, label = { Text("magnet:?xt=... or https://...") }, singleLine = true)
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category / Label (optional)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(enabled = uri.isNotBlank(), onClick = { onAddDownload(uri.trim(), category.trim()); showAddDialog = false }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } },
        )
    }

    itemToRemove?.let { target ->
        var blocklist by remember { mutableStateOf(target.canBlocklist) }
        var deleteFiles by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { itemToRemove = null },
            title = { Text("Remove Queue Item") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(target.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (target.canBlocklist) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = blocklist, onCheckedChange = { blocklist = it })
                            Text("Blocklist release & search again")
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = deleteFiles, onCheckedChange = { deleteFiles = it })
                            Text("Delete downloaded data from disk")
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { onRemoveItem(target, blocklist, deleteFiles); itemToRemove = null }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { itemToRemove = null }) { Text("Cancel") } },
        )
    }

    // Manual Import rescue dialog for stuck *arr queue items
    if (state.manualImportInstanceId != null) {
        AlertDialog(
            onDismissRequest = onDismissManualImport,
            title = { Text("Manual Import") },
            text = {
                if (state.isLoadingManualImport) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Inspecting downloadable files…")
                    }
                } else if (state.manualImportCandidates.isEmpty()) {
                    Text("No importable files found for this queue item.", style = MaterialTheme.typography.bodySmall)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.manualImportCandidates.take(6).forEach { c ->
                            GlobeCard {
                                Text(c.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${c.matchedTitle.ifBlank { "Unmatched" }} · ${c.qualityName} · ${GlobeFormatters.formatBytes(c.sizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (c.rejections.isNotEmpty()) {
                                    Text(c.rejections.joinToString("; "), style = MaterialTheme.typography.labelSmall, color = GlobeColors.Warning)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                val ready = state.manualImportCandidates.filter { it.matchedSeriesOrMovieId > 0 }
                Button(enabled = ready.isNotEmpty(), onClick = { onConfirmManualImport(ready) }) {
                    Text("Import (${ready.size})")
                }
            },
            dismissButton = { TextButton(onClick = onDismissManualImport) { Text("Close") } },
        )
    }
}

@Composable
private fun QueueItemCard(
    item: UnifiedQueueItem,
    onTogglePause: () -> Unit,
    onManualImport: () -> Unit,
    onRemove: () -> Unit,
) {
    val statusColor = when (item.status) {
        QueueItemStatus.DOWNLOADING -> GlobeColors.CyanSecondary
        QueueItemStatus.SEEDING -> GlobeColors.Success
        QueueItemStatus.PAUSED -> GlobeColors.Warning
        QueueItemStatus.FAILED, QueueItemStatus.WARNING -> GlobeColors.Error
        QueueItemStatus.IMPORTING, QueueItemStatus.POST_PROCESSING -> GlobeColors.GoldPrimary
        else -> GlobeColors.Info
    }
    GlobeCard(accentBorder = if (item.status == QueueItemStatus.FAILED || item.status == QueueItemStatus.WARNING) GlobeColors.Error else null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                ServiceBadge(item.serviceType, label = item.instanceName)
                StatusPill(item.status.name, statusColor)
            }
            Text("${(item.progress * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = statusColor)
        }
        Spacer(Modifier.height(6.dp))
        Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { item.progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)),
            color = statusColor,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = listOfNotNull(
                    GlobeFormatters.formatBytes(item.sizeBytes),
                    item.downloadSpeedBytesPerSec.takeIf { it > 0 }?.let { "↓ ${GlobeFormatters.formatSpeed(it)}" },
                    item.etaSeconds.takeIf { it > 0 }?.let { "ETA ${GlobeFormatters.formatEta(it)}" },
                    item.quality.takeIf { it.isNotBlank() },
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row {
                if (item.serviceType.category == ServiceCategory.ARR) {
                    IconButton(onClick = onManualImport) {
                        Icon(Icons.Rounded.DriveFileMove, contentDescription = "Manual Import", tint = GlobeColors.GoldPrimary)
                    }
                } else {
                    IconButton(onClick = onTogglePause) {
                        Icon(
                            if (item.status == QueueItemStatus.PAUSED) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = "Pause or resume",
                        )
                    }
                }
                IconButton(onClick = onRemove) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = GlobeColors.Error)
                }
            }
        }
        if (item.errorMessage.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Warning, contentDescription = null, tint = GlobeColors.Error, modifier = Modifier.size(14.dp))
                Text(item.errorMessage, style = MaterialTheme.typography.bodySmall, color = GlobeColors.Error, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

val activityModule = module {
    viewModel { ActivityViewModel(get()) }
}
