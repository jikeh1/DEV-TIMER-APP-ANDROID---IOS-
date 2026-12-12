package com.example.devtimera.timer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.devtimera.AgitationSchedule
import com.example.devtimera.SyncAction
import com.example.devtimera.TimerAlarm
import com.example.devtimera.TimerController
import com.example.devtimera.TimerMode
import com.example.devtimera.TimerSnapshot
import com.example.devtimera.TimerSyncPayload
import com.example.devtimera.domain.AiFallbackResult
import com.example.devtimera.domain.ChartEntry
import com.example.devtimera.domain.DevelopmentChart
import com.example.devtimera.domain.TemperatureUnit
import com.example.devtimera.domain.adjustedMinutes
import com.example.devtimera.domain.datasheetAgitationSchedule
import com.example.devtimera.domain.getAgitationRegimen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Current timer metadata for black-and-white development, shared with the Wear OS watch. */
data class BwTimerSpec(
    val key: List<Any>,
    val title: String,
    val subtitle: String,
    val agitation: String,
    val durationSeconds: Int,
    val datasheetSchedule: AgitationSchedule = AgitationSchedule(60, 30, "Kodak Datasheet (60s / 30s)")
)

/** The black-and-white settings and timer to save. */
data class BwSnapshot(
    val timer: TimerSnapshot,
    val film: String,
    val developer: String,
    val dilution: String,
    val unit: TemperatureUnit,
    val temperature: Float,
    val stops: Int,
    val isRotary: Boolean,
    val timerKey: List<Any>?,
    val spec: BwTimerSpec,
    val aiKey: List<Any>? = null,
    val latestAiResult: AiFallbackResult? = null
)

