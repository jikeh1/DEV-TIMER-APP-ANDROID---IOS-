package com.example.devtimera.timer

import android.content.Context
import com.example.devtimera.AgitationSchedule
import com.example.devtimera.TimerSnapshot
import com.example.devtimera.domain.AiFallbackResult
import com.example.devtimera.domain.TemperatureUnit
import org.json.JSONArray
import org.json.JSONObject

/** Minimal string persistence abstraction so [SessionPersistence] can be unit-tested without Android. */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
}

private class PrefsKeyValueStore(context: Context) : KeyValueStore {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String) = prefs.edit().putString(key, value).apply()

    private companion object {
        const val FILE = "devtimer_session_prefs"
    }
}

/**
 * Saves and loads the timer sessions so they survive the app process being killed.
 * Android-only: on iOS the same [BwSnapshot] / [C41Snapshot] go to `UserDefaults` instead.
 * Anything unreadable loads as null, so bad saved data can never stop the app from starting.
 */
class SessionPersistence(private val store: KeyValueStore) {
    constructor(context: Context) : this(PrefsKeyValueStore(context))

    fun saveBw(snapshot: BwSnapshot) = store.putString(BW_KEY, encodeBw(snapshot))
    fun saveC41(snapshot: C41Snapshot) = store.putString(C41_KEY, encodeC41(snapshot))

    fun loadBw(): BwSnapshot? = store.getString(BW_KEY)?.let { runCatching { decodeBw(it) }.getOrNull() }
    fun loadC41(): C41Snapshot? = store.getString(C41_KEY)?.let { runCatching { decodeC41(it) }.getOrNull() }

