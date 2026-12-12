package com.example.devtimera

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.devtimera.timer.BwSession
import com.example.devtimera.timer.C41Session
import com.example.devtimera.timer.RollStore
import com.example.devtimera.timer.SessionCoordinator
import com.example.devtimera.timer.SessionPersistence
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.MainScope
import java.util.concurrent.atomic.AtomicLong

data class WatchAgitationConfig(
    val preset: AgitationBuzzPreset = AgitationBuzzPreset.DATASHEET_AUTO,
    val customFirstSeconds: Int = 60,
    val customIntervalSeconds: Int = 60
)

/** One instance of each session for the life of the app process, plus Wear OS bridge state. */
object AppSessions {
    lateinit var bw: BwSession
        private set
    lateinit var c41: C41Session
        private set

    var wearStatus by mutableStateOf<String?>(null)
    var watchConnected by mutableStateOf(false)
        private set
    var showWatchControls by mutableStateOf(true)
        private set
    var agitationBuzzEnabled by mutableStateOf(true)
        private set
    var bwAgitationConfig by mutableStateOf(WatchAgitationConfig(AgitationBuzzPreset.DATASHEET_AUTO, 60, 60))
        private set
    var c41AgitationConfig by mutableStateOf(WatchAgitationConfig(AgitationBuzzPreset.DATASHEET_AUTO, 30, 30))
        private set

    private lateinit var appContext: Context
    private lateinit var coordinator: SessionCoordinator
    private val sequence = AtomicLong(System.currentTimeMillis())
    private var wearSyncArmed = false
    private var lastSyncedMode: TimerMode = TimerMode.BW

    fun init(context: Context) {
        if (::bw.isInitialized) return
        val app = context.applicationContext
        appContext = app
        val prefs = app.getSharedPreferences("devtimer_prefs", Context.MODE_PRIVATE)
        showWatchControls = prefs.getBoolean("show_watch_controls", true)
        agitationBuzzEnabled = prefs.getBoolean("watch_agitation_buzz_enabled", true)
        bwAgitationConfig = loadConfig(prefs, TimerMode.BW, defaultFirst = 60, defaultInterval = 60)
        c41AgitationConfig = loadConfig(prefs, TimerMode.C41, defaultFirst = 30, defaultInterval = 30)

        val scope = MainScope()
        val clock = { SystemClock.elapsedRealtime() }
        bw = BwSession(AndroidTimerAlarm(app, 1), clock, scope) { mode, source ->
            saveSessions()
            if (wearSyncArmed || bw.timer.running || source == "watch_ack") {
                pushToWatch(mode, openWatch = false, source = source)
            }
        }
        c41 = C41Session(PrefsRollStore(app), AndroidTimerAlarm(app, 2), clock, scope) { mode, source ->
            saveSessions()
            if (wearSyncArmed || c41.timer.running || source == "watch_ack") {
                pushToWatch(mode, openWatch = false, source = source)
            }
        }
        coordinator = SessionCoordinator(SessionPersistence(app), bw, c41)
        coordinator.restore()
        refreshWatchConnection()
    }

    /** Saves both sessions. Called on every timer change and when the app leaves the screen. */
    fun saveSessions() {
        if (!::coordinator.isInitialized) return
        coordinator.save()
    }

    private fun loadConfig(
        prefs: android.content.SharedPreferences,
        mode: TimerMode,
        defaultFirst: Int,
        defaultInterval: Int
    ): WatchAgitationConfig {
        val prefix = "watch_${mode.name.lowercase()}"
        val presetName = prefs.getString("${prefix}_preset", AgitationBuzzPreset.DATASHEET_AUTO.name)
        val preset = runCatching { AgitationBuzzPreset.valueOf(presetName ?: "") }
            .getOrDefault(AgitationBuzzPreset.DATASHEET_AUTO)
        val first = prefs.getInt("${prefix}_first", defaultFirst).coerceIn(0, 300)
        val interval = prefs.getInt("${prefix}_interval", defaultInterval).coerceIn(0, 300)
        return WatchAgitationConfig(preset, first, interval)
    }

