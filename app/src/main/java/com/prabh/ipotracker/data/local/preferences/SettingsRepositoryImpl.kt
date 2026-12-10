package com.prabh.ipotracker.data.local.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.prabh.ipotracker.domain.repository.AppSettings
import com.prabh.ipotracker.domain.repository.SettingsRepository
import com.prabh.ipotracker.domain.repository.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ipo_tracker_settings",
)

/** User preferences, stored on device. */
class SettingsRepositoryImpl(private val context: Context) : SettingsRepository {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val AUTO_SYNC = booleanPreferencesKey("auto_sync")
        val WIFI_ONLY = booleanPreferencesKey("sync_wifi_only")
        val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        val NOTIFY_OPEN = booleanPreferencesKey("notify_open")
        val NOTIFY_CLOSE = booleanPreferencesKey("notify_close")
        val NOTIFY_ALLOTMENT = booleanPreferencesKey("notify_allotment")
        val NOTIFY_LISTING = booleanPreferencesKey("notify_listing")
        val SHOW_SME = booleanPreferencesKey("show_sme")
        val IPOGURU_API_KEY = stringPreferencesKey("ipoguru_api_key")
    }

    override val settings: Flow<AppSettings> = context.settingsDataStore.data
        // A corrupted preferences file must not take the app down - fall back to defaults.
        .catch { cause -> if (cause is IOException) emit(emptyPreferences()) else throw cause }
        .map { it.toSettings() }

    override suspend fun current(): AppSettings = settings.first()

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.settingsDataStore.edit { prefs ->
            val updated = transform(prefs.toSettings())
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.DYNAMIC_COLOR] = updated.useDynamicColor
            prefs[Keys.AUTO_SYNC] = updated.autoSyncEnabled
            prefs[Keys.WIFI_ONLY] = updated.syncOnWifiOnly
            prefs[Keys.NOTIFICATIONS] = updated.notificationsEnabled
            prefs[Keys.NOTIFY_OPEN] = updated.notifyOpen
            prefs[Keys.NOTIFY_CLOSE] = updated.notifyClose
            prefs[Keys.NOTIFY_ALLOTMENT] = updated.notifyAllotment
            prefs[Keys.NOTIFY_LISTING] = updated.notifyListing
            prefs[Keys.SHOW_SME] = updated.showSmeIssues
            val apiKey = updated.ipoGuruApiKey.trim()
            if (apiKey.isEmpty()) prefs.remove(Keys.IPOGURU_API_KEY) else prefs[Keys.IPOGURU_API_KEY] = apiKey
        }
    }

    private fun Preferences.toSettings(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            themeMode = this[Keys.THEME_MODE]
                ?.let { stored -> runCatching { ThemeMode.valueOf(stored) }.getOrNull() }
                ?: defaults.themeMode,
            useDynamicColor = this[Keys.DYNAMIC_COLOR] ?: defaults.useDynamicColor,
            autoSyncEnabled = this[Keys.AUTO_SYNC] ?: defaults.autoSyncEnabled,
            syncOnWifiOnly = this[Keys.WIFI_ONLY] ?: defaults.syncOnWifiOnly,
            notificationsEnabled = this[Keys.NOTIFICATIONS] ?: defaults.notificationsEnabled,
            notifyOpen = this[Keys.NOTIFY_OPEN] ?: defaults.notifyOpen,
            notifyClose = this[Keys.NOTIFY_CLOSE] ?: defaults.notifyClose,
            notifyAllotment = this[Keys.NOTIFY_ALLOTMENT] ?: defaults.notifyAllotment,
            notifyListing = this[Keys.NOTIFY_LISTING] ?: defaults.notifyListing,
            showSmeIssues = this[Keys.SHOW_SME] ?: defaults.showSmeIssues,
            ipoGuruApiKey = this[Keys.IPOGURU_API_KEY] ?: defaults.ipoGuruApiKey,
        )
    }
}
