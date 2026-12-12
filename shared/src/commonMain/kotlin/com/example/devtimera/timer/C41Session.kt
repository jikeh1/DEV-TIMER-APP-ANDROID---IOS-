package com.example.devtimera.timer

import androidx.compose.runtime.getValue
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
import com.example.devtimera.domain.C41Stage
import com.example.devtimera.domain.CS41_TEMPERATURE_PRESETS
import com.example.devtimera.domain.CineStillCs41Kinetics
import kotlinx.coroutines.CoroutineScope

interface RollStore {
    var rolls: Int
    var maxRolls: Int
}

/** What to tell the user after Blix finishes. */
data class BlixNotice(val rollCounted: Boolean, val rollNumber: Int)

/** The process state to save. Roll counts are already kept by [RollStore]. */
data class C41Snapshot(
    val timer: TimerSnapshot,
    val stageIndex: Int,
    val presetIndex: Int,
    val stops: Int,
    val developerDone: Boolean
)

/** The C-41 batch and process sequence. */
class C41Session(
    private val store: RollStore,
    alarm: TimerAlarm,
    clock: () -> Long,
    scope: CoroutineScope?,
    private val onChanged: () -> Unit = {},
    private val onSync: (TimerMode, String) -> Unit = { _, _ -> }
) {
    val stages = listOf(C41Stage.DEVELOPER, C41Stage.BLIX, C41Stage.WASH, C41Stage.STABILIZER)

    var rollsProcessed by mutableIntStateOf(store.rolls)
        private set
    var maxRolls by mutableIntStateOf(store.maxRolls)
        private set
    var presetIndex by mutableIntStateOf(0)
    var stops by mutableIntStateOf(0)
    var stageIndex by mutableIntStateOf(0)
        private set
    var timerOverlayVisible by mutableStateOf(false)
    var blixNotice by mutableStateOf<BlixNotice?>(null)

    private var developerDone = false

    val stage: C41Stage get() = stages[stageIndex]

    val developerSeconds: Int
        get() = CineStillCs41Kinetics.calculateDeveloperSeconds(
            CS41_TEMPERATURE_PRESETS[presetIndex].baseDeveloperSeconds, rollsProcessed, stops
        )

    val stageSeconds: Int
        get() = when (stage) {
            C41Stage.DEVELOPER -> developerSeconds
            C41Stage.BLIX -> CineStillCs41Kinetics.calculateBlixSeconds(rollsProcessed)
            C41Stage.WASH -> CineStillCs41Kinetics.calculateWashSeconds()
            C41Stage.STABILIZER -> CineStillCs41Kinetics.calculateStabilizerSeconds()
        }

    val timer = TimerController(alarm, clock, scope, onChanged = onChanged) { onStageFinished() }
    private var loadedSettings = 0 to 0

    init {
        loadedSettings = stageIndex to stageSeconds
        timer.load(stageSeconds)
    }

    fun resetTimer(syncSource: String = "phone") {
        loadedSettings = stageIndex to stageSeconds
        timer.load(stageSeconds)
        onSync(TimerMode.C41, syncSource)
    }

    /** Call when settings may have changed. Reopening the screen alone keeps a paused time. */
    fun syncTimer() {
        val settings = stageIndex to stageSeconds
        if (settings == loadedSettings) return
        loadedSettings = settings
        if (!timer.running) {
            timer.load(stageSeconds)
            onSync(TimerMode.C41, "phone")
        }
    }

    fun toggleTimer(syncSource: String = "phone") {
        if (timer.running) {
            timer.pause()
            onSync(TimerMode.C41, syncSource)
            return
        }
        if (timer.remainingSeconds == 0) {
            loadedSettings = stageIndex to stageSeconds
            timer.load(stageSeconds)
        }
        timer.start("${stage.title} is finished.")
        onSync(TimerMode.C41, syncSource)
    }

    fun selectStage(index: Int, syncSource: String = "phone") {
        if (index == stageIndex || index !in stages.indices) return
        stageIndex = index
        resetTimer(syncSource)
    }

    fun updateRolls(count: Int) {
        rollsProcessed = count.coerceAtLeast(0)
        store.rolls = rollsProcessed
        if (rollsProcessed == 0) developerDone = false
        onChanged()
    }

    fun updateMaxRolls(count: Int) {
        maxRolls = count.coerceIn(1, 50)
        store.maxRolls = maxRolls
        onChanged()
    }

    fun applyRemoteCommand(action: SyncAction) {
        when (action) {
            SyncAction.START -> {
                if (!timer.running) toggleTimer(syncSource = "watch_ack")
                else onSync(TimerMode.C41, "watch_ack")
            }
            SyncAction.PAUSE -> {
                if (timer.running) timer.pause()
                onSync(TimerMode.C41, "watch_ack")
            }
            SyncAction.RESET -> resetTimer(syncSource = "watch_ack")
        }
    }

    fun toSyncPayload(
        sequence: Long,
        nowEpochMs: Long,
        source: String = "phone",
        agitationBuzzEnabled: Boolean = true,
        schedule: AgitationSchedule = stage.datasheetAgitationSchedule()
    ): TimerSyncPayload {
        val tempLabel = CS41_TEMPERATURE_PRESETS[presetIndex].label.substringBefore(" (")
        return TimerSyncPayload(
            mode = TimerMode.C41,
            title = stage.title,
            subtitle = "CS41 • Roll #${rollsProcessed + 1} • $tempLabel",
            agitation = stage.agitationAdvice,
            durationSeconds = stageSeconds,
            remainingMs = timer.remainingMs(),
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

    fun snapshot(nowEpochMs: Long) =
        C41Snapshot(timer.snapshot(nowEpochMs), stageIndex, presetIndex, stops, developerDone)

    /** Call once, on a new session. See [TimerController.restore]. */
    fun restore(saved: C41Snapshot, nowEpochMs: Long) {
        presetIndex = saved.presetIndex.coerceIn(CS41_TEMPERATURE_PRESETS.indices)
        stops = saved.stops.coerceIn(-2, 3)
        stageIndex = saved.stageIndex.coerceIn(stages.indices)
        developerDone = saved.developerDone
        loadedSettings = stageIndex to stageSeconds
        timer.restore(saved.timer, nowEpochMs, "${stage.title} is finished.")
        onChanged()
    }

    private fun onStageFinished() {
        when (stage) {
            C41Stage.DEVELOPER -> {
                developerDone = true
                selectStage(1)
            }
            C41Stage.BLIX -> {
                // A roll counts only when it went through Developer and then Blix
                if (developerDone) updateRolls(rollsProcessed + 1)
                blixNotice = BlixNotice(developerDone, rollsProcessed)
                developerDone = false
                selectStage(2)
            }
            C41Stage.WASH -> selectStage(3)
            C41Stage.STABILIZER -> onSync(TimerMode.C41, "phone")
        }
    }
}
