package com.theglobe.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ServiceCategory {
    ARR,
    INDEXER,
    SUBTITLE,
    DOWNLOAD_CLIENT,
    REQUESTS,
    MEDIA_SERVER,
}

@Serializable
enum class ServiceType(
    val displayName: String,
    val category: ServiceCategory,
    val defaultPort: Int,
    val accentHex: Long,
    val apiPathHint: String,
) {
    SONARR("Sonarr", ServiceCategory.ARR, 8989, 0xFF35C5F4, "/api/v3"),
    RADARR("Radarr", ServiceCategory.ARR, 7878, 0xFFFFC230, "/api/v3"),
    LIDARR("Lidarr", ServiceCategory.ARR, 8686, 0xFF159552, "/api/v1"),
    PROWLARR("Prowlarr", ServiceCategory.INDEXER, 9696, 0xFFE66001, "/api/v1"),
    BAZARR("Bazarr", ServiceCategory.SUBTITLE, 6767, 0xFF9B59B6, "/api"),
    SABNZBD("SABnzbd", ServiceCategory.DOWNLOAD_CLIENT, 8080, 0xFFF4B400, "/api"),
    NZBGET("NZBGet", ServiceCategory.DOWNLOAD_CLIENT, 6789, 0xFF4CAF50, "/jsonrpc"),
    QBITTORRENT("qBittorrent", ServiceCategory.DOWNLOAD_CLIENT, 8080, 0xFF2F67BA, "/api/v2"),
    TRANSMISSION("Transmission", ServiceCategory.DOWNLOAD_CLIENT, 9091, 0xFFD93829, "/transmission/rpc"),
    DELUGE("Deluge", ServiceCategory.DOWNLOAD_CLIENT, 8112, 0xFF3B82F6, "/json"),
    SEERR("Seerr", ServiceCategory.REQUESTS, 5055, 0xFF7C3AED, "/api/v1"),
    JELLYFIN("Jellyfin", ServiceCategory.MEDIA_SERVER, 8096, 0xFF00A4DC, ""),
    PLEX("Plex", ServiceCategory.MEDIA_SERVER, 32400, 0xFFE5A00D, ""),
    TAUTULLI("Tautulli", ServiceCategory.MEDIA_SERVER, 8181, 0xFFEB9814, "/api/v2"),
}

@Serializable
enum class ServiceHealthStatus {
    HEALTHY,
    WARNING,
    ERROR,
    UNKNOWN,
}

@Serializable
enum class ConnectionRoute {
    LAN,
    REMOTE,
    OFFLINE,
}

@Serializable
data class ServiceInstance(
    val id: String,
    val name: String,
    val type: ServiceType,
    val lanUrl: String,
    val remoteUrl: String = "",
    val lanSsids: List<String> = emptyList(),
    val useBasicAuth: Boolean = false,
    val basicAuthUsername: String = "",
    val customHeaderKeys: List<String> = emptyList(),
    val mtlsEnabled: Boolean = false,
    val connectTimeoutMs: Long = 10_000L,
    val readTimeoutMs: Long = 20_000L,
    val enabled: Boolean = true,
    val detectedVersion: String = "",
    val healthStatus: ServiceHealthStatus = ServiceHealthStatus.UNKNOWN,
    val activeRoute: ConnectionRoute = ConnectionRoute.LAN,
    val sortOrder: Int = 0,
) {
    fun effectiveBaseUrl(preferRemote: Boolean): String {
        val primary = if (preferRemote && remoteUrl.isNotBlank()) remoteUrl else lanUrl
        val fallback = if (primary.isBlank()) remoteUrl.ifBlank { lanUrl } else primary
        return fallback.trim().trimEnd('/')
    }
}

/**
 * In-memory decrypted credentials for a [ServiceInstance].
 * Persisted exclusively via Android Keystore AES-256-GCM encryption.
 */
@Serializable
data class ServiceSecrets(
    val apiKey: String = "",
    val username: String = "",
    val password: String = "",
    val basicAuthPassword: String = "",
    val customHeaders: Map<String, String> = emptyMap(),
    val mtlsPassphrase: String = "",
)

data class ConnectionTestResult(
    val success: Boolean,
    val routeUsed: ConnectionRoute,
    val detectedVersion: String = "",
    val appName: String = "",
    val latencyMs: Long = 0L,
    val error: GlobeError? = null,
)
