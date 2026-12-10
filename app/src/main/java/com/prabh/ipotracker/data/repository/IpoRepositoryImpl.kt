package com.prabh.ipotracker.data.repository

import com.prabh.ipotracker.core.AppConfig
import com.prabh.ipotracker.core.network.NetworkMonitor
import com.prabh.ipotracker.core.network.retryWithBackoff
import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.core.util.DateUtils
import com.prabh.ipotracker.data.local.database.DemandDao
import com.prabh.ipotracker.data.local.database.DocumentDao
import com.prabh.ipotracker.data.local.database.IpoDao
import com.prabh.ipotracker.data.local.database.NotificationLogDao
import com.prabh.ipotracker.data.local.database.SubscriptionDao
import com.prabh.ipotracker.data.local.database.SyncMetadataDao
import com.prabh.ipotracker.data.local.database.SyncMetadataEntity
import com.prabh.ipotracker.data.local.database.WatchlistDao
import com.prabh.ipotracker.data.mapper.NseIssueInfoParser
import com.prabh.ipotracker.data.mapper.aggregatorAliases
import com.prabh.ipotracker.data.mapper.mergedWith
import com.prabh.ipotracker.data.mapper.storedDuplicates
import com.prabh.ipotracker.data.mapper.toDemandPoints
import com.prabh.ipotracker.data.mapper.toDocuments
import com.prabh.ipotracker.data.mapper.toDomain
import com.prabh.ipotracker.data.mapper.toEntity
import com.prabh.ipotracker.data.mapper.toIpo
import com.prabh.ipotracker.data.mapper.toSnapshot
import com.prabh.ipotracker.data.mapper.toSubscriptionSnapshot
import com.prabh.ipotracker.data.mapper.withIssueInfo
import com.prabh.ipotracker.data.remote.finapi.FinApiClient
import com.prabh.ipotracker.data.remote.nse.NseApi
import com.prabh.ipotracker.domain.model.DemandPoint
import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.model.IpoBoard
import com.prabh.ipotracker.domain.model.IpoDocument
import com.prabh.ipotracker.domain.model.SubscriptionSnapshot
import com.prabh.ipotracker.domain.repository.IpoRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import kotlin.time.Duration

