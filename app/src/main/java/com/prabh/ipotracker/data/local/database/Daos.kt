package com.prabh.ipotracker.data.local.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface IpoDao {

    @Query("SELECT * FROM ipos")
    fun observeAll(): Flow<List<IpoEntity>>

    @Query("SELECT * FROM ipos WHERE symbol = :symbol LIMIT 1")
    fun observe(symbol: String): Flow<IpoEntity?>

    @Query("SELECT * FROM ipos WHERE symbol = :symbol LIMIT 1")
    suspend fun get(symbol: String): IpoEntity?

    @Query("SELECT * FROM ipos")
    suspend fun getAll(): List<IpoEntity>

    @Query("SELECT symbol FROM ipos")
    suspend fun allSymbols(): List<String>

    @Upsert
    suspend fun upsert(entity: IpoEntity)

    @Upsert
    suspend fun upsertAll(entities: List<IpoEntity>)

    @Query("UPDATE ipos SET detailFetchedAt = :timestamp WHERE symbol = :symbol")
    suspend fun markDetailFetched(symbol: String, timestamp: Long)

    /** Drops duplicate rows of an issue that is kept under another symbol. */
    @Query("DELETE FROM ipos WHERE symbol IN (:symbols)")
    suspend fun deleteSymbols(symbols: List<String>)

    /** Housekeeping: drop issues that listed before [epochDay]. */
    @Query("DELETE FROM ipos WHERE listingDate IS NOT NULL AND listingDate < :epochDay")
    suspend fun deleteListedBefore(epochDay: Long): Int

    /** Symbols worth polling for live subscription - open today or closing today. */
    @Query(
        """
        SELECT symbol FROM ipos
        WHERE openDate IS NOT NULL AND openDate <= :today
          AND (closeDate IS NULL OR closeDate >= :today)
        """,
    )
    suspend fun liveSymbols(today: Long): List<String>
}

@Dao
interface SubscriptionDao {

    @Query(
        """
        SELECT * FROM subscription_snapshots
        WHERE symbol = :symbol
        ORDER BY capturedAt DESC LIMIT 1
        """,
    )
    fun observeLatest(symbol: String): Flow<SubscriptionSnapshotEntity?>

    @Query("SELECT * FROM subscription_snapshots WHERE symbol = :symbol ORDER BY capturedAt ASC")
    fun observeHistory(symbol: String): Flow<List<SubscriptionSnapshotEntity>>

    @Query(
        """
        SELECT * FROM subscription_snapshots
        WHERE symbol = :symbol
        ORDER BY capturedAt DESC LIMIT 1
        """,
    )
    suspend fun latest(symbol: String): SubscriptionSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: SubscriptionSnapshotEntity)

    @Query("DELETE FROM subscription_snapshots WHERE symbol = :symbol")
    suspend fun deleteFor(symbol: String)

    @Query("DELETE FROM subscription_snapshots WHERE symbol NOT IN (SELECT symbol FROM ipos)")
    suspend fun deleteOrphans()
}

@Dao
interface DemandDao {

    @Query("SELECT * FROM demand_points WHERE symbol = :symbol ORDER BY price ASC")
    fun observe(symbol: String): Flow<List<DemandPointEntity>>

    @Upsert
    suspend fun upsertAll(points: List<DemandPointEntity>)

    @Query("DELETE FROM demand_points WHERE symbol = :symbol")
    suspend fun deleteFor(symbol: String)

    @Transaction
    suspend fun replaceFor(symbol: String, points: List<DemandPointEntity>) {
        deleteFor(symbol)
        upsertAll(points)
    }

    @Query("DELETE FROM demand_points WHERE symbol NOT IN (SELECT symbol FROM ipos)")
    suspend fun deleteOrphans()
}

@Dao
interface DocumentDao {

    @Query("SELECT * FROM documents WHERE symbol = :symbol ORDER BY type ASC")
    fun observe(symbol: String): Flow<List<DocumentEntity>>

    @Upsert
    suspend fun upsertAll(documents: List<DocumentEntity>)

    @Query("DELETE FROM documents WHERE symbol NOT IN (SELECT symbol FROM ipos)")
    suspend fun deleteOrphans()
}

@Dao
interface GmpDao {

    @Query("SELECT * FROM gmp_quotes WHERE symbol = :symbol ORDER BY observedOn DESC LIMIT 1")
    fun observeLatest(symbol: String): Flow<GmpQuoteEntity?>

    @Query("SELECT * FROM gmp_quotes WHERE symbol = :symbol ORDER BY observedOn ASC")
    fun observeHistory(symbol: String): Flow<List<GmpQuoteEntity>>

