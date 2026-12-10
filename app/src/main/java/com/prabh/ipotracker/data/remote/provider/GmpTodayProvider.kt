package com.prabh.ipotracker.data.remote.provider

import com.prabh.ipotracker.core.AppConfig
import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.data.mapper.toGmpQuotes
import com.prabh.ipotracker.data.remote.HttpClientFactory
import com.prabh.ipotracker.data.remote.gmptoday.GmpTodayResponse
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.net.UnknownHostException
import java.time.Instant

/** GMP from gmptoday.in's public feed. */
class GmpTodayProvider(
    private val client: HttpClient,
    private val issues: Flow<List<Ipo>>,
) : GmpProvider {

    override val name: String = AppConfig.GmpToday.SOURCE

    /** Public and keyless. */
    override val isConfigured: Boolean = true

    /** CC-BY-4.0 asks for a link to the site wherever its figures appear. */
    override val attributionUrl: String = AppConfig.GmpToday.SITE_URL

    override val coverageNote: String =
        "gmptoday.in's free feed carries only the few issues with the strongest grey-market " +
            "signal at any time, so most issues have no reading."

    private val mutex = Mutex()
    private var cached: GmpTodayResponse? = null
    private var cachedAt = 0L

    override suspend fun fetchAll(): Outcome<List<GmpQuote>> =
        feed().map { it.toGmpQuotes(known = issues.first(), now = Instant.now()) }

    override suspend fun fetch(symbol: String, companyName: String): Outcome<List<GmpQuote>> =
        fetchAll().flatMap { quotes ->
            val own = quotes.filter { it.symbol == symbol }
            if (own.isNotEmpty()) {
                Outcome.success(own)
            } else {
                Outcome.failure(AppError.ProviderUnavailable(providerName = "Grey Market Premium", reason = coverageNote))
            }
        }

    private suspend fun feed(): Outcome<GmpTodayResponse> = mutex.withLock {
        val memo = cached
        if (memo != null && System.currentTimeMillis() - cachedAt < AppConfig.GmpToday.MEMO_TTL.inWholeMilliseconds) {
            return@withLock Outcome.success(memo)
        }
        download().onSuccess {
            cached = it
            cachedAt = System.currentTimeMillis()
        }
    }

    private suspend fun download(): Outcome<GmpTodayResponse> = try {
        val response = client.get(AppConfig.GmpToday.FEED_URL) {
            header(HttpHeaders.Accept, "application/json")
        }
        if (!response.status.isSuccess()) {
            Outcome.failure(AppError.Http(response.status.value))
        } else {
            runCatching {
                HttpClientFactory.json.decodeFromString(GmpTodayResponse.serializer(), response.bodyAsText())
            }.fold(
                onSuccess = { Outcome.success(it) },
                onFailure = { Outcome.failure(AppError.Parse("gmptoday.in feed: ${it.message}")) },
            )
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