/** Offline-first implementation of [IpoRepository]. */
class IpoRepositoryImpl(
    private val api: NseApi,
    private val finApiClient: FinApiClient,
    private val ipoDao: IpoDao,
    private val subscriptionDao: SubscriptionDao,
    private val demandDao: DemandDao,
    private val documentDao: DocumentDao,
    private val syncMetadataDao: SyncMetadataDao,
    private val notificationLogDao: NotificationLogDao,
    private val watchlistDao: WatchlistDao,
    private val networkMonitor: NetworkMonitor,
    private val issueInfoParser: NseIssueInfoParser = NseIssueInfoParser(),
) : IpoRepository {

    private companion object {
        const val KEY_IPO_LIST = "ipo-list"
        fun detailKey(symbol: String) = "detail:$symbol"
    }

    /** Serialises list refreshes so a pull-to-refresh during auto-sync cannot double-fetch. */
    private val listRefreshMutex = Mutex()

    // --- Reads --------------------------------------------------------------

    override fun observeAll(): Flow<List<Ipo>> =
        ipoDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observe(symbol: String): Flow<Ipo?> =
        ipoDao.observe(symbol).map { it?.toDomain() }

    override fun observeLastSync(): Flow<Instant?> =
        syncMetadataDao.observe(KEY_IPO_LIST).map { meta ->
            meta?.lastSuccessAt?.let(Instant::ofEpochMilli)
        }

    override fun observeSubscription(symbol: String): Flow<SubscriptionSnapshot?> =
        subscriptionDao.observeLatest(symbol).map { it?.toDomain() }

    override fun observeSubscriptionHistory(symbol: String): Flow<List<SubscriptionSnapshot>> =
        subscriptionDao.observeHistory(symbol).map { rows -> rows.map { it.toDomain() } }

    override fun observeDemandCurve(symbol: String): Flow<List<DemandPoint>> =
        demandDao.observe(symbol).map { rows -> rows.map { it.toDomain() } }

    override fun observeDocuments(symbol: String): Flow<List<IpoDocument>> =
        documentDao.observe(symbol).map { rows -> rows.map { it.toDomain() } }

    // --- Refresh ------------------------------------------------------------

    override suspend fun refreshAll(force: Boolean): Outcome<Unit> = listRefreshMutex.withLock {
        if (!force && isFresh(KEY_IPO_LIST, AppConfig.Cache.LIVE_IPO_LIST)) {
            return@withLock Outcome.success(Unit)
        }
        if (!networkMonitor.isCurrentlyOnline()) {
            return@withLock Outcome.failure(AppError.Offline)
        }

        val now = Instant.now()
        val collected = LinkedHashMap<String, Ipo>()
        var anySucceeded = false
        var lastError: AppError? = null

        /** Folds one endpoint's rows into the accumulator, keeping the richest version. */
        fun absorb(items: List<Ipo>) {
            items.forEach { incoming ->
                val existing = collected[incoming.symbol]
                collected[incoming.symbol] =
                    if (existing == null) incoming else existing.mergedWith(incoming)
            }
        }

        // Each endpoint is independent: one failing (SME is often simply empty) must not discard
        // what the others returned.
        suspend fun <T> pull(block: suspend () -> Outcome<List<T>>, map: (T) -> Ipo?) {
            when (val result = retryWithBackoff { block() }) {
                is Outcome.Success -> {
                    anySucceeded = true
                    absorb(result.data.mapNotNull(map))
                }
                is Outcome.Failure -> lastError = result.error
            }
        }

        pull({ api.currentIssues() }) { it.toIpo(now) }
        pull({ api.upcomingIssues("ipo") }) { it.toIpo(now) }
        pull({ api.upcomingIssues("sme") }) { it.toIpo(now) }
        pull({ api.pastIssues() }) { it.toIpo(now) }

        // What the exchange itself lists, before the aggregator is mixed in: the symbols every
        // other source is reconciled to.
        val exchangeRows = collected.values.toList()

        // The aggregator is folded in last so its published allotment/refund/credit dates, lot
        // sizes and issue-size breakdown fill the gaps the exchange feed leaves.
        val aggregated = retryWithBackoff { finApiClient.fetchAll(force = force) }
        if (aggregated is Outcome.Success) {
            anySucceeded = true
            val rows = aggregated.data.mapNotNull { it.toIpo(now) }
            val aliases = aggregatorAliases(
                aggregator = rows,
                exchange = exchangeRows,
                stored = ipoDao.getAll().map { it.toDomain() },
            )
            absorb(rows.map { row -> aliases[row.symbol]?.let { row.copy(symbol = it) } ?: row })
            persistAggregatorExtras(aggregated.data, now, aliases)
        } else if (aggregated is Outcome.Failure) {
            lastError = aggregated.error
        }

        if (!anySucceeded) {
            recordFailure(KEY_IPO_LIST)
            return@withLock Outcome.failure(lastError ?: AppError.NoData)
        }

        persistMerged(collected.values.toList())
        removeDuplicates(exchangeRows)
        recordSuccess(KEY_IPO_LIST)
        Outcome.success(Unit)
    }

    /**
     * Stores the parts of the aggregator payload that do not belong on the IPO row: prospectus
     * links and category-wise subscription.
     */
    private suspend fun persistAggregatorExtras(
        rows: List<com.prabh.ipotracker.data.remote.finapi.FinApiIpoDto>,
        now: Instant,
        aliases: Map<String, String>,
    ) {
        rows.forEach { row ->
            val own = row.symbol?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEach
            // Filed under the same symbol as the row itself, or they would hang off nothing.
            val symbol = aliases[own] ?: own

            val documents = row.toDocuments().map { it.copy(symbol = symbol) }
            if (documents.isNotEmpty()) {
                documentDao.upsertAll(documents.map { it.toEntity() })
            }

            row.subscriptionNumbers?.toSnapshot(symbol, now)?.let { storeSnapshotIfChanged(it) }
        }
    }

    override suspend fun refreshDetail(symbol: String, force: Boolean): Outcome<Unit> {
        val key = detailKey(symbol)
        // Live issues need their subscription re-read far more often than a listed issue needs its
        // static terms re-read, so the window depends on the issue's state.
        val existing = ipoDao.get(symbol)?.toDomain()
        val ttl = if (existing?.status?.isLive == true) {
            AppConfig.Cache.SUBSCRIPTION
        } else {
            AppConfig.Cache.IPO_DETAIL
        }

        if (!force && isFresh(key, ttl)) return Outcome.success(Unit)
        if (!networkMonitor.isCurrentlyOnline()) return Outcome.failure(AppError.Offline)

        val series = existing?.series
            ?: if (existing?.board == IpoBoard.SME) "SME" else "EQ"

        val detailResult = retryWithBackoff { api.ipoDetail(symbol, series) }
        val detail = when (detailResult) {
            is Outcome.Failure -> {
                recordFailure(key)
                return Outcome.failure(detailResult.error)
            }
            is Outcome.Success -> detailResult.data
        }

        val now = Instant.now()

        // 1. Terms, registrar and lead managers from the issue-information table.
        val parsed = issueInfoParser.parse(symbol, detail.issueInfo)
        val base = existing ?: Ipo(symbol = symbol, companyName = detail.companyName ?: symbol)
        val updated = base.withIssueInfo(parsed).copy(lastUpdated = now)
        ipoDao.upsert(updated.toEntity(detailFetchedAt = now.toEpochMilli()))

        // 2. Subscription, from the category endpoint when NSE serves it.
        val snapshot = when (val active = api.activeCategory(symbol)) {
            is Outcome.Success -> active.data.toSubscriptionSnapshot(symbol, now)
                ?: detail.toSubscriptionSnapshot(symbol, now)
            is Outcome.Failure -> detail.toSubscriptionSnapshot(symbol, now)
        }
        snapshot?.let { storeSnapshotIfChanged(it) }

        // 3. Price-wise demand curve, replaced as a whole.
        val demand = (detail.demandGraph ?: detail.demandGraphALL)?.toDemandPoints().orEmpty()
        if (demand.isNotEmpty()) {
            demandDao.replaceFor(symbol, demand.map { it.toEntity(symbol, now) })
        }

        // 4. Filings.
        if (parsed.documents.isNotEmpty()) {
            documentDao.upsertAll(parsed.documents.map { it.toEntity() })
        }

        recordSuccess(key)
        return Outcome.success(Unit)
    }

    override suspend fun pruneExpiredData() {
        val cutoff = DateUtils.today().minusDays(AppConfig.Cache.RETENTION_DAYS).toEpochDay()
        ipoDao.deleteListedBefore(cutoff)
        sweepOrphans()
    }

    // --- Internals ----------------------------------------------------------

    /**
     * Child tables have no foreign keys (Room cascade would fight destructive migration), so
     * orphans are swept explicitly after parent rows go.
     */
    private suspend fun sweepOrphans() {
        subscriptionDao.deleteOrphans()
        demandDao.deleteOrphans()
        documentDao.deleteOrphans()
        notificationLogDao.deleteOrphans()
    }

    /**
     * Deletes stored rows that duplicate an issue the exchange lists under another symbol - left by
     * an earlier aggregator code, or by a symbol the exchange has since changed.
     */
    private suspend fun removeDuplicates(exchangeRows: List<Ipo>) {
        val duplicates = storedDuplicates(
            stored = ipoDao.getAll().map { it.toDomain() },
            exchange = exchangeRows,
        )
        if (duplicates.isEmpty()) return

        val watched = watchlistDao.getAll().associateBy { it.symbol }
        duplicates.forEach { (duplicate, kept) ->
            val entry = watched[duplicate] ?: return@forEach
            if (kept !in watched) watchlistDao.upsert(entry.copy(symbol = kept))
            watchlistDao.delete(duplicate)
        }
        ipoDao.deleteSymbols(duplicates.keys.toList())
        sweepOrphans()
    }

    /** Writes the merged list, preserving anything the detail endpoint already supplied. */
    private suspend fun persistMerged(incoming: List<Ipo>) {
        if (incoming.isEmpty()) return

        val existingBySymbol = ipoDao.getAll().associateBy { it.symbol }
        val rows = incoming.map { fresh ->
            val existing = existingBySymbol[fresh.symbol]
            if (existing == null) {
                fresh.toEntity()
            } else {
                existing.toDomain()
                    .mergedWith(fresh)
                    .toEntity(detailFetchedAt = existing.detailFetchedAt)
            }
        }
        ipoDao.upsertAll(rows)
    }

    /** Appends a subscription reading only when it differs from the previous one. */
    private suspend fun storeSnapshotIfChanged(snapshot: SubscriptionSnapshot) {
        val previous = subscriptionDao.latest(snapshot.symbol)?.toDomain()
        if (previous != null && !hasChanged(previous, snapshot)) return
        subscriptionDao.insert(snapshot.toEntity())

        // Keep the headline figure on the IPO row so the home screen can show it without joining
        // onto the snapshot history.
        snapshot.overallTimes?.let { overall ->
            ipoDao.get(snapshot.symbol)?.let { row ->
                ipoDao.upsert(
                    row.copy(
                        overallSubscription = overall,
                        subscriptionUpdatedAt = snapshot.exchangeUpdatedAt,
                        lastUpdated = snapshot.capturedAt.toEpochMilli(),
                    ),
                )
            }
        }
    }

    private fun hasChanged(previous: SubscriptionSnapshot, next: SubscriptionSnapshot): Boolean {
        if (previous.overallTimes != next.overallTimes) return true
        if (previous.categories.size != next.categories.size) return true
        return previous.categories.zip(next.categories).any { (a, b) ->
            a.times != b.times || a.sharesBid != b.sharesBid
        }
    }

    private suspend fun isFresh(key: String, ttl: Duration): Boolean {
        val meta = syncMetadataDao.get(key) ?: return false
        val lastSuccess = meta.lastSuccessAt ?: return false
        return System.currentTimeMillis() - lastSuccess < ttl.inWholeMilliseconds
    }

    private suspend fun recordSuccess(key: String) {
        val now = System.currentTimeMillis()
        syncMetadataDao.upsert(
            SyncMetadataEntity(
                resourceKey = key,
                lastSyncedAt = now,
                lastSuccessAt = now,
                failureCount = 0,
            ),
        )
    }

    private suspend fun recordFailure(key: String) {
        val previous = syncMetadataDao.get(key)
        syncMetadataDao.upsert(
            SyncMetadataEntity(
                resourceKey = key,
                lastSyncedAt = System.currentTimeMillis(),
                lastSuccessAt = previous?.lastSuccessAt,
                failureCount = (previous?.failureCount ?: 0) + 1,
            ),
        )
    }
}
