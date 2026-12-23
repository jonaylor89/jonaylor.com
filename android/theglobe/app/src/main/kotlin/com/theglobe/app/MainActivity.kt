package com.theglobe.app

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.theglobe.core.designsystem.GlobeCard
import com.theglobe.core.designsystem.GlobeColors
import com.theglobe.core.designsystem.GlobeTheme
import com.theglobe.core.designsystem.StatusPill
import com.theglobe.core.domain.GlobeRepository
import com.theglobe.core.model.AppSettings
import com.theglobe.core.model.ServiceCategory
import com.theglobe.core.model.ServiceInstance
import com.theglobe.core.model.ServiceType
import com.theglobe.core.model.ThemeMode
import com.theglobe.core.ui.GlobeAdaptiveShell
import com.theglobe.core.ui.TopLevelDestination
import com.theglobe.core.ui.isExpandedLayout
import com.theglobe.feature.activity.ActivityRoute
import com.theglobe.feature.bazarr.BazarrRoute
import com.theglobe.feature.dashboard.DashboardRoute
import com.theglobe.feature.downloads.DownloadsRoute
import com.theglobe.feature.lidarr.LidarrDetailRoute
import com.theglobe.feature.lidarr.LidarrRoute
import com.theglobe.feature.media.MediaServerRoute
import com.theglobe.feature.onboarding.OnboardingRoute
import com.theglobe.feature.prowlarr.ProwlarrRoute
import com.theglobe.feature.radarr.RadarrDetailRoute
import com.theglobe.feature.radarr.RadarrRoute
import com.theglobe.feature.search.GlobalSearchRoute
import com.theglobe.feature.seerr.DiscoverDetailRoute
import com.theglobe.feature.seerr.DiscoverRoute
import com.theglobe.feature.seerr.DiscoverScope
import com.theglobe.feature.seerr.SeerrRoute
import com.theglobe.feature.settings.SettingsRoute
import com.theglobe.feature.sonarr.SonarrDetailRoute
import com.theglobe.feature.sonarr.SonarrRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject
import java.net.URLDecoder
import java.net.URLEncoder

class MainActivity : FragmentActivity() {

    private val repository: GlobeRepository by inject()
    private val pendingDownloadUri = mutableStateOf<String?>(null)
    private val launchStartRoute = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val settings by repository.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
            val instances by repository.activeInstancesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
            val coroutineScope = rememberCoroutineScope()

            var isUnlocked by remember { mutableStateOf(true) }
            LaunchedEffect(settings.biometricLockEnabled) {
                if (settings.biometricLockEnabled) {
                    isUnlocked = false
                    promptBiometricUnlock { ok -> isUnlocked = ok }
                } else {
                    isUnlocked = true
                }
            }

            // Debug-only encrypted local provisioning hook
            LaunchedEffect(intent) {
                if (BuildConfig.DEBUG) {
                    val pass = intent?.getStringExtra(EXTRA_PROVISION_PASSPHRASE)
                    val file = cacheDir.resolve("provision.enc.json")
                    if (!pass.isNullOrBlank() && file.exists()) {
                        val raw = withContext(Dispatchers.IO) {
                            val text = file.readText()
                            file.delete()
                            text
                        }
                        repository.settingsStore.importEncryptedBackup(raw, pass)
                        repository.refreshDashboardAndQueues()
                    }
                }
                intent?.getStringExtra(EXTRA_THEME)?.let { themeName ->
                    ThemeMode.entries.firstOrNull { it.name.equals(themeName, true) }?.let {
                        repository.settingsStore.setThemeMode(it)
                    }
                }
            }

