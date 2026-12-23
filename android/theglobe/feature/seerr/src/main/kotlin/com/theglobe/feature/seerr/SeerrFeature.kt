package com.theglobe.feature.seerr

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.theglobe.core.designsystem.CinemaBackdropImage
import com.theglobe.core.designsystem.CinemaPosterCard
import com.theglobe.core.designsystem.GlobeCard
import com.theglobe.core.designsystem.GlobeColors
import com.theglobe.core.designsystem.GlobeEmptyState
import com.theglobe.core.designsystem.GlobeErrorState
import com.theglobe.core.designsystem.GlobeLoadingState
import com.theglobe.core.designsystem.GlobePosterImage
import com.theglobe.core.designsystem.MediaSpecChip
import com.theglobe.core.designsystem.RatingPill
import com.theglobe.core.designsystem.SectionHeader
import com.theglobe.core.designsystem.StatusPill
import com.theglobe.core.domain.GlobeRepository
import com.theglobe.core.model.MediaRecentlyAddedItem
import com.theglobe.core.model.SeerrCastMember
import com.theglobe.core.model.SeerrDiscoverItem
import com.theglobe.core.model.SeerrGenre
import com.theglobe.core.model.SeerrMediaDetail
import com.theglobe.core.model.SeerrRequestItem
import com.theglobe.core.model.SeerrRequestStatus
import com.theglobe.core.model.ServiceType
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

enum class DiscoverScope(val label: String, val mediaType: String?) {
    ALL("Discover", null),
    MOVIES("Movies", "movie"),
    TV("TV Shows", "tv"),
}

enum class DiscoverTab(val label: String) {
    EXPLORE("Discover"),
    LIBRARY("Library"),
    REQUESTS("Requests"),
}

@Immutable
data class DiscoverUiState(
    val activeTab: DiscoverTab = DiscoverTab.EXPLORE,
    val query: String = "",
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val seerrConfigured: Boolean = false,
    val seerrInitialized: Boolean = true,
    val seerrUrl: String = "",
    val trending: ImmutableList<SeerrDiscoverItem> = persistentListOf(),
    val popularMovies: ImmutableList<SeerrDiscoverItem> = persistentListOf(),
    val popularTv: ImmutableList<SeerrDiscoverItem> = persistentListOf(),
    val upcomingMovies: ImmutableList<SeerrDiscoverItem> = persistentListOf(),
    val upcomingTv: ImmutableList<SeerrDiscoverItem> = persistentListOf(),
    val genres: ImmutableList<SeerrGenre> = persistentListOf(),
    val selectedGenre: SeerrGenre? = null,
    val genreItems: ImmutableList<SeerrDiscoverItem> = persistentListOf(),
    val isLoadingGenre: Boolean = false,
    val searchResults: ImmutableList<SeerrDiscoverItem> = persistentListOf(),
    val isSearching: Boolean = false,
    val requests: ImmutableList<SeerrRequestItem> = persistentListOf(),
    val recentlyAdded: ImmutableList<MediaRecentlyAddedItem> = persistentListOf(),
    val banner: String? = null,
    val error: String? = null,
)

class DiscoverViewModel(private val repository: GlobeRepository) : ViewModel() {
    private val _state = MutableStateFlow(DiscoverUiState())
    val state: StateFlow<DiscoverUiState> = _state.asStateFlow()
    private var searchJob: Job? = null

    init {
        refresh()
    }

    fun selectTab(tab: DiscoverTab) = _state.update { it.copy(activeTab = tab) }

