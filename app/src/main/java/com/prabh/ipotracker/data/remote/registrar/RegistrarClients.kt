package com.prabh.ipotracker.data.remote.registrar

import com.prabh.ipotracker.core.AppConfig
import com.prabh.ipotracker.core.network.RateLimiter
import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.data.mapper.extractKfinBundlePath
import com.prabh.ipotracker.data.mapper.extractKfinIssues
import com.prabh.ipotracker.data.mapper.parseBigshareIssues
import com.prabh.ipotracker.data.mapper.toApplication
import com.prabh.ipotracker.data.mapper.toApplications
import com.prabh.ipotracker.data.mapper.toIssues
import com.prabh.ipotracker.data.remote.HttpClientFactory
import com.prabh.ipotracker.domain.model.AllotmentResult
import com.prabh.ipotracker.domain.model.Registrar
import com.prabh.ipotracker.domain.model.RegistrarIssue
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.KSerializer
import java.io.IOException
import java.net.UnknownHostException

/** A registrar whose allotment status can be read without a browser. */
interface RegistrarClient {

    val registrar: Registrar

    /** Issues the registrar currently offers on its status page. */
    suspend fun issues(): Outcome<List<RegistrarIssue>>

    suspend fun check(issueId: String, pan: String): Outcome<AllotmentResult>
}

/** KFin Technologies. */
class KfinClient(
    private val client: HttpClient,
    private val rateLimiter: RateLimiter = RateLimiter(AppConfig.Registrar.MIN_REQUEST_INTERVAL_MS),
) : RegistrarClient {

    override val registrar = Registrar.KFIN

    override suspend fun issues(): Outcome<List<RegistrarIssue>> {
        val portal = AppConfig.Registrar.Kfin.PORTAL_URL
        val index = rateLimiter.request { client.get(portal) { acceptPage() } }.flatMap { it.textOrError() }
        val path = when (index) {
            is Outcome.Failure -> return index
            is Outcome.Success -> extractKfinBundlePath(index.data)
                ?: return Outcome.failure(AppError.Parse("KFin status page has no script bundle"))
        }
        return rateLimiter.request { client.get(portal + path) { acceptPage() } }
            .flatMap { it.textOrError() }
            .flatMap { bundle -> extractKfinIssues(bundle).nonEmptyOr("KFin issue list not found") }
    }

    override suspend fun check(issueId: String, pan: String): Outcome<AllotmentResult> {
        val response = rateLimiter.request {
            client.get(AppConfig.Registrar.Kfin.QUERY_URL) {
                parameter("type", "pan")
                header("client_id", issueId)
                header("reqparam", pan)
                header(HttpHeaders.Accept, "application/json")
                header(HttpHeaders.Origin, AppConfig.Registrar.Kfin.PORTAL_URL.trimEnd('/'))
                header(HttpHeaders.Referrer, AppConfig.Registrar.Kfin.PORTAL_URL)
            }
        }
        return response.flatMap { reply ->
            when {
                reply.status.value == 404 -> Outcome.success(AllotmentResult.NoApplication)
                !reply.status.isSuccess() -> Outcome.failure(reply.toError())
                else -> decode(reply.bodyAsText(), KfinQueryResponse.serializer()).map { body ->
                    if (body.data.isEmpty()) AllotmentResult.NoApplication
                    else AllotmentResult.Applied(body.data.map { it.toApplication() })
                }
            }
        }
    }
}

/** Bigshare Services. */
class BigshareClient(
    private val client: HttpClient,
    private val rateLimiter: RateLimiter = RateLimiter(AppConfig.Registrar.MIN_REQUEST_INTERVAL_MS),
) : RegistrarClient {

    override val registrar = Registrar.BIGSHARE

    override suspend fun issues(): Outcome<List<RegistrarIssue>> =
        rateLimiter.request { client.get(AppConfig.Registrar.Bigshare.PORTAL_URL) { acceptPage() } }
            .flatMap { it.textOrError() }
            .flatMap { html -> parseBigshareIssues(html).nonEmptyOr("Bigshare issue list not found") }

    override suspend fun check(issueId: String, pan: String): Outcome<AllotmentResult> {
        val response = rateLimiter.request {
            client.post(AppConfig.Registrar.Bigshare.QUERY_URL) {
                contentType(ContentType.Application.Json)
                header(HttpHeaders.Accept, "application/json")
                header(HttpHeaders.Referrer, AppConfig.Registrar.Bigshare.PORTAL_URL)
                header("X-Requested-With", "XMLHttpRequest")
                setBody(BigshareQueryRequest.forPan(companyId = issueId, pan = pan))
            }
        }
        return response.flatMap { reply ->
            if (!reply.status.isSuccess()) Outcome.failure(reply.toError())
            else decode(reply.bodyAsText(), BigshareQueryResponse.serializer())
                .flatMap { body -> body.d?.toResult() ?: Outcome.failure(AppError.Parse(UNREADABLE)) }
        }
    }

    private fun BigshareResultDto.toResult(): Outcome<AllotmentResult> =
        when (status?.trim()?.uppercase()) {
            null, "", "OK" -> {
                val applications = toApplications()
                // An "OK" with nothing in it is how the endpoint reported a miss before it gained
                // explicit statuses; treat it the same as NOTFOUND.
                val empty = applications.all {
                    it.applicantName == null && it.sharesApplied == null && it.sharesAllotted == null
                }
                Outcome.success(
                    if (empty) AllotmentResult.NoApplication else AllotmentResult.Applied(applications),
                )
            }
            "NOTFOUND" -> Outcome.success(AllotmentResult.NoApplication)
            // The same cool-downs the status page itself applies.
            "RATELIMIT" -> Outcome.failure(AppError.RateLimited(retryAfterSeconds = 30))
            "WARMING" -> Outcome.failure(AppError.RateLimited(retryAfterSeconds = 10))
            else -> Outcome.failure(
                AppError.Unknown(message?.takeIf { it.isNotBlank() } ?: "Bigshare rejected the request."),
            )
        }
}

