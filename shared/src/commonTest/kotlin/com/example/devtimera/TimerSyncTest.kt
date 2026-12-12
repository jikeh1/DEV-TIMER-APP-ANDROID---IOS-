package com.example.devtimera

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TimerSyncTest {
    @Test
    fun payloadRoundTripsUnicodeAndAgitationSchedule() {
        val original = TimerSyncPayload(
            mode = TimerMode.BW,
            title = "Kodak Tri-X 400",
            subtitle = "Kodak D-76 (1:1) • 20 °C",
            agitation = "First 30s continuous,\nthen 2 inversions / 30s",
            durationSeconds = 585,
            remainingMs = 420_500L,
            running = true,
            sentAtEpochMs = 1_700_000_000_000L,
            sequence = 42L,
            source = "phone",
            agitationBuzzEnabled = true,
            firstBuzzSeconds = 60,
            buzzIntervalSeconds = 60,
            agitationLabel = "B&W Top of Minute"
        )
        val decoded = TimerSyncPayload.decode(original.encode())
        assertEquals(original, decoded)
    }

    @Test
    fun adjustedRemainingAccountsForTransitDelayWhenRunning() {
        val payload = TimerSyncPayload(
            mode = TimerMode.C41,
            title = "Color Developer",
            subtitle = "CS41 • Roll #5",
            agitation = "4 inversions / 30s",
            durationSeconds = 227,
            remainingMs = 227_000L,
            running = true,
            sentAtEpochMs = 10_000L,
            sequence = 1L
        )
        assertEquals(225_500L, payload.adjustedRemainingMs(11_500L))

        val paused = payload.copy(running = false)
        assertEquals(227_000L, paused.adjustedRemainingMs(25_000L))
    }

    @Test
    fun commandRoundTripsAndRejectsGarbage() {
        val cmd = TimerSyncCommand(SyncAction.START, TimerMode.C41, 7L, 50_000L)
        val decoded = TimerSyncCommand.decode(cmd.encode())
        assertNotNull(decoded)
        assertEquals(cmd, decoded)
        assertNull(TimerSyncCommand.decode("broken"))
        assertNull(TimerSyncPayload.decode(""))
    }

    @Test
    fun bwTopOfMinuteSkipsFirst30sAndBuzzesAtMinuteMarks() {
        val tracker = AgitationVibrationTracker()
        val duration = 300
        tracker.configure(firstBuzzSeconds = 60, intervalSeconds = 60, durationSeconds = duration, remainingSeconds = duration)

        // No vibration during initial 30s agitation or at 30s
        assertFalse(tracker.shouldBuzz(duration, duration - 15))
        assertFalse(tracker.shouldBuzz(duration, duration - 30))
        assertFalse(tracker.shouldBuzz(duration, duration - 59))

        // Buzz once at top of minute 1 (elapsed 60s)
        assertTrue(tracker.shouldBuzz(duration, duration - 60))
        assertFalse(tracker.shouldBuzz(duration, duration - 61))

        // Buzz at minute 2 (120s), skip finish window
        assertTrue(tracker.shouldBuzz(duration, duration - 120))
        assertFalse(tracker.shouldBuzz(duration, 2))
        assertFalse(tracker.shouldBuzz(duration, 0))
    }

    @Test
    fun c41ScheduleBuzzesEvery30Seconds() {
        val tracker = AgitationVibrationTracker()
        val duration = 210
        tracker.configure(firstBuzzSeconds = 30, intervalSeconds = 30, durationSeconds = duration, remainingSeconds = duration)

        assertFalse(tracker.shouldBuzz(duration, duration - 29))
        assertTrue(tracker.shouldBuzz(duration, duration - 30))
        assertFalse(tracker.shouldBuzz(duration, duration - 31))
        assertTrue(tracker.shouldBuzz(duration, duration - 60))
        assertTrue(tracker.shouldBuzz(duration, duration - 90))
        assertFalse(tracker.shouldBuzz(duration, 0))
    }

    @Test
    fun standOnceFiresOnlyAtFirstMark() {
        val tracker = AgitationVibrationTracker()
        val duration = 600
        tracker.configure(firstBuzzSeconds = 60, intervalSeconds = 0, durationSeconds = duration, remainingSeconds = duration)

        assertTrue(tracker.shouldBuzz(duration, duration - 60))
        assertFalse(tracker.shouldBuzz(duration, duration - 120))
        assertFalse(tracker.shouldBuzz(duration, duration - 180))
    }
}
