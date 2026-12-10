package com.prabh.ipotracker.core.result

/** Every failure the app can surface, expressed in terms the UI can act on. */
sealed class AppError {

    /** No usable network connection. */
    data object Offline : AppError()

    /** The request timed out or the socket dropped. */
    data class Timeout(val cause: String? = null) : AppError()

    /** Upstream answered, but not with success. */
    data class Http(val code: Int, val body: String? = null) : AppError()

    /** Upstream answered with something we could not read. */
    data class Parse(val detail: String? = null) : AppError()

    /** The source asked us to slow down. */
    data class RateLimited(val retryAfterSeconds: Long? = null) : AppError()

    /** A data source the app deliberately does not ship (GMP, financials, company profile). */
    data class ProviderUnavailable(val providerName: String, val reason: String) : AppError()

    /** Nothing cached and nothing upstream. */
    data object NoData : AppError()

    data class Unknown(val detail: String? = null) : AppError()

    /** Whether offering the user a "Retry" affordance makes sense. */
    val isRetryable: Boolean
        get() = when (this) {
            is Offline, is Timeout, is RateLimited, is Unknown -> true
            is Http -> code >= 500 || code == 408 || code == 429
            is Parse, is ProviderUnavailable, is NoData -> false
        }
}
