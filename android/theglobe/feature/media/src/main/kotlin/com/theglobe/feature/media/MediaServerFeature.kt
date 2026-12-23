package com.theglobe.feature.media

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
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.theglobe.core.designsystem.CinemaPosterCard
import com.theglobe.core.designsystem.GlobeCard
import com.theglobe.core.designsystem.GlobeColors
import com.theglobe.core.designsystem.GlobeEmptyState
import com.theglobe.core.designsystem.GlobeLoadingState
import com.theglobe.core.designsystem.GlobePosterImage
import com.theglobe.core.designsystem.SectionHeader
import com.theglobe.core.designsystem.ServiceBadge
import com.theglobe.core.designsystem.StatusPill
import com.theglobe.core.domain.GlobeFormatters
import com.theglobe.core.domain.GlobeRepository
import com.theglobe.core.model.MediaLibraryStat
import com.theglobe.core.model.MediaRecentlyAddedItem
import com.theglobe.core.model.MediaSession
import com.theglobe.core.model.MediaUserStat
import com.theglobe.core.model.MediaWatchHistory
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

data class MediaServerUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val selectedTab: Int = 0, // 0 = Now Playing & Recent, 1 = History, 2 = Stats
    val sessions: ImmutableList<MediaSession> = persistentListOf(),
    val recentlyAdded: ImmutableList<MediaRecentlyAddedItem> = persistentListOf(),
    val history: ImmutableList<MediaWatchHistory> = persistentListOf(),
    val userStats: ImmutableList<MediaUserStat> = persistentListOf(),
    val libraryStats: ImmutableList<MediaLibraryStat> = persistentListOf(),
)

class MediaServerViewModel(private val repository: GlobeRepository) : ViewModel() {
    private val _state = MutableStateFlow(MediaServerUiState())
    val state: StateFlow<MediaServerUiState> = _state.asStateFlow()

    init { refresh() }

    fun refresh(isPull: Boolean = false) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = !isPull && it.libraryStats.isEmpty(), isRefreshing = isPull) }
            repository.getMediaOverview().onSuccess { ov ->
                _state.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        sessions = ov.sessions.toImmutableList(),
                        recentlyAdded = ov.recentlyAdded.toImmutableList(),
                        history = ov.history.toImmutableList(),
                        userStats = ov.userStats.toImmutableList(),
                        libraryStats = ov.libraryStats.toImmutableList(),
                    )
                }
            }.onFailure { _state.update { it.copy(isLoading = false, isRefreshing = false) } }
        }
    }

    fun selectTab(i: Int) = _state.update { it.copy(selectedTab = i) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaServerRoute(viewModel: MediaServerViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Media Server", fontWeight = FontWeight.Bold)
                    StatusPill("${state.sessions.size} live", GlobeColors.CyanSecondary)
                }
            },
            actions = { IconButton(onClick = { viewModel.refresh(isPull = true) }) { Icon(Icons.Rounded.Refresh, contentDescription = "Refresh") } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
        PrimaryTabRow(selectedTabIndex = state.selectedTab, containerColor = MaterialTheme.colorScheme.background) {
            Tab(selected = state.selectedTab == 0, onClick = { viewModel.selectTab(0) }, text = { Text("Now Playing") })
            Tab(selected = state.selectedTab == 1, onClick = { viewModel.selectTab(1) }, text = { Text("History") })
            Tab(selected = state.selectedTab == 2, onClick = { viewModel.selectTab(2) }, text = { Text("Stats") })
        }

        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.refresh(isPull = true) },
            modifier = Modifier.fillMaxSize(),
        ) {
            if (state.isLoading && state.sessions.isEmpty() && state.recentlyAdded.isEmpty() && state.history.isEmpty()) {
                GlobeLoadingState("Loading Jellyfin / Plex / Tautulli…")
            } else {
                when (state.selectedTab) {
                    0 -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (state.sessions.isEmpty()) {
                            item(key = "no-sessions") {
                                GlobeCard {
                                    Text("No Active Streams", style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(4.dp))
                                    Text("Active Jellyfin, Plex, and Tautulli playback sessions appear here live.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        } else {
                            items(state.sessions, key = { it.id }) { s ->
                                GlobeCard(accentBorder = if (s.isTranscoding) GlobeColors.Warning else GlobeColors.Success) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        GlobePosterImage(s.posterUrl, s.title, s.serviceType, Modifier.size(width = 64.dp, height = 96.dp), cornerRadius = 10.dp)
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                ServiceBadge(s.serviceType)
                                                StatusPill(if (s.isTranscoding) "Transcode" else "Direct Play", if (s.isTranscoding) GlobeColors.Warning else GlobeColors.Success)
                                            }
                                            Text(s.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${s.userName} · ${s.clientName} on ${s.deviceName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(s.streamSummary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                            LinearProgressIndicator(
                                                progress = { s.progress },
                                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (state.recentlyAdded.isNotEmpty()) {
                            item(key = "recent-added-hdr") {
                                SectionHeader(title = "Recently Added", eyebrow = "READY TO WATCH")
                            }
                            item(key = "recent-added-rail") {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(state.recentlyAdded, key = { it.id }) { r ->
                                        CinemaPosterCard(
                                            title = r.title,
                                            subtitle = r.year.takeIf { it > 0 }?.toString() ?: r.subtitle,
                                            posterUrl = r.posterUrl,
                                            serviceType = r.serviceType,
                                            rating = r.rating,
                                            onClick = {},
                                        )
                                    }
                                }
                            }
                        }
                    }

                    1 -> if (state.history.isEmpty()) {
                        GlobeEmptyState("No Watch History", "Completed plays from your media server appear here.")
                    } else {
                        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(state.history, key = { it.id }) { h ->
                                GlobeCard {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(h.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        StatusPill("${h.percentComplete}%", GlobeColors.Success)
                                    }
                                    Text("${h.userName} · ${h.player} · ${h.durationMinutes}m · ${GlobeFormatters.formatShortDateTime(h.watchedAtIso)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        item(key = "lib-stats") {
                            GlobeCard {
                                Text("Library Stats", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(8.dp))
                                state.libraryStats.forEach { lib ->
                                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(lib.libraryName, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            if (lib.childCount > 0) "${lib.itemCount} · ${lib.childCount} items" else "${lib.itemCount} titles",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                        item(key = "user-stats") {
                            GlobeCard {
                                Text("Users", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(8.dp))
                                state.userStats.forEach { u ->
                                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column {
                                            Text(u.userName, style = MaterialTheme.typography.titleSmall)
                                            Text("Last active ${GlobeFormatters.formatShortDateTime(u.lastSeenIso)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        StatusPill("${u.totalPlays} plays · ${"%.0f".format(u.totalDurationHours)}h", GlobeColors.CyanSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

val mediaModule = module {
    viewModel { MediaServerViewModel(get()) }
}