    private companion object {
        const val BW_KEY = "bw_session"
        const val C41_KEY = "c41_session"
        const val VERSION = 1

        fun encodeTimer(t: TimerSnapshot) = JSONObject()
            .put("remainingMs", t.remainingMs)
            .put("endsAtEpochMs", t.endsAtEpochMs ?: JSONObject.NULL)

        fun decodeTimer(o: JSONObject) = TimerSnapshot(
            remainingMs = o.getLong("remainingMs").coerceAtLeast(0L),
            endsAtEpochMs = if (o.isNull("endsAtEpochMs")) null else o.getLong("endsAtEpochMs")
        )

        // Keys hold strings, ints and booleans, which JSON keeps apart, so == still matches after loading
        fun encodeKey(key: List<Any>) = JSONArray().also { array -> key.forEach { array.put(it) } }
        fun decodeKey(array: JSONArray): List<Any> = List(array.length()) { array.get(it) }

        fun encodeAiResult(r: AiFallbackResult) = JSONObject()
            .put("found", r.found)
            .put("developmentMinutes", r.developmentMinutes)
            .put("temperatureC", r.temperatureC)
            .put("dilution", r.dilution)
            .put("notes", r.notes)
            .put("confidence", r.confidence)
            .put("sourceUrl", r.sourceUrl)
            .put("engine", r.engine)

        fun decodeAiResult(o: JSONObject): AiFallbackResult? {
            val minutes = o.getDouble("developmentMinutes")
            val tempC = o.getDouble("temperatureC")
            if (!minutes.isFinite() || !tempC.isFinite()) return null
            return AiFallbackResult(
                found = o.getBoolean("found"),
                developmentMinutes = minutes,
                temperatureC = tempC,
                dilution = o.getString("dilution"),
                notes = o.getString("notes"),
                confidence = o.getString("confidence"),
                sourceUrl = o.getString("sourceUrl"),
                engine = o.optString("engine", "Gemini").ifEmpty { "Gemini" }
            )
        }

        fun encodeBw(s: BwSnapshot) = JSONObject()
            .put("v", VERSION)
            .put("timer", encodeTimer(s.timer))
            .put("film", s.film)
            .put("developer", s.developer)
            .put("dilution", s.dilution)
            .put("unit", s.unit.name)
            .put("temperature", s.temperature.toDouble())
            .put("stops", s.stops)
            .put("isRotary", s.isRotary)
            .put("timerKey", s.timerKey?.let(::encodeKey) ?: JSONObject.NULL)
            .put("aiKey", s.aiKey?.let(::encodeKey) ?: JSONObject.NULL)
            .put("latestAiResult", s.latestAiResult?.let(::encodeAiResult) ?: JSONObject.NULL)
            .put(
                "spec", JSONObject()
                    .put("key", encodeKey(s.spec.key))
                    .put("title", s.spec.title)
                    .put("subtitle", s.spec.subtitle)
                    .put("agitation", s.spec.agitation)
                    .put("durationSeconds", s.spec.durationSeconds)
                    .put("firstBuzzSeconds", s.spec.datasheetSchedule.firstBuzzSeconds)
                    .put("intervalSeconds", s.spec.datasheetSchedule.intervalSeconds)
                    .put("scheduleLabel", s.spec.datasheetSchedule.label)
            ).toString()

        fun decodeBw(text: String): BwSnapshot? {
            val o = JSONObject(text)
            if (o.getInt("v") != VERSION) return null
            val temperature = o.getDouble("temperature").toFloat()
            if (!temperature.isFinite()) return null
            val spec = o.getJSONObject("spec")
            val aiKey = o.optJSONArray("aiKey")?.let(::decodeKey)
            val latestAiResult = o.optJSONObject("latestAiResult")?.let { decodeAiResult(it) ?: return null }
            return BwSnapshot(
                timer = decodeTimer(o.getJSONObject("timer")),
                film = o.getString("film"),
                developer = o.getString("developer"),
                dilution = o.getString("dilution"),
                unit = TemperatureUnit.valueOf(o.getString("unit")),
                temperature = temperature,
                stops = o.getInt("stops"),
                isRotary = o.getBoolean("isRotary"),
                timerKey = o.optJSONArray("timerKey")?.let(::decodeKey),
                spec = BwTimerSpec(
                    key = decodeKey(spec.getJSONArray("key")),
                    title = spec.getString("title"),
                    subtitle = spec.getString("subtitle"),
                    agitation = spec.getString("agitation"),
                    durationSeconds = spec.getInt("durationSeconds").coerceAtLeast(0),
                    datasheetSchedule = AgitationSchedule(
                        spec.getInt("firstBuzzSeconds"),
                        spec.getInt("intervalSeconds"),
                        spec.getString("scheduleLabel")
                    )
                ),
                aiKey = aiKey,
                latestAiResult = latestAiResult
            )
        }

        fun encodeC41(s: C41Snapshot) = JSONObject()
            .put("v", VERSION)
            .put("timer", encodeTimer(s.timer))
            .put("stageIndex", s.stageIndex)
            .put("presetIndex", s.presetIndex)
            .put("stops", s.stops)
            .put("developerDone", s.developerDone)
            .toString()

        fun decodeC41(text: String): C41Snapshot? {
            val o = JSONObject(text)
            if (o.getInt("v") != VERSION) return null
            return C41Snapshot(
                timer = decodeTimer(o.getJSONObject("timer")),
                stageIndex = o.getInt("stageIndex"),
                presetIndex = o.getInt("presetIndex"),
                stops = o.getInt("stops"),
                developerDone = o.getBoolean("developerDone")
            )
        }
    }
}

/**
 * Coordinates saving and restoring both sessions together.
 * Suppresses intermediate saves triggered by finish callbacks during [restore], so restoring
 * one finished session never overwrites the other session before it is loaded.
 */
internal class SessionCoordinator(
    private val persistence: SessionPersistence,
    private val bw: BwSession,
    private val c41: C41Session,
    private val nowEpochMs: () -> Long = { System.currentTimeMillis() }
) {
    private var restoring = false

    fun save() {
        if (restoring) return
        val now = nowEpochMs()
        persistence.saveBw(bw.snapshot(now))
        persistence.saveC41(c41.snapshot(now))
    }

    fun restore() {
        val now = nowEpochMs()
        val bwSaved = persistence.loadBw()
        val c41Saved = persistence.loadC41()
        restoring = true
        try {
            bwSaved?.let { bw.restore(it, now) }
            c41Saved?.let { c41.restore(it, now) }
        } finally {
            restoring = false
        }
        save()
    }
}