            val systemDark = isSystemInDarkTheme()
            LaunchedEffect(settings.themeMode, systemDark) {
                val isLight = when (settings.themeMode) {
                    ThemeMode.LIGHT -> true
                    ThemeMode.DARK -> false
                    ThemeMode.SYSTEM -> !systemDark
                }
                enableEdgeToEdge(
                    statusBarStyle = if (isLight) {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (isLight) {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    },
                )
            }

            GlobeTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor,
            ) {
                if (!isUnlocked) {
                    BiometricLockScreen(onUnlock = { promptBiometricUnlock { ok -> isUnlocked = ok } })
                } else {
                    GlobeRootApp(
                        settings = settings,
                        instances = instances,
                        overrideStartRoute = launchStartRoute.value,
                    )
                }

                // System-wide magnet: / .torrent / .nzb handler dialog
                pendingDownloadUri.value?.let { uri ->
                    val clients = instances.filter { it.type.category == ServiceCategory.DOWNLOAD_CLIENT }
                    AlertDialog(
                        onDismissRequest = { pendingDownloadUri.value = null },
                        title = { Text("Send Download to Client") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(uri, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                if (clients.isEmpty()) {
                                    Text("No download client configured yet.", color = GlobeColors.Warning)
                                } else {
                                    clients.forEach { client ->
                                        OutlinedButton(
                                            onClick = {
                                                coroutineScope.launch {
                                                    repository.addDownloadToClient(client.id, uri)
                                                }
                                                pendingDownloadUri.value = null
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text("Send to ${client.name} (${client.type.displayName})")
                                        }
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { pendingDownloadUri.value = null }) { Text("Close") }
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        intent.getStringExtra(EXTRA_START_ROUTE)?.takeIf { it.isNotBlank() }?.let {
            launchStartRoute.value = it
        }
        when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString?.takeIf {
                it.startsWith("magnet:", ignoreCase = true) ||
                    it.endsWith(".torrent", ignoreCase = true) ||
                    it.endsWith(".nzb", ignoreCase = true)
            }?.let { pendingDownloadUri.value = it }

            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()?.takeIf {
                it.startsWith("magnet:", ignoreCase = true) || it.startsWith("http", ignoreCase = true)
            }?.let { pendingDownloadUri.value = it }
        }
    }

    private fun promptBiometricUnlock(onResult: (Boolean) -> Unit) {
        val manager = BiometricManager.from(this)
        val canAuth = manager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
        )
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            onResult(true)
            return
        }
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onResult(true)
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onResult(false)
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock The Globe")
            .setSubtitle("Authenticate to access your media servers")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            )
            .build()
        prompt.authenticate(info)
    }

    companion object {
        const val EXTRA_START_ROUTE = "start_route"
        const val EXTRA_THEME = "theme"
        const val EXTRA_PROVISION_PASSPHRASE = "provision_passphrase"
    }
}

@Composable
private fun BiometricLockScreen(onUnlock: () -> Unit) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = GlobeColors.GoldPrimary, modifier = Modifier.size(64.dp))
            Spacer(Modifier.height(16.dp))
            Text("The Globe is Locked", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Button(onClick = onUnlock) { Text("Unlock") }
        }
    }
}

