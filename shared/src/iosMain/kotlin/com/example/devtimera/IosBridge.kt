package com.example.devtimera

import com.example.devtimera.data.queryDirectGemini
import com.example.devtimera.data.testGeminiApiKey
import com.example.devtimera.domain.AiFallbackResult
import com.example.devtimera.domain.C41Stage
import com.example.devtimera.domain.C41TempPreset
import com.example.devtimera.domain.CS41_TEMPERATURE_PRESETS
import com.example.devtimera.domain.ChartEntry
import com.example.devtimera.domain.CineStillCs41Kinetics
import com.example.devtimera.domain.DevelopmentChart
import com.example.devtimera.domain.ILFORD_ARCHIVAL_WASH_STEPS
import com.example.devtimera.domain.TemperatureUnit
import com.example.devtimera.domain.adjustedMinutes
import com.example.devtimera.domain.availableDevelopers
import com.example.devtimera.domain.availableFilms
import com.example.devtimera.domain.calculatePhotographicTime
import com.example.devtimera.domain.celsiusFrom
import com.example.devtimera.domain.datasheetAgitationSchedule
import com.example.devtimera.domain.dilutionsFor
import com.example.devtimera.domain.displayTemperature
import com.example.devtimera.domain.formatDuration
import com.example.devtimera.domain.getAgitationRegimen
import com.example.devtimera.timer.BwSession
import com.example.devtimera.timer.BwTimerSpec
import com.example.devtimera.timer.C41Session
import com.example.devtimera.timer.RollStore
import com.example.devtimera.timer.decodeBwSnapshotJson
import com.example.devtimera.timer.decodeC41SnapshotJson
import com.example.devtimera.timer.encodeBwSnapshotJson
import com.example.devtimera.timer.encodeC41SnapshotJson
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970

/**
 * Swift-friendly bridge over the shared KMP domain, chart, Gemini client, and timer sessions.
 */
object IosBridge {
    private val iosScope: CoroutineScope by lazy { MainScope() }

