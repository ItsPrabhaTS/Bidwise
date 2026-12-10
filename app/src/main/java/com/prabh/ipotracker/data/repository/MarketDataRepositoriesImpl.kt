package com.prabh.ipotracker.data.repository

import com.prabh.ipotracker.core.AppConfig
import com.prabh.ipotracker.core.network.NetworkMonitor
import com.prabh.ipotracker.core.network.retryWithBackoff
import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.data.local.database.CompanyProfileDao
import com.prabh.ipotracker.data.local.database.FinancialsDao
import com.prabh.ipotracker.data.local.database.GmpDao
import com.prabh.ipotracker.data.local.database.NewsDao
import com.prabh.ipotracker.data.local.database.SyncMetadataDao
import com.prabh.ipotracker.data.local.database.SyncMetadataEntity
import com.prabh.ipotracker.data.mapper.toDomain
import com.prabh.ipotracker.data.mapper.toEntity
import com.prabh.ipotracker.data.remote.provider.CompanyProfileProvider
import com.prabh.ipotracker.data.remote.provider.FinancialsProvider
import com.prabh.ipotracker.data.remote.provider.GmpProvider
import com.prabh.ipotracker.data.remote.provider.GmpSource
import com.prabh.ipotracker.data.remote.provider.NewsProvider
import com.prabh.ipotracker.domain.model.CompanyProfile
import com.prabh.ipotracker.domain.model.Financials
import com.prabh.ipotracker.domain.model.GmpQuote
import com.prabh.ipotracker.domain.model.GmpTrend
import com.prabh.ipotracker.domain.model.NewsArticle
import com.prabh.ipotracker.domain.repository.CompanyRepository
import com.prabh.ipotracker.domain.repository.FinancialsRepository
import com.prabh.ipotracker.domain.repository.GmpRepository
import com.prabh.ipotracker.domain.repository.NewsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import kotlin.time.Duration

/** GMP, backed by whichever provider [source] currently selects. */
class GmpRepositoryImpl(
    private val source: GmpSource,
    private val dao: GmpDao,
    private val networkMonitor: NetworkMonitor,
    private val syncMetadataDao: SyncMetadataDao,
) : GmpRepository {

    override val isProviderConfigured: Boolean get() = source.current.isConfigured

    override val providerName: String get() = source.current.name

    override val providerUrl: String? get() = source.current.attributionUrl

    override val coverageNote: String? get() = source.current.coverageNote

    override fun observeProviderName(): Flow<String> =
        source.changes.map { it.name }.distinctUntilChanged()

    override fun observeLatest(symbol: String): Flow<GmpQuote?> =
        dao.observeLatest(symbol).map { it?.toDomain() }

    override fun observeHistory(symbol: String): Flow<List<GmpQuote>> =
        dao.observeHistory(symbol).map { rows -> rows.map { it.toDomain() } }

    override fun observeAllTrends(): Flow<Map<String, GmpTrend>> =
        dao.observeAll().map { rows ->
            rows.map { it.toDomain() }
                .groupBy { it.symbol }
                .mapValues { (_, history) -> GmpTrend.of(history) }
                .filterValues { it.latest != null }
        }

    /** One bulk refresh at a time. */
    private val refreshAllMutex = Mutex()

    override suspend fun refreshAll(force: Boolean): Outcome<Unit> = refreshAllMutex.withLock {
        // Resolved once, so the quota check and the request concern the same provider.
        val provider = source.resolve()
        if (!provider.isConfigured) return@withLock Outcome.success(Unit)
        val keyAll = keyAllFor(provider)

        val quotaInterval = provider.minFetchInterval
        if (quotaInterval != null) {
            // A daily quota is not reset by pulling to refresh, so neither is this.
            if (attemptedWithin(keyAll, quotaInterval)) return@withLock Outcome.success(Unit)
        } else if (!force && isAllFresh(keyAll)) {
            return@withLock Outcome.success(Unit)
        }
        if (!networkMonitor.isCurrentlyOnline()) return@withLock Outcome.failure(AppError.Offline)

        // Before the call: a request that fails still spends quota.
        if (quotaInterval != null) recordAttempt(keyAll)

        // Same upsert-by-day as a single refresh: today's reading is replaced, earlier days are
        // backfilled, and days the source has since dropped are kept.
        provider.fetchAll().map { quotes ->
            if (quotes.isNotEmpty()) dao.upsertAll(quotes.map { it.toEntity() })
            val now = System.currentTimeMillis()
            syncMetadataDao.upsert(
                SyncMetadataEntity(
                    resourceKey = keyAll,
                    lastSyncedAt = now,
                    lastSuccessAt = now,
                    failureCount = 0,
                ),
            )
        }
    }

    private suspend fun isAllFresh(keyAll: String): Boolean {
        val lastSuccess = syncMetadataDao.get(keyAll)?.lastSuccessAt ?: return false
        return System.currentTimeMillis() - lastSuccess < AppConfig.Cache.GMP.inWholeMilliseconds
    }

    /** Stored, not in memory: restarting the app must not hand out a fresh quota. */
    private suspend fun attemptedWithin(keyAll: String, interval: Duration): Boolean {
        val lastAttempt = syncMetadataDao.get(keyAll)?.lastSyncedAt ?: return false
        return System.currentTimeMillis() - lastAttempt < interval.inWholeMilliseconds
    }

    private suspend fun recordAttempt(keyAll: String) {
        val previous = syncMetadataDao.get(keyAll)
        syncMetadataDao.upsert(
            SyncMetadataEntity(
                resourceKey = keyAll,
                lastSyncedAt = System.currentTimeMillis(),
                lastSuccessAt = previous?.lastSuccessAt,
                failureCount = previous?.failureCount ?: 0,
            ),
        )
    }

    /**
     * Per provider (and per key), so a refresh by a previous provider is not mistaken for a fresh
     * one by this one - otherwise switching source leaves the cards empty until the window lapses.
     */
    private fun keyAllFor(provider: GmpProvider): String = "$KEY_ALL:${provider.syncKey}"

    override suspend fun refresh(symbol: String, force: Boolean): Outcome<Unit> {
        val provider = source.resolve()
        if (!provider.isConfigured) {
            return provider.fetch(symbol, symbol).map { }
        }
        // A quota-limited source is read in bulk only; this issue's reading comes from that read,
        // and the screen shows whatever is stored.
        if (provider.minFetchInterval != null) return refreshAll(force)
        if (!force && isFresh(symbol)) return Outcome.success(Unit)
        if (!networkMonitor.isCurrentlyOnline()) return Outcome.failure(AppError.Offline)

        return retryWithBackoff { provider.fetch(symbol, symbol) }
            .map { quotes ->
                // The table is keyed on (symbol, observedOn), so writing a whole series upserts one
                // row per day: re-fetching refreshes today's reading and backfills any earlier days
                // the device had not seen yet.
                quotes.forEach { dao.upsert(it.toEntity()) }
            }
    }

    private suspend fun isFresh(symbol: String): Boolean {
        val latest = dao.latest(symbol) ?: return false
        val age = System.currentTimeMillis() - latest.observedAt
        return age < AppConfig.Cache.GMP.inWholeMilliseconds
    }

    private companion object {
        const val KEY_ALL = "gmp-all"
    }
}

