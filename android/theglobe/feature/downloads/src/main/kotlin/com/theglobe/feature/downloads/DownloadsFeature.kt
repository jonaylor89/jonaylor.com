package com.theglobe.feature.downloads

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import com.theglobe.core.designsystem.GlobeEmptyState
import com.theglobe.core.designsystem.ServiceBadge
import com.theglobe.core.designsystem.StatusPill
import com.theglobe.core.domain.GlobeFormatters
import com.theglobe.core.domain.GlobeRepository
import com.theglobe.core.model.DownloadClientSummary
import com.theglobe.core.model.DownloadHistoryItem
import com.theglobe.core.model.ServiceCategory
import com.theglobe.core.model.ServiceType
import com.theglobe.core.model.TorrentFileInfo
import com.theglobe.core.model.TorrentTrackerInfo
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

data class DownloadsUiState(
    val selectedTab: Int = 0, // 0 = Torrents, 1 = Usenet Queue, 2 = Usenet History
    val summaries: ImmutableList<DownloadClientSummary> = persistentListOf(),
    val torrents: ImmutableList<UnifiedQueueItem> = persistentListOf(),
    val usenetQueue: ImmutableList<UnifiedQueueItem> = persistentListOf(),
    val usenetHistory: ImmutableList<DownloadHistoryItem> = persistentListOf(),
    val statusFilter: String = "All",
    val inspectedTorrent: UnifiedQueueItem? = null,
    val torrentFiles: ImmutableList<TorrentFileInfo> = persistentListOf(),
    val torrentTrackers: ImmutableList<TorrentTrackerInfo> = persistentListOf(),
)

class DownloadsViewModel(private val repository: GlobeRepository) : ViewModel() {
    private val _state = MutableStateFlow(DownloadsUiState())
    val state: StateFlow<DownloadsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(repository.observeUnifiedQueue(), repository.clientSummaries) { queue, sums ->
                val torrents = queue.filter { it.protocol.equals("torrent", true) && it.serviceType.category == ServiceCategory.DOWNLOAD_CLIENT }
                val usenet = queue.filter { it.protocol.equals("usenet", true) && it.serviceType.category == ServiceCategory.DOWNLOAD_CLIENT }
                _state.value.copy(
                    summaries = sums.toImmutableList(),
                    torrents = torrents.toImmutableList(),
                    usenetQueue = usenet.toImmutableList(),
                )
            }.collect { _state.value = it }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            repository.refreshActivity()
            val sab = repository.getActiveInstances(ServiceType.SABNZBD).firstOrNull()
            if (sab != null) {
                val hist = repository.getDownloadHistory(sab.id).getOrNull().orEmpty()
                _state.update { it.copy(usenetHistory = hist.toImmutableList()) }
            }
        }
    }

    fun selectTab(index: Int) = _state.update { it.copy(selectedTab = index) }
    fun selectStatusFilter(f: String) = _state.update { it.copy(statusFilter = f) }

    fun inspectTorrent(item: UnifiedQueueItem) {
        viewModelScope.launch {
            _state.update { it.copy(inspectedTorrent = item) }
            repository.getTorrentDetails(item.instanceId, item.id).onSuccess { (files, trackers) ->
                _state.update { it.copy(torrentFiles = files.toImmutableList(), torrentTrackers = trackers.toImmutableList()) }
            }
        }
    }

    fun dismissInspect() = _state.update { it.copy(inspectedTorrent = null) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsRoute(viewModel: DownloadsViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Download Clients", fontWeight = FontWeight.Bold) },
            actions = { IconButton(onClick = viewModel::refresh) { Icon(Icons.Rounded.Refresh, contentDescription = "Refresh") } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
        PrimaryTabRow(selectedTabIndex = state.selectedTab, containerColor = MaterialTheme.colorScheme.background) {
            Tab(selected = state.selectedTab == 0, onClick = { viewModel.selectTab(0) }, text = { Text("Torrents (${state.torrents.size})") })
            Tab(selected = state.selectedTab == 1, onClick = { viewModel.selectTab(1) }, text = { Text("Usenet (${state.usenetQueue.size})") })
            Tab(selected = state.selectedTab == 2, onClick = { viewModel.selectTab(2) }, text = { Text("History") })
        }

        when (state.selectedTab) {
            0 -> {
                val filtered = state.torrents.filter {
                    state.statusFilter == "All" || it.status.name.equals(state.statusFilter, true)
                }
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("All", "DOWNLOADING", "SEEDING", "PAUSED"), key = { it }) { f ->
                        FilterChip(selected = state.statusFilter == f, onClick = { viewModel.selectStatusFilter(f) }, label = { Text(f.lowercase().replaceFirstChar { it.uppercase() }) })
                    }
                }
                if (filtered.isEmpty()) {
                    GlobeEmptyState("No Torrents", "Torrents from Transmission, qBittorrent, and Deluge appear here.")
                } else {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(filtered, key = { it.id }) { item ->
                            GlobeCard(onClick = { viewModel.inspectTorrent(item) }) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    ServiceBadge(item.serviceType, label = item.instanceName)
                                    StatusPill("Ratio ${"%.2f".format(item.ratio)}", GlobeColors.Success)
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "${(item.progress * 100).toInt()}% · ${GlobeFormatters.formatBytes(item.sizeBytes)} · ${item.seeders}S/${item.peers}P · ${item.savePath}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
            1 -> if (state.usenetQueue.isEmpty()) {
                GlobeEmptyState("Usenet Queue Empty", "SABnzbd and NZBGet active jobs appear here.")
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.usenetQueue, key = { it.id }) { item ->
                        GlobeCard {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                ServiceBadge(item.serviceType, label = item.instanceName)
                                StatusPill("${item.category} · ${item.priority}", GlobeColors.GoldPrimary)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                            Text("${(item.progress * 100).toInt()}% · ${GlobeFormatters.formatBytes(item.sizeBytes)} · ETA ${GlobeFormatters.formatEta(item.etaSeconds)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            else -> if (state.usenetHistory.isEmpty()) {
                GlobeEmptyState("No Usenet History", "Completed SABnzbd & NZBGet jobs and post-processing status appear here.")
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.usenetHistory, key = { it.id }) { h ->
                        GlobeCard {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(h.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.width(8.dp))
                                StatusPill(h.status, if (h.status.equals("Failed", true)) GlobeColors.Error else GlobeColors.Success)
                            }
                            Text("${h.category} · ${GlobeFormatters.formatBytes(h.sizeBytes)} · ${h.postProcessMessage}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    state.inspectedTorrent?.let { tor ->
        ModalBottomSheet(onDismissRequest = viewModel::dismissInspect) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tor.title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(tor.savePath, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("Files (${state.torrentFiles.size})", style = MaterialTheme.typography.titleSmall)
                state.torrentFiles.forEach { f ->
                    Text("• ${f.name} (${GlobeFormatters.formatBytes(f.sizeBytes)} · ${(f.progress * 100).toInt()}%)", style = MaterialTheme.typography.bodySmall)
                }
                Text("Trackers (${state.torrentTrackers.size})", style = MaterialTheme.typography.titleSmall)
                state.torrentTrackers.forEach { t ->
                    Text("• ${t.url} — ${t.status} (${t.seeders}S / ${t.peers}P)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

val downloadsModule = module {
    viewModel { DownloadsViewModel(get()) }
}