    fun refresh(isPull: Boolean = false) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isLoading = !isPull && it.trending.isEmpty() && it.recentlyAdded.isEmpty(),
                    isRefreshing = isPull,
                    error = null,
                )
            }
            val seerrUrl = repository.getActiveInstances(ServiceType.SEERR).firstOrNull()?.let {
                it.lanUrl.ifBlank { it.remoteUrl }
            }.orEmpty()
            val bundle = repository.loadDiscoverBundle()
            _state.update {
                it.copy(
                    isLoading = false,
                    isRefreshing = false,
                    seerrConfigured = bundle.seerrConfigured,
                    seerrInitialized = bundle.seerrInitialized,
                    seerrUrl = seerrUrl,
                    trending = bundle.trending.toImmutableList(),
                    popularMovies = bundle.popularMovies.toImmutableList(),
                    popularTv = bundle.popularTv.toImmutableList(),
                    upcomingMovies = bundle.upcomingMovies.toImmutableList(),
                    upcomingTv = bundle.upcomingTv.toImmutableList(),
                    genres = bundle.genres.toImmutableList(),
                    requests = bundle.requests.toImmutableList(),
                    recentlyAdded = bundle.recentlyAdded.toImmutableList(),
                    error = bundle.error,
                )
            }
        }
    }

    fun updateQuery(q: String) {
        _state.update { it.copy(query = q) }
        searchJob?.cancel()
        if (q.trim().length < 2) {
            _state.update { it.copy(searchResults = persistentListOf(), isSearching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(280L)
            _state.update { it.copy(isSearching = true) }
            repository.searchDiscover(q.trim())
                .onSuccess { items -> _state.update { it.copy(searchResults = items.toImmutableList(), isSearching = false) } }
                .onFailure { _state.update { it.copy(isSearching = false) } }
        }
    }

    fun selectGenre(genre: SeerrGenre?) {
        if (genre == null || genre == _state.value.selectedGenre) {
            _state.update { it.copy(selectedGenre = null, genreItems = persistentListOf(), isLoadingGenre = false) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(selectedGenre = genre, isLoadingGenre = true) }
            repository.loadDiscoverByGenre(genre.mediaType, genre.id)
                .onSuccess { items -> _state.update { it.copy(genreItems = items.toImmutableList(), isLoadingGenre = false) } }
                .onFailure { _state.update { it.copy(isLoadingGenre = false) } }
        }
    }

    fun quickRequest(item: SeerrDiscoverItem, is4k: Boolean = false) {
        viewModelScope.launch {
            repository.requestSeerrMedia(item.tmdbId, item.mediaType, is4k)
                .onSuccess {
                    _state.update { it.copy(banner = "Requested ${item.title}") }
                    refresh(isPull = true)
                }
                .onFailure { err -> _state.update { it.copy(banner = err.userMessage) } }
        }
    }

    fun handleRequest(requestId: Int, approve: Boolean) {
        viewModelScope.launch {
            repository.handleSeerrRequest(requestId, approve)
                .onSuccess {
                    _state.update { it.copy(banner = if (approve) "Request approved" else "Request declined") }
                    refresh(isPull = true)
                }
                .onFailure { err -> _state.update { it.copy(banner = err.userMessage) } }
        }
    }
}

@Composable
fun DiscoverRoute(
    onOpenDetail: (mediaType: String, tmdbId: Int) -> Unit,
    onOpenSettings: () -> Unit,
    scope: DiscoverScope = DiscoverScope.ALL,
    initialTab: DiscoverTab = DiscoverTab.EXPLORE,
    onOpenSearch: (() -> Unit)? = null,
    libraryContent: (@Composable () -> Unit)? = null,
    viewModel: DiscoverViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(initialTab) {
        if (initialTab != DiscoverTab.EXPLORE) viewModel.selectTab(initialTab)
    }
    DiscoverScreen(
        state = state,
        scope = scope,
        onSelectTab = viewModel::selectTab,
        onRefresh = { viewModel.refresh(isPull = true) },
        onQueryChange = viewModel::updateQuery,
        onSelectGenre = viewModel::selectGenre,
        onOpenDetail = onOpenDetail,
        onQuickRequest = viewModel::quickRequest,
        onHandleRequest = viewModel::handleRequest,
        onOpenSettings = onOpenSettings,
        onOpenSearch = onOpenSearch,
        libraryContent = libraryContent,
    )
}

/** Alias route when opened from the Services hub as "Seerr Requests". */
@Composable
fun SeerrRoute(
    onOpenDetail: (mediaType: String, tmdbId: Int) -> Unit = { _, _ -> },
    onOpenSettings: () -> Unit = {},
) {
    DiscoverRoute(
        onOpenDetail = onOpenDetail,
        onOpenSettings = onOpenSettings,
        initialTab = DiscoverTab.REQUESTS,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    state: DiscoverUiState,
    onSelectTab: (DiscoverTab) -> Unit,
    onRefresh: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectGenre: (SeerrGenre?) -> Unit,
    onOpenDetail: (String, Int) -> Unit,
    onQuickRequest: (SeerrDiscoverItem, Boolean) -> Unit,
    onHandleRequest: (Int, Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    scope: DiscoverScope = DiscoverScope.ALL,
    onOpenSearch: (() -> Unit)? = null,
    libraryContent: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current

    val scopedTrending = remember(state.trending, state.popularMovies, state.popularTv, scope) {
        when (scope) {
            DiscoverScope.ALL -> state.trending
            DiscoverScope.MOVIES -> state.trending.filter { it.mediaType == "movie" }.ifEmpty { state.popularMovies }.toImmutableList()
            DiscoverScope.TV -> state.trending.filter { it.mediaType == "tv" }.ifEmpty { state.popularTv }.toImmutableList()
        }
    }
    val scopedGenres = remember(state.genres, scope) {
        when (scope) {
            DiscoverScope.ALL -> state.genres
            DiscoverScope.MOVIES -> state.genres.filter { it.mediaType == "movie" }.toImmutableList()
            DiscoverScope.TV -> state.genres.filter { it.mediaType == "tv" }.toImmutableList()
        }
    }
    val scopedRequests = remember(state.requests, scope) {
        when (scope) {
            DiscoverScope.ALL -> state.requests
            DiscoverScope.MOVIES -> state.requests.filter { it.mediaType == "movie" }.toImmutableList()
            DiscoverScope.TV -> state.requests.filter { it.mediaType == "tv" }.toImmutableList()
        }
    }
    val scopedRecentlyAdded = remember(state.recentlyAdded, scope) {
        when (scope) {
            DiscoverScope.ALL -> state.recentlyAdded
            DiscoverScope.MOVIES -> state.recentlyAdded.filter { it.mediaType == "movie" }.toImmutableList()
            DiscoverScope.TV -> state.recentlyAdded.filter { it.mediaType == "series" || it.mediaType == "episode" }.toImmutableList()
        }
    }
    val scopedSearchResults = remember(state.searchResults, scope) {
        when (scope) {
            DiscoverScope.ALL -> state.searchResults
            DiscoverScope.MOVIES -> state.searchResults.filter { it.mediaType == "movie" }.toImmutableList()
            DiscoverScope.TV -> state.searchResults.filter { it.mediaType == "tv" }.toImmutableList()
        }
    }
    val visibleTabs = remember(libraryContent) {
        if (libraryContent != null) DiscoverTab.entries else listOf(DiscoverTab.EXPLORE, DiscoverTab.REQUESTS)
    }
    val pendingCount = scopedRequests.count { it.status == SeerrRequestStatus.PENDING }

    // Library tab embeds Radarr / Sonarr full experience right below a crisp mode switcher
    if (state.activeTab == DiscoverTab.LIBRARY && libraryContent != null) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.background) {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    visibleTabs.forEachIndexed { idx, tab ->
                        val badge = if (tab == DiscoverTab.REQUESTS && pendingCount > 0) " ($pendingCount)" else ""
                        SegmentedButton(
                            selected = state.activeTab == tab,
                            onClick = { onSelectTab(tab) },
                            shape = SegmentedButtonDefaults.itemShape(idx, visibleTabs.size),
                        ) {
                            Text("${tab.label}$badge")
                        }
                    }
                }
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                libraryContent()
            }
        }
        return
    }

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        if (state.isLoading && scopedTrending.isEmpty() && scopedRecentlyAdded.isEmpty()) {
            GlobeLoadingState("Curating your cinema stage…")
            return@PullToRefreshBox
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Cinematic Hero Spotlight OR sleek header when empty / on Requests tab
            if (state.activeTab == DiscoverTab.EXPLORE && state.query.isBlank() && scopedTrending.isNotEmpty()) {
                item(key = "hero-spotlight") {
                    CinemaHeroSpotlight(
                        items = scopedTrending.take(5).toImmutableList(),
                        brandLabel = if (scope == DiscoverScope.ALL) "THE GLOBE" else "THE GLOBE · ${scope.label.uppercase()}",
                        pendingCount = pendingCount,
                        onOpenDetail = onOpenDetail,
                        onRequest = { item ->
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onQuickRequest(item, false)
                        },
                        onOpenRequests = { onSelectTab(DiscoverTab.REQUESTS) },
                        onOpenSearch = onOpenSearch,
                        onOpenSettings = onOpenSettings,
                    )
                }
            } else {
                item(key = "compact-header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "THE GLOBE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = if (state.activeTab == DiscoverTab.REQUESTS) "${scope.label} Requests" else scope.label,
                                style = MaterialTheme.typography.headlineMedium,
                            )
                        }
                        Row {
                            if (onOpenSearch != null) {
                                IconButton(onClick = onOpenSearch) {
                                    Icon(Icons.Rounded.Search, contentDescription = "Global search")
                                }
                            }
                            IconButton(onClick = onOpenSettings) {
                                Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                            }
                        }
                    }
                }
            }

            // Segmented Switch (Discover / Library / Requests) + Search bar
            item(key = "controls") {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        visibleTabs.forEachIndexed { idx, tab ->
                            val badge = if (tab == DiscoverTab.REQUESTS && pendingCount > 0) " ($pendingCount)" else ""
                            SegmentedButton(
                                selected = state.activeTab == tab,
                                onClick = { onSelectTab(tab) },
                                shape = SegmentedButtonDefaults.itemShape(idx, visibleTabs.size),
                            ) {
                                Text("${tab.label}$badge")
                            }
                        }
                    }

                    if (state.activeTab == DiscoverTab.EXPLORE && state.seerrConfigured && state.seerrInitialized) {
                        OutlinedTextField(
                            value = state.query,
                            onValueChange = onQueryChange,
                            placeholder = {
                                Text(
                                    when (scope) {
                                        DiscoverScope.MOVIES -> "Search movies on TMDB…"
                                        DiscoverScope.TV -> "Search TV shows on TMDB…"
                                        DiscoverScope.ALL -> "Search movies & series on TMDB…"
                                    },
                                )
                            },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (state.query.isNotBlank()) {
                                    IconButton(onClick = { onQueryChange("") }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Banner toast
            state.banner?.let { msg ->
                item(key = "banner") {
                    GlobeCard(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        accentBorder = GlobeColors.GoldPrimary,
                    ) {
                        Text(msg, style = MaterialTheme.typography.labelLarge, color = GlobeColors.GoldPrimary)
                    }
                }
            }

            // Seerr unconfigured / uninitialized honest guidance card
            if (!state.seerrConfigured || !state.seerrInitialized) {
                item(key = "seerr-setup-card") {
                    GlobeCard(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        accentBorder = GlobeColors.VioletDiscover,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Explore, contentDescription = null, tint = GlobeColors.VioletDiscover)
                            Text(
                                text = if (!state.seerrConfigured) "Connect Seerr to Unlock Discovery" else "Finish Seerr Setup",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = state.error ?: "Add your Seerr instance in Settings to browse live TMDB trending, upcoming releases, genre carousels, trailers, cast, and 1-tap requests.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (state.seerrUrl.isNotBlank() && !state.seerrInitialized) {
                                Button(onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(state.seerrUrl)))
                                    }
                                }) {
                                    Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open Seerr Setup")
                                }
                            }
                            OutlinedButton(onClick = onOpenSettings) {
                                Text("Configure Services")
                            }
                        }
                    }
                }
            }

            if (state.activeTab == DiscoverTab.REQUESTS) {
                if (scopedRequests.isEmpty()) {
                    item(key = "no-requests") {
                        GlobeEmptyState(
                            title = "No Active Requests",
                            subtitle = "Titles you or your users request through Seerr will appear here for instant approval.",
                        )
                    }
                } else {
                    items(scopedRequests, key = { "req-${it.id}" }) { req ->
                        SeerrRequestCard(
                            req = req,
                            modifier = Modifier.padding(horizontal = 16.dp),
                            onClick = { if (req.tmdbId > 0) onOpenDetail(req.mediaType, req.tmdbId) },
                            onApprove = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onHandleRequest(req.id, true)
                            },
                            onDecline = { onHandleRequest(req.id, false) },
                        )
                    }
                }
            } else if (state.query.trim().length >= 2) {
                if (state.isSearching) {
                    item(key = "searching") {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                } else if (scopedSearchResults.isEmpty()) {
                    item(key = "search-empty") {
                        GlobeEmptyState("No Matches", "Nothing found on TMDB for \"${state.query}\".")
                    }
                } else {
                    items(scopedSearchResults, key = { "srch-${it.mediaType}-${it.tmdbId}" }) { item ->
                        DiscoverSearchRow(
                            item = item,
                            modifier = Modifier.padding(horizontal = 16.dp),
                            onClick = { onOpenDetail(item.mediaType, item.tmdbId) },
                            onRequest = { onQuickRequest(item, false) },
                        )
                    }
                }
            } else {
                // Recently Added on Jellyfin
                if (scopedRecentlyAdded.isNotEmpty()) {
                    item(key = "recently-added-rail") {
                        RecentlyAddedRail(items = scopedRecentlyAdded)
                    }
                }

                // Live Genre Explorer
                if (scopedGenres.isNotEmpty()) {
                    item(key = "genre-explorer") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionHeader(
                                title = "Browse by Genre",
                                eyebrow = "CURATED",
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(scopedGenres, key = { "g-${it.mediaType}-${it.id}" }) { genre ->
                                    FilterChip(
                                        selected = state.selectedGenre == genre,
                                        onClick = { onSelectGenre(genre) },
                                        label = { Text(genre.name) },
                                    )
                                }
                            }
                            if (state.isLoadingGenre) {
                                Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                }
                            } else if (state.selectedGenre != null && state.genreItems.isNotEmpty() &&
                                (scope.mediaType == null || state.selectedGenre.mediaType == scope.mediaType)
                            ) {
                                DiscoverPosterRail(
                                    title = "${state.selectedGenre.name} Picks",
                                    eyebrow = state.selectedGenre.mediaType.uppercase(),
                                    items = state.genreItems,
                                    onOpenDetail = onOpenDetail,
                                )
                            }
                        }
                    }
                }

                // Scoped Live Poster Rails
                if (scopedTrending.isNotEmpty()) {
                    item(key = "rail-trending") {
                        DiscoverPosterRail(
                            title = if (scope == DiscoverScope.ALL) "Trending Now" else "Trending ${scope.label}",
                            eyebrow = "SPOTLIGHT",
                            items = scopedTrending,
                            onOpenDetail = onOpenDetail,
                        )
                    }
                }
                if (scope != DiscoverScope.TV && state.popularMovies.isNotEmpty()) {
                    item(key = "rail-movies") {
                        DiscoverPosterRail(
                            title = "Popular Movies",
                            eyebrow = "CINEMA",
                            items = state.popularMovies,
                            onOpenDetail = onOpenDetail,
                        )
                    }
                }
                if (scope != DiscoverScope.MOVIES && state.popularTv.isNotEmpty()) {
                    item(key = "rail-tv") {
                        DiscoverPosterRail(
                            title = "Popular Series",
                            eyebrow = "TELEVISION",
                            items = state.popularTv,
                            onOpenDetail = onOpenDetail,
                        )
                    }
                }
                if (scope != DiscoverScope.TV && state.upcomingMovies.isNotEmpty()) {
                    item(key = "rail-upcoming-movies") {
                        DiscoverPosterRail(
                            title = "Upcoming Movies",
                            eyebrow = "COMING SOON",
                            items = state.upcomingMovies,
                            onOpenDetail = onOpenDetail,
                        )
                    }
                }
                if (scope != DiscoverScope.MOVIES && state.upcomingTv.isNotEmpty()) {
                    item(key = "rail-upcoming-tv") {
                        DiscoverPosterRail(
                            title = "Upcoming Series",
                            eyebrow = "COMING SOON",
                            items = state.upcomingTv,
                            onOpenDetail = onOpenDetail,
                        )
                    }
                }

                // Pending requests quick strip
                val pending = scopedRequests.filter { it.status == SeerrRequestStatus.PENDING }
                if (pending.isNotEmpty()) {
                    item(key = "pending-requests-hdr") {
                        SectionHeader(
                            title = "Pending Requests (${pending.size})",
                            eyebrow = "ACTION NEEDED",
                            actionLabel = "All Requests",
                            onAction = { onSelectTab(DiscoverTab.REQUESTS) },
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                    items(pending.take(3), key = { "pend-${it.id}" }) { req ->
                        SeerrRequestCard(
                            req = req,
                            modifier = Modifier.padding(horizontal = 16.dp),
                            onClick = { if (req.tmdbId > 0) onOpenDetail(req.mediaType, req.tmdbId) },
                            onApprove = { onHandleRequest(req.id, true) },
                            onDecline = { onHandleRequest(req.id, false) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CinemaHeroSpotlight(
    items: ImmutableList<SeerrDiscoverItem>,
    brandLabel: String,
    pendingCount: Int,
    onOpenDetail: (String, Int) -> Unit,
    onRequest: (SeerrDiscoverItem) -> Unit,
    onOpenRequests: () -> Unit,
    onOpenSearch: (() -> Unit)?,
    onOpenSettings: () -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { items.size })
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(410.dp),
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val item = items[page]
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { onOpenDetail(item.mediaType, item.tmdbId) },
            ) {
                CinemaBackdropImage(
                    url = item.backdropUrl.ifBlank { item.posterUrl },
                    title = item.title,
                    modifier = Modifier.fillMaxSize(),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MediaSpecChip("TRENDING #${page + 1}", highlight = true)
                        MediaSpecChip(if (item.mediaType == "tv") "SERIES" else "FILM")
                        if (item.year > 0) MediaSpecChip(item.year.toString())
                        if (item.rating > 0.0) RatingPill(item.rating)
                    }
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.displaySmall,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.overview.isNotBlank()) {
                        Text(
                            text = item.overview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.80f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val requested = item.requestStatus != SeerrRequestStatus.NOT_REQUESTED
                        Button(
                            onClick = { if (requested) onOpenDetail(item.mediaType, item.tmdbId) else onRequest(item) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (requested) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.primary,
                                contentColor = if (requested) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) {
                            Icon(
                                if (requested) Icons.Rounded.Check else Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when (item.requestStatus) {
                                    SeerrRequestStatus.AVAILABLE -> "Available"
                                    SeerrRequestStatus.PENDING -> "Pending"
                                    SeerrRequestStatus.APPROVED, SeerrRequestStatus.PROCESSING -> "Processing"
                                    else -> "Request"
                                },
                            )
                        }
                        OutlinedButton(
                            onClick = { onOpenDetail(item.mediaType, item.tmdbId) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        ) {
                            Text("Details", color = Color.White)
                        }
                    }
                }
            }
        }

        // Floating top bar over hero backdrop
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.55f),
                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.16f)),
            ) {
                Text(
                    text = brandLabel,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = GlobeColors.GoldPrimary,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (pendingCount > 0) {
                    Surface(
                        onClick = onOpenRequests,
                        shape = RoundedCornerShape(999.dp),
                        color = GlobeColors.VioletDiscover.copy(alpha = 0.85f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Inbox, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Text("$pendingCount", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        }
                    }
                }
                if (onOpenSearch != null) {
                    Surface(
                        onClick = onOpenSearch,
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f),
                    ) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = "Global search",
                            tint = Color.White,
                            modifier = Modifier.padding(8.dp).size(18.dp),
                        )
                    }
                }
                Surface(
                    onClick = onOpenSettings,
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.55f),
                ) {
                    Icon(
                        Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        tint = Color.White,
                        modifier = Modifier.padding(8.dp).size(18.dp),
                    )
                }
            }
        }

        // Pager indicators
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            repeat(items.size) { i ->
                val active = pagerState.currentPage == i
                Box(
                    modifier = Modifier
                        .size(width = if (active) 18.dp else 6.dp, height = 5.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (active) GlobeColors.GoldPrimary else Color.White.copy(alpha = 0.35f)),
                )
            }
        }
    }
}

