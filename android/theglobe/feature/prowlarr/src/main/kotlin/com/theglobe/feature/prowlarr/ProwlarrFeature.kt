package com.theglobe.feature.prowlarr

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Switch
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
import com.theglobe.core.designsystem.GlobeLoadingState
import com.theglobe.core.designsystem.StatusPill
import com.theglobe.core.domain.GlobeFormatters
import com.theglobe.core.domain.GlobeRepository
import com.theglobe.core.model.HealthIssue
import com.theglobe.core.model.HistoryEvent
import com.theglobe.core.model.ProwlarrAppSync
import com.theglobe.core.model.ProwlarrIndexer
import com.theglobe.core.model.ProwlarrIndexerStat
import com.theglobe.core.model.ProwlarrSearchResult
import com.theglobe.core.model.ServiceCategory
import com.theglobe.core.model.ServiceInstance
import com.theglobe.core.model.ServiceType
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

enum class ProwlarrTab(val label: String) { INDEXERS("Indexers"), SEARCH("Search"), STATS("Stats & Sync") }

data class ProwlarrUiState(
    val isLoading: Boolean = true,
    val tab: ProwlarrTab = ProwlarrTab.INDEXERS,
    val indexers: ImmutableList<ProwlarrIndexer> = persistentListOf(),
    val stats: ImmutableList<ProwlarrIndexerStat> = persistentListOf(),
    val apps: ImmutableList<ProwlarrAppSync> = persistentListOf(),
    val health: ImmutableList<HealthIssue> = persistentListOf(),
    val history: ImmutableList<HistoryEvent> = persistentListOf(),
    val searchQuery: String = "",
    val selectedCategory: String = "All",
    val searchResults: ImmutableList<ProwlarrSearchResult> = persistentListOf(),
    val isSearching: Boolean = false,
    val downloadClients: ImmutableList<ServiceInstance> = persistentListOf(),
    val selectedClientId: String = "",
    val bannerMessage: String? = null,
)

