package com.theglobe.core.network

import com.theglobe.core.model.ConnectionRoute
import com.theglobe.core.model.GlobeError
import com.theglobe.core.model.GlobeResult
import com.theglobe.core.model.ServiceInstance
import com.theglobe.core.model.ServiceSecrets
import com.theglobe.core.model.ServiceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Simple in-memory per-host CookieJar supporting real qBittorrent WebUI & Deluge Web sessions.
 */
private class InMemoryCookieJar : CookieJar {
    private val store = ConcurrentHashMap<String, MutableList<Cookie>>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val host = "${url.host}:${url.port}"
        val bucket = store.getOrPut(host) { mutableListOf() }
        synchronized(bucket) {
            cookies.forEach { incoming ->
                bucket.removeAll { it.name == incoming.name && it.path == incoming.path }
                bucket.add(incoming)
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val host = "${url.host}:${url.port}"
        val bucket = store[host] ?: return emptyList()
        val now = System.currentTimeMillis()
        synchronized(bucket) {
            bucket.removeAll { it.expiresAt < now }
            return bucket.toList()
        }
    }
}

/**
 * Central OkHttp factory implementing HTTP/2, connection pooling, gzip (built-in OkHttp),
 * per-service auth headers, Basic Auth, session cookies (qBittorrent / Deluge),
 * custom reverse-proxy headers, configurable timeouts, Transmission 409 session-id negotiation,
 * and automatic LAN ↔ Remote fallback.
 */
class GlobeHttpClient(
    val endpointRouter: EndpointRouter,
    baseClient: OkHttpClient? = null,
) {
    private val transmissionSessionIds = ConcurrentHashMap<String, String>()

    val sharedClient: OkHttpClient = baseClient ?: OkHttpClient.Builder()
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .connectionPool(ConnectionPool(12, 5, TimeUnit.MINUTES))
        .cookieJar(InMemoryCookieJar())
        .retryOnConnectionFailure(true)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    fun clientFor(instance: ServiceInstance): OkHttpClient =
        sharedClient.newBuilder()
            .connectTimeout(instance.connectTimeoutMs.coerceIn(2_000L, 60_000L), TimeUnit.MILLISECONDS)
            .readTimeout(instance.readTimeoutMs.coerceIn(3_000L, 120_000L), TimeUnit.MILLISECONDS)
            .build()

    fun activeBaseUrl(instance: ServiceInstance): String = endpointRouter.activeBaseUrl(instance)

    suspend fun executeRaw(
        instance: ServiceInstance,
        secrets: ServiceSecrets,
        path: String,
        method: String = "GET",
        jsonBody: String? = null,
        formBody: RequestBody? = null,
        extraHeaders: Map<String, String> = emptyMap(),
    ): GlobeResult<Pair<ConnectionRoute, String>> = withContext(Dispatchers.IO) {
        val candidates = endpointRouter.resolveEndpoints(instance)
        if (candidates.isEmpty()) {
            return@withContext GlobeResult.Failure(
                GlobeError.Validation("URL", "No LAN or remote URL configured for ${instance.name}"),
            )
        }

        val client = clientFor(instance)
        var lastError: GlobeError? = null

        for ((index, candidate) in candidates.withIndex()) {
            val (route, baseUrl) = candidate
            val normalizedPath = if (path.startsWith("/")) path else "/$path"
            val fullUrl = "$baseUrl$normalizedPath"

            val requestBuilder = Request.Builder()
                .url(fullUrl)
                .header("Accept", "application/json")
                .header("User-Agent", "TheGlobe/1.0 (Android)")

            applyAuthHeaders(requestBuilder, instance, secrets)
            extraHeaders.forEach { (k, v) -> requestBuilder.header(k, v) }

            val body = when {
                formBody != null -> formBody
                jsonBody != null -> jsonBody.toRequestBody(JSON_MEDIA_TYPE)
                method == "POST" || method == "PUT" || method == "PATCH" -> "".toRequestBody(JSON_MEDIA_TYPE)
                else -> null
            }
            requestBuilder.method(method, body)

            try {
                val response = executeWithTransmissionHandshake(client, instance, requestBuilder)
                response.use { resp ->
                    if (resp.isSuccessful) {
                        endpointRouter.recordSuccess(instance.id, route)
                        val responseText = resp.body?.string().orEmpty()
                        return@withContext GlobeResult.Success(route to responseText)
                    }
                    // HTTP 4xx/5xx came from the server itself; don't fall back on auth/client errors.
                    val err = resp.toHttpGlobeError(instance.name, fullUrl)
                    if (resp.code in 400..499) {
                        return@withContext GlobeResult.Failure(err)
                    }
                    lastError = err
                }
            } catch (io: IOException) {
                lastError = io.toGlobeError(
                    endpoint = fullUrl,
                    timeoutMs = instance.readTimeoutMs,
                    triedFallback = index > 0 || candidates.size > 1,
                )
            } catch (t: Throwable) {
                return@withContext GlobeResult.Failure(t.toGlobeError(fullUrl, instance.readTimeoutMs))
            }
        }

        GlobeResult.Failure(lastError ?: GlobeError.Unknown("Request failed for ${instance.name}"))
    }

    private fun executeWithTransmissionHandshake(
        client: OkHttpClient,
        instance: ServiceInstance,
        builder: Request.Builder,
    ): Response {
        if (instance.type == ServiceType.TRANSMISSION) {
            transmissionSessionIds[instance.id]?.let { sid ->
                builder.header("X-Transmission-Session-Id", sid)
            }
        }
        val firstResponse = client.newCall(builder.build()).execute()
        if (instance.type == ServiceType.TRANSMISSION && firstResponse.code == 409) {
            val newSessionId = firstResponse.header("X-Transmission-Session-Id")
            firstResponse.close()
            if (!newSessionId.isNullOrBlank()) {
                transmissionSessionIds[instance.id] = newSessionId
                builder.header("X-Transmission-Session-Id", newSessionId)
                return client.newCall(builder.build()).execute()
            }
        }
        return firstResponse
    }

    private fun applyAuthHeaders(
        builder: Request.Builder,
        instance: ServiceInstance,
        secrets: ServiceSecrets,
    ) {
        // Custom reverse-proxy headers first
        secrets.customHeaders.forEach { (k, v) ->
            if (k.isNotBlank()) builder.header(k, v)
        }

        // Optional HTTP Basic Auth (reverse proxy or Transmission/NZBGet)
        if (instance.useBasicAuth && instance.basicAuthUsername.isNotBlank()) {
            builder.header(
                "Authorization",
                Credentials.basic(instance.basicAuthUsername, secrets.basicAuthPassword),
            )
        } else if ((instance.type == ServiceType.TRANSMISSION || instance.type == ServiceType.NZBGET) &&
            secrets.username.isNotBlank()
        ) {
            builder.header("Authorization", Credentials.basic(secrets.username, secrets.password))
        }

        // Service-specific API key / token headers
        if (secrets.apiKey.isNotBlank()) {
            when (instance.type) {
                ServiceType.SONARR,
                ServiceType.RADARR,
                ServiceType.LIDARR,
                ServiceType.PROWLARR,
                ServiceType.BAZARR,
                ServiceType.SEERR,
                -> builder.header("X-Api-Key", secrets.apiKey)

                ServiceType.JELLYFIN -> {
                    builder.header("X-Emby-Token", secrets.apiKey)
                    builder.header(
                        "Authorization",
                        "MediaBrowser Client=\"TheGlobe\", Device=\"Android\", DeviceId=\"theglobe-android\", Version=\"1.0.0\", Token=\"${secrets.apiKey}\"",
                    )
                }

                ServiceType.PLEX -> builder.header("X-Plex-Token", secrets.apiKey)
                else -> Unit
            }
        }
    }

    companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