@Composable
private fun RecentlyAddedRail(items: ImmutableList<MediaRecentlyAddedItem>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(
            title = "Ready to Watch",
            eyebrow = "RECENTLY ADDED ON JELLYFIN",
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { it.id }) { item ->
                CinemaPosterCard(
                    title = item.title,
                    subtitle = listOfNotNull(item.year.takeIf { it > 0 }?.toString(), item.subtitle.takeIf { it.isNotBlank() }).joinToString(" · "),
                    posterUrl = item.posterUrl,
                    serviceType = item.serviceType,
                    rating = item.rating,
                    badgeText = "READY",
                    badgeColor = GlobeColors.Success,
                    onClick = {},
                )
            }
        }
    }
}

@Composable
private fun DiscoverPosterRail(
    title: String,
    eyebrow: String,
    items: ImmutableList<SeerrDiscoverItem>,
    onOpenDetail: (String, Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(
            title = title,
            eyebrow = eyebrow,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { "${title}-${it.mediaType}-${it.tmdbId}" }) { item ->
                val (badge, color) = statusBadgeFor(item.requestStatus)
                CinemaPosterCard(
                    title = item.title,
                    subtitle = listOfNotNull(
                        item.year.takeIf { it > 0 }?.toString(),
                        if (item.mediaType == "tv") "Series" else "Movie",
                    ).joinToString(" · "),
                    posterUrl = item.posterUrl,
                    serviceType = ServiceType.SEERR,
                    rating = item.rating,
                    badgeText = badge,
                    badgeColor = color,
                    onClick = { onOpenDetail(item.mediaType, item.tmdbId) },
                )
            }
        }
    }
}

