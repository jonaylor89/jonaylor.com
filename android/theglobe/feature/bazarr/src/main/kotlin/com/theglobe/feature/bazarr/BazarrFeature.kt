package com.theglobe.feature.bazarr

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.theglobe.core.model.BazarrHistoryItem
import com.theglobe.core.model.BazarrMissingSubtitle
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

data class BazarrUiState(
    val isLoading: Boolean = true,
    val showHistory: Boolean = false,
    val missing: ImmutableList<BazarrMissingSubtitle> = persistentListOf(),
    val history: ImmutableList<BazarrHistoryItem> = persistentListOf(),
    val banner: String? = null,
)

class BazarrViewModel(private val repository: GlobeRepository) : ViewModel() {
    private val _state = MutableStateFlow(BazarrUiState())
    val state: StateFlow<BazarrUiState> = _state.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            repository.getBazarrData().onSuccess { (m, h) ->
                _state.update { it.copy(isLoading = false, missing = m.toImmutableList(), history = h.toImmutableList()) }
            }.onFailure { _state.update { it.copy(isLoading = false) } }
        }
    }

    fun selectTab(history: Boolean) = _state.update { it.copy(showHistory = history) }

    fun downloadSubtitle(item: BazarrMissingSubtitle) {
        viewModelScope.launch {
            repository.searchBazarrSubtitle(item)
            _state.update { s ->
                s.copy(
                    missing = s.missing.filterNot { it.id == item.id }.toImmutableList(),
                    banner = "Downloaded subtitles for ${item.title}",
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BazarrRoute(viewModel: BazarrViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val accent = GlobeColors.accentFor(ServiceType.BAZARR)

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Bazarr", fontWeight = FontWeight.Bold)
                    StatusPill("${state.missing.size} missing", accent)
                }
            },
            actions = { IconButton(onClick = viewModel::refresh) { Icon(Icons.Rounded.Refresh, contentDescription = "Refresh") } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
        PrimaryTabRow(selectedTabIndex = if (state.showHistory) 1 else 0, containerColor = MaterialTheme.colorScheme.background) {
            Tab(selected = !state.showHistory, onClick = { viewModel.selectTab(false) }, text = { Text("Missing Subtitles") })
            Tab(selected = state.showHistory, onClick = { viewModel.selectTab(true) }, text = { Text("History") })
        }
        state.banner?.let { b ->
            GlobeCard(accentBorder = GlobeColors.Success, modifier = Modifier.padding(16.dp)) {
                Text(b, style = MaterialTheme.typography.labelLarge, color = GlobeColors.Success)
            }
        }
        when {
            state.isLoading && state.missing.isEmpty() -> GlobeLoadingState("Checking Bazarr subtitles…")
            !state.showHistory && state.missing.isEmpty() -> GlobeEmptyState("No Missing Subtitles", "All episodes and movies have subtitles.")
            !state.showHistory -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.missing, key = { it.id }) { item ->
                    GlobeCard {
                        Text(item.title, style = MaterialTheme.typography.titleMedium)
                        Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item.missingLanguages.forEach { lang -> StatusPill(lang, accent) }
                            }
                            Button(onClick = { viewModel.downloadSubtitle(item) }) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Fetch")
                            }
                        }
                    }
                }
            }
            else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.history, key = { it.id }) { h ->
                    GlobeCard {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(h.title, style = MaterialTheme.typography.titleSmall)
                            StatusPill("${h.language} · ${h.score}", GlobeColors.Success)
                        }
                        Text("${h.action} via ${h.provider} · ${GlobeFormatters.formatShortDateTime(h.timestampIso)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

val bazarrModule = module {
    viewModel { BazarrViewModel(get()) }
}
