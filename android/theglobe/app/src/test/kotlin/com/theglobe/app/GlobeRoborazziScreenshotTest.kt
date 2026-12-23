package com.theglobe.app

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.theglobe.core.designsystem.GlobeTheme
import com.theglobe.core.domain.GlobeFormatters
import com.theglobe.core.model.AppSettings
import com.theglobe.core.model.ArrLibraryItem
import com.theglobe.core.model.DiskSpaceInfo
import com.theglobe.core.model.DownloadClientSummary
import com.theglobe.core.model.HealthIssue
import com.theglobe.core.model.HistoryEvent
import com.theglobe.core.model.MediaRecentlyAddedItem
import com.theglobe.core.model.MediaSession
import com.theglobe.core.model.QueueItemStatus
import com.theglobe.core.model.SeerrCastMember
import com.theglobe.core.model.SeerrDiscoverItem
import com.theglobe.core.model.SeerrGenre
import com.theglobe.core.model.SeerrMediaDetail
import com.theglobe.core.model.SeerrRequestItem
import com.theglobe.core.model.SeerrRequestStatus
import com.theglobe.core.model.ServiceInstance
import com.theglobe.core.model.ServiceType
import com.theglobe.core.model.SpeedSample
import com.theglobe.core.model.ThemeMode
import com.theglobe.core.model.UnifiedQueueItem
import com.theglobe.core.ui.ArrServiceHubScreen
import com.theglobe.core.ui.ArrServiceUiState
import com.theglobe.feature.activity.ActivityScreen
import com.theglobe.feature.activity.ActivityUiState
import com.theglobe.feature.dashboard.DashboardScreen
import com.theglobe.feature.dashboard.DashboardUiState
import com.theglobe.feature.onboarding.OnboardingScreen
import com.theglobe.feature.onboarding.OnboardingUiState
import com.theglobe.feature.seerr.DiscoverDetailScreen
import com.theglobe.feature.seerr.DiscoverDetailUiState
import com.theglobe.feature.seerr.DiscoverScreen
import com.theglobe.feature.seerr.DiscoverUiState
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class GlobeRoborazziScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun testInstances(): List<ServiceInstance> = listOf(
        ServiceInstance("sonarr", "Sonarr", ServiceType.SONARR, "http://sonarr.local:8989", detectedVersion = "4.0.20"),
        ServiceInstance("radarr", "Radarr", ServiceType.RADARR, "http://radarr.local:7878", detectedVersion = "7.0.3"),
        ServiceInstance("lidarr", "Lidarr", ServiceType.LIDARR, "http://lidarr.local:8686", detectedVersion = "3.1.6"),
        ServiceInstance("prowlarr", "Prowlarr", ServiceType.PROWLARR, "http://prowlarr.local:9696", detectedVersion = "3.2.1"),
        ServiceInstance("bazarr", "Bazarr", ServiceType.BAZARR, "http://bazarr.local:6767", detectedVersion = "1.6.3"),
        ServiceInstance("transmission", "Transmission", ServiceType.TRANSMISSION, "http://transmission.local:9091", detectedVersion = "4.1.1"),
        ServiceInstance("seerr", "Seerr", ServiceType.SEERR, "http://seerr.local:5055", detectedVersion = "3.5.2"),
        ServiceInstance("jellyfin", "Jellyfin", ServiceType.JELLYFIN, "http://jellyfin.local:8096", detectedVersion = "10.10.7"),
    )

    private fun testDiscoverItems(): List<SeerrDiscoverItem> = listOf(
        SeerrDiscoverItem(693134, "movie", "Dune: Part Two", 2024, "Paul Atreides unites with the Fremen on a path of revenge.", "", "", 8.3, listOf(878, 12), SeerrRequestStatus.AVAILABLE),
        SeerrDiscoverItem(95396, "tv", "Severance", 2022, "Mark leads a team of office workers whose memories have been surgically divided.", "", "", 8.4, listOf(18, 9648), SeerrRequestStatus.PENDING, 12, "Johannes"),
        SeerrDiscoverItem(872585, "movie", "Oppenheimer", 2023, "The story of J. Robert Oppenheimer's role in the development of the atomic bomb.", "", "", 8.1, listOf(18, 36), SeerrRequestStatus.NOT_REQUESTED),
        SeerrDiscoverItem(83867, "tv", "Andor", 2022, "In an era filled with danger, deception and intrigue, Cassian Andor embarks on a path.", "", "", 8.2, listOf(10765, 18), SeerrRequestStatus.AVAILABLE),
    )

    private fun testQueueItems(): List<UnifiedQueueItem> = listOf(
        UnifiedQueueItem(
            id = "q1",
            instanceId = "transmission",
            instanceName = "Transmission",
            serviceType = ServiceType.TRANSMISSION,
            title = "Andor.S02E09.2160p.WEB-DL.DDP5.1.Atmos.DV.H.265-FLUX",
            status = QueueItemStatus.DOWNLOADING,
            protocol = "torrent",
            sizeBytes = 8_420_000_000L,
            remainingBytes = 2_190_000_000L,
            progress = 0.74f,
            downloadSpeedBytesPerSec = 42_600_000L,
            uploadSpeedBytesPerSec = 4_200_000L,
            etaSeconds = 51L,
            canBlocklist = false,
        ),
        UnifiedQueueItem(
            id = "q2",
            instanceId = "radarr",
            instanceName = "Radarr",
            serviceType = ServiceType.RADARR,
            title = "The.Zone.of.Interest.2023.2160p.UHD.BluRay.REMUX",
            status = QueueItemStatus.IMPORTING,
            protocol = "torrent",
            sizeBytes = 54_800_000_000L,
            remainingBytes = 0L,
            progress = 1.0f,
            quality = "Remux-2160p",
            canBlocklist = true,
        ),
    )

    private fun testDashboardState(): DashboardUiState = DashboardUiState(
        isLoading = false,
        widgets = AppSettings.defaultDashboardWidgets().toImmutableList(),
        instances = testInstances().toImmutableList(),
        queueItems = testQueueItems().toImmutableList(),
        speedHistory = listOf(22, 34, 48, 52, 60, 58, 72, 81).mapIndexed { idx, mb ->
            SpeedSample(1_766_440_000_000L + idx * 2500L, mb * 1_000_000L, (8 + idx) * 1_000_000L)
        }.toImmutableList(),
        totalDownloadSpeed = 81_000_000L,
        totalUploadSpeed = 15_000_000L,
        mediaSessions = persistentListOf(
            MediaSession(
                id = "s1",
                instanceId = "jellyfin",
                serviceType = ServiceType.JELLYFIN,
                userName = "Johannes",
                title = "Halt and Catch Fire",
                subtitle = "S01E01 · I/O",
                mediaType = "episode",
                clientName = "Jellyfin Android",
                deviceName = "Pixel 10",
                isTranscoding = false,
                streamSummary = "Direct Play · 1080p HEVC",
                progress = 0.58f,
                isPaused = false,
                posterUrl = "",
            ),
        ),
        recentlyAdded = persistentListOf(
            MediaRecentlyAddedItem("r1", "jellyfin", ServiceType.JELLYFIN, "Halt and Catch Fire", "Series", 2014, "series", "", "", 8.4),
            MediaRecentlyAddedItem("r2", "jellyfin", ServiceType.JELLYFIN, "Dune: Part Two", "Movie", 2024, "movie", "", "", 8.3),
        ),
        trending = testDiscoverItems().toImmutableList(),
        diskSpaces = persistentListOf(
            DiskSpaceInfo("sonarr", "/data", "Media Pool", 6_480_000_000_000L, 18_000_000_000_000L),
        ),
        healthIssues = persistentListOf(),
        recentHistory = persistentListOf(
            HistoryEvent(1, "sonarr", ServiceType.SONARR, "downloadFolderImported", "Halt.and.Catch.Fire.S01E01.1080p", "Halt and Catch Fire S01E01", "Bluray-1080p", "2026-12-22T18:42:00Z"),
        ),
    )

    private fun testSonarrItems(): List<ArrLibraryItem> = listOf(
        "Halt and Catch Fire" to 2014,
        "Severance" to 2022,
        "Andor" to 2022,
        "The Bear" to 2022,
        "Slow Horses" to 2022,
        "Shogun" to 2024,
    ).mapIndexed { idx, (title, year) ->
        ArrLibraryItem(
            compositeId = "sonarr:${idx + 1}",
            instanceId = "sonarr",
            serviceType = ServiceType.SONARR,
            remoteId = idx + 1,
            title = title,
            sortTitle = title.lowercase(),
            year = year,
            status = "continuing",
            overview = "",
            networkOrStudio = "AMC",
            posterUrl = "",
            backdropUrl = "",
            monitored = true,
            hasFile = true,
            sizeOnDiskBytes = 18_000_000_000L,
            qualityProfileId = 1,
            qualityProfileName = "HD-1080p",
            rootFolderPath = "/data/tv",
            path = "/data/tv/$title",
            rating = 8.4,
            itemCount = 10,
            availableCount = 10,
        )
    }

    @Test
    fun captureDiscoverAmoled() {
        val items = testDiscoverItems().toImmutableList()
        composeRule.setContent {
            GlobeTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
                DiscoverScreen(
                    state = DiscoverUiState(
                        isLoading = false,
                        seerrConfigured = true,
                        seerrInitialized = true,
                        trending = items,
                        popularMovies = items,
                        popularTv = items,
                        genres = persistentListOf(SeerrGenre(878, "Sci-Fi"), SeerrGenre(18, "Drama"), SeerrGenre(53, "Thriller")),
                        requests = persistentListOf(
                            SeerrRequestItem(12, "seerr", 95396, "tv", "Severance", 2022, "", "", "Johannes", "2026-12-22", SeerrRequestStatus.PENDING, true),
                        ),
                        recentlyAdded = persistentListOf(
                            MediaRecentlyAddedItem("r1", "jellyfin", ServiceType.JELLYFIN, "Halt and Catch Fire", "Series", 2014, "series", "", "", 8.4),
                        ),
                    ),
                    onSelectTab = {}, onRefresh = {}, onQueryChange = {}, onSelectGenre = {},
                    onOpenDetail = { _, _ -> }, onQuickRequest = { _, _ -> }, onHandleRequest = { _, _ -> }, onOpenSettings = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("../screenshots/golden/discover_dark.png")
    }

    @Test
    fun captureDiscoverDetailAmoled() {
        composeRule.setContent {
            GlobeTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
                DiscoverDetailScreen(
                    state = DiscoverDetailUiState(
                        isLoading = false,
                        detail = SeerrMediaDetail(
                            tmdbId = 693134,
                            mediaType = "movie",
                            title = "Dune: Part Two",
                            tagline = "Long live the fighters.",
                            year = 2024,
                            runtimeMinutes = 166,
                            status = "Released",
                            overview = "Follow the mythic journey of Paul Atreides as he unites with Chani and the Fremen while on a warpath of revenge against the conspirators who destroyed his family.",
                            rating = 8.3,
                            certification = "PG-13",
                            imdbId = "tt15239678",
                            trailerUrl = "https://www.youtube.com/watch?v=Way9Dexny3w",
                            genres = listOf("Science Fiction", "Adventure"),
                            directorOrCreator = "Denis Villeneuve",
                            networkOrStudio = "Legendary Pictures",
                            cast = listOf(
                                SeerrCastMember(1, "Timothée Chalamet", "Paul Atreides", ""),
                                SeerrCastMember(2, "Zendaya", "Chani", ""),
                                SeerrCastMember(3, "Rebecca Ferguson", "Lady Jessica", ""),
                            ),
                            recommendations = testDiscoverItems(),
                            requestStatus = SeerrRequestStatus.NOT_REQUESTED,
                        ),
                    ),
                    onBack = {}, onRetry = {}, onSubmitRequest = { _, _ -> }, onOpenRelated = { _, _ -> },
                )
            }
        }
        composeRule.onRoot().captureRoboImage("../screenshots/golden/discover_detail_dark.png")
    }

    @Test
    fun captureOnboardingAmoled() {
        composeRule.setContent {
            GlobeTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
                OnboardingScreen(
                    state = OnboardingUiState(),
                    onSelectType = {}, onNameChange = {}, onLanUrlChange = {}, onRemoteUrlChange = {},
                    onApiKeyChange = {}, onLanSsidsChange = {}, onToggleAdvanced = {},
                    onUseBasicAuthChange = {}, onBasicUserChange = {}, onBasicPassChange = {},
                    onCustomHeaderKeyChange = {}, onCustomHeaderValueChange = {},
                    onTestConnection = {}, onSaveInstance = {}, onRemoveInstance = {},
                    onFinish = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("../screenshots/golden/onboarding_dark.png")
    }

    @Test
    fun captureDashboardPopulatedAmoled() {
        composeRule.setContent {
            GlobeTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
                DashboardScreen(
                    state = testDashboardState(),
                    onRefresh = {}, onToggleWidget = { _, _ -> }, onMoveWidget = { _, _ -> },
                    onOpenActivity = {}, onOpenDiscover = {}, onOpenDiscoverDetail = { _, _ -> },
                    onOpenService = {}, onOpenSettings = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("../screenshots/golden/dashboard_populated_dark.png")
    }

    @Test
    fun captureDashboardPopulatedLight() {
        composeRule.setContent {
            GlobeTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                DashboardScreen(
                    state = testDashboardState(),
                    onRefresh = {}, onToggleWidget = { _, _ -> }, onMoveWidget = { _, _ -> },
                    onOpenActivity = {}, onOpenDiscover = {}, onOpenDiscoverDetail = { _, _ -> },
                    onOpenService = {}, onOpenSettings = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("../screenshots/golden/dashboard_populated_light.png")
    }

    @Test
    fun captureDashboardLoadingEmptyError() {
        composeRule.setContent {
            GlobeTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
                DashboardScreen(
                    state = DashboardUiState(isLoading = false, errorMessage = "Could not reach server. Check Tailscale."),
                    onRefresh = {}, onToggleWidget = { _, _ -> }, onMoveWidget = { _, _ -> },
                    onOpenActivity = {}, onOpenDiscover = {}, onOpenDiscoverDetail = { _, _ -> },
                    onOpenService = {}, onOpenSettings = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("../screenshots/golden/dashboard_error_dark.png")
    }

    @Test
    fun captureDashboardEmptyState() {
        composeRule.setContent {
            GlobeTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
                DashboardScreen(
                    state = DashboardUiState(isLoading = false),
                    onRefresh = {}, onToggleWidget = { _, _ -> }, onMoveWidget = { _, _ -> },
                    onOpenActivity = {}, onOpenDiscover = {}, onOpenDiscoverDetail = { _, _ -> },
                    onOpenService = {}, onOpenSettings = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("../screenshots/golden/dashboard_empty_dark.png")
    }

    @Test
    fun captureSonarrLibraryGridAmoled() {
        val items = testSonarrItems()
        composeRule.setContent {
            GlobeTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
                ArrServiceHubScreen(
                    state = ArrServiceUiState(
                        serviceType = ServiceType.SONARR,
                        isLoading = false,
                        items = items.toImmutableList(),
                        totalLibraryCount = items.size,
                        isGridView = true,
                    ),
                    onSelectTab = {}, onSelectInstance = {}, onSearchQueryChange = {},
                    onSelectFilter = {}, onSelectSort = {}, onToggleGridView = {},
                    onRefresh = {}, onOpenDetail = {}, onToggleSelectItem = {},
                    onClearSelection = {}, onBulkMonitor = {}, onBulkSearch = {},
                    onBulkDelete = {}, onToggleWantedMode = {}, onLookupQueryChange = {},
                    onExecuteLookup = {}, onAddMedia = { _, _ -> }, onRunTask = {},
                    onRestartService = {}, formatBytes = GlobeFormatters::formatBytes,
                    formatDate = GlobeFormatters::formatShortDateTime,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("../screenshots/golden/sonarr_grid_dark.png")
    }

    @Test
    fun captureActivityQueueAmoled() {
        composeRule.setContent {
            GlobeTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
                ActivityScreen(
                    state = ActivityUiState(
                        queueItems = testQueueItems().toImmutableList(),
                        clientSummaries = persistentListOf(
                            DownloadClientSummary("transmission", "Transmission", ServiceType.TRANSMISSION, 42_600_000L, 4_200_000L, false, 0L, 1, 0),
                        ),
                        speedHistory = testDashboardState().speedHistory,
                        totalDownloadSpeed = 42_600_000L,
                        totalUploadSpeed = 4_200_000L,
                    ),
                    onRefresh = {}, onSelectFilter = {}, onTogglePauseItem = {},
                    onPauseAll = {}, onResumeAll = {}, onSetSpeedLimit = {},
                    onRemoveItem = { _, _, _ -> }, onAddDownload = { _, _ -> }, onOpenDownloads = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("../screenshots/golden/activity_queue_dark.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w1280dp-h800dp-xhdpi")
    fun captureDashboardTablet() {
        composeRule.setContent {
            GlobeTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
                DashboardScreen(
                    state = testDashboardState(),
                    onRefresh = {}, onToggleWidget = { _, _ -> }, onMoveWidget = { _, _ -> },
                    onOpenActivity = {}, onOpenDiscover = {}, onOpenDiscoverDetail = { _, _ -> },
                    onOpenService = {}, onOpenSettings = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("../screenshots/golden/dashboard_tablet_dark.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w915dp-h412dp-xxhdpi")
    fun captureDashboardLandscape() {
        composeRule.setContent {
            GlobeTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
                DashboardScreen(
                    state = testDashboardState(),
                    onRefresh = {}, onToggleWidget = { _, _ -> }, onMoveWidget = { _, _ -> },
                    onOpenActivity = {}, onOpenDiscover = {}, onOpenDiscoverDetail = { _, _ -> },
                    onOpenService = {}, onOpenSettings = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("../screenshots/golden/dashboard_landscape_dark.png")
    }

    @Test
    fun captureDashboardLoadingState() {
        composeRule.setContent {
            GlobeTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
                DashboardScreen(
                    state = DashboardUiState(isLoading = true),
                    onRefresh = {}, onToggleWidget = { _, _ -> }, onMoveWidget = { _, _ -> },
                    onOpenActivity = {}, onOpenDiscover = {}, onOpenDiscoverDetail = { _, _ -> },
                    onOpenService = {}, onOpenSettings = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("../screenshots/golden/dashboard_loading_dark.png")
    }

    @Test
    fun captureSonarrListAmoled() {
        val items = testSonarrItems()
        composeRule.setContent {
            GlobeTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
                ArrServiceHubScreen(
                    state = ArrServiceUiState(
                        serviceType = ServiceType.SONARR,
                        isLoading = false,
                        items = items.toImmutableList(),
                        totalLibraryCount = items.size,
                        isGridView = false,
                    ),
                    onSelectTab = {}, onSelectInstance = {}, onSearchQueryChange = {},
                    onSelectFilter = {}, onSelectSort = {}, onToggleGridView = {},
                    onRefresh = {}, onOpenDetail = {}, onToggleSelectItem = {},
                    onClearSelection = {}, onBulkMonitor = {}, onBulkSearch = {},
                    onBulkDelete = {}, onToggleWantedMode = {}, onLookupQueryChange = {},
                    onExecuteLookup = {}, onAddMedia = { _, _ -> }, onRunTask = {},
                    onRestartService = {}, formatBytes = GlobeFormatters::formatBytes,
                    formatDate = GlobeFormatters::formatShortDateTime,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("../screenshots/golden/sonarr_list_dark.png")
    }
}