@Composable
private fun DiscoverSearchRow(
    item: SeerrDiscoverItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onRequest: () -> Unit,
) {
    GlobeCard(modifier = modifier.fillMaxWidth(), onClick = onClick) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            GlobePosterImage(
                url = item.posterUrl,
                title = item.title,
                serviceType = ServiceType.SEERR,
                modifier = Modifier.size(width = 62.dp, height = 92.dp),
                cornerRadius = 10.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (item.year > 0) Text("${item.year}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MediaSpecChip(if (item.mediaType == "tv") "SERIES" else "FILM")
                    if (item.rating > 0) {
                        Text("★ ${"%.1f".format(item.rating)}", style = MaterialTheme.typography.labelSmall, color = GlobeColors.GoldPrimary)
                    }
                }
                if (item.overview.isNotBlank()) {
                    Text(item.overview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (item.requestStatus == SeerrRequestStatus.NOT_REQUESTED) {
                OutlinedButton(onClick = onRequest, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                    Text("Request")
                }
            } else {
                val (badge, col) = statusBadgeFor(item.requestStatus)
                if (badge != null) StatusPill(badge, col)
            }
        }
    }
}

@Composable
private fun SeerrRequestCard(
    req: SeerrRequestItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onApprove: () -> Unit,
    onDecline: () -> Unit,
) {
    val (_, color) = statusBadgeFor(req.status)
    GlobeCard(modifier = modifier.fillMaxWidth(), onClick = onClick) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            GlobePosterImage(
                url = req.posterUrl,
                title = req.title,
                serviceType = ServiceType.SEERR,
                modifier = Modifier.size(width = 52.dp, height = 78.dp),
                cornerRadius = 10.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(req.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (req.is4k) MediaSpecChip("4K", highlight = true)
                }
                Text(
                    "Requested by ${req.requestedBy} · ${req.mediaType.uppercase()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                StatusPill(req.status.name, color)
            }
            if (req.status == SeerrRequestStatus.PENDING) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = onApprove) {
                        Icon(Icons.Rounded.Check, contentDescription = "Approve", tint = GlobeColors.Success)
                    }
                    IconButton(onClick = onDecline) {
                        Icon(Icons.Rounded.Close, contentDescription = "Decline", tint = GlobeColors.Error)
                    }
                }
            }
        }
    }
}