    private fun saveConfig(mode: TimerMode, config: WatchAgitationConfig) {
        if (!::appContext.isInitialized) return
        val prefix = "watch_${mode.name.lowercase()}"
        appContext.getSharedPreferences("devtimer_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("${prefix}_preset", config.preset.name)
            .putInt("${prefix}_first", config.customFirstSeconds)
            .putInt("${prefix}_interval", config.customIntervalSeconds)
            .apply()
    }

    fun configFor(mode: TimerMode): WatchAgitationConfig =
        if (mode == TimerMode.BW) bwAgitationConfig else c41AgitationConfig

    fun datasheetScheduleFor(mode: TimerMode): AgitationSchedule = when (mode) {
        TimerMode.BW -> bw.activeSpec.datasheetSchedule
        TimerMode.C41 -> c41.stage.datasheetAgitationSchedule()
    }

    fun resolvedScheduleFor(mode: TimerMode): AgitationSchedule {
        val cfg = configFor(mode)
        return when (cfg.preset) {
            AgitationBuzzPreset.DATASHEET_AUTO -> datasheetScheduleFor(mode)
            AgitationBuzzPreset.CUSTOM -> AgitationSchedule(
                firstBuzzSeconds = cfg.customFirstSeconds,
                intervalSeconds = cfg.customIntervalSeconds,
                label = "Custom"
            )
            else -> AgitationSchedule(
                firstBuzzSeconds = cfg.preset.defaultFirstSeconds,
                intervalSeconds = cfg.preset.defaultIntervalSeconds,
                label = cfg.preset.title
            )
        }
    }

    private fun updateConfig(mode: TimerMode, next: WatchAgitationConfig) {
        if (mode == TimerMode.BW) bwAgitationConfig = next else c41AgitationConfig = next
        saveConfig(mode, next)
        if (wearSyncArmed && lastSyncedMode == mode) {
            pushToWatch(mode, openWatch = false, source = "phone")
        }
    }

    fun setAgitationPreset(mode: TimerMode, preset: AgitationBuzzPreset) {
        val current = resolvedScheduleFor(mode)
        val next = when (preset) {
            AgitationBuzzPreset.CUSTOM -> WatchAgitationConfig(
                preset = preset,
                customFirstSeconds = current.firstBuzzSeconds,
                customIntervalSeconds = current.intervalSeconds
            )
            AgitationBuzzPreset.DATASHEET_AUTO -> {
                val ds = datasheetScheduleFor(mode)
                WatchAgitationConfig(preset, ds.firstBuzzSeconds, ds.intervalSeconds)
            }
            else -> WatchAgitationConfig(preset, preset.defaultFirstSeconds, preset.defaultIntervalSeconds)
        }
        updateConfig(mode, next)
    }

    fun adjustFirstBuzz(mode: TimerMode, deltaSeconds: Int) {
        val current = resolvedScheduleFor(mode)
        val nextFirst = (current.firstBuzzSeconds + deltaSeconds).coerceIn(0, 300)
        updateConfig(
            mode,
            WatchAgitationConfig(
                preset = AgitationBuzzPreset.CUSTOM,
                customFirstSeconds = nextFirst,
                customIntervalSeconds = current.intervalSeconds
            )
        )
    }

    fun adjustInterval(mode: TimerMode, deltaSeconds: Int) {
        val current = resolvedScheduleFor(mode)
        val nextInterval = (current.intervalSeconds + deltaSeconds).coerceIn(0, 300)
        updateConfig(
            mode,
            WatchAgitationConfig(
                preset = AgitationBuzzPreset.CUSTOM,
                customFirstSeconds = current.firstBuzzSeconds,
                customIntervalSeconds = nextInterval
            )
        )
    }

    fun refreshWatchConnection() {
        if (!::appContext.isInitialized) return
        Wearable.getNodeClient(appContext).connectedNodes
            .addOnSuccessListener { nodes ->
                watchConnected = nodes.isNotEmpty()
                if (!watchConnected) wearStatus = null
            }
            .addOnFailureListener {
                watchConnected = false
                wearStatus = null
            }
    }

    fun updateShowWatchControls(enabled: Boolean) {
        showWatchControls = enabled
        if (!enabled) wearStatus = null
        if (::appContext.isInitialized) {
            appContext.getSharedPreferences("devtimer_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean("show_watch_controls", enabled).apply()
        }
    }

    fun updateAgitationBuzzEnabled(enabled: Boolean) {
        agitationBuzzEnabled = enabled
        if (::appContext.isInitialized) {
            appContext.getSharedPreferences("devtimer_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean("watch_agitation_buzz_enabled", enabled).apply()
            if (wearSyncArmed) {
                pushToWatch(lastSyncedMode, openWatch = false, source = "phone")
            }
        }
    }

    fun sendToWatch(mode: TimerMode, openWatch: Boolean = true) {
        wearSyncArmed = true
        pushToWatch(mode, openWatch = openWatch, source = "phone")
    }

    fun handleWatchCommand(command: TimerSyncCommand) {
        wearSyncArmed = true
        lastSyncedMode = command.mode
        when (command.mode) {
            TimerMode.BW -> bw.applyRemoteCommand(command.action)
            TimerMode.C41 -> c41.applyRemoteCommand(command.action)
        }
    }

    private fun pushToWatch(mode: TimerMode, openWatch: Boolean, source: String) {
        if (!::appContext.isInitialized) return
        if (source == "phone" && !openWatch && mode != lastSyncedMode && !bw.timer.running && !c41.timer.running) {
            return
        }
        wearSyncArmed = true
        lastSyncedMode = mode
        val now = System.currentTimeMillis()
        val seq = sequence.incrementAndGet()
        val schedule = resolvedScheduleFor(mode)
        val payload = when (mode) {
            TimerMode.BW -> bw.toSyncPayload(seq, now, source, agitationBuzzEnabled, schedule)
            TimerMode.C41 -> c41.toSyncPayload(seq, now, source, agitationBuzzEnabled, schedule)
        }
        val putReq = PutDataMapRequest.create(WearSyncPaths.STATE_PATH).apply {
            dataMap.putString(WearSyncPaths.STATE_KEY, payload.encode())
            setUrgent()
        }.asPutDataRequest()

        Wearable.getDataClient(appContext).putDataItem(putReq)

        Wearable.getNodeClient(appContext).connectedNodes
            .addOnSuccessListener { nodes ->
                watchConnected = nodes.isNotEmpty()
                if (!openWatch) return@addOnSuccessListener
                if (nodes.isEmpty()) {
                    wearStatus = "No Wear OS watch connected"
                } else {
                    val msg = ByteArray(0)
                    nodes.forEach { node ->
                        Wearable.getMessageClient(appContext).sendMessage(node.id, WearSyncPaths.OPEN_PATH, msg)
                    }
                    wearStatus = "Sent to ${nodes.joinToString { it.displayName }}"
                }
            }
            .addOnFailureListener { error ->
                watchConnected = false
                if (openWatch) {
                    wearStatus = "Watch sync unavailable: ${error.message ?: "Bluetooth disconnected"}"
                }
            }
    }
}

private class PrefsRollStore(context: Context) : RollStore {
    private val prefs = context.getSharedPreferences("devtimer_c41_prefs", Context.MODE_PRIVATE)
    override var rolls: Int
        get() = prefs.getInt("rolls_processed", 0)
        set(value) = prefs.edit().putInt("rolls_processed", value).apply()
    override var maxRolls: Int
        get() = prefs.getInt("max_rolls", 24)
        set(value) = prefs.edit().putInt("max_rolls", value).apply()
}

/** Receives Start / Pause / Reset commands triggered from the Wear OS watch. */
class PhoneWearListenerService : WearableListenerService() {
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        AppSessions.init(this)
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path != WearSyncPaths.CMD_PATH) return
        val command = TimerSyncCommand.decode(messageEvent.data.decodeToString()) ?: return
        mainHandler.post {
            AppSessions.handleWatchCommand(command)
        }
    }
}
