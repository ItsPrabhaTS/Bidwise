package com.prabh.ipotracker.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Observes real connectivity - not just "a network exists", but "it validated and can reach the
 * internet".
 */
interface NetworkMonitor {
    /** Emits on every connectivity change, starting with the current state. */
    val isOnline: Flow<Boolean>

    /** Point-in-time check, for callers that cannot collect a flow. */
    fun isCurrentlyOnline(): Boolean
}

class AndroidNetworkMonitor(private val context: Context) : NetworkMonitor {

    private val connectivityManager: ConnectivityManager?
        get() = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    override val isOnline: Flow<Boolean> = callbackFlow {
        val manager = connectivityManager
        if (manager == null) {
            trySend(false)
            awaitClose { }
            return@callbackFlow
        }

        // Track networks by handle: losing one (Wi-Fi) while another (cellular) is still up must
        // not report the device as offline.
        val validated = mutableSetOf<Network>()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val caps = manager.getNetworkCapabilities(network)
                if (caps.hasInternet()) {
                    validated += network
                    trySend(true)
                }
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                if (caps.hasInternet()) validated += network else validated -= network
                trySend(validated.isNotEmpty())
            }

            override fun onLost(network: Network) {
                validated -= network
                trySend(validated.isNotEmpty())
            }

            override fun onUnavailable() {
                trySend(validated.isNotEmpty())
            }
        }

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        trySend(isCurrentlyOnline())
        runCatching { manager.registerNetworkCallback(request, callback) }

        awaitClose { runCatching { manager.unregisterNetworkCallback(callback) } }
    }.distinctUntilChanged()

    override fun isCurrentlyOnline(): Boolean {
        val manager = connectivityManager ?: return false
        val active = manager.activeNetwork ?: return false
        return manager.getNetworkCapabilities(active).hasInternet()
    }

    private fun NetworkCapabilities?.hasInternet(): Boolean {
        if (this == null) return false
        val hasInternet = hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isValidated = hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        return hasInternet && isValidated
    }
}
