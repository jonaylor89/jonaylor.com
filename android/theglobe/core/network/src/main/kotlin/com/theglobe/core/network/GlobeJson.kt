package com.theglobe.core.network

import com.theglobe.core.model.GlobeError
import com.theglobe.core.model.GlobeResult
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Response
import java.io.IOException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLException

object GlobeJson {
    val instance: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
        explicitNulls = false
        encodeDefaults = true
    }
}

fun Throwable.toGlobeError(endpoint: String, timeoutMs: Long = 20_000L, triedFallback: Boolean = false): GlobeError =
    when (this) {
        is SocketTimeoutException -> GlobeError.Timeout(endpoint, timeoutMs)
        is SSLException -> GlobeError.TlsFailure(endpoint, message ?: "SSL error")
        is SerializationException -> GlobeError.SerializationDrift(endpoint, message ?: "JSON parse error")
        is IOException -> GlobeError.NetworkUnreachable(endpoint, triedFallback, message)
        else -> GlobeError.Unknown(message ?: this::class.java.simpleName)
    }

fun Response.toHttpGlobeError(serviceName: String, endpoint: String): GlobeError =
    when (code) {
        401, 403 -> GlobeError.Unauthorized(serviceName, code)
        404 -> GlobeError.NotFound(endpoint)
        in 500..599 -> GlobeError.ServerError(code, body?.string()?.take(240))
        else -> GlobeError.ServerError(code, message.ifBlank { "HTTP $code" })
    }

inline fun <T> runNetworkCatching(
    endpoint: String,
    timeoutMs: Long = 20_000L,
    triedFallback: Boolean = false,
    block: () -> GlobeResult<T>,
): GlobeResult<T> = try {
    block()
} catch (t: Throwable) {
    GlobeResult.Failure(t.toGlobeError(endpoint, timeoutMs, triedFallback))
}
