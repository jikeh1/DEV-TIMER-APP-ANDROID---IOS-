package com.example.devtimera

/**
 * A countdown defined by the moment it ends, so it stays accurate however late the screen updates.
 * All times are in milliseconds on a monotonic clock.
 */
data class Countdown(val storedMs: Long = 0L, val endsAtMs: Long? = null) {
    val isRunning: Boolean get() = endsAtMs != null

    fun remainingMs(nowMs: Long): Long = endsAtMs?.let { (it - nowMs).coerceAtLeast(0L) } ?: storedMs

    /** Rounded up, so 00:00 only shows when the time is really over. */
    fun remainingSeconds(nowMs: Long): Int = ((remainingMs(nowMs) + 999) / 1000).toInt()

    fun start(nowMs: Long): Countdown =
        if (isRunning || storedMs <= 0) this else Countdown(storedMs, nowMs + storedMs)

    fun pause(nowMs: Long): Countdown = if (isRunning) Countdown(remainingMs(nowMs)) else this
}
