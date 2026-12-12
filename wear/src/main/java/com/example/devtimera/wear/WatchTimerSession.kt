package com.example.devtimera.wear

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.devtimera.AgitationSchedule
import com.example.devtimera.AgitationVibrationTracker
import com.example.devtimera.AndroidTimerAlarm
import com.example.devtimera.SyncAction
import com.example.devtimera.TimerController
import com.example.devtimera.TimerMode
import com.example.devtimera.TimerSyncCommand
import com.example.devtimera.TimerSyncPayload
import com.example.devtimera.WearSyncPaths
import com.example.devtimera.vibrateInversionCue
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.MainScope
import java.util.concurrent.atomic.AtomicLong

/**
 * Watch-side timer session.
 * Receives timer payloads from the phone via Wearable Data Layer and runs an independent
 * monotonic TimerController on the wrist with calibrated agitation vibration cues.
 */
object WatchTimerSession : DataClient.OnDataChangedListener {
    lateinit var timer: TimerController
        private set

    var activePayload by mutableStateOf<TimerSyncPayload?>(null)
        private set
    var phoneConnected by mutableStateOf(false)
        private set
    var finishedBanner by mutableStateOf(false)
        private set
    var agitationBuzzEnabled by mutableStateOf(true)
        private set
    var firstBuzzSeconds by mutableIntStateOf(60)
        private set
    var buzzIntervalSeconds by mutableIntStateOf(60)
        private set
    var agitationLabel by mutableStateOf("Auto (Datasheet)")
        private set

    private lateinit var appContext: Context
    private val mainHandler = Handler(Looper.getMainLooper())
    private val commandSeq = AtomicLong(1L)
    private val agitationTracker = AgitationVibrationTracker()
    private var lastAppliedPhoneSeq = -1L
    private var lastLocalCommandAtMs = 0L

    fun currentSchedule(): AgitationSchedule =
        AgitationSchedule(firstBuzzSeconds, buzzIntervalSeconds, agitationLabel)

    fun init(context: Context) {
        if (::timer.isInitialized) return
        appContext = context.applicationContext
        val clock = { SystemClock.elapsedRealtime() }
        timer = TimerController(
            alarm = AndroidTimerAlarm(appContext, 10),
            clock = clock,
            scope = MainScope(),
            onTick = { handleTick() },
            onFinished = { finishedBanner = true }
        )
        fetchLatestFromPhone()
    }

    fun startListening() {
        if (!::appContext.isInitialized) return
        Wearable.getDataClient(appContext).addListener(this)
        fetchLatestFromPhone()
    }

    fun stopListening() {
        if (!::appContext.isInitialized) return
        Wearable.getDataClient(appContext).removeListener(this)
    }

    fun setAgitationBuzz(enabled: Boolean) {
        agitationBuzzEnabled = enabled
        reconfigureTracker()
    }

    fun adjustFirstBuzz(deltaSeconds: Int) {
        firstBuzzSeconds = (firstBuzzSeconds + deltaSeconds).coerceIn(0, 300)
        agitationLabel = "Custom"
        reconfigureTracker()
    }

    fun adjustInterval(deltaSeconds: Int) {
        buzzIntervalSeconds = (buzzIntervalSeconds + deltaSeconds).coerceIn(0, 300)
        agitationLabel = "Custom"
        reconfigureTracker()
    }

    private fun reconfigureTracker() {
        val payload = activePayload ?: return
        agitationTracker.configure(
            firstBuzzSeconds = firstBuzzSeconds,
            intervalSeconds = buzzIntervalSeconds,
            durationSeconds = payload.durationSeconds,
            remainingSeconds = timer.remainingSeconds
        )
    }

    private fun handleTick() {
        val payload = activePayload ?: return
        if (agitationBuzzEnabled && agitationTracker.shouldBuzz(payload.durationSeconds, timer.remainingSeconds)) {
            vibrateInversionCue(appContext)
        }
    }