class FinancialsRepositoryImpl(
    private val provider: FinancialsProvider,
    private val dao: FinancialsDao,
    private val networkMonitor: NetworkMonitor,
) : FinancialsRepository {

    override val isProviderConfigured: Boolean get() = provider.isConfigured

    override val providerName: String get() = provider.name

    override fun observe(symbol: String): Flow<Financials?> =
        dao.observe(symbol).map { it?.toDomain() }

    override suspend fun refresh(symbol: String, force: Boolean): Outcome<Unit> {
        if (!provider.isConfigured) return provider.fetch(symbol, symbol).map { }

        val cached = dao.get(symbol)
        if (!force && cached != null) {
            val age = System.currentTimeMillis() - cached.fetchedAt
            if (age < AppConfig.Cache.FINANCIALS.inWholeMilliseconds) return Outcome.success(Unit)
        }
        if (!networkMonitor.isCurrentlyOnline()) return Outcome.failure(AppError.Offline)

        return retryWithBackoff { provider.fetch(symbol, symbol) }
            .map { financials -> dao.upsert(financials.toEntity()) }
    }
}

class CompanyRepositoryImpl(
    private val provider: CompanyProfileProvider,
    private val dao: CompanyProfileDao,
    private val networkMonitor: NetworkMonitor,
) : CompanyRepository {

    override val isProviderConfigured: Boolean get() = provider.isConfigured

    override fun observeProfile(symbol: String): Flow<CompanyProfile?> =
        dao.observe(symbol).map { it?.toDomain() }

    override suspend fun refreshProfile(symbol: String, force: Boolean): Outcome<Unit> {
        if (!provider.isConfigured) return provider.fetch(symbol, symbol).map { }

        val cached = dao.get(symbol)
        if (!force && cached != null) {
            val age = System.currentTimeMillis() - cached.fetchedAt
            if (age < AppConfig.Cache.FINANCIALS.inWholeMilliseconds) return Outcome.success(Unit)
        }
        if (!networkMonitor.isCurrentlyOnline()) return Outcome.failure(AppError.Offline)

        return retryWithBackoff { provider.fetch(symbol, symbol) }
            .map { profile -> dao.upsert(profile.toEntity()) }
    }
}

class NewsRepositoryImpl(
    private val provider: NewsProvider,
    private val dao: NewsDao,
    private val networkMonitor: NetworkMonitor,
) : NewsRepository {

    override val providerName: String get() = provider.name

    override fun observe(symbol: String): Flow<List<NewsArticle>> =
        dao.observe(symbol).map { rows -> rows.map { it.toDomain() } }

    override suspend fun refresh(
        symbol: String,
        companyName: String,
        force: Boolean,
    ): Outcome<Unit> {
        if (!force) {
            val lastFetched = dao.lastFetchedAt(symbol)
            if (lastFetched != null) {
                val age = System.currentTimeMillis() - lastFetched
                if (age < AppConfig.Cache.NEWS.inWholeMilliseconds) return Outcome.success(Unit)
            }
        }
        if (!networkMonitor.isCurrentlyOnline()) return Outcome.failure(AppError.Offline)

        val now = Instant.now()
        return retryWithBackoff { provider.fetch(symbol, companyName) }
            .map { articles ->
                if (articles.isNotEmpty()) {
                    dao.upsertAll(articles.map { it.toEntity(now) })
                }
            }
    }
}
