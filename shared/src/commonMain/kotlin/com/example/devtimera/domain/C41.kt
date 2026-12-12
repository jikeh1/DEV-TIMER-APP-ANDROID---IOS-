package com.example.devtimera.domain

import com.example.devtimera.AgitationSchedule

import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

data class C41TempPreset(
    val fahrenheit: Int,
    val celsius: Double,
    val baseDeveloperSeconds: Int,
    val label: String
)

val CS41_TEMPERATURE_PRESETS = listOf(
    C41TempPreset(102, 39.0, 210, "102 °F / 39 °C (Recommended Standard)"),
    C41TempPreset(95, 35.0, 345, "95 °F / 35 °C (5:45 base)"),
    C41TempPreset(90, 32.0, 510, "90 °F / 32 °C (8:30 base)"),
    C41TempPreset(85, 29.5, 780, "85 °F / 29.5 °C (13:00 base)"),
    C41TempPreset(80, 27.0, 1260, "80 °F / 27 °C (21:00 base)"),
    C41TempPreset(75, 24.0, 2100, "75 °F / 24 °C (35:00 base)"),
    C41TempPreset(72, 22.0, 3000, "72 °F / 22 °C (50:00 base)")
)

enum class C41Stage(
    val title: String,
    val tempAdvice: String,
    val agitationAdvice: String
) {
    DEVELOPER(
        title = "Color Developer",
        tempAdvice = "Maintain target temperature strictly (±0.5 °F / ±0.25 °C in water bath).",
        agitationAdvice = "Initial 10–15s continuous vigorous agitation, then 4 inversions every 30 seconds."
    ),
    BLIX(
        title = "Blix (Bleach-Fix)",
        tempAdvice = "95 °F–105 °F (35 °C–40 °C). Broad temperature tolerance.",
        agitationAdvice = "First 10–15s continuous, then 4 inversions every 30s. Burp tank lid occasionally if gas pressure builds."
    ),
    WASH(
        title = "Final Wash",
        tempAdvice = "75 °F–105 °F (24 °C–40 °C).",
        agitationAdvice = "Wash with running water for 3 minutes, or fill and invert the tank 7 full times."
    ),
    STABILIZER(
        title = "Stabilizer / Final Rinse",
        tempAdvice = "Room temperature 65 °F–75 °F (18 °C–24 °C).",
        agitationAdvice = "Agitate gently for 15 seconds, then soak for 45 seconds. IMPORTANT: Do NOT wash with water after stabilizer!"
    );

    fun datasheetAgitationSchedule(): AgitationSchedule = when (this) {
        DEVELOPER -> AgitationSchedule(30, 30, "C-41 Dev (Every 30s)")
        BLIX -> AgitationSchedule(30, 30, "C-41 Blix (Every 30s)")
        WASH -> AgitationSchedule(0, 0, "Final Wash (Continuous)")
        STABILIZER -> AgitationSchedule(15, 0, "Stabilizer (15s once)")
    }
}

object CineStillCs41Kinetics {
    const val INSTRUCTIONS_URL = "https://cdn.shopify.com/s/files/1/0339/5113/files/CS41powder_Instructions_Complete.pdf?14374404616962145803"
    const val RICHARD_SUMILANG_URL = "https://www.richardsumilang.com/posts/photography/chemicals/cinestill-c41-developer-times/"

    /**
     * CineStill CS41 Developer Time Calculation:
     * Base time increases by +2% for each roll previously processed through the chemistry.
     * Time = BaseSeconds * (1.02 ^ rollsPreviouslyProcessed) * pushPullMultiplier
     */
    fun calculateDeveloperSeconds(
        baseSeconds: Int,
        rollsPreviouslyProcessed: Int,
        pushPullStops: Int = 0
    ): Int {
        val safeRolls = max(0, rollsPreviouslyProcessed)
        val exhaustionFactor = 1.02.pow(safeRolls.toDouble())
        val pushFactor = when (pushPullStops) {
            1 -> 1.30
            2 -> 1.70
            3 -> 2.00
            -1 -> 0.80
            -2 -> 0.65
            else -> 1.00
        }
        return (baseSeconds * exhaustionFactor * pushFactor).roundToInt().coerceAtLeast(10)
    }

    /**
     * Blix duration:
     * Standard is 8 minutes (480s).
     * When reusing beyond 16 rolls, CineStill recommends extending to 10 minutes (600s).
     */
    fun calculateBlixSeconds(rollsPreviouslyProcessed: Int): Int {
        return if (rollsPreviouslyProcessed >= 16) 600 else 480
    }

    fun calculateWashSeconds(): Int = 180 // 3 minutes

    fun calculateStabilizerSeconds(): Int = 60 // 1 minute

    fun getCapacityStatus(rollsProcessed: Int, maxRolls: Int): String {
        val safeMax = max(1, maxRolls)
        val ratio = rollsProcessed.toFloat() / safeMax
        val percentIncrease = ((1.02.pow(rollsProcessed.toDouble()) - 1.0) * 100.0).roundToInt()
        return when {
            rollsProcessed == 0 -> "Fresh Chemistry (Max potency, base 3:30)"
            ratio <= 0.40f -> "Fresh Batch (+${percentIncrease}% dev time)"
            ratio <= 0.70f -> "Mid-Life (+${percentIncrease}% dev time, +${rollsProcessed * 4}s)"
            ratio < 1.00f -> "Near Exhaustion (${maxRolls - rollsProcessed} rolls remaining, +${percentIncrease}% dev time)"
            rollsProcessed == maxRolls -> "Batch Rated Capacity Reached ($maxRolls rolls)"
            else -> "Exceeded Rated Capacity ($rollsProcessed / $maxRolls rolls) — Fresh kit recommended"
        }
    }
}