private fun statusBadgeFor(status: SeerrRequestStatus): Pair<String?, Color> = when (status) {
    SeerrRequestStatus.AVAILABLE -> "AVAILABLE" to GlobeColors.Success
    SeerrRequestStatus.PENDING -> "PENDING" to GlobeColors.Warning
    SeerrRequestStatus.APPROVED -> "APPROVED" to GlobeColors.Info
    SeerrRequestStatus.PROCESSING -> "PROCESSING" to GlobeColors.CyanSecondary
    SeerrRequestStatus.DECLINED -> "DECLINED" to GlobeColors.Error
    SeerrRequestStatus.NOT_REQUESTED -> null to GlobeColors.GoldPrimary
}

// --- Rich Cinematic Media Detail Screen ---

@Immutable
data class DiscoverDetailUiState(
    val isLoading: Boolean = true,
    val detail: SeerrMediaDetail? = null,
    val isSubmittingRequest: Boolean = false,
    val banner: String? = null,
    val error: String? = null,
)

class DiscoverDetailViewModel(private val repository: GlobeRepository) : ViewModel() {
    private val _state = MutableStateFlow(DiscoverDetailUiState())
    val state: StateFlow<DiscoverDetailUiState> = _state.asStateFlow()

    fun load(mediaType: String, tmdbId: Int) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            repository.getSeerrMediaDetail(mediaType, tmdbId)
                .onSuccess { d -> _state.update { it.copy(isLoading = false, detail = d) } }
                .onFailure { e -> _state.update { it.copy(isLoading = false, error = e.userMessage) } }
        }
    }

    fun submitRequest(mediaType: String, tmdbId: Int, is4k: Boolean, seasons: List<Int>?) {
        viewModelScope.launch {
            _state.update { it.copy(isSubmittingRequest = true) }
            repository.requestSeerrMedia(tmdbId, mediaType, is4k, seasons)
                .onSuccess {
                    _state.update { it.copy(isSubmittingRequest = false, banner = "Request submitted!") }
                    load(mediaType, tmdbId)
                }
                .onFailure { e ->
                    _state.update { it.copy(isSubmittingRequest = false, banner = e.userMessage) }
                }
        }
    }
}

