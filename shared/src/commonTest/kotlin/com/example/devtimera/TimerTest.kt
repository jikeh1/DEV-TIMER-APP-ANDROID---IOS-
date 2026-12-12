package com.example.devtimera

import com.example.devtimera.domain.AiFallbackResult
import com.example.devtimera.domain.C41Stage
import com.example.devtimera.domain.ChartEntry
import com.example.devtimera.timer.BwSession
import com.example.devtimera.timer.C41Session
import com.example.devtimera.timer.RollStore
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable

class TimerTest {
    private var now = 1_000L

    private class FakeAlarm : TimerAlarm {
        var pendingDelayMs: Long? = null
        var cancelled = 0
        override fun schedule(delayMs: Long, message: String) {
            pendingDelayMs = delayMs
        }
        override fun cancel() {
            pendingDelayMs = null
            cancelled++
        }
    }

    private class FakeStore(override var rolls: Int = 0, override var maxRolls: Int = 24) : RollStore

    private val alarm = FakeAlarm()
    private val store = FakeStore()
    private val testEntry = ChartEntry("Kodak Tri-X 400", "Kodak D-76", "Stock", 6.75)

    private fun c41() = C41Session(store, alarm, { now }, null)
    private fun bw(
        scope: CoroutineScope? = null,
        io: CoroutineDispatcher = Dispatchers.Unconfined
    ) = BwSession(alarm, { now }, scope, io, initialEntry = testEntry)

    private fun C41Session.runStage() {
        toggleTimer()
        now += timer.remainingSeconds * 1000L
        timer.tick()
    }

    @Test
    fun timeComesFromTheClockNotFromCountingTicks() {
        val timer = TimerController(alarm, { now }, null)
        timer.load(60)
        timer.start("done")
        now += 45_000
        timer.tick()
        assertEquals(15, timer.remainingSeconds)
    }

    @Test
    fun pauseKeepsTheRestAndCancelsTheAlarm() {
        val timer = TimerController(alarm, { now }, null)
        timer.load(60)
        timer.start("done")
        now += 20_000
        timer.pause()
        now += 500_000
        assertEquals(40, timer.remainingSeconds)
        assertEquals(null, alarm.pendingDelayMs)
        timer.start("done")
        assertEquals(40_000L, alarm.pendingDelayMs)
    }

    @Test
    fun finishingDoesNotCancelTheAlarmThatIsAboutToRing() {
        val session = c41()
        session.runStage()
        assertEquals(C41Stage.BLIX, session.stage)
        assertEquals(0, alarm.cancelled)
        assertFalse(session.timer.running)
    }

    @Test
    fun developerThenBlixCountsOneRoll() {
        val session = c41()
        session.runStage()
        session.runStage()
        assertEquals(1, store.rolls)
        assertTrue(session.blixNotice!!.rollCounted)
        assertEquals(C41Stage.WASH, session.stage)
    }

    @Test
    fun blixAloneCountsNoRoll() {
        val session = c41()
        session.selectStage(1)
        session.runStage()
        assertEquals(0, store.rolls)
        assertFalse(session.blixNotice!!.rollCounted)
    }

    @Test
    fun reopeningTheScreenKeepsAPausedTime() {
        val session = c41()
        session.toggleTimer()
        now += 30_000
        session.toggleTimer()
        val paused = session.timer.remainingSeconds
        session.syncTimer()
        assertEquals(paused, session.timer.remainingSeconds)
        session.stops = 1
        session.syncTimer()
        assertEquals(session.stageSeconds, session.timer.remainingSeconds)
    }

    @Test
    fun blackAndWhiteStartReloadsOnlyWhenSettingsChanged() {
        val session = bw()
        session.toggleTimer(listOf("a"), 600)
        now += 100_000
        session.toggleTimer(listOf("a"), 600)
        session.toggleTimer(listOf("a"), 600)
        assertEquals(500, session.timer.remainingSeconds)
        session.toggleTimer(listOf("a"), 600)
        session.toggleTimer(listOf("b"), 300)
        assertEquals(300, session.timer.remainingSeconds)
    }