class ProwlarrViewModel(private val repository: GlobeRepository) : ViewModel() {
    private val _state = MutableStateFlow(ProwlarrUiState())
    val state: StateFlow<ProwlarrUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repository.activeInstancesFlow.collect { all ->
                val clients = all.filter { it.type.category == ServiceCategory.DOWNLOAD_CLIENT }
                _state.update {
                    it.copy(
                        downloadClients = clients.toImmutableList(),
                        selectedClientId = it.selectedClientId.ifBlank { clients.firstOrNull()?.id.orEmpty() },
                    )
                }
            }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            repository.getProwlarrBundle().onSuccess { b ->
                _state.update {
                    it.copy(
                        isLoading = false,
                        indexers = b.indexers.toImmutableList(),
                        stats = b.stats.toImmutableList(),
                        apps = b.apps.toImmutableList(),
                        health = b.health.toImmutableList(),
                        history = b.history.toImmutableList(),
                    )
                }
            }.onFailure { _state.update { it.copy(isLoading = false) } }
        }
    }

    fun selectTab(tab: ProwlarrTab) = _state.update { it.copy(tab = tab) }
    fun updateQuery(q: String) = _state.update { it.copy(searchQuery = q) }
    fun selectCategory(c: String) = _state.update { it.copy(selectedCategory = c) }
    fun selectClient(id: String) = _state.update { it.copy(selectedClientId = id) }

    fun toggleIndexer(idx: ProwlarrIndexer, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleProwlarrIndexer(idx.id, enabled)
            _state.update { s ->
                s.copy(
                    indexers = s.indexers.map { if (it.id == idx.id) it.copy(enabled = enabled) else it }.toImmutableList(),
                    bannerMessage = "${idx.name} ${if (enabled) "enabled" else "disabled"}",
                )
            }
        }
    }

    fun testIndexer(idx: ProwlarrIndexer) {
        viewModelScope.launch {
            val res = repository.testProwlarrIndexer(idx.id)
            _state.update {
                it.copy(bannerMessage = if (res.isSuccess) "${idx.name} test succeeded" else "${idx.name} test failed")
            }
        }
    }

    fun search() {
        val q = _state.value.searchQuery.trim()
        if (q.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(isSearching = true) }
            val cat = _state.value.selectedCategory.takeUnless { it == "All" }.orEmpty()
            val results = repository.searchProwlarr(q, cat).getOrNull().orEmpty()
            _state.update { it.copy(isSearching = false, searchResults = results.toImmutableList()) }
        }
    }

    fun grab(result: ProwlarrSearchResult) {
        val target = _state.value.selectedClientId
        viewModelScope.launch {
            repository.grabProwlarrResult(result, target)
            val clientName = _state.value.downloadClients.firstOrNull { it.id == target }?.name ?: "client"
            _state.update { it.copy(bannerMessage = "Sent to $clientName: ${result.title.take(40)}") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProwlarrRoute(viewModel: ProwlarrViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val accent = GlobeColors.accentFor(ServiceType.PROWLARR)

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Prowlarr", fontWeight = FontWeight.Bold)
                    StatusPill("${state.indexers.size} indexers", accent)
                }
            },
            actions = { IconButton(onClick = viewModel::refresh) { Icon(Icons.Rounded.Refresh, contentDescription = "Refresh") } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
        PrimaryTabRow(selectedTabIndex = state.tab.ordinal, containerColor = MaterialTheme.colorScheme.background) {
            ProwlarrTab.entries.forEach { t ->
                Tab(selected = state.tab == t, onClick = { viewModel.selectTab(t) }, text = { Text(t.label) })
            }
        }
        state.bannerMessage?.let { msg ->
            GlobeCard(accentBorder = GlobeColors.Success, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                Text(msg, style = MaterialTheme.typography.labelLarge, color = GlobeColors.Success)
            }
        }

        if (state.isLoading && state.indexers.isEmpty()) {
            GlobeLoadingState("Loading indexers…")
        } else {
            when (state.tab) {
                ProwlarrTab.INDEXERS -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.indexers, key = { it.id }) { idx ->
                        GlobeCard(accentBorder = if (idx.statusHealthy) null else GlobeColors.Warning) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            if (idx.statusHealthy) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                                            contentDescription = null,
                                            tint = if (idx.statusHealthy) GlobeColors.Success else GlobeColors.Warning,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(idx.name, style = MaterialTheme.typography.titleMedium)
                                    }
                                    Text(
                                        "${idx.protocol.uppercase()} · ${idx.privacy} · Priority ${idx.priority}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (idx.failureMessage.isNotBlank()) {
                                        Text(idx.failureMessage, style = MaterialTheme.typography.labelSmall, color = GlobeColors.Warning)
                                    }
                                }
                                Switch(checked = idx.enabled, onCheckedChange = { viewModel.toggleIndexer(idx, it) })
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Text(idx.categories.joinToString(", "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                OutlinedButton(onClick = { viewModel.testIndexer(idx) }) {
                                    Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Test")
                                }
                            }
                        }
                    }
                }

                ProwlarrTab.SEARCH -> Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = viewModel::updateQuery,
                            placeholder = { Text("Cross-indexer search (e.g. Dune 4K)…") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(onClick = viewModel::search) { Icon(Icons.Rounded.Search, contentDescription = "Search") }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("All", "Movies", "TV", "Audio", "Books"), key = { it }) { cat ->
                            FilterChip(selected = state.selectedCategory == cat, onClick = { viewModel.selectCategory(cat) }, label = { Text(cat) })
                        }
                    }
                    if (state.downloadClients.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(state.downloadClients, key = { it.id }) { c ->
                                FilterChip(selected = state.selectedClientId == c.id, onClick = { viewModel.selectClient(c.id) }, label = { Text("Grab → ${c.name}") })
                            }
                        }
                    }
                    if (state.isSearching) {
                        GlobeLoadingState("Querying indexers…")
                    } else if (state.searchResults.isEmpty()) {
                        GlobeEmptyState("Cross-Indexer Search", "Search across all enabled torrent & Usenet indexers and grab directly to your client.")
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.searchResults, key = { it.guid }) { res ->
                                GlobeCard {
                                    Text(res.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Spacer(Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusPill(res.indexerName, accent)
                                        StatusPill(GlobeFormatters.formatBytes(res.sizeBytes), MaterialTheme.colorScheme.onSurfaceVariant)
                                        res.seeders?.let { StatusPill("${it}S", GlobeColors.Success) } ?: StatusPill("USENET", GlobeColors.GoldPrimary)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        Button(onClick = { viewModel.grab(res) }) {
                                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Grab")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                ProwlarrTab.STATS -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item(key = "apps") {
                        GlobeCard {
                            Text("Application Sync Status", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            state.apps.forEach { app ->
                                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column {
                                        Text(app.name, style = MaterialTheme.typography.titleSmall)
                                        Text("${app.implementation} · ${app.syncLevel}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    StatusPill(app.lastSyncStatus, GlobeColors.Success)
                                }
                            }
                        }
                    }
                    item(key = "stats") {
                        GlobeCard {
                            Text("Indexer Metrics", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            state.stats.forEach { st ->
                                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(st.indexerName, style = MaterialTheme.typography.titleSmall)
                                        Text("${st.numberOfQueries} queries · ${st.numberOfGrabs} grabs · ${st.numberOfFailedQueries} failed", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    StatusPill("${st.averageResponseTimeMs} ms", if (st.averageResponseTimeMs < 300) GlobeColors.Success else GlobeColors.Warning)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

val prowlarrModule = module {
    viewModel { ProwlarrViewModel(get()) }
}