/** Everything on the black-and-white screen that must survive tab switches and rotation. */
class BwSession(
    alarm: TimerAlarm,
    clock: () -> Long,
    private val scope: CoroutineScope?,
    private val io: CoroutineDispatcher = Dispatchers.Default,
    private val initialEntry: ChartEntry = DevelopmentChart.entries.first(),
    private val onChanged: () -> Unit = {},
    private val onSync: (TimerMode, String) -> Unit = { _, _ -> }
) {

    var selectedFilm by mutableStateOf(initialEntry.film)
    var selectedDeveloper by mutableStateOf(initialEntry.developer)
    var selectedDilution by mutableStateOf(initialEntry.dilution)
    var unit by mutableStateOf(TemperatureUnit.CELSIUS)
    var temperature by mutableFloatStateOf(20f)
    var stops by mutableIntStateOf(0)
    var isRotary by mutableStateOf(false)
    var timerOverlayVisible by mutableStateOf(false)

    // The settings that the latest lookup and the current timer belong to
    var aiKey by mutableStateOf<List<Any>?>(null)
        private set
    var timerKey by mutableStateOf<List<Any>?>(null)
        private set
    var latestAiResult by mutableStateOf<AiFallbackResult?>(null)
        private set
    var aiLoading by mutableStateOf(false)
        private set
    var aiError by mutableStateOf<String?>(null)
        private set

    var activeSpec by mutableStateOf(
        BwTimerSpec(
            key = listOf<Any>(initialEntry.film, initialEntry.developer, initialEntry.dilution, 200, 0, false),
            title = initialEntry.film,
            subtitle = "${initialEntry.developer} (${initialEntry.dilution}) • 20 °C",
            agitation = getAgitationRegimen(initialEntry.developer, initialEntry.dilution, false),
            durationSeconds = (adjustedMinutes(initialEntry, 20.0, 0, false) * 60).toInt(),
            datasheetSchedule = datasheetAgitationSchedule(initialEntry.developer, initialEntry.dilution, false)
        )
    )
        private set

    val timer = TimerController(alarm, clock, scope, onChanged = onChanged) { onSync(TimerMode.BW, "phone") }
    private var lookupNumber = 0

    fun updateSpec(spec: BwTimerSpec) {
        activeSpec = spec
        onChanged()
    }

    fun resetTimer(key: List<Any>, seconds: Int, syncSource: String = "phone") {
        timer.load(seconds)
        timerKey = key
        onSync(TimerMode.BW, syncSource)
        onChanged()
    }

    /** Pausing always works. Starting after the settings changed loads the new time. */
    fun toggleTimer(key: List<Any>, seconds: Int, syncSource: String = "phone") {
        if (timer.running) {
            timer.pause()
            onSync(TimerMode.BW, syncSource)
            return
        }
        if (timer.remainingSeconds == 0 || timerKey != key) {
            timer.load(seconds)
            timerKey = key
        }
        timer.start("Black & white development is finished.")
        onSync(TimerMode.BW, syncSource)
    }

    fun snapshot(nowEpochMs: Long) = BwSnapshot(
        timer.snapshot(nowEpochMs), selectedFilm, selectedDeveloper, selectedDilution,
        unit, temperature, stops, isRotary, timerKey, activeSpec, aiKey, latestAiResult
    )

    /** Call once, on a new session. See [TimerController.restore]. */
    fun restore(saved: BwSnapshot, nowEpochMs: Long) {
        selectedFilm = saved.film
        selectedDeveloper = saved.developer
        selectedDilution = saved.dilution
        unit = saved.unit
        temperature = saved.temperature
        stops = saved.stops
        isRotary = saved.isRotary
        timerKey = saved.timerKey
        activeSpec = saved.spec
        aiKey = saved.aiKey
        latestAiResult = saved.latestAiResult
        timer.restore(saved.timer, nowEpochMs, "Black & white development is finished.")
        onChanged()
    }

    fun applyRemoteCommand(action: SyncAction) {
        val spec = activeSpec
        when (action) {
            SyncAction.START -> {
                if (!timer.running) toggleTimer(spec.key, spec.durationSeconds, syncSource = "watch_ack")
                else onSync(TimerMode.BW, "watch_ack")
            }
            SyncAction.PAUSE -> {
                if (timer.running) timer.pause()
                onSync(TimerMode.BW, "watch_ack")
            }
            SyncAction.RESET -> resetTimer(spec.key, spec.durationSeconds, syncSource = "watch_ack")
        }
    }

    fun toSyncPayload(
        sequence: Long,
        nowEpochMs: Long,
        source: String = "phone",
        agitationBuzzEnabled: Boolean = true,
        schedule: AgitationSchedule = activeSpec.datasheetSchedule
    ): TimerSyncPayload {
        val spec = activeSpec
        val effectiveDuration = spec.durationSeconds.coerceAtLeast(timer.remainingSeconds)
        val remainingMs = if (timer.remainingSeconds > 0 || timer.running) {
            timer.remainingMs()
        } else {
            effectiveDuration * 1000L
        }
        return TimerSyncPayload(
            mode = TimerMode.BW,
            title = spec.title,
            subtitle = spec.subtitle,
            agitation = spec.agitation,
            durationSeconds = effectiveDuration,
            remainingMs = remainingMs,
            running = timer.running,
            sentAtEpochMs = nowEpochMs,
            sequence = sequence,
            source = source,
            agitationBuzzEnabled = agitationBuzzEnabled,
            firstBuzzSeconds = schedule.firstBuzzSeconds,
            buzzIntervalSeconds = schedule.intervalSeconds,
            agitationLabel = schedule.label
        )
    }

    /**
     * Shows the offline answer at once, then replaces it if the online one arrives with a time.
     * Runs here rather than in the screen, so leaving the tab does not cancel it.
     * A newer lookup makes any older one that is still waiting irrelevant.
     */
    fun lookup(key: List<Any>, offline: () -> AiFallbackResult, online: (suspend () -> AiFallbackResult?)?) {
        val number = ++lookupNumber
        aiKey = key
        aiError = null
        latestAiResult = offline()
        aiLoading = online != null && scope != null
        onChanged()
        if (online == null) return
        scope?.launch {
            val answer = try {
                withContext(io) { online() }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
            if (number != lookupNumber) return@launch
            if (answer != null && answer.found) {
                latestAiResult = answer
            } else {
                aiError = "Gemini did not return a time. Showing the offline answer."
            }
            aiLoading = false
            onChanged()
        }
    }
}