    fun currentEpochMs(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()

    fun createBwSession(
        alarm: TimerAlarm,
        onChanged: () -> Unit,
        onSync: () -> Unit
    ): BwSession = BwSession(
        alarm = alarm,
        clock = { currentEpochMs() },
        scope = iosScope,
        onChanged = onChanged,
        onSync = { _, _ -> onSync() }
    )

    fun createC41Session(
        store: RollStore,
        alarm: TimerAlarm,
        onChanged: () -> Unit,
        onSync: () -> Unit
    ): C41Session = C41Session(
        store = store,
        alarm = alarm,
        clock = { currentEpochMs() },
        scope = iosScope,
        onChanged = onChanged,
        onSync = { _, _ -> onSync() }
    )

    fun availableFilmOptions(): List<String> = availableFilms
    fun availableDeveloperOptions(): List<String> = availableDevelopers
    fun dilutionOptionsFor(film: String, developer: String): List<String> = dilutionsFor(film, developer)

    fun findChartEntry(film: String, developer: String, dilution: String): ChartEntry? =
        DevelopmentChart.entries.find {
            it.film == film && it.developer == developer && it.dilution == dilution
        }

    fun computeAdjustedMinutes(
        entry: ChartEntry,
        temperatureC: Double,
        stops: Int,
        isRotary: Boolean
    ): Double = adjustedMinutes(entry, temperatureC, stops, isRotary)

    fun bwSelectionKey(
        film: String,
        developer: String,
        dilution: String,
        temperatureC: Double,
        stops: Int,
        isRotary: Boolean
    ): List<Any> = listOf(film, developer, dilution, (temperatureC * 10).roundToInt(), stops, isRotary)

    fun isBwTimerForKey(session: BwSession, key: List<Any>): Boolean = session.timerKey == key
    fun isBwAskingGeminiForKey(session: BwSession, key: List<Any>): Boolean =
        session.aiLoading && session.aiKey == key

    fun bwLatestAiResultForKey(session: BwSession, key: List<Any>): AiFallbackResult? =
        session.latestAiResult.takeIf { session.aiKey == key }

    fun bwAiErrorForKey(session: BwSession, key: List<Any>): String? =
        session.aiError.takeIf { session.aiKey == key }

    fun resetBwTimer(session: BwSession, key: List<Any>, seconds: Int) {
        session.resetTimer(key, seconds, "phone")
    }

    fun toggleBwTimer(session: BwSession, key: List<Any>, seconds: Int) {
        session.toggleTimer(key, seconds, "phone")
    }

    fun resetC41Timer(session: C41Session) {
        session.resetTimer("phone")
    }

    fun toggleC41Timer(session: C41Session) {
        session.toggleTimer("phone")
    }

    fun selectC41Stage(session: C41Session, index: Int) {
        session.selectStage(index, "phone")
    }

    fun updateBwTimerSpec(
        session: BwSession,
        key: List<Any>,
        film: String,
        developer: String,
        dilution: String,
        temperatureC: Double,
        unit: TemperatureUnit,
        isRotary: Boolean,
        timerSeconds: Int
    ) {
        session.updateSpec(
            BwTimerSpec(
                key = key,
                title = film,
                subtitle = "$developer ($dilution) • ${displayTemperature(temperatureC, unit)}",
                agitation = getAgitationRegimen(developer, dilution, isRotary),
                durationSeconds = timerSeconds,
                datasheetSchedule = datasheetAgitationSchedule(developer, dilution, isRotary)
            )
        )
    }

    fun startBwLookup(
        session: BwSession,
        apiKey: String,
        key: List<Any>,
        film: String,
        developer: String,
        dilution: String,
        temperatureC: Double,
        stops: Int,
        isRotary: Boolean
    ) {
        val cleanKey = apiKey.trim()
        session.lookup(
            key = key,
            offline = { calculatePhotographicTime(film, developer, dilution, temperatureC, stops, isRotary) },
            online = if (cleanKey.isBlank()) null else {
                { queryDirectGemini(cleanKey, film, developer, dilution, temperatureC, stops, isRotary) }
            }
        )
    }

    fun verifyGeminiKeyAsync(
        apiKey: String,
        onResult: (Boolean, String) -> Unit
    ) {
        iosScope.launch {
            val result = testGeminiApiKey(apiKey)
            onResult(result.first, result.second)
        }
    }

    fun c41TemperaturePresets(): List<C41TempPreset> = CS41_TEMPERATURE_PRESETS
    fun c41Stages(session: C41Session): List<C41Stage> = session.stages
    fun archivalWashSteps(): List<String> = ILFORD_ARCHIVAL_WASH_STEPS

    fun formatDurationText(minutes: Double): String = formatDuration(minutes)
    fun formatSecondsText(seconds: Int): String = formatSeconds(seconds)
    fun celsiusFromValue(value: Float, unit: TemperatureUnit): Double = celsiusFrom(value, unit)
    fun displayTemperatureText(celsius: Double, unit: TemperatureUnit): String = displayTemperature(celsius, unit)
    fun agitationRegimenText(developer: String, dilution: String, isRotary: Boolean): String =
        getAgitationRegimen(developer, dilution, isRotary)

    fun c41CapacityStatus(rollsProcessed: Int, maxRolls: Int): String =
        CineStillCs41Kinetics.getCapacityStatus(rollsProcessed, maxRolls)

    fun c41BlixSeconds(rollsProcessed: Int): Int =
        CineStillCs41Kinetics.calculateBlixSeconds(rollsProcessed)

    fun c41InstructionsUrl(): String = CineStillCs41Kinetics.INSTRUCTIONS_URL
    fun c41SumilangUrl(): String = CineStillCs41Kinetics.RICHARD_SUMILANG_URL
    fun devChartSourceUrl(): String = DevelopmentChart.sourceUrl

    fun encodeBwSnapshot(session: BwSession): String =
        encodeBwSnapshotJson(session.snapshot(currentEpochMs()))

    fun restoreBwSnapshot(session: BwSession, json: String): Boolean {
        val snapshot = decodeBwSnapshotJson(json) ?: return false
        session.restore(snapshot, currentEpochMs())
        return true
    }

    fun encodeC41Snapshot(session: C41Session): String =
        encodeC41SnapshotJson(session.snapshot(currentEpochMs()))

    fun restoreC41Snapshot(session: C41Session, json: String): Boolean {
        val snapshot = decodeC41SnapshotJson(json) ?: return false
        session.restore(snapshot, currentEpochMs())
        return true
    }
}
