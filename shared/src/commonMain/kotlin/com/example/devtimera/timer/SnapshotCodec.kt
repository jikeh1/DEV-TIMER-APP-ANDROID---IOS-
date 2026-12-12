package com.example.devtimera.timer

import com.example.devtimera.AgitationSchedule
import com.example.devtimera.TimerSnapshot
import com.example.devtimera.domain.AiFallbackResult
import com.example.devtimera.domain.TemperatureUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

private const val SNAPSHOT_VERSION = 1

private val snapshotJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

@Serializable
private data class TimerSnapshotDto(
    val remainingMs: Long,
    val endsAtEpochMs: Long? = null
)

@Serializable
private data class BwSpecDto(
    val key: List<JsonElement>,
    val title: String,
    val subtitle: String,
    val agitation: String,
    val durationSeconds: Int,
    val firstBuzzSeconds: Int,
    val intervalSeconds: Int,
    val scheduleLabel: String
)

@Serializable
private data class AiFallbackResultDto(
    val found: Boolean,
    val developmentMinutes: Double,
    val temperatureC: Double,
    val dilution: String,
    val notes: String,
    val confidence: String,
    val sourceUrl: String,
    val engine: String = "Gemini"
)

@Serializable
private data class BwSnapshotDto(
    val v: Int = SNAPSHOT_VERSION,
    val timer: TimerSnapshotDto,
    val film: String,
    val developer: String,
    val dilution: String,
    val unit: String,
    val temperature: Float,
    val stops: Int,
    val isRotary: Boolean,
    val timerKey: List<JsonElement>? = null,
    val spec: BwSpecDto,
    val aiKey: List<JsonElement>? = null,
    val latestAiResult: AiFallbackResultDto? = null
)

@Serializable
private data class C41SnapshotDto(
    val v: Int = SNAPSHOT_VERSION,
    val timer: TimerSnapshotDto,
    val stageIndex: Int,
    val presetIndex: Int,
    val stops: Int,
    val developerDone: Boolean
)

private fun encodeKey(key: List<Any>): List<JsonElement> = key.map { value ->
    when (value) {
        is Boolean -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        else -> JsonPrimitive(value.toString())
    }
}

private fun decodeKey(elements: List<JsonElement>): List<Any> = elements.map { element ->
    val primitive = element as? JsonPrimitive ?: return@map element.toString()
    if (primitive.isString) {
        primitive.content
    } else {
        primitive.booleanOrNull
            ?: primitive.intOrNull
            ?: primitive.longOrNull
            ?: primitive.doubleOrNull
            ?: primitive.content
    }
}

fun encodeBwSnapshotJson(snapshot: BwSnapshot): String {
    val dto = BwSnapshotDto(
        timer = TimerSnapshotDto(snapshot.timer.remainingMs, snapshot.timer.endsAtEpochMs),
        film = snapshot.film,
        developer = snapshot.developer,
        dilution = snapshot.dilution,
        unit = snapshot.unit.name,
        temperature = snapshot.temperature,
        stops = snapshot.stops,
        isRotary = snapshot.isRotary,
        timerKey = snapshot.timerKey?.let(::encodeKey),
        spec = BwSpecDto(
            key = encodeKey(snapshot.spec.key),
            title = snapshot.spec.title,
            subtitle = snapshot.spec.subtitle,
            agitation = snapshot.spec.agitation,
            durationSeconds = snapshot.spec.durationSeconds,
            firstBuzzSeconds = snapshot.spec.datasheetSchedule.firstBuzzSeconds,
            intervalSeconds = snapshot.spec.datasheetSchedule.intervalSeconds,
            scheduleLabel = snapshot.spec.datasheetSchedule.label
        ),
        aiKey = snapshot.aiKey?.let(::encodeKey),
        latestAiResult = snapshot.latestAiResult?.let {
            AiFallbackResultDto(
                found = it.found,
                developmentMinutes = it.developmentMinutes,
                temperatureC = it.temperatureC,
                dilution = it.dilution,
                notes = it.notes,
                confidence = it.confidence,
                sourceUrl = it.sourceUrl,
                engine = it.engine
            )
        }
    )
    return snapshotJson.encodeToString(dto)
}

fun decodeBwSnapshotJson(raw: String): BwSnapshot? = runCatching {
    val dto = snapshotJson.decodeFromString<BwSnapshotDto>(raw)
    if (dto.v != SNAPSHOT_VERSION) return null
    BwSnapshot(
        timer = TimerSnapshot(dto.timer.remainingMs, dto.timer.endsAtEpochMs),
        film = dto.film,
        developer = dto.developer,
        dilution = dto.dilution,
        unit = TemperatureUnit.valueOf(dto.unit),
        temperature = dto.temperature,
        stops = dto.stops,
        isRotary = dto.isRotary,
        timerKey = dto.timerKey?.let(::decodeKey),
        spec = BwTimerSpec(
            key = decodeKey(dto.spec.key),
            title = dto.spec.title,
            subtitle = dto.spec.subtitle,
            agitation = dto.spec.agitation,
            durationSeconds = dto.spec.durationSeconds,
            datasheetSchedule = AgitationSchedule(
                dto.spec.firstBuzzSeconds,
                dto.spec.intervalSeconds,
                dto.spec.scheduleLabel
            )
        ),
        aiKey = dto.aiKey?.let(::decodeKey),
        latestAiResult = dto.latestAiResult?.let {
            AiFallbackResult(
                found = it.found,
                developmentMinutes = it.developmentMinutes,
                temperatureC = it.temperatureC,
                dilution = it.dilution,
                notes = it.notes,
                confidence = it.confidence,
                sourceUrl = it.sourceUrl,
                engine = it.engine
            )
        }
    )
}.getOrNull()

fun encodeC41SnapshotJson(snapshot: C41Snapshot): String {
    val dto = C41SnapshotDto(
        timer = TimerSnapshotDto(snapshot.timer.remainingMs, snapshot.timer.endsAtEpochMs),
        stageIndex = snapshot.stageIndex,
        presetIndex = snapshot.presetIndex,
        stops = snapshot.stops,
        developerDone = snapshot.developerDone
    )
    return snapshotJson.encodeToString(dto)
}

fun decodeC41SnapshotJson(raw: String): C41Snapshot? = runCatching {
    val dto = snapshotJson.decodeFromString<C41SnapshotDto>(raw)
    if (dto.v != SNAPSHOT_VERSION) return null
    C41Snapshot(
        timer = TimerSnapshot(dto.timer.remainingMs, dto.timer.endsAtEpochMs),
        stageIndex = dto.stageIndex,
        presetIndex = dto.presetIndex,
        stops = dto.stops,
        developerDone = dto.developerDone
    )
}.getOrNull()
