package com.theglobe.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.theglobe.core.model.ConnectionRoute
import com.theglobe.core.model.ServiceInstance
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

data class NetworkEnvironment(
    val onWifi: Boolean = false,
    val onVpn: Boolean = false, // True when Tailscale / WireGuard is active
    val onCellular: Boolean = false,
    val currentSsid: String = "",
)

/**
 * Resolves LAN vs Remote (Tailscale / Reverse Proxy) URLs dynamically based on
 * active Android network capabilities, configured home SSIDs, and per-instance fallback cache.
 */
class EndpointRouter(
    context: Context? = null,
) {
    private val _environment = MutableStateFlow(NetworkEnvironment())
    val environment: StateFlow<NetworkEnvironment> = _environment.asStateFlow()

    private val activeRouteCache = ConcurrentHashMap<String, ConnectionRoute>()

    init {
        if (context != null) {
            runCatching { registerNetworkCallback(context) }
        }
    }

    private fun registerNetworkCallback(context: Context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        updateFromCapabilities(cm.getNetworkCapabilities(cm.activeNetwork))
        cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                activeRouteCache.clear()
                updateFromCapabilities(caps)
            }

            override fun onLost(network: Network) {
                activeRouteCache.clear()
                _environment.value = NetworkEnvironment()
            }
        })
    }

    private fun updateFromCapabilities(caps: NetworkCapabilities?) {
        if (caps == null) {
            _environment.value = NetworkEnvironment()
            return
        }
        _environment.value = NetworkEnvironment(
            onWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI),
            onVpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN),
            onCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR),
        )
    }

    fun updateEnvironmentForTest(env: NetworkEnvironment) {
        activeRouteCache.clear()
        _environment.value = env
    }

    /**
     * Returns ordered list of candidate `(ConnectionRoute, baseUrl)` pairs to attempt.
     */
    fun resolveEndpoints(instance: ServiceInstance): List<Pair<ConnectionRoute, String>> {
        val lan = instance.lanUrl.trim().trimEnd('/')
        val remote = instance.remoteUrl.trim().trimEnd('/')

        val env = _environment.value
        val ssidMatchesLan = instance.lanSsids.isNotEmpty() &&
            env.currentSsid.isNotBlank() &&
            instance.lanSsids.any { it.equals(env.currentSsid, ignoreCase = true) }

        val cached = activeRouteCache[instance.id]
        val preferRemote = when {
            lan.isBlank() && remote.isNotBlank() -> true
            remote.isBlank() -> false
            cached == ConnectionRoute.REMOTE -> true
            cached == ConnectionRoute.LAN -> false
            ssidMatchesLan -> false
            env.onVpn && !env.onWifi -> true
            env.onCellular && !env.onWifi -> true
            else -> false
        }

        val ordered = mutableListOf<Pair<ConnectionRoute, String>>()
        if (preferRemote) {
            if (remote.isNotBlank()) ordered += ConnectionRoute.REMOTE to remote
            if (lan.isNotBlank() && lan != remote) ordered += ConnectionRoute.LAN to lan
        } else {
            if (lan.isNotBlank()) ordered += ConnectionRoute.LAN to lan
            if (remote.isNotBlank() && remote != lan) ordered += ConnectionRoute.REMOTE to remote
        }
        return ordered
    }

    fun recordSuccess(instanceId: String, route: ConnectionRoute) {
        activeRouteCache[instanceId] = route
    }

    fun activeRouteFor(instanceId: String): ConnectionRoute =
        activeRouteCache[instanceId] ?: ConnectionRoute.LAN

    fun activeBaseUrl(instance: ServiceInstance): String {
        val route = activeRouteCache[instance.id]
        return when (route) {
            ConnectionRoute.REMOTE -> instance.remoteUrl.ifBlank { instance.lanUrl }
            else -> instance.lanUrl.ifBlank { instance.remoteUrl }
        }.trim().trimEnd('/')
    }
}
