package com.prabh.ipotracker.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.prabh.ipotracker.core.AppConfig
import java.util.concurrent.TimeUnit

/** Registers the periodic background refresh. */
class SyncScheduler(private val context: Context) {

    fun schedule(requireUnmeteredNetwork: Boolean = false) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(
                if (requireUnmeteredNetwork) NetworkType.UNMETERED else NetworkType.CONNECTED,
            )
            .setRequiresBatteryNotLow(true)
            .build()

        val request = PeriodicWorkRequestBuilder<IpoSyncWorker>(
            AppConfig.Sync.PERIODIC_INTERVAL.inWholeMinutes,
            TimeUnit.MINUTES,
        )
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            AppConfig.Sync.PERIODIC_WORK_NAME,
            // UPDATE rather than KEEP so a change to the Wi-Fi-only setting takes effect
            // immediately instead of at the next natural reschedule.
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(AppConfig.Sync.PERIODIC_WORK_NAME)
    }
}
