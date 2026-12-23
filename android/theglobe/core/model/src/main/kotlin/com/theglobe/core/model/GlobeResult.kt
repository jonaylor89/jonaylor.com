package com.theglobe.core.model

sealed interface GlobeError {
    val userMessage: String

    data class NetworkUnreachable(
        val endpoint: String,
        val triedFallback: Boolean = false,
        val causeMessage: String? = null,
    ) : GlobeError {
        override val userMessage: String =
            if (triedFallback) {
                "Could not reach $endpoint on LAN or remote URL."
            } else {
                "Could not reach $endpoint. Check Tailscale or network connection."
            }
    }

    data class Timeout(
        val endpoint: String,
        val timeoutMs: Long,
    ) : GlobeError {
        override val userMessage: String = "Request to $endpoint timed out after ${timeoutMs / 1000}s."
    }

    data class Unauthorized(
        val serviceName: String,
        val httpCode: Int,
    ) : GlobeError {
        override val userMessage: String =
            "Authentication failed for $serviceName (HTTP $httpCode). Verify your API key or proxy credentials."
    }

    data class NotFound(
        val resource: String,
    ) : GlobeError {
        override val userMessage: String = "Endpoint or resource not found: $resource."
    }

    data class ServerError(
        val httpCode: Int,
        val detail: String? = null,
    ) : GlobeError {
        override val userMessage: String =
            detail?.takeIf { it.isNotBlank() } ?: "Server returned HTTP $httpCode."
    }

    data class SerializationDrift(
        val endpoint: String,
        val detail: String,
    ) : GlobeError {
        override val userMessage: String = "Unexpected response format from $endpoint."
    }

    data class TlsFailure(
        val host: String,
        val reason: String,
    ) : GlobeError {
        override val userMessage: String = "TLS/mTLS handshake failed for $host: $reason"
    }

    data class Validation(
        val field: String,
        val reason: String,
    ) : GlobeError {
        override val userMessage: String = "$field: $reason"
    }

    data class Unknown(
        val detail: String,
    ) : GlobeError {
        override val userMessage: String = detail.ifBlank { "An unexpected error occurred." }
    }
}

sealed class GlobeResult<out T> {
    data class Success<T>(val data: T) : GlobeResult<T>()
    data class Failure(val error: GlobeError) : GlobeResult<Nothing>()

    val isSuccess: Boolean get() = this is Success
    val isFailure: Boolean get() = this is Failure

    fun getOrNull(): T? = (this as? Success)?.data
    fun errorOrNull(): GlobeError? = (this as? Failure)?.error

    inline fun <R> map(transform: (T) -> R): GlobeResult<R> = when (this) {
        is Success -> Success(transform(data))
        is Failure -> this
    }

    inline fun <R> flatMap(transform: (T) -> GlobeResult<R>): GlobeResult<R> = when (this) {
        is Success -> transform(data)
        is Failure -> this
    }

    inline fun onSuccess(block: (T) -> Unit): GlobeResult<T> {
        if (this is Success) block(data)
        return this
    }

    inline fun onFailure(block: (GlobeError) -> Unit): GlobeResult<T> {
        if (this is Failure) block(error)
        return this
    }
}
