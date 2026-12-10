package com.prabh.ipotracker.data.local.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.prabh.ipotracker.domain.model.SavedPan
import com.prabh.ipotracker.domain.repository.PanRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.time.Instant

/**
 * Its own file rather than a Room table: the database is a rebuildable cache that is wiped on every
 * schema change, and these are the user's own entries.
 */
private val Context.panDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "saved_pans",
)

/** Saved PANs, stored on device as one JSON array. */
class PanRepositoryImpl(private val context: Context) : PanRepository {

    private val key = stringPreferencesKey("pans")

    private val json = Json { ignoreUnknownKeys = true }

    override fun observeAll(): Flow<List<SavedPan>> = context.panDataStore.data
        // A corrupted file must not take the screen down - show an empty list instead.
        .catch { cause -> if (cause is IOException) emit(emptyPreferences()) else throw cause }
        .map { prefs -> decode(prefs[key]) }

    override suspend fun save(pan: SavedPan) {
        context.panDataStore.edit { prefs ->
            val current = decode(prefs[key])
            val existing = current.indexOfFirst { it.pan == pan.pan }
            // Renaming keeps the PAN's place in the list and its original added date.
            val updated = if (existing >= 0) {
                current.toMutableList().apply { set(existing, current[existing].copy(label = pan.label)) }
            } else {
                current + pan
            }
            prefs[key] = encode(updated)
        }
    }

    override suspend fun remove(pan: String) {
        context.panDataStore.edit { prefs ->
            prefs[key] = encode(decode(prefs[key]).filterNot { it.pan == pan })
        }
    }

    private fun decode(raw: String?): List<SavedPan> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<StoredPan>>(raw) }
            .getOrDefault(emptyList())
            .map { SavedPan(pan = it.pan, label = it.label, addedAt = Instant.ofEpochMilli(it.addedAt)) }
    }

    private fun encode(pans: List<SavedPan>): String = json.encodeToString(
        pans.map { StoredPan(pan = it.pan, label = it.label, addedAt = it.addedAt.toEpochMilli()) },
    )

    @Serializable
    private data class StoredPan(val pan: String, val label: String, val addedAt: Long)
}
