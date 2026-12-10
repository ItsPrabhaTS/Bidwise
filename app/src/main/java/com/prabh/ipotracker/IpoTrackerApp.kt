package com.prabh.ipotracker

import android.app.Application
import com.prabh.ipotracker.di.appModules
import com.prabh.ipotracker.domain.repository.SettingsRepository
import com.prabh.ipotracker.notification.IpoNotifier
import com.prabh.ipotracker.sync.SyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin
import org.koin.core.logger.Level

class IpoTrackerApp : Application() {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val notifier: IpoNotifier by inject()
    private val syncScheduler: SyncScheduler by inject()
    private val settingsRepository: SettingsRepository by inject()

    override fun onCreate() {
        super.onCreate()

        startKoin {
            androidLogger(if (BuildConfig.DEBUG) Level.ERROR else Level.NONE)
            androidContext(this@IpoTrackerApp)
            modules(appModules)
        }

        notifier.ensureChannels()

        // Keep the background schedule in step with the user's preferences.
        applicationScope.launch {
            settingsRepository.settings
                .map { it.autoSyncEnabled to it.syncOnWifiOnly }
                .distinctUntilChanged()
                .collect { (autoSync, wifiOnly) ->
                    if (autoSync) syncScheduler.schedule(requireUnmeteredNetwork = wifiOnly)
                    else syncScheduler.cancel()
                }
        }
    }
}
