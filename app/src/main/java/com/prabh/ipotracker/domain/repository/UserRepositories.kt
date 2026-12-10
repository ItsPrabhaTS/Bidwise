package com.prabh.ipotracker.domain.repository

import com.prabh.ipotracker.domain.model.SavedPan
import com.prabh.ipotracker.domain.model.WatchlistEntry
import kotlinx.coroutines.flow.Flow

/** Saved IPOs and their per-issue reminder preferences. */
interface WatchlistRepository {

    fun observeAll(): Flow<List<WatchlistEntry>>

    fun observeSymbols(): Flow<Set<String>>

    fun isWatched(symbol: String): Flow<Boolean>

    suspend fun add(symbol: String)

    suspend fun remove(symbol: String)

    suspend fun toggle(symbol: String): Boolean

    suspend fun updateReminders(entry: WatchlistEntry)
}

/** PANs the user checks allotment for. */
interface PanRepository {

    /** Saved PANs, oldest first, so the list keeps the order the user built it in. */
    fun observeAll(): Flow<List<SavedPan>>

    /** Adds [pan], or renames it when that PAN is already saved. */
    suspend fun save(pan: SavedPan)

    suspend fun remove(pan: String)
}

/** Recent search terms, kept locally to power the search screen's suggestions. */
interface SearchHistoryRepository {

    fun observeRecent(limit: Int = 10): Flow<List<String>>

    suspend fun record(query: String)

    suspend fun remove(query: String)

    suspend fun clear()
}

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = true,
    val autoSyncEnabled: Boolean = true,
    val syncOnWifiOnly: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val notifyOpen: Boolean = true,
    val notifyClose: Boolean = true,
    val notifyAllotment: Boolean = true,
    val notifyListing: Boolean = true,
    val showSmeIssues: Boolean = true,
    /** The user's own IPO Guru key; blank means the free gmptoday.in sample. */
    val ipoGuruApiKey: String = "",
)

interface SettingsRepository {

    val settings: Flow<AppSettings>

    suspend fun current(): AppSettings

    suspend fun update(transform: (AppSettings) -> AppSettings)
}
