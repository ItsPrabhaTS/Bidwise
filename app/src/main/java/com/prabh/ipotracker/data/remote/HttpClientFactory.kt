package com.prabh.ipotracker.data.remote

import com.prabh.ipotracker.BuildConfig
import com.prabh.ipotracker.core.AppConfig
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent
import io.ktor.client.plugins.cache.HttpCache
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit

/** Builds the one [HttpClient] the whole app shares. */
object HttpClientFactory {

    /** Lenient on purpose: the upstream feeds add and drop fields without notice. */
    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
        allowSpecialFloatingPointValues = true
    }

    /** Pass cacheResponses = false for clients that send personal data, like PAN lookups. */
    fun create(cacheResponses: Boolean = true): HttpClient = HttpClient(OkHttp) {
        // Non-2xx responses are handled as data, not thrown, so callers can map a 429 to
        // AppError.RateLimited rather than catching exceptions for control flow.
        expectSuccess = false

        install(ContentNegotiation) { json(json) }

        install(HttpTimeout) {
            connectTimeoutMillis = AppConfig.Network.CONNECT_TIMEOUT_MS
            requestTimeoutMillis = AppConfig.Network.REQUEST_TIMEOUT_MS
            socketTimeoutMillis = AppConfig.Network.SOCKET_TIMEOUT_MS
        }

        // The exchange hands out session cookies on the landing page and expects them back on every
        // JSON call.
        install(HttpCookies) { storage = AcceptAllCookiesStorage() }

        // Honours upstream Cache-Control, saving a round trip on unchanged responses.
        if (cacheResponses) install(HttpCache)

        install(UserAgent) { agent = AppConfig.Nse.USER_AGENT }

        // Transport-level retry only (dropped connections).
        install(HttpRequestRetry) {
            retryOnExceptionIf(maxRetries = 1) { _, cause ->
                cause is java.io.IOException
            }
            exponentialDelay()
        }

        if (BuildConfig.DEBUG) {
            install(Logging) {
                // URLs and status codes only: allotment requests carry PANs in headers and bodies.
                level = LogLevel.INFO
                // Maashitla's lookup carries the PAN in the URL itself, so a request with a `pan`
                // query parameter is left out of the log entirely.
                filter { request ->
                    request.url.parameters.names().none { it.equals("pan", ignoreCase = true) }
                }
                logger = object : Logger {
                    override fun log(message: String) {
                        android.util.Log.d("IpoHttp", message)
                    }
                }
            }
        }

        engine {
            config {
                retryOnConnectionFailure(true)
                followRedirects(true)
                callTimeout(AppConfig.Network.REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            }
        }
    }
}