    @Test
    fun restoredRunningTimerKeepsItsEndTime() {
        val first = c41()
        first.toggleTimer()
        val saved = first.snapshot(nowEpochMs = 5_000_000)
        now = 50 // a new process, so the monotonic clock may have restarted
        val second = c41()
        second.restore(saved, nowEpochMs = 5_060_000)
        assertTrue(second.timer.running)
        assertEquals(first.developerSeconds - 60, second.timer.remainingSeconds)
        assertEquals((first.developerSeconds - 60) * 1000L, alarm.pendingDelayMs)
    }

    @Test
    fun developerThatEndedWhileClosedStillCountsTheRoll() {
        val first = c41()
        first.toggleTimer()
        val saved = first.snapshot(5_000_000)
        val second = c41()
        second.restore(saved, 9_000_000)
        assertEquals(C41Stage.BLIX, second.stage)
        second.runStage()
        assertEquals(1, store.rolls)
    }

    @Test
    fun blixThatEndedWhileClosedCountsOneRoll() {
        val first = c41()
        first.runStage()
        first.toggleTimer()
        val saved = first.snapshot(5_000_000)
        val second = c41()
        second.restore(saved, 9_000_000)
        assertEquals(1, store.rolls)
        assertEquals(C41Stage.WASH, second.stage)
    }

    @Test
    fun settingTheWallClockBackAddsNoTime() {
        val timer = TimerController(alarm, { now }, null)
        timer.load(60)
        timer.start("done")
        val saved = timer.snapshot(5_000_000)
        timer.restore(saved, 1_000_000, "done")
        assertEquals(60, timer.remainingSeconds)
    }

    @Test
    fun restoredPausedBlackAndWhiteTimerResumes() {
        val first = bw()
        first.toggleTimer(listOf("a"), 600)
        now += 100_000
        first.toggleTimer(listOf("a"), 600)
        val second = bw()
        second.restore(first.snapshot(5_000_000), 9_000_000)
        assertFalse(second.timer.running)
        second.toggleTimer(listOf("a"), 600)
        assertEquals(500, second.timer.remainingSeconds)
    }

    /** Holds background work until the test runs it, like a slow network. */
    private class HeldDispatcher : CoroutineDispatcher() {
        val waiting = mutableListOf<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            waiting.add(block)
        }
    }

    private val network = HeldDispatcher()
    private fun onlineSession() = bw(CoroutineScope(Dispatchers.Unconfined), network)

    private fun answer(minutes: Double) =
        AiFallbackResult(true, minutes, 20.0, "1:1", "", "medium", "")

    @Test
    fun offlineAnswerShowsBeforeTheOnlineOne() {
        val session = onlineSession()
        session.lookup(listOf("a"), { answer(8.0) }, { answer(9.0) })
        assertEquals(8.0, session.latestAiResult!!.developmentMinutes, 0.0)
        assertTrue(session.aiLoading)
        network.waiting.removeAt(0).run()
        assertEquals(9.0, session.latestAiResult!!.developmentMinutes, 0.0)
        assertFalse(session.aiLoading)
    }

    @Test
    fun failedOnlineLookupKeepsTheOfflineAnswer() {
        val session = onlineSession()
        session.lookup(listOf("a"), { answer(8.0) }, { null })
        network.waiting.removeAt(0).run()
        assertEquals(8.0, session.latestAiResult!!.developmentMinutes, 0.0)
        assertTrue(session.aiError != null)
    }

    @Test
    fun lateAnswerFromAnOlderLookupIsIgnored() {
        val session = onlineSession()
        session.lookup(listOf("a"), { answer(8.0) }, { answer(9.0) })
        session.lookup(listOf("b"), { answer(5.0) }, null)
        network.waiting.removeAt(0).run()
        assertEquals(5.0, session.latestAiResult!!.developmentMinutes, 0.0)
        assertFalse(session.aiLoading)
    }
}
