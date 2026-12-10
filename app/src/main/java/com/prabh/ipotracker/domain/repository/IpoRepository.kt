package com.prabh.ipotracker.domain.repository

import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.domain.model.DemandPoint
import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.model.IpoDocument
import com.prabh.ipotracker.domain.model.SubscriptionSnapshot
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** The single source of truth for IPO data. */
interface IpoRepository {

    fun observeAll(): Flow<List<Ipo>>

    fun observe(symbol: String): Flow<Ipo?>

    /** Most recent successful sync, for the "updated x min ago" label. */
    fun observeLastSync(): Flow<Instant?>

    /** Pulls the current, upcoming and past issue lists. */
    suspend fun refreshAll(force: Boolean = false): Outcome<Unit>

    /** Pulls the per-issue detail: terms, registrar, documents, category subscription. */
    suspend fun refreshDetail(symbol: String, force: Boolean = false): Outcome<Unit>

    fun observeSubscription(symbol: String): Flow<SubscriptionSnapshot?>

    /** Every subscription reading captured for this issue, oldest first. */
    fun observeSubscriptionHistory(symbol: String): Flow<List<SubscriptionSnapshot>>

    fun observeDemandCurve(symbol: String): Flow<List<DemandPoint>>

    fun observeDocuments(symbol: String): Flow<List<IpoDocument>>

    /** Drops issues that listed long ago, keeping the local database bounded. */
    suspend fun pruneExpiredData()
}
