package com.prabh.ipotracker.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.core.util.DateUtils
import com.prabh.ipotracker.data.local.database.IpoDao
import com.prabh.ipotracker.data.local.database.NotificationLogDao
import com.prabh.ipotracker.data.local.database.NotificationLogEntity
import com.prabh.ipotracker.data.local.database.WatchlistDao
import com.prabh.ipotracker.data.mapper.toDomain
import com.prabh.ipotracker.domain.model.IpoTimeline
import com.prabh.ipotracker.domain.model.TimelineStage
import com.prabh.ipotracker.domain.repository.AppSettings
import com.prabh.ipotracker.domain.repository.GmpRepository
import com.prabh.ipotracker.domain.repository.IpoRepository
import com.prabh.ipotracker.domain.repository.SettingsRepository
import com.prabh.ipotracker.notification.IpoNotifier
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.time.Instant

/** Periodic on-device sync. */
class IpoSyncWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params), KoinComponent {

    private val ipoRepository: IpoRepository by inject()
    private val gmpRepository: GmpRepository by inject()
    private val settingsRepository: SettingsRepository by inject()
    private val notifier: IpoNotifier by inject()
    private val ipoDao: IpoDao by inject()
    private val watchlistDao: WatchlistDao by inject()
    private val notificationLogDao: NotificationLogDao by inject()

    override suspend fun doWork(): Result {
        val settings = settingsRepository.current()
        if (!settings.autoSyncEnabled) return Result.success()

        when (val refresh = ipoRepository.refreshAll(force = true)) {
            is Outcome.Success -> Unit
            is Outcome.Failure -> {
                // Being offline is not worth retry budget: the network constraint will schedule us
                // again as soon as connectivity is back.
                return if (refresh.error == AppError.Offline) Result.success() else Result.retry()
            }
        }

        refreshLiveIssues()

        // After the list refresh, so the GMP feed can be matched to the stored issues.
        runCatching { gmpRepository.refreshAll(force = true) }

        if (settings.notificationsEnabled && notifier.canPostNotifications()) {
            raiseDueReminders(settings)
        }

        runCatching { ipoRepository.pruneExpiredData() }
        return Result.success()
    }

    /** Deepens only issues currently accepting bids; everything else is static. */
    private suspend fun refreshLiveIssues() {
        val today = DateUtils.today().toEpochDay()
        val liveSymbols = runCatching { ipoDao.liveSymbols(today) }.getOrDefault(emptyList())
        liveSymbols.forEach { symbol ->
            runCatching { ipoRepository.refreshDetail(symbol, force = true) }
        }
    }

    /** Raises reminders for watchlisted issues whose milestone falls today. */
    private suspend fun raiseDueReminders(settings: AppSettings) {
        val today = DateUtils.today()
        val entries = runCatching { watchlistDao.getAll() }.getOrDefault(emptyList())

        entries.forEach { row ->
            val entry = row.toDomain()
            val ipo = ipoDao.get(entry.symbol)?.toDomain() ?: return@forEach

            IpoTimeline.build(ipo, today).forEach inner@{ event ->
                if (event.date != today) return@inner

                val allowed = when (event.stage) {
                    TimelineStage.OPEN -> settings.notifyOpen && entry.notifyOnOpen
                    TimelineStage.CLOSE -> settings.notifyClose && entry.notifyOnClose
                    TimelineStage.ALLOTMENT -> settings.notifyAllotment && entry.notifyOnAllotment
                    TimelineStage.LISTING -> settings.notifyListing && entry.notifyOnListing
                    // Refund and demat credit share the allotment date; firing all three would mean
                    // three notifications on the same morning.
                    TimelineStage.REFUND, TimelineStage.DEMAT_CREDIT -> false
                }
                if (!allowed) return@inner

                val stageName = event.stage.name
                if (notificationLogDao.wasNotified(ipo.symbol, stageName)) return@inner

                notifier.notifyMilestone(ipo, event.stage)
                notificationLogDao.record(
                    NotificationLogEntity(
                        symbol = ipo.symbol,
                        stage = stageName,
                        notifiedAt = Instant.now().toEpochMilli(),
                    ),
                )
            }
        }
    }
}