@Composable
private fun GlobeRootApp(
    settings: AppSettings,
    instances: List<ServiceInstance>,
    overrideStartRoute: String?,
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: TopLevelDestination.MOVIES.route

    val startDestination = when {
        !overrideStartRoute.isNullOrBlank() -> overrideStartRoute
        settings.onboardingCompleted || instances.isNotEmpty() -> TopLevelDestination.MOVIES.route
        else -> "onboarding"
    }

    LaunchedEffect(overrideStartRoute) {
        if (!overrideStartRoute.isNullOrBlank() && currentRoute != overrideStartRoute) {
            navController.navigate(overrideStartRoute) {
                launchSingleTop = true
            }
        }
    }

    val showChrome = currentRoute != "onboarding" && !currentRoute.contains("/detail/")

    fun openDiscoverDetail(mediaType: String, tmdbId: Int) {
        navController.navigate("discover/detail/$mediaType/$tmdbId")
    }

    fun navigateToService(type: ServiceType) {
        val route = when (type) {
            ServiceType.RADARR -> TopLevelDestination.MOVIES.route
            ServiceType.SONARR -> TopLevelDestination.TV_SHOWS.route
            ServiceType.LIDARR -> TopLevelDestination.MUSIC.route
            ServiceType.PROWLARR -> "prowlarr"
            ServiceType.BAZARR -> "bazarr"
            ServiceType.SEERR -> "seerr"
            ServiceType.JELLYFIN, ServiceType.PLEX, ServiceType.TAUTULLI -> "media"
            ServiceType.SABNZBD, ServiceType.NZBGET, ServiceType.QBITTORRENT,
            ServiceType.TRANSMISSION, ServiceType.DELUGE,
            -> "downloads"
        }
        navController.navigate(route) { launchSingleTop = true }
    }

    GlobeAdaptiveShell(
        currentRoute = currentRoute,
        showNavigation = showChrome,
        onSelectDestination = { dest ->
            navController.navigate(dest.route) {
                popUpTo(TopLevelDestination.MOVIES.route) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        },
    ) { contentModifier ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = contentModifier,
        ) {
            composable("onboarding") {
                OnboardingRoute(
                    onComplete = {
                        navController.navigate(TopLevelDestination.MOVIES.route) {
                            popUpTo("onboarding") { inclusive = true }
                        }
                    },
                )
            }

            // Tab 1: Movies (Discover Movies + Radarr Library + Movie Requests)
            composable(TopLevelDestination.MOVIES.route) {
                DiscoverRoute(
                    scope = DiscoverScope.MOVIES,
                    onOpenDetail = ::openDiscoverDetail,
                    onOpenSearch = { navController.navigate("search") },
                    onOpenSettings = { navController.navigate("settings") },
                    libraryContent = {
                        RadarrRoute(
                            embedded = true,
                            onOpenDetail = { id -> navController.navigate("radarr/detail/${URLEncoder.encode(id, "UTF-8")}") },
                        )
                    },
                )
            }

            // Tab 2: TV Shows (Discover TV + Sonarr Library + TV Requests)
            composable(TopLevelDestination.TV_SHOWS.route) {
                DiscoverRoute(
                    scope = DiscoverScope.TV,
                    onOpenDetail = ::openDiscoverDetail,
                    onOpenSearch = { navController.navigate("search") },
                    onOpenSettings = { navController.navigate("settings") },
                    libraryContent = {
                        SonarrRoute(
                            embedded = true,
                            onOpenDetail = { id -> navController.navigate("sonarr/detail/${URLEncoder.encode(id, "UTF-8")}") },
                        )
                    },
                )
            }

            // Tab 3: Music (Lidarr)
            composable(TopLevelDestination.MUSIC.route) {
                LidarrRoute(
                    onOpenDetail = { id -> navController.navigate("lidarr/detail/${URLEncoder.encode(id, "UTF-8")}") },
                )
            }

            // Tab 4: Server (Overview + Live Activity + Services/Tools/Settings)
            composable(TopLevelDestination.SERVER.route) {
                ServerHubScreen(
                    instances = instances,
                    disabledServices = settings.disabledServices,
                    onOpenDiscoverDetail = ::openDiscoverDetail,
                    onOpenMovies = { navController.navigate(TopLevelDestination.MOVIES.route) },
                    onOpenService = ::navigateToService,
                    onOpenRoute = { route -> navController.navigate(route) { launchSingleTop = true } },
                )
            }

            // Rich Cinema Detail (TMDB via Seerr)
            composable(
                route = "discover/detail/{mediaType}/{tmdbId}",
                arguments = listOf(
                    navArgument("mediaType") { type = NavType.StringType },
                    navArgument("tmdbId") { type = NavType.IntType },
                ),
            ) { entry ->
                val mediaType = entry.arguments?.getString("mediaType") ?: "movie"
                val tmdbId = entry.arguments?.getInt("tmdbId") ?: 0
                DiscoverDetailRoute(
                    mediaType = mediaType,
                    tmdbId = tmdbId,
                    onBack = { navController.popBackStack() },
                    onOpenDetail = ::openDiscoverDetail,
                )
            }

            // Secondary / Detail routes
            composable(
                route = "sonarr/detail/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) { entry ->
                val id = URLDecoder.decode(entry.arguments?.getString("id").orEmpty(), "UTF-8")
                SonarrDetailRoute(compositeId = id, onBack = { navController.popBackStack() })
            }
            composable(
                route = "radarr/detail/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) { entry ->
                val id = URLDecoder.decode(entry.arguments?.getString("id").orEmpty(), "UTF-8")
                RadarrDetailRoute(compositeId = id, onBack = { navController.popBackStack() })
            }
            composable(
                route = "lidarr/detail/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) { entry ->
                val id = URLDecoder.decode(entry.arguments?.getString("id").orEmpty(), "UTF-8")
                LidarrDetailRoute(compositeId = id, onBack = { navController.popBackStack() })
            }

            composable("search") {
                GlobalSearchRoute(
                    onOpenService = ::navigateToService,
                    onOpenDiscoverDetail = ::openDiscoverDetail,
                )
            }
            composable("settings") {
                SettingsRoute(onOpenAddInstance = { navController.navigate("onboarding") })
            }
            composable("prowlarr") { ProwlarrRoute() }
            if (BuildConfig.ENABLE_BAZARR_MODULE) {
                composable("bazarr") { BazarrRoute() }
            }
            composable("downloads") { DownloadsRoute() }
            composable("seerr") {
                SeerrRoute(
                    onOpenDetail = ::openDiscoverDetail,
                    onOpenSettings = { navController.navigate("settings") },
                )
            }
            composable("media") { MediaServerRoute() }
            composable("activity") {
                ActivityRoute(onOpenDownloads = { navController.navigate("downloads") })
            }
        }
    }
}

private enum class ServerTab(val label: String) {
    OVERVIEW("Overview"),
    ACTIVITY("Activity"),
    SERVICES("Services"),
}

