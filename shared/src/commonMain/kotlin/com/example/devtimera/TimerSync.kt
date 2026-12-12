package com.example.devtimera

object WearSyncPaths {
    const val STATE_PATH = "/devtimer/state"
    const val STATE_KEY = "payload"
    const val CMD_PATH = "/devtimer/cmd"
    const val OPEN_PATH = "/devtimer/open"
}

enum class TimerMode { BW, C41 }

enum class SyncAction { START, PAUSE, RESET }

/** Defines when watch agitation haptic cues fire (first cue + periodic repeat; 0 disables). */
data class AgitationSchedule(
    val firstBuzzSeconds: Int,
    val intervalSeconds: Int,
    val label: String = "Custom"
) {
    val isActive: Boolean get() = firstBuzzSeconds > 0

    fun formatSummary(): String = when {
        firstBuzzSeconds <= 0 -> "Off (continuous)"
        intervalSeconds <= 0 -> "Once at ${firstBuzzSeconds}s"
        else -> "First ${firstBuzzSeconds}s, every ${intervalSeconds}s"
    }

    fun formatCompact(): String = when {
        firstBuzzSeconds <= 0 -> "buzz off"
        intervalSeconds <= 0 -> "buzz @${firstBuzzSeconds}s"
        else -> "buzz ${firstBuzzSeconds}s/+${intervalSeconds}s"
    }
}

enum class AgitationBuzzPreset(
    val title: String,
    val defaultFirstSeconds: Int,
    val defaultIntervalSeconds: Int
) {
    DATASHEET_AUTO("Auto (Datasheet)", -1, -1),
    BW_TOP_OF_MINUTE("B&W Top of Minute (30s init → 60s)", 60, 60),
    KODAK_SMALL_TANK("Kodak Small-Tank (30s init → 30s)", 60, 30),
    EVERY_30S("Every 30s (C-41 Standard)", 30, 30),
    STAND_60S_ONCE("Stand Init 60s (Once)", 60, 0),
    CUSTOM("Custom Adjustments", 60, 60)
}

/**
 * Snapshot of the active timer pushed between phone and Wear OS watch.
 * Encoded as UTF-8 query pairs so serialization works identically on Android and JVM tests.
 */
data class TimerSyncPayload(
    val mode: TimerMode,
    val title: String,
    val subtitle: String,
    val agitation: String,
    val durationSeconds: Int,
    val remainingMs: Long,
    val running: Boolean,
    val sentAtEpochMs: Long,
    val sequence: Long,
    val source: String = "phone",
    val agitationBuzzEnabled: Boolean = true,
    val firstBuzzSeconds: Int = 60,
    val buzzIntervalSeconds: Int = 60,
    val agitationLabel: String = "Auto (Datasheet)"
) {
    /** Accounts for brief Bluetooth/DataLayer transit latency when the timer is actively counting down. */
    fun adjustedRemainingMs(nowEpochMs: Long): Long =
        if (running) {
            (remainingMs - (nowEpochMs - sentAtEpochMs).coerceIn(0L, 10_000L)).coerceAtLeast(0L)
        } else {
            remainingMs.coerceAtLeast(0L)
        }

    fun encode(): String = encodePairs(
        "mode" to mode.name,
        "title" to title,
        "subtitle" to subtitle,
        "agitation" to agitation,
        "durationSeconds" to durationSeconds.toString(),
        "remainingMs" to remainingMs.toString(),
        "running" to running.toString(),
        "sentAtEpochMs" to sentAtEpochMs.toString(),
        "sequence" to sequence.toString(),
        "source" to source,
        "agitationBuzzEnabled" to agitationBuzzEnabled.toString(),
        "firstBuzzSeconds" to firstBuzzSeconds.toString(),
        "buzzIntervalSeconds" to buzzIntervalSeconds.toString(),
        "agitationLabel" to agitationLabel
    )

    companion object {
        fun decode(raw: String): TimerSyncPayload? {
            val map = decodePairs(raw)
            val mode = map["mode"]?.let { runCatching { TimerMode.valueOf(it) }.getOrNull() } ?: return null
            val durationSeconds = map["durationSeconds"]?.toIntOrNull() ?: return null
            val remainingMs = map["remainingMs"]?.toLongOrNull() ?: return null
            val running = map["running"]?.toBooleanStrictOrNull() ?: return null
            val sentAtEpochMs = map["sentAtEpochMs"]?.toLongOrNull() ?: return null
            val sequence = map["sequence"]?.toLongOrNull() ?: return null
            val legacyBuzz = map["inversionBuzz30s"]?.toBooleanStrictOrNull()
            return TimerSyncPayload(
                mode = mode,
                title = map["title"] ?: "",
                subtitle = map["subtitle"] ?: "",
                agitation = map["agitation"] ?: "",
                durationSeconds = durationSeconds.coerceAtLeast(0),
                remainingMs = remainingMs.coerceAtLeast(0L),
                running = running,
                sentAtEpochMs = sentAtEpochMs,
                sequence = sequence,
                source = map["source"] ?: "phone",
                agitationBuzzEnabled = map["agitationBuzzEnabled"]?.toBooleanStrictOrNull() ?: legacyBuzz ?: false,
                firstBuzzSeconds = (map["firstBuzzSeconds"]?.toIntOrNull() ?: 30).coerceAtLeast(0),
                buzzIntervalSeconds = (map["buzzIntervalSeconds"]?.toIntOrNull() ?: 30).coerceAtLeast(0),
                agitationLabel = map["agitationLabel"] ?: "Custom"
            )
        }
    }
}

