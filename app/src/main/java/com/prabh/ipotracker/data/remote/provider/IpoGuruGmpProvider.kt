package com.prabh.ipotracker.data.remote.provider

import com.prabh.ipotracker.core.AppConfig
import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.data.mapper.toGmpQuotes
import com.prabh.ipotracker.data.remote.HttpClientFactory
import com.prabh.ipotracker.data.remote.ipoguru.IpoGuruGmpResponse
import com.prabh.ipotracker.domain.model.GmpQuote
import com.prabh.ipotracker.domain.model.Ipo
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.io.IOException
import java.net.UnknownHostException
import java.time.Instant
import kotlin.time.Duration

/**
 * GMP from IPO Guru: one call returns the premium for every open and upcoming issue, mainboard and
 * SME.
 */
class IpoGuruGmpProvider(
    private val client: HttpClient,
    private val apiKey: String,
    private val issues: Flow<List<Ipo>>,
) : GmpProvider {

    override val name: String = AppConfig.IpoGuru.SOURCE

    override val isConfigured: Boolean get() = apiKey.isNotBlank()

    /** Its terms ask for a link wherever the data appears. */
    override val attributionUrl: String = AppConfig.IpoGuru.SITE_URL

    override val coverageNote: String =
        "IPO Guru quotes premiums for open and upcoming issues, and stops once an issue " +
            "lists. The app reads it every few hours."

    override val minFetchInterval: Duration = AppConfig.IpoGuru.MIN_FETCH_INTERVAL

    // A hash, not the key: the sync table is not the place for a secret.
    override val syncKey: String = "$name:${apiKey.hashCode().toUInt().toString(16)}"

    override suspend fun fetchAll(): Outcome<List<GmpQuote>> =
        download().flatMap { response ->
            if (response.data == null) {
                Outcome.failure(AppError.Parse("IPO Guru's GMP list is missing from its response"))
            } else {
                Outcome.success(response.toGmpQuotes(known = issues.first(), now = Instant.now()))
            }
        }

    /** Never called for a quota-limited provider; kept correct for completeness. */
    override suspend fun fetch(symbol: String, companyName: String): Outcome<List<GmpQuote>> =
        fetchAll().map { quotes -> quotes.filter { it.symbol == symbol } }

    private suspend fun download(): Outcome<IpoGuruGmpResponse> = try {
        val response = client.get(AppConfig.IpoGuru.GMP_URL) {
            header("X-API-KEY", apiKey)
            header(HttpHeaders.Accept, "application/json")
        }
        when (val code = response.status.value) {
            401, 403 -> Outcome.failure(
                AppError.ProviderUnavailable(
                    providerName = "Grey Market Premium",
                    reason = "IPO Guru did not accept the API key. Check the key in Settings.",
                ),
            )
            429 -> Outcome.failure(
                AppError.RateLimited(response.headers[HttpHeaders.RetryAfter]?.toLongOrNull()),
            )
            else -> if (!response.status.isSuccess()) {
                Outcome.failure(AppError.Http(code))
            } else {
                runCatching {
                    HttpClientFactory.json.decodeFromString(IpoGuruGmpResponse.serializer(), response.bodyAsText())
                }.fold(
                    onSuccess = { Outcome.success(it) },
                    onFailure = { Outcome.failure(AppError.Parse("IPO Guru response: ${it.message}")) },
                )
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: UnknownHostException) {
        Outcome.failure(AppError.Offline)
    } catch (e: IOException) {
        Outcome.failure(AppError.Timeout(e.message))
    } catch (e: Exception) {
        Outcome.failure(AppError.Unknown(e.message))
    }
}
