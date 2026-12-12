package com.example.devtimera

import com.example.devtimera.domain.AiFallbackResult
import com.example.devtimera.domain.TemperatureUnit
import com.example.devtimera.timer.BwSnapshot
import com.example.devtimera.timer.BwTimerSpec
import com.example.devtimera.timer.C41Snapshot
import com.example.devtimera.timer.decodeBwSnapshotJson
import com.example.devtimera.timer.decodeC41SnapshotJson
import com.example.devtimera.timer.encodeBwSnapshotJson
import com.example.devtimera.timer.encodeC41SnapshotJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SnapshotCodecTest {
    @Test
    fun bwSnapshotRoundTripsWithTypedKeysAndAiResult() {
        val key = listOf<Any>("Kodak Tri-X 400", "Kodak D-76", "1:1", 200, 1, false)
        val original = BwSnapshot(
            timer = TimerSnapshot(remainingMs = 123_456L, endsAtEpochMs = 9_999_000L),
            film = "Kodak Tri-X 400",
            developer = "Kodak D-76",
            dilution = "1:1",
            unit = TemperatureUnit.FAHRENHEIT,
            temperature = 68f,
            stops = 1,
            isRotary = false,
            timerKey = key,
            spec = BwTimerSpec(
                key = key,
                title = "Kodak Tri-X 400",
                subtitle = "Kodak D-76 (1:1) • 68 °F",
                agitation = "Kodak scheme",
                durationSeconds = 585,
                datasheetSchedule = AgitationSchedule(60, 30, "Kodak Datasheet")
            ),
            aiKey = key,
            latestAiResult = AiFallbackResult(
                found = true,
                developmentMinutes = 9.75,
                temperatureC = 20.0,
                dilution = "1:1",
                notes = "Chart match",
                confidence = "high",
                sourceUrl = "https://example.com"
            )
        )
        val decoded = decodeBwSnapshotJson(encodeBwSnapshotJson(original))
        assertNotNull(decoded)
        assertEquals(original, decoded)
        assertNull(decodeBwSnapshotJson("not json"))
    }

    @Test
    fun c41SnapshotRoundTrips() {
        val original = C41Snapshot(
            timer = TimerSnapshot(remainingMs = 45_000L, endsAtEpochMs = null),
            stageIndex = 1,
            presetIndex = 2,
            stops = -1,
            developerDone = true
        )
        val decoded = decodeC41SnapshotJson(encodeC41SnapshotJson(original))
        assertEquals(original, decoded)
        assertNull(decodeC41SnapshotJson("""{"v":99}"""))
    }
}
