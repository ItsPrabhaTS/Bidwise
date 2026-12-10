package com.prabh.ipotracker.core.network

import com.prabh.ipotracker.core.AppConfig
import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.core.result.Outcome
import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.random.Random

/** Retries a network call with exponential backoff and jitter. */
suspend fun <T> retryWithBackoff(
    maxAttempts: Int = AppConfig.Network.MAX_RETRIES,
    initialDelayMs: Long = AppConfig.Network.INITIAL_BACKOFF_MS,
    maxDelayMs: Long = AppConfig.Network.MAX_BACKOFF_MS,
    multiplier: Double = AppConfig.Network.BACKOFF_MULTIPLIER,
    block: suspend (attempt: Int) -> Outcome<T>,
): Outcome<T> {
    var delayMs = initialDelayMs
    var last: Outcome<T> = Outcome.failure(AppError.Unknown("no attempt made"))

    repeat(maxAttempts) { attempt ->
        last = block(attempt)

        when (last) {
            is Outcome.Success -> return last
            is Outcome.Failure -> {
                val error = (last as Outcome.Failure).error
                if (!error.isRetryable || attempt == maxAttempts - 1) return last

                // Honour Retry-After when the source told us how long to wait.
                val serverDelay = (error as? AppError.RateLimited)
                    ?.retryAfterSeconds
                    ?.times(1000)

                val jitter = Random.nextLong(0, delayMs / 2 + 1)
                delay(serverDelay ?: (delayMs + jitter))
                delayMs = min((delayMs * multiplier).toLong(), maxDelayMs)
            }
        }
    }
    return last
}