@Composable
fun DiscoverDetailRoute(
    mediaType: String,
    tmdbId: Int,
    onBack: () -> Unit,
    onOpenDetail: (String, Int) -> Unit,
    viewModel: DiscoverDetailViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(mediaType, tmdbId) {
        viewModel.load(mediaType, tmdbId)
    }
    DiscoverDetailScreen(
        state = state,
        onBack = onBack,
        onRetry = { viewModel.load(mediaType, tmdbId) },
        onSubmitRequest = { is4k, seasons -> viewModel.submitRequest(mediaType, tmdbId, is4k, seasons) },
        onOpenRelated = onOpenDetail,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscoverDetailScreen(
    state: DiscoverDetailUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSubmitRequest: (Boolean, List<Int>?) -> Unit,
    onOpenRelated: (String, Int) -> Unit,
) {
    val context = LocalContext.current
    var showRequestDialog by remember { mutableStateOf(false) }

    when {
        state.isLoading && state.detail == null -> GlobeLoadingState("Loading details…")
        state.error != null && state.detail == null -> GlobeErrorState(state.error, onRetry = onRetry)
        state.detail != null -> {
            val detail = state.detail
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // Full-bleed Backdrop Header
                item(key = "backdrop") {
                    Box(modifier = Modifier.fillMaxWidth().height(300.dp)) {
                        CinemaBackdropImage(
                            url = detail.backdropUrl.ifBlank { detail.posterUrl },
                            title = detail.title,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Surface(
                            onClick = onBack,
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.55f),
                            modifier = Modifier
                                .statusBarsPadding()
                                .padding(14.dp),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White,
                                modifier = Modifier.padding(10.dp).size(20.dp),
                            )
                        }

                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            GlobePosterImage(
                                url = detail.posterUrl,
                                title = detail.title,
                                serviceType = ServiceType.SEERR,
                                modifier = Modifier.size(width = 104.dp, height = 156.dp),
                                cornerRadius = 14.dp,
                                enableCrossfade = true,
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(detail.title, style = MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (detail.tagline.isNotBlank()) {
                                    Text(
                                        "\"${detail.tagline}\"",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (detail.year > 0) MediaSpecChip("${detail.year}")
                                    if (detail.runtimeMinutes > 0) MediaSpecChip("${detail.runtimeMinutes} MIN")
                                    if (detail.certification.isNotBlank()) MediaSpecChip(detail.certification)
                                    if (detail.rating > 0) RatingPill(detail.rating)
                                }
                            }
                        }
                    }
                }

                // Banner
                state.banner?.let { msg ->
                    item(key = "detail-banner") {
                        GlobeCard(modifier = Modifier.padding(horizontal = 16.dp), accentBorder = GlobeColors.Success) {
                            Text(msg, style = MaterialTheme.typography.labelLarge, color = GlobeColors.Success)
                        }
                    }
                }

                // Action Row: Request + Trailer + IMDb
                item(key = "actions") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val canRequest = detail.requestStatus == SeerrRequestStatus.NOT_REQUESTED
                        Button(
                            onClick = { if (canRequest) showRequestDialog = true },
                            enabled = canRequest && !state.isSubmittingRequest,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            if (state.isSubmittingRequest) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    if (canRequest) Icons.Rounded.Add else Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when (detail.requestStatus) {
                                    SeerrRequestStatus.AVAILABLE -> "In Library"
                                    SeerrRequestStatus.PENDING -> "Requested"
                                    SeerrRequestStatus.APPROVED, SeerrRequestStatus.PROCESSING -> "Processing"
                                    else -> "Request"
                                },
                            )
                        }

                        if (detail.trailerUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(detail.trailerUrl)))
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Trailer")
                            }
                        }

                        if (detail.imdbId.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.imdb.com/title/${detail.imdbId}/")))
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("IMDb")
                            }
                        }
                    }
                }

                // Genres & Synopsis
                item(key = "synopsis") {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (detail.genres.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                detail.genres.forEach { g -> MediaSpecChip(g) }
                            }
                        }
                        if (detail.overview.isNotBlank()) {
                            Text(detail.overview, style = MaterialTheme.typography.bodyLarge)
                        }
                        val metaLine = listOfNotNull(
                            detail.directorOrCreator.takeIf { it.isNotBlank() }?.let { "By $it" },
                            detail.networkOrStudio.takeIf { it.isNotBlank() },
                            detail.status.takeIf { it.isNotBlank() },
                        ).joinToString(" · ")
                        if (metaLine.isNotBlank()) {
                            Text(metaLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                // Seasons (for TV)
                if (detail.seasons.isNotEmpty()) {
                    item(key = "seasons") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionHeader("Seasons", eyebrow = "${detail.seasons.size} SEASONS", modifier = Modifier.padding(horizontal = 16.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(detail.seasons, key = { "s-${it.seasonNumber}" }) { s ->
                                    GlobeCard(modifier = Modifier.width(156.dp)) {
                                        Text(s.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${s.episodeCount} episodes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (s.airDate.isNotBlank()) {
                                            Text(s.airDate.take(4), style = MaterialTheme.typography.labelSmall, color = GlobeColors.GoldPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Cast & Crew Carousel
                if (detail.cast.isNotEmpty()) {
                    item(key = "cast") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionHeader("Cast", eyebrow = "STARRING", modifier = Modifier.padding(horizontal = 16.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(detail.cast, key = { "cast-${it.id}-${it.name}" }) { member ->
                                    CastCard(member)
                                }
                            }
                        }
                    }
                }

                // Recommendations
                if (detail.recommendations.isNotEmpty()) {
                    item(key = "recs") {
                        DiscoverPosterRail(
                            title = "Recommended",
                            eyebrow = "IF YOU LIKED THIS",
                            items = detail.recommendations.toImmutableList(),
                            onOpenDetail = onOpenRelated,
                        )
                    }
                }

                // Similar
                if (detail.similar.isNotEmpty()) {
                    item(key = "similar") {
                        DiscoverPosterRail(
                            title = "More Like This",
                            eyebrow = "SIMILAR",
                            items = detail.similar.toImmutableList(),
                            onOpenDetail = onOpenRelated,
                        )
                    }
                }
            }

            if (showRequestDialog) {
                RequestOptionsDialog(
                    detail = detail,
                    onDismiss = { showRequestDialog = false },
                    onConfirm = { is4k, seasons ->
                        showRequestDialog = false
                        onSubmitRequest(is4k, seasons)
                    },
                )
            }
        }
    }
}

@Composable
private fun CastCard(member: SeerrCastMember) {
    Column(
        modifier = Modifier.width(88.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        GlobePosterImage(
            url = member.profileUrl,
            title = member.name,
            serviceType = ServiceType.SEERR,
            modifier = Modifier.size(76.dp),
            cornerRadius = 999.dp,
            targetWidthPx = 185,
            targetHeightPx = 185,
        )
        Text(member.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (member.character.isNotBlank()) {
            Text(member.character, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun RequestOptionsDialog(
    detail: SeerrMediaDetail,
    onDismiss: () -> Unit,
    onConfirm: (is4k: Boolean, seasons: List<Int>?) -> Unit,
) {
    var is4k by remember { mutableStateOf(false) }
    var selectedSeasons by remember(detail.seasons) {
        mutableStateOf(detail.seasons.map { it.seasonNumber }.toSet())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Request ${detail.title}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Request in 4K UHD", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = is4k, onCheckedChange = { is4k = it })
                }
                if (detail.mediaType == "tv" && detail.seasons.isNotEmpty()) {
                    Text("Select Seasons", style = MaterialTheme.typography.titleSmall)
                    detail.seasons.take(8).forEach { s ->
                        val checked = s.seasonNumber in selectedSeasons
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedSeasons = if (checked) selectedSeasons - s.seasonNumber else selectedSeasons + s.seasonNumber
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = { c ->
                                selectedSeasons = if (c) selectedSeasons + s.seasonNumber else selectedSeasons - s.seasonNumber
                            })
                            Text("${s.name} (${s.episodeCount} eps)", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val seasons = if (detail.mediaType == "tv" && detail.seasons.isNotEmpty()) selectedSeasons.sorted() else null
                onConfirm(is4k, seasons)
            }) {
                Text("Submit Request")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

val seerrModule = module {
    viewModel { DiscoverViewModel(get()) }
    viewModel { DiscoverDetailViewModel(get()) }
}
