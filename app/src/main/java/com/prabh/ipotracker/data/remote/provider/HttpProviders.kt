package com.prabh.ipotracker.data.remote.provider

import com.prabh.ipotracker.core.AppConfig
import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.data.remote.HttpClientFactory
import com.prabh.ipotracker.domain.model.CompanyProfile
import com.prabh.ipotracker.domain.model.FinancialPeriod
import com.prabh.ipotracker.domain.model.Financials
import com.prabh.ipotracker.domain.model.GmpQuote
import com.prabh.ipotracker.core.util.DateUtils
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import java.io.IOException
import java.net.UnknownHostException
import java.time.Instant
import java.time.LocalDate

/* Generic HTTP adapters for the optional provider slots. */

// --- Wire contracts -----------------------------------------------------------

/** Expected: `{"gmp": 25.0, "kostak": 500, "subjectToSauda": 1200, "observedAt": "..."}` */
@Serializable
private data class GmpResponse(
    val gmp: Double? = null,
    val kostak: Double? = null,
    val subjectToSauda: Double? = null,
    val observedAt: String? = null,
)

@Serializable
private data class FinancialPeriodResponse(
    val label: String? = null,
    val periodEnd: String? = null,
    val revenue: Double? = null,
    val profitAfterTax: Double? = null,
    val totalAssets: Double? = null,
    val totalLiabilities: Double? = null,
    val netWorth: Double? = null,
    val earningsPerShare: Double? = null,
    val returnOnEquityPercent: Double? = null,
    val priceToEarnings: Double? = null,
)

@Serializable
private data class FinancialsResponse(val periods: List<FinancialPeriodResponse> = emptyList())

@Serializable
private data class CompanyProfileResponse(
    val description: String? = null,
    val industry: String? = null,
    val businessModel: String? = null,
    val promoters: List<String> = emptyList(),
    val website: String? = null,
    val registeredOffice: String? = null,
    val foundedYear: Int? = null,
    val logoUrl: String? = null,
    val strengths: List<String> = emptyList(),
    val risks: List<String> = emptyList(),
)

// --- Shared plumbing ----------------------------------------------------------

private suspend inline fun <reified T> HttpClient.getProviderJson(
    baseUrl: String,
    apiKey: String,
    resource: String,
    symbol: String,
    providerLabel: String,
): Outcome<T> = try {
    val response = get("${baseUrl.trimEnd('/')}/$resource") {
        parameter("symbol", symbol)
        if (apiKey.isNotBlank()) header("X-Api-Key", apiKey)
        header("Accept", "application/json")
    }

    when (val code = response.status.value) {
        in 200..299 -> {
            val body = response.bodyAsText()
            runCatching { HttpClientFactory.json.decodeFromString<T>(body) }
                .fold(
                    onSuccess = { Outcome.success(it) },
                    onFailure = { Outcome.failure(AppError.Parse(it.message)) },
                )
        }
        401, 403 -> Outcome.failure(
            AppError.ProviderUnavailable(
                providerName = providerLabel,
                reason = "The configured provider rejected the API key (HTTP $code).",
            ),
        )
        429 -> Outcome.failure(
            AppError.RateLimited(response.headers["Retry-After"]?.toLongOrNull()),
        )
        else -> Outcome.failure(AppError.Http(code))
    }
} catch (e: UnknownHostException) {
    Outcome.failure(AppError.Offline)
} catch (e: IOException) {
    Outcome.failure(AppError.Timeout(e.message))
} catch (e: Exception) {
    Outcome.failure(AppError.Unknown(e.message))
}

private fun parseInstant(raw: String?): Instant? =
    raw?.let { runCatching { Instant.parse(it) }.getOrNull() }

private fun parseDate(raw: String?): LocalDate? =
    raw?.let { runCatching { LocalDate.parse(it) }.getOrNull() ?: DateUtils.parseNseDate(it) }

// --- Implementations ----------------------------------------------------------

