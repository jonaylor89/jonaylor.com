package com.theglobe.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT,
}

@Serializable
enum class DashboardWidgetType(val title: String) {
    NOW_PLAYING("Now Playing"),
    ACTIVITY_QUEUE("Active Queue & Speeds"),
    RECENTLY_ADDED("Recently Added"),
    DISCOVER_TRENDING("Discover Trending"),
    DISK_SPACE("Disk Space"),
    RECENT_DOWNLOADS("Recent Downloads"),
    HEALTH_WARNINGS("Health Warnings"),
    SERVER_STATUS("Server Status"),
}

@Serializable
data class DashboardWidgetConfig(
    val type: DashboardWidgetType,
    val visible: Boolean = true,
    val order: Int = 0,
)

@Serializable
data class NotificationPreferences(
    val enabled: Boolean = true,
    val onGrabbed: Boolean = true,
    val onImported: Boolean = true,
    val onFailedDownload: Boolean = true,
    val onHealthIssue: Boolean = true,
    val onNewRequest: Boolean = true,
    val checkIntervalMinutes: Int = 30,
    val mutedServiceTypes: Set<ServiceType> = emptySet(),
)

@Serializable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val biometricLockEnabled: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val disabledServices: Set<ServiceType> = emptySet(),
    val dashboardWidgets: List<DashboardWidgetConfig> = defaultDashboardWidgets(),
    val notifications: NotificationPreferences = NotificationPreferences(),
) {
    companion object {
        fun defaultDashboardWidgets(): List<DashboardWidgetConfig> =
            DashboardWidgetType.entries.mapIndexed { idx, type ->
                DashboardWidgetConfig(type = type, visible = true, order = idx)
            }
    }
}

@Serializable
data class EncryptedBackupEnvelope(
    val formatVersion: Int = 1,
    val exportedAtEpochMs: Long,
    val saltBase64: String,
    val ivBase64: String,
    val ciphertextBase64: String,
)

@Serializable
data class BackupPayload(
    val settings: AppSettings,
    val instances: List<ServiceInstance>,
    val secretsByInstanceId: Map<String, ServiceSecrets>,
)
