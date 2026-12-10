package com.prabh.ipotracker.data.local.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/* Room schema. */

@Entity(
    tableName = "ipos",
    indices = [
        Index("closeDate"),
        Index("listingDate"),
        Index("board"),
    ],
)
data class IpoEntity(
    @PrimaryKey val symbol: String,
    val companyName: String,
    val board: String,
    val series: String?,

    val priceMin: Double?,
    val priceMax: Double?,
    val issuePrice: Double?,
    val faceValue: Double?,
    val lotSize: Int?,

    val issueSizeShares: Long?,
    val issueSizeText: String?,
    val issueType: String?,

    /** Epoch day; null when the exchange has not published the date. */
    val openDate: Long?,
    val closeDate: Long?,
    val listingDate: Long?,

    /** Published post-close milestones; null means the timeline falls back to an estimate. */
    val allotmentDate: Long?,
    val refundDate: Long?,
    val dematCreditDate: Long?,

    /** Issue economics in ₹ crore. */
    val totalIssueSizeCrore: Double?,
    val freshIssueCrore: Double?,
    val offerForSaleCrore: Double?,

    val logoUrl: String?,
    val detailsUrl: String?,

    val registrarName: String?,
    val registrarAddress: String?,
    val registrarContact: String?,
    /** JSON array - lead managers are display-only, never queried. */
    val leadManagers: String,
    val exchange: String?,

    val overallSubscription: Double?,
    val subscriptionUpdatedAt: String?,

    /** Epoch millis of the last successful write for this row. */
    val lastUpdated: Long,
    /** Set once the per-issue detail endpoint has been read, to avoid redundant calls. */
    val detailFetchedAt: Long?,
)

/** One subscription reading. */
@Entity(
    tableName = "subscription_snapshots",
    indices = [Index(value = ["symbol", "capturedAt"], unique = true)],
)
data class SubscriptionSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val symbol: String,
    /** JSON array of category rows; never filtered in SQL, so it stays denormalised. */
    val categoriesJson: String,
    val overallTimes: Double?,
    val exchangeUpdatedAt: String?,
    val capturedAt: Long,
)

@Entity(tableName = "demand_points", primaryKeys = ["symbol", "price"])
data class DemandPointEntity(
    val symbol: String,
    val price: Double,
    val cumulativeQuantity: Double,
    val capturedAt: Long,
)

@Entity(tableName = "documents", primaryKeys = ["symbol", "url"])
data class DocumentEntity(
    val symbol: String,
    val url: String,
    val type: String,
    val title: String,
)

/** A GMP reading, keyed by day. */
@Entity(tableName = "gmp_quotes", primaryKeys = ["symbol", "observedOn"])
data class GmpQuoteEntity(
    val symbol: String,
    /** Epoch day, in IST. */
    val observedOn: Long,
    val gmp: Double?,
    val kostak: Double?,
    val subjectToSauda: Double?,
    val source: String,
    val observedAt: Long,
)

@Entity(tableName = "financials")
data class FinancialsEntity(
    @PrimaryKey val symbol: String,
    val periodsJson: String,
    val source: String,
    val fetchedAt: Long,
)

@Entity(tableName = "company_profiles")
data class CompanyProfileEntity(
    @PrimaryKey val symbol: String,
    val description: String?,
    val industry: String?,
    val businessModel: String?,
    val promotersJson: String,
    val website: String?,
    val registeredOffice: String?,
    val foundedYear: Int?,
    val logoUrl: String?,
    val strengthsJson: String,
    val risksJson: String,
    val source: String,
    val fetchedAt: Long,
)

@Entity(tableName = "news", indices = [Index("symbol")])
data class NewsEntity(
    @PrimaryKey val id: String,
    val symbol: String,
    val title: String,
    val sourceName: String?,
    val url: String,
    val publishedAt: Long?,
    val snippet: String?,
    val fetchedAt: Long,
)

@Entity(tableName = "watchlist")
data class WatchlistEntity(
    @PrimaryKey val symbol: String,
    val addedAt: Long,
    val notifyOnOpen: Boolean,
    val notifyOnClose: Boolean,
    val notifyOnAllotment: Boolean,
    val notifyOnListing: Boolean,
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val searchedAt: Long,
)

/** Per-resource freshness bookkeeping. */
@Entity(tableName = "sync_metadata")
data class SyncMetadataEntity(
    @PrimaryKey val resourceKey: String,
    val lastSyncedAt: Long,
    val lastSuccessAt: Long?,
    val failureCount: Int,
)

/** Records which notifications already fired, so a reminder is never shown twice. */
@Entity(tableName = "notification_log", primaryKeys = ["symbol", "stage"])
data class NotificationLogEntity(
    val symbol: String,
    val stage: String,
    val notifiedAt: Long,
)
