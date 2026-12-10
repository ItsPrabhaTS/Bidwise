package com.prabh.ipotracker.data.remote.finapi

import com.prabh.ipotracker.core.AppConfig
import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.data.remote.HttpClientFactory
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.net.UnknownHostException

/** Client for the FinAPI IPO feed. */
class FinApiClient(private val client: HttpClient) {

    private val mutex = Mutex()
    private var cached: List<FinApiIpoDto> = emptyList()
    private var cachedAt: Long = 0L

    suspend fun fetchAll(force: Boolean = false): Outcome<List<FinApiIpoDto>> = mutex.withLock {
        val ttl = AppConfig.FinApi.CACHE_TTL.inWholeMilliseconds
        val age = System.currentTimeMillis() - cachedAt

        val serveFromCache = cached.isNotEmpty() && if (force) {
            // Collapse a burst of forced refreshes.
            age < FORCE_COALESCE_WINDOW_MS
        } else {
            age < ttl
        }

        if (serveFromCache) {
            return@withLock Outcome.success(cached)
        }

        try {
            val response = client.get(AppConfig.FinApi.BASE_URL + AppConfig.FinApi.IPO_LIST) {
                header("Accept", "application/json")
            }

            when (val code = response.status.value) {
                in 200..299 -> {
                    val body = response.bodyAsText()
                    runCatching {
                        HttpClientFactory.json.decodeFromString<FinApiResponse>(body)
                    }.fold(
                        onSuccess = { parsed ->
                            val rows = parsed.data.filter { !it.symbol.isNullOrBlank() }
                            // Only replace a good cache with a non-empty result; an upstream hiccup
                            // returning `[]` should not blank the app.
                            if (rows.isNotEmpty()) {
                                cached = rows
                                cachedAt = System.currentTimeMillis()
                            }
                            Outcome.success(if (rows.isNotEmpty()) rows else cached)
                        },
                        onFailure = { Outcome.failure(AppError.Parse(it.message)) },
                    )
                }
                429 -> Outcome.failure(
                    AppError.RateLimited(response.headers["Retry-After"]?.toLongOrNull()),
                )
                else -> Outcome.failure(AppError.Http(code, response.bodyAsText().take(200)))
            }
        } catch (e: UnknownHostException) {
            Outcome.failure(AppError.Offline)
        } catch (e: IOException) {
            Outcome.failure(AppError.Timeout(e.message))
        } catch (e: Exception) {
            Outcome.failure(AppError.Unknown(e.message))
        }
    }

    private companion object {
        /** How long a just-completed forced refresh satisfies further forced requests. */
        const val FORCE_COALESCE_WINDOW_MS = 15_000L
    }
}
