package com.prabh.ipotracker.data.remote.provider

import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.domain.model.CompanyProfile
import com.prabh.ipotracker.domain.model.Financials
import com.prabh.ipotracker.domain.model.GmpQuote
import com.prabh.ipotracker.domain.model.NewsArticle
import kotlin.time.Duration

/** Seams for data the app cannot obtain from an official public source. */

interface GmpProvider {
    val name: String
    val isConfigured: Boolean

    /** A page to link wherever the figures appear, when the source's licence asks for one. */
    val attributionUrl: String? get() = null

    /** What the source covers, shown when an issue has no reading from it. */
    val coverageNote: String? get() = null

    /** Set for a source with a daily request quota. */
    val minFetchInterval: Duration? get() = null

    /**
     * Identifies this provider's sync record. Differs per API key, so a newly pasted key isn't
     * held back by the quota window of the one before it.
     */
    val syncKey: String get() = name

    /** Returns every reading the provider has for this issue, oldest first. */
    suspend fun fetch(symbol: String, companyName: String): Outcome<List<GmpQuote>>

    /**
     * Every issue's readings at once, for a source that publishes its whole dataset in one
     * response.
     */
    suspend fun fetchAll(): Outcome<List<GmpQuote>> = Outcome.success(emptyList())
}

interface FinancialsProvider {
    val name: String
    val isConfigured: Boolean
    suspend fun fetch(symbol: String, companyName: String): Outcome<Financials>
}

interface CompanyProfileProvider {
    val name: String
    val isConfigured: Boolean
    suspend fun fetch(symbol: String, companyName: String): Outcome<CompanyProfile>
}

interface NewsProvider {
    val name: String
    suspend fun fetch(symbol: String, companyName: String): Outcome<List<NewsArticle>>
}

// --- Defaults used when nothing is configured --------------------------------

/** The shipped default for GMP. */
class UnavailableGmpProvider : GmpProvider {
    override val name = "Not configured"
    override val isConfigured = false

    override suspend fun fetch(symbol: String, companyName: String): Outcome<List<GmpQuote>> =
        Outcome.failure(
            AppError.ProviderUnavailable(
                providerName = "Grey Market Premium",
                reason = "GMP is an unofficial over-the-counter price with no public API. " +
                    "Add a licensed provider under gmp.provider.* in local.properties to " +
                    "enable it.",
            ),
        )
}

class UnavailableFinancialsProvider : FinancialsProvider {
    override val name = "Not configured"
    override val isConfigured = false

    override suspend fun fetch(symbol: String, companyName: String): Outcome<Financials> =
        Outcome.failure(
            AppError.ProviderUnavailable(
                providerName = "Financial statements",
                reason = "Company fundamentals are published in the RHP, not in a public " +
                    "API. Add a provider under financials.provider.* in local.properties, " +
                    "or open the filing from the Documents tab.",
            ),
        )
}

class UnavailableCompanyProfileProvider : CompanyProfileProvider {
    override val name = "Not configured"
    override val isConfigured = false

    override suspend fun fetch(symbol: String, companyName: String): Outcome<CompanyProfile> =
        Outcome.failure(
            AppError.ProviderUnavailable(
                providerName = "Company profile",
                reason = "Business description, promoters, strengths and risks come from " +
                    "the prospectus. Open the RHP from the Documents tab, or configure a " +
                    "profile provider.",
            ),
        )
}
