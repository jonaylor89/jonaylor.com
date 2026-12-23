package com.theglobe.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp

enum class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    MOVIES("movies", "Movies", Icons.Rounded.Movie),
    TV_SHOWS("tv", "TV Shows", Icons.Rounded.LiveTv),
    MUSIC("music", "Music", Icons.Rounded.MusicNote),
    SERVER("server", "Server", Icons.Rounded.Dns),
}

@Composable
fun isExpandedLayout(): Boolean {
    val config = LocalConfiguration.current
    return config.screenWidthDp >= 600
}

@Composable
fun GlobeAdaptiveShell(
    currentRoute: String,
    showNavigation: Boolean,
    onSelectDestination: (TopLevelDestination) -> Unit,
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable (Modifier) -> Unit,
) {
    val expanded = isExpandedLayout()

    if (!showNavigation) {
        Scaffold(
            snackbarHost = snackbarHost,
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
        ) { padding ->
            content(Modifier.fillMaxSize().padding(padding))
        }
        return
    }

    if (expanded) {
        Scaffold(
            snackbarHost = snackbarHost,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = MaterialTheme.colorScheme.background,
        ) { padding ->
            Row(modifier = Modifier.fillMaxSize().padding(padding)) {
                NavigationRail(
                    modifier = Modifier.fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Spacer(Modifier.height(12.dp))
                    TopLevelDestination.entries.forEach { dest ->
                        val selected = isDestinationSelected(currentRoute, dest)
                        NavigationRailItem(
                            selected = selected,
                            onClick = { onSelectDestination(dest) },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label, maxLines = 1) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                    }
                }
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    content(Modifier.fillMaxSize())
                }
            }
        }
    } else {
        Scaffold(
            snackbarHost = snackbarHost,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                Column {
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 0.dp,
                    ) {
                        TopLevelDestination.entries.forEach { dest ->
                            val selected = isDestinationSelected(currentRoute, dest)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { onSelectDestination(dest) },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                            )
                        }
                    }
                }
            },
        ) { padding ->
            content(Modifier.fillMaxSize().padding(padding))
        }
    }
}

private fun isDestinationSelected(currentRoute: String, dest: TopLevelDestination): Boolean = when (dest) {
    TopLevelDestination.MOVIES -> currentRoute == "movies" || currentRoute.startsWith("radarr")
    TopLevelDestination.TV_SHOWS -> currentRoute == "tv" || currentRoute.startsWith("sonarr")
    TopLevelDestination.MUSIC -> currentRoute == "music" || currentRoute.startsWith("lidarr")
    TopLevelDestination.SERVER -> currentRoute == "server" ||
        currentRoute in setOf("activity", "prowlarr", "bazarr", "downloads", "media", "seerr", "search", "settings")
}