    @Query("SELECT * FROM gmp_quotes WHERE symbol = :symbol ORDER BY observedOn DESC LIMIT 1")
    suspend fun latest(symbol: String): GmpQuoteEntity?

    /** Every series at once, for the feed. */
    @Query("SELECT * FROM gmp_quotes ORDER BY symbol ASC, observedOn ASC")
    fun observeAll(): Flow<List<GmpQuoteEntity>>

    @Upsert
    suspend fun upsert(entity: GmpQuoteEntity)

    /** One transaction for a whole-dataset refresh, rather than one per reading. */
    @Upsert
    suspend fun upsertAll(entities: List<GmpQuoteEntity>)

    @Query("DELETE FROM gmp_quotes WHERE symbol NOT IN (SELECT symbol FROM ipos)")
    suspend fun deleteOrphans()
}

@Dao
interface FinancialsDao {

    @Query("SELECT * FROM financials WHERE symbol = :symbol LIMIT 1")
    fun observe(symbol: String): Flow<FinancialsEntity?>

    @Query("SELECT * FROM financials WHERE symbol = :symbol LIMIT 1")
    suspend fun get(symbol: String): FinancialsEntity?

    @Upsert
    suspend fun upsert(entity: FinancialsEntity)

    @Query("DELETE FROM financials WHERE symbol NOT IN (SELECT symbol FROM ipos)")
    suspend fun deleteOrphans()
}

@Dao
interface CompanyProfileDao {

    @Query("SELECT * FROM company_profiles WHERE symbol = :symbol LIMIT 1")
    fun observe(symbol: String): Flow<CompanyProfileEntity?>

    @Query("SELECT * FROM company_profiles WHERE symbol = :symbol LIMIT 1")
    suspend fun get(symbol: String): CompanyProfileEntity?

    @Upsert
    suspend fun upsert(entity: CompanyProfileEntity)

    @Query("DELETE FROM company_profiles WHERE symbol NOT IN (SELECT symbol FROM ipos)")
    suspend fun deleteOrphans()
}

@Dao
interface NewsDao {

    @Query("SELECT * FROM news WHERE symbol = :symbol ORDER BY publishedAt DESC")
    fun observe(symbol: String): Flow<List<NewsEntity>>

    @Upsert
    suspend fun upsertAll(articles: List<NewsEntity>)

    @Query("SELECT MAX(fetchedAt) FROM news WHERE symbol = :symbol")
    suspend fun lastFetchedAt(symbol: String): Long?

    @Query("DELETE FROM news WHERE symbol NOT IN (SELECT symbol FROM ipos)")
    suspend fun deleteOrphans()
}

@Dao
interface WatchlistDao {

    @Query("SELECT * FROM watchlist ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<WatchlistEntity>>

    @Query("SELECT symbol FROM watchlist")
    fun observeSymbols(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM watchlist WHERE symbol = :symbol)")
    fun observeIsWatched(symbol: String): Flow<Boolean>

    @Query("SELECT * FROM watchlist")
    suspend fun getAll(): List<WatchlistEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM watchlist WHERE symbol = :symbol)")
    suspend fun isWatched(symbol: String): Boolean

    @Upsert
    suspend fun upsert(entity: WatchlistEntity)

    @Query("DELETE FROM watchlist WHERE symbol = :symbol")
    suspend fun delete(symbol: String)
}

@Dao
interface SearchHistoryDao {

    @Query("SELECT `query` FROM search_history ORDER BY searchedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<String>>

    @Upsert
    suspend fun upsert(entity: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE `query` = :query")
    suspend fun delete(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clear()
}

@Dao
interface SyncMetadataDao {

    @Query("SELECT * FROM sync_metadata WHERE resourceKey = :key LIMIT 1")
    suspend fun get(key: String): SyncMetadataEntity?

    @Query("SELECT * FROM sync_metadata WHERE resourceKey = :key LIMIT 1")
    fun observe(key: String): Flow<SyncMetadataEntity?>

    @Upsert
    suspend fun upsert(entity: SyncMetadataEntity)
}

@Dao
interface NotificationLogDao {

    @Query("SELECT EXISTS(SELECT 1 FROM notification_log WHERE symbol = :symbol AND stage = :stage)")
    suspend fun wasNotified(symbol: String, stage: String): Boolean

    @Upsert
    suspend fun record(entity: NotificationLogEntity)

    @Query("DELETE FROM notification_log WHERE symbol NOT IN (SELECT symbol FROM ipos)")
    suspend fun deleteOrphans()
}