class HttpGmpProvider(private val client: HttpClient) : GmpProvider {

    override val name: String = "Configured GMP provider"
    override val isConfigured: Boolean get() = AppConfig.GmpProvider.isConfigured

    override suspend fun fetch(symbol: String, companyName: String): Outcome<List<GmpQuote>> {
        if (!isConfigured) return UnavailableGmpProvider().fetch(symbol, companyName)

        return client.getProviderJson<GmpResponse>(
            baseUrl = AppConfig.GmpProvider.baseUrl,
            apiKey = AppConfig.GmpProvider.apiKey,
            resource = "gmp",
            symbol = symbol,
            providerLabel = "Grey Market Premium",
        ).map { response ->
            val observed = parseInstant(response.observedAt) ?: Instant.now()
            // This contract returns a single current reading; history accumulates in the local
            // database as the app polls over the life of the issue.
            listOf(
                GmpQuote(
                    symbol = symbol,
                    gmp = response.gmp,
                    kostak = response.kostak,
                    subjectToSauda = response.subjectToSauda,
                    source = name,
                    observedAt = observed,
                    observedOn = observed.atZone(DateUtils.IST).toLocalDate(),
                ),
            )
        }
    }
}

class HttpFinancialsProvider(private val client: HttpClient) : FinancialsProvider {

    override val name: String = "Configured financials provider"
    override val isConfigured: Boolean get() = AppConfig.FinancialsProvider.isConfigured

    override suspend fun fetch(symbol: String, companyName: String): Outcome<Financials> {
        if (!isConfigured) return UnavailableFinancialsProvider().fetch(symbol, companyName)

        return client.getProviderJson<FinancialsResponse>(
            baseUrl = AppConfig.FinancialsProvider.baseUrl,
            apiKey = AppConfig.FinancialsProvider.apiKey,
            resource = "financials",
            symbol = symbol,
            providerLabel = "Financial statements",
        ).map { response ->
            Financials(
                symbol = symbol,
                source = name,
                fetchedAt = Instant.now(),
                periods = response.periods.map { period ->
                    FinancialPeriod(
                        label = period.label.orEmpty().ifBlank { "—" },
                        periodEnd = parseDate(period.periodEnd),
                        revenue = period.revenue,
                        profitAfterTax = period.profitAfterTax,
                        totalAssets = period.totalAssets,
                        totalLiabilities = period.totalLiabilities,
                        netWorth = period.netWorth,
                        earningsPerShare = period.earningsPerShare,
                        returnOnEquityPercent = period.returnOnEquityPercent,
                        priceToEarnings = period.priceToEarnings,
                    )
                },
            )
        }
    }
}

class HttpCompanyProfileProvider(private val client: HttpClient) : CompanyProfileProvider {

    override val name: String = "Configured profile provider"

    // Reuses the financials slot: a provider that serves fundamentals almost always serves the
    // company description too, and asking for two sets of keys would be busywork.
    override val isConfigured: Boolean get() = AppConfig.FinancialsProvider.isConfigured

    override suspend fun fetch(symbol: String, companyName: String): Outcome<CompanyProfile> {
        if (!isConfigured) return UnavailableCompanyProfileProvider().fetch(symbol, companyName)

        return client.getProviderJson<CompanyProfileResponse>(
            baseUrl = AppConfig.FinancialsProvider.baseUrl,
            apiKey = AppConfig.FinancialsProvider.apiKey,
            resource = "profile",
            symbol = symbol,
            providerLabel = "Company profile",
        ).map { response ->
            CompanyProfile(
                symbol = symbol,
                description = response.description,
                industry = response.industry,
                businessModel = response.businessModel,
                promoters = response.promoters,
                website = response.website,
                registeredOffice = response.registeredOffice,
                foundedYear = response.foundedYear,
                logoUrl = response.logoUrl,
                strengths = response.strengths,
                risks = response.risks,
                source = name,
                fetchedAt = Instant.now(),
            )
        }
    }
}
