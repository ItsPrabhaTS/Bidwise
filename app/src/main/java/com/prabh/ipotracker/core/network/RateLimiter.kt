package com.prabh.ipotracker.core.network

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Enforces a minimum gap between outbound requests to one host. */
class RateLimiter(private val minIntervalMs: Long) {

    private val mutex = Mutex()
    private var lastRequestAt = 0L

    suspend fun <T> withPermit(block: suspend () -> T): T {
        mutex.withLock {
            val now = System.currentTimeMillis()
            val elapsed = now - lastRequestAt
            if (lastRequestAt != 0L && elapsed < minIntervalMs) {
                delay(minIntervalMs - elapsed)
            }
            lastRequestAt = System.currentTimeMillis()
        }
        return block()
    }
}
