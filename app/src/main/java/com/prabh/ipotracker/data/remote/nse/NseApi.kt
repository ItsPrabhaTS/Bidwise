package com.prabh.ipotracker.data.remote.nse

import com.prabh.ipotracker.core.AppConfig
import com.prabh.ipotracker.core.network.RateLimiter
import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.data.remote.HttpClientFactory
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.io.IOException
import java.net.UnknownHostException

/** Direct client for NSE India's public market-data JSON. */
class NseApi(
    private val client: HttpClient,
    private val rateLimiter: RateLimiter = RateLimiter(AppConfig.Network.MIN_REQUEST_INTERVAL_MS),
) {

    private val sessionMutex = Mutex()
    private var sessionEstablishedAt: Long = 0L

    // --- Public endpoints ---------------------------------------------------

    suspend fun currentIssues(): Outcome<List<NseCurrentIssueDto>> =
        getJson(AppConfig.Nse.CURRENT_ISSUES)
            .map { decodeList(it, NseCurrentIssueDto.serializer()) }

    suspend fun upcomingIssues(category: String = "ipo"): Outcome<List<NseUpcomingIssueDto>> =
        getJson(AppConfig.Nse.UPCOMING_ISSUES, mapOf("category" to category))
            .map { decodeList(it, NseUpcomingIssueDto.serializer()) }

    suspend fun pastIssues(index: String? = null): Outcome<List<NsePastIssueDto>> =
        getJson(AppConfig.Nse.PAST_ISSUES, index?.let { mapOf("index" to it) }.orEmpty())
            .map { decodeList(it, NsePastIssueDto.serializer()) }

    suspend fun ipoDetail(symbol: String, series: String = "EQ"): Outcome<NseIpoDetailDto> =
        getJson(AppConfig.Nse.IPO_DETAIL, mapOf("symbol" to symbol, "series" to series))
            .flatMap { body -> decodeObject(body, NseIpoDetailDto.serializer()) }

    suspend fun activeCategory(symbol: String): Outcome<NseActiveCategoryDto> =
        getJson(AppConfig.Nse.ACTIVE_CATEGORY, mapOf("symbol" to symbol))
            .flatMap { body -> decodeObject(body, NseActiveCategoryDto.serializer()) }

    // --- Session ------------------------------------------------------------

    /** Seeds the cookies the JSON endpoints require. */
    private suspend fun ensureSession(force: Boolean = false) {
        val ttl = AppConfig.Nse.SESSION_TTL.inWholeMilliseconds
        val age = System.currentTimeMillis() - sessionEstablishedAt
        if (!force && sessionEstablishedAt != 0L && age < ttl) return

        sessionMutex.withLock {
            val recheck = System.currentTimeMillis() - sessionEstablishedAt
            if (!force && sessionEstablishedAt != 0L && recheck < ttl) return

            runCatching {
                rateLimiter.withPermit {
                    client.get(AppConfig.Nse.BASE_URL + AppConfig.Nse.BOOTSTRAP_PATH) {
                        header(HttpHeaders.Accept, "text/html,application/xhtml+xml")
                        header(HttpHeaders.AcceptLanguage, "en-US,en;q=0.9")
                    }
                }
            }.onSuccess { sessionEstablishedAt = System.currentTimeMillis() }
        }
    }

    // --- Transport ----------------------------------------------------------

    private suspend fun getJson(
        path: String,
        params: Map<String, String> = emptyMap(),
    ): Outcome<String> {
        ensureSession()

        val first = execute(path, params)
        // A rejection almost always means the session lapsed rather than that we are blocked, so
        // re-seed the cookies once and try again before reporting failure.
        val response = if (first is Outcome.Failure && first.error.isAuthLike()) {
            ensureSession(force = true)
            execute(path, params)
        } else {
            first
        }
        return response
    }

    private suspend fun execute(
        path: String,
        params: Map<String, String>,
    ): Outcome<String> = try {
        val response: HttpResponse = rateLimiter.withPermit {
            client.get(AppConfig.Nse.BASE_URL + path) {
                params.forEach { (key, value) -> parameter(key, value) }
                header(HttpHeaders.Accept, "application/json, text/plain, */*")
                header(HttpHeaders.Referrer, AppConfig.Nse.BASE_URL + AppConfig.Nse.BOOTSTRAP_PATH)
                header("X-Requested-With", "XMLHttpRequest")
            }
        }

        when (val code = response.status.value) {
            in 200..299 -> {
                val body = response.bodyAsText()
                if (body.isBlank()) Outcome.failure(AppError.NoData)
                else Outcome.success(body)
            }
            HttpStatusCode.TooManyRequests.value -> Outcome.failure(
                AppError.RateLimited(
                    retryAfterSeconds = response.headers["Retry-After"]?.toLongOrNull(),
                ),
            )
            else -> Outcome.failure(AppError.Http(code, response.bodyAsText().take(300)))
        }
    } catch (e: UnknownHostException) {
        Outcome.failure(AppError.Offline)
    } catch (e: IOException) {
        Outcome.failure(AppError.Timeout(e.message))
    } catch (e: Exception) {
        Outcome.failure(AppError.Unknown(e.message))
    }

    private fun AppError.isAuthLike(): Boolean =
        this is AppError.Http && (code == 401 || code == 403)

    // --- Decoding -----------------------------------------------------------

    /** Decodes a JSON array, treating any other shape (notably `{}`) as "no rows". */
    private fun <T> decodeList(body: String, serializer: KSerializer<T>): List<T> = runCatching {
        val element = HttpClientFactory.json.parseToJsonElement(body)
        if (element !is JsonArray) return emptyList()
        HttpClientFactory.json.decodeFromJsonElement(ListSerializer(serializer), element)
    }.getOrDefault(emptyList())

    private fun <T> decodeObject(body: String, serializer: KSerializer<T>): Outcome<T> =
        runCatching {
            val element = HttpClientFactory.json.parseToJsonElement(body)
            if (element !is JsonObject) {
                return Outcome.failure(AppError.Parse("expected an object"))
            }
            Outcome.success(HttpClientFactory.json.decodeFromJsonElement(serializer, element))
        }.getOrElse { Outcome.failure(AppError.Parse(it.message)) }
}
