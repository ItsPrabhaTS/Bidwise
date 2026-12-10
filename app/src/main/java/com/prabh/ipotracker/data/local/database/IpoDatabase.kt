package com.prabh.ipotracker.data.local.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/** The on-device database. */
@Database(
    entities = [
        IpoEntity::class,
        SubscriptionSnapshotEntity::class,
        DemandPointEntity::class,
        DocumentEntity::class,
        GmpQuoteEntity::class,
        FinancialsEntity::class,
        CompanyProfileEntity::class,
        NewsEntity::class,
        WatchlistEntity::class,
        SearchHistoryEntity::class,
        SyncMetadataEntity::class,
        NotificationLogEntity::class,
    ],
    // v2 added the published allotment/refund/credit dates, issue-size breakdown and logo columns
    // that the aggregator feed supplies.
    version = 2,
    exportSchema = false,
)
abstract class IpoDatabase : RoomDatabase() {

    abstract fun ipoDao(): IpoDao
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun demandDao(): DemandDao
    abstract fun documentDao(): DocumentDao
    abstract fun gmpDao(): GmpDao
    abstract fun financialsDao(): FinancialsDao
    abstract fun companyProfileDao(): CompanyProfileDao
    abstract fun newsDao(): NewsDao
    abstract fun watchlistDao(): WatchlistDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun syncMetadataDao(): SyncMetadataDao
    abstract fun notificationLogDao(): NotificationLogDao

    companion object {
        private const val NAME = "ipo_tracker.db"

        const val MIGRATION_STRATEGY = "destructive; cached market data is re-fetchable"

        fun build(context: Context): IpoDatabase =
            Room.databaseBuilder(context.applicationContext, IpoDatabase::class.java, NAME)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