    fun fetchLatestFromPhone() {
        if (!::appContext.isInitialized) return
        Wearable.getNodeClient(appContext).connectedNodes
            .addOnSuccessListener { nodes -> phoneConnected = nodes.isNotEmpty() }
            .addOnFailureListener { phoneConnected = false }

        Wearable.getDataClient(appContext)
            .getDataItems(Uri.parse("wear://*${WearSyncPaths.STATE_PATH}"))
            .addOnSuccessListener { buffer ->
                try {
                    var latest: TimerSyncPayload? = null
                    for (item in buffer) {
                        val raw = DataMapItem.fromDataItem(item).dataMap.getString(WearSyncPaths.STATE_KEY) ?: continue
                        val parsed = TimerSyncPayload.decode(raw) ?: continue
                        if (latest == null || parsed.sequence > latest.sequence) {
                            latest = parsed
                        }
                    }
                    latest?.let { applyPhonePayload(it) }
                } finally {
                    buffer.release()
                }
            }
    }

    fun applyPhonePayload(incoming: TimerSyncPayload) {
        if (incoming.sequence <= lastAppliedPhoneSeq) return
        if (incoming.source == "watch_ack" &&
            SystemClock.elapsedRealtime() - lastLocalCommandAtMs < 2_500L &&
            activePayload != null
        ) {
            lastAppliedPhoneSeq = incoming.sequence
            activePayload = incoming
            return
        }
        lastAppliedPhoneSeq = incoming.sequence
        activePayload = incoming
        agitationBuzzEnabled = incoming.agitationBuzzEnabled
        firstBuzzSeconds = incoming.firstBuzzSeconds
        buzzIntervalSeconds = incoming.buzzIntervalSeconds
        agitationLabel = incoming.agitationLabel
        finishedBanner = false

        val adjustedMs = incoming.adjustedRemainingMs(System.currentTimeMillis())
        timer.applySyncSnapshot(adjustedMs, incoming.running, "${incoming.title} is finished.")
        reconfigureTracker()
    }

    fun toggleWatchTimer() {
        val payload = activePayload ?: return
        finishedBanner = false
        lastLocalCommandAtMs = SystemClock.elapsedRealtime()
        if (timer.running) {
            timer.pause()
            sendCommandToPhone(SyncAction.PAUSE, payload.mode)
        } else {
            if (timer.remainingSeconds == 0) {
                timer.load(payload.durationSeconds)
                reconfigureTracker()
            }
            timer.start("${payload.title} is finished.")
            sendCommandToPhone(SyncAction.START, payload.mode)
        }
    }

    fun resetWatchTimer() {
        val payload = activePayload ?: return
        finishedBanner = false
        lastLocalCommandAtMs = SystemClock.elapsedRealtime()
        timer.load(payload.durationSeconds)
        reconfigureTracker()
        sendCommandToPhone(SyncAction.RESET, payload.mode)
    }

    private fun sendCommandToPhone(action: SyncAction, mode: TimerMode) {
        if (!::appContext.isInitialized) return
        val cmd = TimerSyncCommand(
            action = action,
            mode = mode,
            sequence = commandSeq.incrementAndGet(),
            sentAtEpochMs = System.currentTimeMillis()
        )
        val bytes = cmd.encode().toByteArray(Charsets.UTF_8)
        Wearable.getNodeClient(appContext).connectedNodes
            .addOnSuccessListener { nodes ->
                phoneConnected = nodes.isNotEmpty()
                nodes.forEach { node ->
                    Wearable.getMessageClient(appContext).sendMessage(node.id, WearSyncPaths.CMD_PATH, bytes)
                }
            }
            .addOnFailureListener { phoneConnected = false }
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        try {
            var latest: TimerSyncPayload? = null
            for (event in dataEvents) {
                if (event.type == DataEvent.TYPE_CHANGED && event.dataItem.uri.path == WearSyncPaths.STATE_PATH) {
                    val raw = DataMapItem.fromDataItem(event.dataItem).dataMap.getString(WearSyncPaths.STATE_KEY) ?: continue
                    val parsed = TimerSyncPayload.decode(raw) ?: continue
                    if (latest == null || parsed.sequence > latest.sequence) {
                        latest = parsed
                    }
                }
            }
            latest?.let { payload ->
                mainHandler.post { applyPhonePayload(payload) }
            }
        } finally {
            dataEvents.release()
        }
    }
}

/** Receives background Data Layer pushes & "open watch timer" messages from the phone. */
class WatchWearListenerService : WearableListenerService() {
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        WatchTimerSession.init(this)
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        WatchTimerSession.onDataChanged(dataEvents)
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path == WearSyncPaths.OPEN_PATH) {
            mainHandler.post {
                WatchTimerSession.fetchLatestFromPhone()
                val launch = Intent(this, WearMainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                startActivity(launch)
            }
        }
    }
}
