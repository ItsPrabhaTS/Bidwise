package com.prabh.ipotracker.ui.screens.settings

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prabh.ipotracker.BuildConfig
import com.prabh.ipotracker.core.AppConfig
import com.prabh.ipotracker.domain.repository.AppSettings
import com.prabh.ipotracker.domain.repository.FinancialsRepository
import com.prabh.ipotracker.domain.repository.GmpRepository
import com.prabh.ipotracker.domain.repository.NewsRepository
import com.prabh.ipotracker.domain.repository.SettingsRepository
import com.prabh.ipotracker.domain.repository.ThemeMode
import com.prabh.ipotracker.notification.IpoNotifier
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val supportsDynamicColor: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
    val hasNotificationPermission: Boolean = true,
    val isGmpConfigured: Boolean = false,
    val gmpProviderName: String = "",
    val isFinancialsConfigured: Boolean = false,
    val financialsProviderName: String = "",
    val newsProviderName: String = "",
    /** A key from local.properties is in this build (developer builds only). */
    val hasBundledGmpKey: Boolean = AppConfig.IpoGuru.bundledApiKey.isNotBlank(),
    val versionName: String = BuildConfig.VERSION_NAME,
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val gmpRepository: GmpRepository,
    private val financialsRepository: FinancialsRepository,
    private val newsRepository: NewsRepository,
    private val notifier: IpoNotifier,
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.settings,
        gmpRepository.observeProviderName(),
    ) { settings, gmpProviderName ->
        SettingsUiState(
            settings = settings,
            supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
            hasNotificationPermission = notifier.canPostNotifications(),
            isGmpConfigured = gmpRepository.isProviderConfigured,
            gmpProviderName = gmpProviderName,
            isFinancialsConfigured = financialsRepository.isProviderConfigured,
            financialsProviderName = financialsRepository.providerName,
            newsProviderName = newsRepository.providerName,
        )
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SettingsUiState(),
        )

    private fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settingsRepository.update(transform) }
    }

    fun setThemeMode(mode: ThemeMode) = update { it.copy(themeMode = mode) }
    fun setDynamicColor(enabled: Boolean) = update { it.copy(useDynamicColor = enabled) }
    fun setAutoSync(enabled: Boolean) = update { it.copy(autoSyncEnabled = enabled) }
    fun setWifiOnly(enabled: Boolean) = update { it.copy(syncOnWifiOnly = enabled) }
    fun setShowSme(enabled: Boolean) = update { it.copy(showSmeIssues = enabled) }
    fun setNotificationsEnabled(enabled: Boolean) =
        update { it.copy(notificationsEnabled = enabled) }

    fun setNotifyOpen(enabled: Boolean) = update { it.copy(notifyOpen = enabled) }
    fun setNotifyClose(enabled: Boolean) = update { it.copy(notifyClose = enabled) }
    fun setNotifyAllotment(enabled: Boolean) = update { it.copy(notifyAllotment = enabled) }
    fun setNotifyListing(enabled: Boolean) = update { it.copy(notifyListing = enabled) }

    /** The home feed picks the new key up on its next refresh. */
    fun setIpoGuruApiKey(key: String) = update { it.copy(ipoGuruApiKey = key.trim()) }
}
