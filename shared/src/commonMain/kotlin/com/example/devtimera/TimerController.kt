package com.example.devtimera

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Rings when a countdown ends, even if the app is not on screen. */
interface TimerAlarm {
    fun schedule(delayMs: Long, message: String)
    fun cancel()
}

/**
 * What a timer needs to survive the app being closed. [endsAtEpochMs] is wall-clock time and is
 * null when the timer was not running. [remainingMs] is what was left when the snapshot was taken.
 */
data class TimerSnapshot(val remainingMs: Long, val endsAtEpochMs: Long?)

/** One timer. It lives outside the screens, so tab switches and rotation do not stop it. */
class TimerController(
    private val alarm: TimerAlarm,
    private val clock: () -> Long,
    private val scope: CoroutineScope?,
    private val onChanged: () -> Unit = {},
    private val onTick: () -> Unit = {},
    private val onFinished: () -> Unit = {}
) {
    private var countdown = Countdown()
    private var ticker: Job? = null

    var remainingSeconds by mutableIntStateOf(0)
        private set
    var running by mutableStateOf(false)
        private set

    fun remainingMs(): Long = countdown.remainingMs(clock())

    /** Replaces whatever the timer holds, without starting it. */
    fun load(seconds: Int) {
        // A finished countdown keeps its alarm, which may not have rung yet
        if (running) alarm.cancel()
        update(Countdown(seconds.coerceAtLeast(0) * 1000L))
    }

    /** Loads a millisecond-accurate snapshot and optionally starts it right away. */
    fun applySyncSnapshot(remainingMs: Long, shouldRun: Boolean, finishedMessage: String) {
        if (running) alarm.cancel()
        val clamped = remainingMs.coerceAtLeast(0L)
        if (shouldRun && clamped > 0L) {
            val started = Countdown(clamped).start(clock())
            update(started)
            alarm.schedule(started.remainingMs(clock()), finishedMessage)
            startTicker()
        } else {
            update(Countdown(clamped))
        }
    }

    fun snapshot(nowEpochMs: Long): TimerSnapshot {
        val left = remainingMs()
        return TimerSnapshot(left, if (running) nowEpochMs + left else null)
    }

    /**
     * Brings back a saved timer. One that ran out while the app was closed counts as finished.
     * Save a new snapshot right after this, so that the same finish is never handled twice.
     */
    fun restore(saved: TimerSnapshot, nowEpochMs: Long, finishedMessage: String) {
        val endsAt = saved.endsAtEpochMs
        if (endsAt == null) {
            applySyncSnapshot(saved.remainingMs, false, finishedMessage)
            return
        }
        // Never more than was left when saved, in case the wall clock was set back
        val left = (endsAt - nowEpochMs).coerceAtMost(saved.remainingMs)
        if (left > 0) {
            applySyncSnapshot(left, true, finishedMessage)
        } else {
            // The alarm is left alone: it has rung or is about to
            update(Countdown())
            onFinished()
        }
    }

    fun start(finishedMessage: String) {
        if (running) return
        val started = countdown.start(clock())
        if (!started.isRunning) return
        update(started)
        alarm.schedule(started.remainingMs(clock()), finishedMessage)
        startTicker()
    }

    fun pause() {
        if (!running) return
        if (countdown.remainingMs(clock()) == 0L) {
            tick()
            return
        }
        alarm.cancel()
        update(countdown.pause(clock()))
    }

    fun tick() {
        if (!running) return
        if (countdown.remainingMs(clock()) > 0) {
            val nextSeconds = countdown.remainingSeconds(clock())
            if (nextSeconds != remainingSeconds) {
                remainingSeconds = nextSeconds
                onChanged()
            }
            onTick()
        } else {
            update(Countdown())
            onFinished()
        }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope?.launch {
            while (true) {
                delay(200)
                tick()
            }
        }
    }

    private fun update(next: Countdown) {
        countdown = next
        if (!next.isRunning) {
            ticker?.cancel()
            ticker = null
        }
        running = next.isRunning
        remainingSeconds = next.remainingSeconds(clock())
        onChanged()
    }
}
