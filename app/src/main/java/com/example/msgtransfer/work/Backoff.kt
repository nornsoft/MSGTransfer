package com.example.msgtransfer.work

/** Delays between attempts to send one message. All values are milliseconds. */
object Backoff {

    const val BASE_MS = 5_000L
    const val MAX_MS = 300_000L

    /** 409 `in_progress`: the server is still handling this `external_id`. */
    const val IN_PROGRESS_MS = 5_000L

    /** 429 without `retry_after`: the server limit is counted per minute. */
    const val DEFAULT_RATE_LIMIT_MS = 60_000L

    /** A message is dropped after 24 hours anyway, so a longer server delay is pointless. */
    const val MAX_SERVER_DELAY_MS = 24L * 60 * 60 * 1000

    /**
     * Exponential backoff 5 s, 10 s, 20 s ... capped at 5 minutes. [attempt] starts at 1.
     * A longer delay requested by the server wins.
     */
    fun failureDelay(attempt: Int, retryAfterSeconds: Long?): Long {
        val step = (attempt - 1).coerceIn(0, 16)
        val exponential = (BASE_MS shl step).coerceAtMost(MAX_MS)
        return maxOf(exponential, serverDelay(retryAfterSeconds) ?: 0L)
    }

    fun rateLimitDelay(retryAfterSeconds: Long?): Long =
        serverDelay(retryAfterSeconds) ?: DEFAULT_RATE_LIMIT_MS

    private fun serverDelay(seconds: Long?): Long? {
        if (seconds == null || seconds <= 0) return null
        return seconds.coerceAtMost(MAX_SERVER_DELAY_MS / 1000) * 1000
    }
}
