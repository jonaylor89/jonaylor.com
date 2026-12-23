package com.theglobe.feature.search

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.theglobe.core.designsystem.GlobePosterImage
import com.theglobe.core.designsystem.ServiceBadge
import com.theglobe.core.designsystem.StatusPill
import com.theglobe.core.domain.GlobeRepository
import com.theglobe.core.model.GlobalSearchResult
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

data class GlobalSearchUiState(
    val query: String = "",
    val isSearching: Boolean = false,
    val selectedService: ServiceType? = null,
    val results: ImmutableList<GlobalSearchResult> = persistentListOf(),
)

class GlobalSearchViewModel(private val repository: GlobeRepository) : ViewModel() {
    private val _state = MutableStateFlow(GlobalSearchUiState())
    val state: StateFlow<GlobalSearchUiState> = _state.asStateFlow()

    fun updateQuery(q: String) = _state.update { it.copy(query = q) }
    fun selectFilter(type: ServiceType?) = _state.update { it.copy(selectedService = type) }

    fun executeSearch() {
        val q = _state.value.query.trim()
        if (q.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(isSearching = true) }
            val res = repository.globalSearch(q)
            _state.update { it.copy(isSearching = false, results = res.toImmutableList()) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalSearchRoute(
    onOpenService: (ServiceType) -> Unit,
    onOpenDiscoverDetail: (String, Int) -> Unit = { _, _ -> },
    viewModel: GlobalSearchViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val filtered = state.results.filter { state.selectedService == null || it.sourceService == state.selectedService }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Search", fontWeight = FontWeight.Bold) },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::updateQuery,
                placeholder = { Text("Search Discover, Sonarr, Radarr, Lidarr, Prowlarr…") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
            )
            Button(onClick = viewModel::executeSearch) {
                Icon(Icons.Rounded.Search, contentDescription = "Search")
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item(key = "all") {
                FilterChip(selected = state.selectedService == null, onClick = { viewModel.selectFilter(null) }, label = { Text("All") })
            }
            items(listOf(ServiceType.SEERR, ServiceType.SONARR, ServiceType.RADARR, ServiceType.LIDARR, ServiceType.PROWLARR), key = { it.name }) { type ->
                FilterChip(selected = state.selectedService == type, onClick = { viewModel.selectFilter(type) }, label = { Text(type.displayName) })
            }
        }
        when {
            state.isSearching -> GlobeLoadingState("Searching across your stack…")
            filtered.isEmpty() -> GlobeEmptyState(
                title = "Search Your Entire Stack",
                subtitle = "Query Seerr discovery, local libraries, metadata lookups, and Prowlarr indexers in one shot.",
            )
            else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filtered, key = { it.id }) { r ->
                    GlobeCard(onClick = {
                        val tmdbId = r.externalId.toIntOrNull()
                        if (r.sourceService == ServiceType.SEERR && tmdbId != null && tmdbId > 0) {
                            onOpenDiscoverDetail(r.mediaType.ifBlank { "movie" }, tmdbId)
                        } else {
                            onOpenService(r.sourceService)
                        }
                    }) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            GlobePosterImage(r.posterUrl, r.title, r.sourceService, Modifier.size(width = 48.dp, height = 72.dp), cornerRadius = 8.dp)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ServiceBadge(r.sourceService, label = r.instanceName)
                                    if (r.extraBadge.isNotBlank()) {
                                        StatusPill(r.extraBadge, if (r.inLibrary) GlobeColors.Success else GlobeColors.GoldPrimary)
                                    }
                                }
                                Text(r.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(r.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

val searchModule = module {
    viewModel { GlobalSearchViewModel(get()) }
}