/** Maashitla Securities. */
class MaashitlaClient(
    private val client: HttpClient,
    private val rateLimiter: RateLimiter = RateLimiter(AppConfig.Registrar.MIN_REQUEST_INTERVAL_MS),
) : RegistrarClient {

    override val registrar = Registrar.MAASHITLA

    override suspend fun issues(): Outcome<List<RegistrarIssue>> =
        rateLimiter.request {
            client.get(AppConfig.Registrar.Maashitla.ISSUES_URL) {
                header(HttpHeaders.Accept, "application/json")
            }
        }
            .flatMap { it.textOrError() }
            .flatMap { decode(it, MaashitlaDirectoryResponse.serializer()) }
            // Unlike the scraped lists, an empty one here is real: Maashitla runs few issues and
            // often has none open.
            .flatMap { body ->
                body.toIssues()?.let { Outcome.success(it) }
                    ?: Outcome.failure(AppError.Parse("Maashitla issue list not found"))
            }

    override suspend fun check(issueId: String, pan: String): Outcome<AllotmentResult> {
        val response = rateLimiter.request {
            client.get(AppConfig.Registrar.Maashitla.CHECK_URL) {
                url { appendPathSegments(issueId) }
                parameter("pan", pan)
                header(HttpHeaders.Accept, "application/json")
            }
        }
        return response.flatMap { reply ->
            when {
                reply.status.value == 404 -> Outcome.success(AllotmentResult.NoApplication)
                !reply.status.isSuccess() -> Outcome.failure(reply.toError())
                else -> decode(reply.bodyAsText(), MaashitlaCheckResponse.serializer()).map { body ->
                    if (body.name.isNullOrBlank()) AllotmentResult.NoApplication
                    else AllotmentResult.Applied(listOf(body.toApplication()))
                }
            }
        }
    }
}

// --- Shared transport ------------------------------------------------------------

private const val UNREADABLE = "unexpected response from registrar"

/** What a browser sends when loading a page or its scripts. */
private const val PAGE_ACCEPT = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"

/** Marks a request for one of the registrars' own pages or scripts. */
private fun HttpRequestBuilder.acceptPage() {
    header(HttpHeaders.Accept, PAGE_ACCEPT)
}

/** Runs one request inside the limiter and maps transport failures to [AppError]. */
private suspend fun RateLimiter.request(block: suspend () -> HttpResponse): Outcome<HttpResponse> =
    try {
        Outcome.success(withPermit { block() })
    } catch (e: CancellationException) {
        throw e
    } catch (e: UnknownHostException) {
        Outcome.failure(AppError.Offline)
    } catch (e: IOException) {
        Outcome.failure(AppError.Timeout(e.message))
    } catch (e: Exception) {
        Outcome.failure(AppError.Unknown(e.message))
    }

private suspend fun HttpResponse.textOrError(): Outcome<String> =
    if (status.isSuccess()) Outcome.success(bodyAsText()) else Outcome.failure(toError())

/**
 * The response body is deliberately left out of the error: these replies can carry the applicant's
 * name and PAN.
 */
private fun HttpResponse.toError(): AppError = when (val code = status.value) {
    429, 503 -> AppError.RateLimited(headers[HttpHeaders.RetryAfter]?.toLongOrNull())
    else -> AppError.Http(code)
}

/** Decoding errors from kotlinx quote the input, which here is personal data - so drop them. */
private fun <T> decode(body: String, serializer: KSerializer<T>): Outcome<T> =
    runCatching { HttpClientFactory.json.decodeFromString(serializer, body) }
        .fold(
            onSuccess = { Outcome.success(it) },
            onFailure = { Outcome.failure(AppError.Parse(UNREADABLE)) },
        )

/** An empty issue list means the page changed shape, not that the registrar has no issues. */
private fun List<RegistrarIssue>.nonEmptyOr(detail: String): Outcome<List<RegistrarIssue>> =
    if (isEmpty()) Outcome.failure(AppError.Parse(detail)) else Outcome.success(this)