private data class ServerToolTile(
    val key: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val badge: String,
    val onClick: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ServerHubScreen(
    instances: List<ServiceInstance>,
    disabledServices: Set<ServiceType>,
    onOpenDiscoverDetail: (String, Int) -> Unit,
    onOpenMovies: () -> Unit,
    onOpenService: (ServiceType) -> Unit,
    onOpenRoute: (String) -> Unit,
) {
    var activeTab by rememberSaveable { mutableStateOf(ServerTab.OVERVIEW) }
    val expanded = isExpandedLayout()

    Column(modifier = Modifier.fillMaxSize()) {
        // Unified Server Header + Segmented Switcher
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Server", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    StatusPill("${instances.size} ONLINE", GlobeColors.Success)
                }
                Row {
                    IconButton(onClick = { onOpenRoute("search") }) {
                        Icon(Icons.Rounded.Search, contentDescription = "Global search")
                    }
                    IconButton(onClick = { onOpenRoute("settings") }) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                    }
                }
            }
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ServerTab.entries.forEachIndexed { idx, tab ->
                    SegmentedButton(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        shape = SegmentedButtonDefaults.itemShape(idx, ServerTab.entries.size),
                    ) {
                        Text(tab.label)
                    }
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (activeTab) {
                ServerTab.OVERVIEW -> DashboardRoute(
                    embedded = true,
                    onOpenActivity = { activeTab = ServerTab.ACTIVITY },
                    onOpenDiscover = onOpenMovies,
                    onOpenDiscoverDetail = onOpenDiscoverDetail,
                    onOpenService = onOpenService,
                    onOpenSettings = { onOpenRoute("settings") },
                )

                ServerTab.ACTIVITY -> ActivityRoute(
                    embedded = true,
                    onOpenDownloads = { onOpenRoute("downloads") },
                )

                ServerTab.SERVICES -> {
                    val tiles = buildList {
                        if (ServiceType.PROWLARR !in disabledServices) {
                            val c = instances.count { it.type == ServiceType.PROWLARR }
                            add(ServerToolTile("prowlarr", "Prowlarr", "Indexers & Search", Icons.Rounded.Radar, GlobeColors.accentFor(ServiceType.PROWLARR), if (c > 0) "$c online" else "Setup") { onOpenRoute("prowlarr") })
                        }
                        if (BuildConfig.ENABLE_BAZARR_MODULE && ServiceType.BAZARR !in disabledServices) {
                            val c = instances.count { it.type == ServiceType.BAZARR }
                            add(ServerToolTile("bazarr", "Bazarr", "Subtitles & Sync", Icons.Rounded.Subtitles, GlobeColors.accentFor(ServiceType.BAZARR), if (c > 0) "$c online" else "Setup") { onOpenRoute("bazarr") })
                        }
                        val dlCount = instances.count { it.type.category == ServiceCategory.DOWNLOAD_CLIENT }
                        add(ServerToolTile("downloads", "Downloads", "Transmission · SAB · qBit", Icons.Rounded.Download, GlobeColors.accentFor(ServiceType.TRANSMISSION), if (dlCount > 0) "$dlCount online" else "Setup") { onOpenRoute("downloads") })

                        val mediaCount = instances.count { it.type.category == ServiceCategory.MEDIA_SERVER }
                        add(ServerToolTile("media", "Media Server", "Jellyfin · Plex · Tautulli", Icons.Rounded.PlayCircle, GlobeColors.accentFor(ServiceType.JELLYFIN), if (mediaCount > 0) "$mediaCount online" else "Setup") { onOpenRoute("media") })

                        if (ServiceType.SEERR !in disabledServices) {
                            val c = instances.count { it.type == ServiceType.SEERR }
                            add(ServerToolTile("seerr", "Seerr Requests", "Pending & Approvals", Icons.Rounded.Explore, GlobeColors.accentFor(ServiceType.SEERR), if (c > 0) "$c online" else "Setup") { onOpenRoute("seerr") })
                        }
                        add(ServerToolTile("search", "Global Search", "Query entire stack", Icons.Rounded.Search, GlobeColors.CyanSecondary, "ALL") { onOpenRoute("search") })
                        add(ServerToolTile("settings", "Settings", "Servers, Backup & Theme", Icons.Rounded.Settings, GlobeColors.GoldPrimary, "${instances.size} hosts") { onOpenRoute("settings") })
                    }

                    LazyVerticalGrid(
                        columns = if (expanded) GridCells.Adaptive(210.dp) else GridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(tiles, key = { it.key }) { tile ->
                            GlobeCard(onClick = tile.onClick, accentBorder = tile.accent) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(tile.icon, contentDescription = null, tint = tile.accent, modifier = Modifier.size(28.dp))
                                    StatusPill(tile.badge, if (tile.badge == "Setup") MaterialTheme.colorScheme.onSurfaceVariant else GlobeColors.Success)
                                }
                                Spacer(Modifier.height(12.dp))
                                Text(tile.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(tile.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
