package com.example.devtimera

import com.example.devtimera.domain.AiFallbackResult
import com.example.devtimera.domain.C41Stage
import com.example.devtimera.domain.TemperatureUnit
import com.example.devtimera.timer.BwSession
import com.example.devtimera.timer.BwSnapshot
import com.example.devtimera.timer.BwTimerSpec
import com.example.devtimera.timer.C41Session
import com.example.devtimera.timer.C41Snapshot
import com.example.devtimera.timer.KeyValueStore
import com.example.devtimera.timer.RollStore
import com.example.devtimera.timer.SessionCoordinator
import com.example.devtimera.timer.SessionPersistence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionPersistenceTest {
    private class MemoryStore : KeyValueStore {
        val data = mutableMapOf<String, String>()
        override fun getString(key: String): String? = data[key]
        override fun putString(key: String, value: String) {
            data[key] = value
        }
    }

    private class FakeAlarm : TimerAlarm {
        override fun schedule(delayMs: Long, message: String) = Unit
        override fun cancel() = Unit
    }

    private class FakeRollStore(override var rolls: Int = 0, override var maxRolls: Int = 24) : RollStore

    @Test
    fun bwSnapshotRoundTripsWithAiResultAndKeys() {
        val store = MemoryStore()
        val key = listOf<Any>("Kodak Plus-X 125", "Kodak XTOL", "1:1", 203, 1, true)
        val snapshot = BwSnapshot(
            timer = TimerSnapshot(remainingMs = 123_456L, endsAtEpochMs = 9_999_000L),
            film = "Kodak Plus-X 125",
            developer = "Kodak XTOL",
            dilution = "1:1",
            unit = TemperatureUnit.FAHRENHEIT,
            temperature = 68.5f,
            stops = 1,
            isRotary = true,
            timerKey = key,
            spec = BwTimerSpec(
                key = key,
                title = "Kodak Plus-X 125",
                subtitle = "Kodak XTOL (1:1) • 68 °F",
                agitation = "Continuous rotary",
                durationSeconds = 480,
                datasheetSchedule = AgitationSchedule(0, 0, "Rotary")
            ),
            aiKey = key,
            latestAiResult = AiFallbackResult(
                found = true,
                developmentMinutes = 8.0,
                temperatureC = 20.3,
                dilution = "1:1",
                notes = "Estimated time",
                confidence = "medium",
                sourceUrl = "https://example.com",
                engine = "Offline engine"
            )
        )

        SessionPersistence(store).saveBw(snapshot)
        val loaded = SessionPersistence(store).loadBw()

        assertEquals(snapshot, loaded)
    }

    @Test
    fun c41SnapshotRoundTrips() {
        val store = MemoryStore()
        val snapshot = C41Snapshot(
            timer = TimerSnapshot(remainingMs = 210_000L, endsAtEpochMs = 5_210_000L),
            stageIndex = 1,
            presetIndex = 2,
            stops = -1,
            developerDone = true
        )

        SessionPersistence(store).saveC41(snapshot)
        val loaded = SessionPersistence(store).loadC41()

        assertEquals(snapshot, loaded)
    }

    @Test
    fun decodesLegacyV1BwJsonWithoutAiFields() {
        val store = MemoryStore()
        store.putString(
            "bw_session",
            """
            {
              "v": 1,
              "timer": {"remainingMs": 60000, "endsAtEpochMs": null},
              "film": "Kodak Tri-X 400",
              "developer": "Kodak D-76",
              "dilution": "1:1",
              "unit": "CELSIUS",
              "temperature": 20.0,
              "stops": 0,
              "isRotary": false,
              "timerKey": ["Kodak Tri-X 400", "Kodak D-76", "1:1", 200, 0, false],
              "spec": {
                "key": ["Kodak Tri-X 400", "Kodak D-76", "1:1", 200, 0, false],
                "title": "Kodak Tri-X 400",
                "subtitle": "Kodak D-76 (1:1) • 20 °C",
                "agitation": "30s initial",
                "durationSeconds": 585,
                "firstBuzzSeconds": 60,
                "intervalSeconds": 30,
                "scheduleLabel": "Kodak Datasheet"
              }
            }
            """.trimIndent()
        )

        val loaded = SessionPersistence(store).loadBw()
        assertNotNull(loaded)
        assertNull(loaded!!.aiKey)
        assertNull(loaded.latestAiResult)
        assertEquals(585, loaded.spec.durationSeconds)
    }

    @Test
    fun corruptOrWrongVersionOrNonFiniteDataReturnsNull() {
        val store = MemoryStore()
        val persistence = SessionPersistence(store)

        store.putString("bw_session", "not-json")
        store.putString("c41_session", "{\"v\":99}")
        assertNull(persistence.loadBw())
        assertNull(persistence.loadC41())

        store.putString(
            "bw_session",
            """
            {
              "v": 1,
              "timer": {"remainingMs": 60000, "endsAtEpochMs": null},
              "film": "A", "developer": "B", "dilution": "1:1",
              "unit": "CELSIUS", "temperature": 1e40, "stops": 0, "isRotary": false,
              "spec": {
                "key": ["A"], "title": "A", "subtitle": "B", "agitation": "C",
                "durationSeconds": 60, "firstBuzzSeconds": 60, "intervalSeconds": 30, "scheduleLabel": "L"
              }
            }
            """.trimIndent()
        )
        assertNull(persistence.loadBw())
    }

    @Test
    fun bwSessionRestorePreservesNonChartLookupResult() {
        val store = MemoryStore()
        val key = listOf<Any>("Kodak Plus-X 125", "Kodak XTOL", "1:1", 200, 0, false)
        val result = AiFallbackResult(true, 8.0, 20.0, "1:1", "Estimated", "low", "", "Offline engine")
        var monoClock = 1_000L

        val first = BwSession(FakeAlarm(), { monoClock }, null)
        first.selectedFilm = "Kodak Plus-X 125"
        first.selectedDeveloper = "Kodak XTOL"
        first.selectedDilution = "1:1"
        first.updateSpec(BwTimerSpec(key, "Kodak Plus-X 125", "Kodak XTOL (1:1) • 20 °C", "Std", 480))
        first.lookup(key, { result }, null)
        first.toggleTimer(key, 480)
        SessionPersistence(store).saveBw(first.snapshot(nowEpochMs = 5_000_000L))

        monoClock = 100L
        val second = BwSession(FakeAlarm(), { monoClock }, null)
        second.restore(SessionPersistence(store).loadBw()!!, nowEpochMs = 5_060_000L)

        assertEquals(key, second.aiKey)
        assertEquals(result, second.latestAiResult)
        assertEquals(key, second.timerKey)
        assertEquals(480, second.activeSpec.durationSeconds)
        assertTrue(second.timer.running)
        assertEquals(420, second.timer.remainingSeconds)
    }

    @Test
    fun bwFinishingWhileClosedDoesNotClobberSavedC41Session() {
        val store = MemoryStore()
        val rollStore = FakeRollStore()
        val alarm = FakeAlarm()
        var epochMs = 5_000_000L
        var monoClock = 1_000L

        fun buildWiredCoordinator(): Triple<BwSession, C41Session, SessionCoordinator> {
            lateinit var coord: SessionCoordinator
            val bw = BwSession(alarm, { monoClock }, null) { _, _ -> coord.save() }
            val c41 = C41Session(rollStore, alarm, { monoClock }, null) { _, _ -> coord.save() }
            coord = SessionCoordinator(SessionPersistence(store), bw, c41) { epochMs }
            return Triple(bw, c41, coord)
        }

        val (bw1, c411, coord1) = buildWiredCoordinator()
        bw1.toggleTimer(listOf("Tri-X"), 10) // ends at 5_010_000
        c411.presetIndex = 2
        c411.stops = 1
        c411.selectStage(2) // WASH (180s), paused
        coord1.save()

        // Reopen 50s later: B&W finished while closed, C-41 should keep stage=2, preset=2, stops=1
        epochMs = 5_050_000L
        monoClock = 50L
        val (bw2, c412, coord2) = buildWiredCoordinator()
        coord2.restore()

        assertFalse(bw2.timer.running)
        assertEquals(0, bw2.timer.remainingSeconds)
        assertEquals(2, c412.stageIndex)
        assertEquals(2, c412.presetIndex)
        assertEquals(1, c412.stops)
        assertEquals(180, c412.timer.remainingSeconds)
    }

    @Test
    fun blixFinishingWhileClosedCountsRollOnceAcrossRestores() {
        val store = MemoryStore()
        val rollStore = FakeRollStore()
        val alarm = FakeAlarm()
        var epochMs = 5_000_000L
        var monoClock = 1_000L

        fun buildWiredCoordinator(): Triple<BwSession, C41Session, SessionCoordinator> {
            lateinit var coord: SessionCoordinator
            val bw = BwSession(alarm, { monoClock }, null) { _, _ -> coord.save() }
            val c41 = C41Session(rollStore, alarm, { monoClock }, null) { _, _ -> coord.save() }
            coord = SessionCoordinator(SessionPersistence(store), bw, c41) { epochMs }
            return Triple(bw, c41, coord)
        }

        val (_, c411, coord1) = buildWiredCoordinator()
        c411.toggleTimer()
        monoClock += c411.timer.remainingSeconds * 1000L
        c411.timer.tick() // developer finishes -> moves to BLIX with developerDone=true
        c411.toggleTimer() // start BLIX (480s) at 5_000_000
        coord1.save()

        epochMs = 6_000_000L
        monoClock = 100L
        val (_, c412, coord2) = buildWiredCoordinator()
        coord2.restore()

        assertEquals(1, rollStore.rolls)
        assertEquals(C41Stage.WASH, c412.stage)
        assertTrue(c412.blixNotice!!.rollCounted)

        // Another relaunch must not count the same Blix finish again
        epochMs = 6_010_000L
        val (_, c413, coord3) = buildWiredCoordinator()
        coord3.restore()

        assertEquals(1, rollStore.rolls)
        assertEquals(C41Stage.WASH, c413.stage)
    }
}