data class TimerSyncCommand(
    val action: SyncAction,
    val mode: TimerMode,
    val sequence: Long,
    val sentAtEpochMs: Long
) {
    fun encode(): String = encodePairs(
        "action" to action.name,
        "mode" to mode.name,
        "sequence" to sequence.toString(),
        "sentAtEpochMs" to sentAtEpochMs.toString()
    )

    companion object {
        fun decode(raw: String): TimerSyncCommand? {
            val map = decodePairs(raw)
            val action = map["action"]?.let { runCatching { SyncAction.valueOf(it) }.getOrNull() } ?: return null
            val mode = map["mode"]?.let { runCatching { TimerMode.valueOf(it) }.getOrNull() } ?: return null
            val sequence = map["sequence"]?.toLongOrNull() ?: return null
            val sentAtEpochMs = map["sentAtEpochMs"]?.toLongOrNull() ?: return null
            return TimerSyncCommand(action, mode, sequence, sentAtEpochMs)
        }
    }
}

fun formatSeconds(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    return formatClock(safe)
}

/**
 * Tracks agitation haptic cues starting at [firstBuzzSeconds] and repeating every [intervalSeconds].
 * Skips the final 2 seconds so cues never collide with the end-of-timer alarm.
 */
class AgitationVibrationTracker {
    private var firstBuzzSeconds: Int = 0
    private var intervalSeconds: Int = 0
    private var lastTriggeredElapsed: Int = -1

    fun configure(
        firstBuzzSeconds: Int,
        intervalSeconds: Int,
        durationSeconds: Int,
        remainingSeconds: Int
    ) {
        this.firstBuzzSeconds = firstBuzzSeconds.coerceAtLeast(0)
        this.intervalSeconds = intervalSeconds.coerceAtLeast(0)
        val elapsed = (durationSeconds - remainingSeconds).coerceAtLeast(0)
        lastTriggeredElapsed = latestMarkAtOrBefore(elapsed)
    }

    private fun latestMarkAtOrBefore(elapsed: Int): Int {
        if (firstBuzzSeconds <= 0 || elapsed < firstBuzzSeconds) return -1
        if (intervalSeconds <= 0) return firstBuzzSeconds
        val steps = (elapsed - firstBuzzSeconds) / intervalSeconds
        return firstBuzzSeconds + steps * intervalSeconds
    }

    fun shouldBuzz(durationSeconds: Int, remainingSeconds: Int): Boolean {
        if (firstBuzzSeconds <= 0 || remainingSeconds <= 2) return false
        val elapsed = (durationSeconds - remainingSeconds).coerceAtLeast(0)
        val mark = latestMarkAtOrBefore(elapsed)
        if (mark > lastTriggeredElapsed && mark > 0) {
            lastTriggeredElapsed = mark
            return true
        }
        return false
    }
}

private fun encodePairs(vararg pairs: Pair<String, String>): String =
    pairs.joinToString("&") { (k, v) ->
        "${formEncode(k)}=${formEncode(v)}"
    }

private fun decodePairs(raw: String): Map<String, String> {
    if (raw.isBlank()) return emptyMap()
    return raw.split("&").mapNotNull { part ->
        val idx = part.indexOf('=')
        if (idx <= 0) null
        else {
            val key = formDecode(part.substring(0, idx))
            val value = formDecode(part.substring(idx + 1))
            key to value
        }
    }.toMap()
}
