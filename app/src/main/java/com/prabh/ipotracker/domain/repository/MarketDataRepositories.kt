package com.prabh.ipotracker.domain.repository

import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.domain.model.CompanyProfile
import com.prabh.ipotracker.domain.model.Financials
import com.prabh.ipotracker.domain.model.GmpQuote
import com.prabh.ipotracker.domain.model.GmpTrend
import com.prabh.ipotracker.domain.model.NewsArticle
import kotlinx.coroutines.flow.Flow

/** Grey Market Premium. */
interface GmpRepository {

    val isProviderConfigured: Boolean

    /** Name of the active provider, shown as attribution next to every GMP figure. */
    val providerName: String

    /** The provider's page, linked from the attribution when its licence asks for that. */
    val providerUrl: String?

    /** What the provider covers, for the empty state of an issue it has no reading for. */
    val coverageNote: String?

    /** The active provider's name, updated when the user saves or removes an API key. */
    fun observeProviderName(): Flow<String>

    fun observeLatest(symbol: String): Flow<GmpQuote?>

    /** Readings over time, oldest first, for the historical GMP chart. */
    fun observeHistory(symbol: String): Flow<List<GmpQuote>>

    /** Every issue's series, keyed by symbol, for GMP on the IPO cards. */
    fun observeAllTrends(): Flow<Map<String, GmpTrend>>

    suspend fun refresh(symbol: String, force: Boolean = false): Outcome<Unit>

    /**
     * Refreshes every issue at once when the provider publishes a whole dataset; a no-op for
     * per-issue providers.
     */
    suspend fun refreshAll(force: Boolean = false): Outcome<Unit>
}

/** Company fundamentals. */
interface FinancialsRepository {

    val isProviderConfigured: Boolean

    val providerName: String

    fun observe(symbol: String): Flow<Financials?>

    suspend fun refresh(symbol: String, force: Boolean = false): Outcome<Unit>
}

/** Company background, strengths and risks. */
interface CompanyRepository {

    val isProviderConfigured: Boolean

    fun observeProfile(symbol: String): Flow<CompanyProfile?>

    suspend fun refreshProfile(symbol: String, force: Boolean = false): Outcome<Unit>
}

/** Company news, sourced from a public feed and cached on device. */
interface NewsRepository {

    val providerName: String

    fun observe(symbol: String): Flow<List<NewsArticle>>

    suspend fun refresh(
        symbol: String,
        companyName: String,
        force: Boolean = false,
    ): Outcome<Unit>
}
