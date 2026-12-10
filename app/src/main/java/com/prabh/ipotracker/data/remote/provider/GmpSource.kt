package com.prabh.ipotracker.data.remote.provider

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Which GMP provider to read. It can change while the app runs. */
interface GmpSource {

    /** The provider as of now, for labels and attribution. */
    val current: GmpProvider

    /** Emits whenever the provider changes. */
    val changes: Flow<GmpProvider>

    /**
     * The provider to fetch from. Waits for stored settings, so a fetch right after launch can't
     * pick the fallback while the user's key is still loading.
     */
    suspend fun resolve(): GmpProvider
}

/** A provider fixed at build time. */
class FixedGmpSource(override val current: GmpProvider) : GmpSource {
    override val changes: Flow<GmpProvider> = flowOf(current)
    override suspend fun resolve(): GmpProvider = current
}

/**
 * IPO Guru with the user's own key when one is saved in Settings, or with a key from a local
 * build's local.properties; [fallback] otherwise. Public release builds carry no key, so every
 * install spends its own free quota rather than the developer's.
 */
class KeyedGmpSource(
    savedKey: Flow<String>,
    private val bundledKey: String,
    private val fallback: GmpProvider,
    private val ipoGuru: (apiKey: String) -> GmpProvider,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : GmpSource {

    private val keys: Flow<String> = savedKey
        .map { it.trim().ifBlank { bundledKey } }
        .distinctUntilChanged()

    private val latestKey: StateFlow<String> = keys.stateIn(scope, SharingStarted.Eagerly, bundledKey)

    @Volatile
    private var built: Pair<String, GmpProvider>? = null

    override val current: GmpProvider get() = providerFor(latestKey.value)

    override val changes: Flow<GmpProvider> = latestKey.map { providerFor(it) }

    override suspend fun resolve(): GmpProvider = providerFor(keys.first())

    private fun providerFor(key: String): GmpProvider {
        if (key.isBlank()) return fallback
        built?.let { (builtFor, provider) -> if (builtFor == key) return provider }
        return ipoGuru(key).also { built = key to it }
    }
}
