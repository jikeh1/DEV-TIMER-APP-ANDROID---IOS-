package com.example.devtimera.domain

import com.example.devtimera.formatClock
import com.example.devtimera.formatFixed
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

enum class TemperatureUnit { CELSIUS, FAHRENHEIT }

// ==============================================================================
// Mathematical Compensation Engine (Ilford, RH Designs, Belinda Jiao, Rollei)
// ==============================================================================

/**
 * Standard semi-logarithmic temperature compensation curve.
 * Based on the Ilford Temperature Compensation Chart and RH Designs ProcessMaster II
 * implementation (~8.15% time adjustment per degree Celsius).
 *
 * Formula: Factor(T) = exp(-0.0815 * (T - 20.0))
 * Yields exact manufacturer multipliers:
 * 16°C: ~1.39x, 18°C: ~1.18x, 20°C: 1.00x, 22°C: ~0.85x, 24°C: ~0.72x
 */
fun temperatureCompensationFactor(temperatureC: Double): Double {
    return exp(-0.0815 * (temperatureC - 20.0))
}

/**
 * Exponential push/pull compensation formula.
 * Based on Belinda Jiao's definitive guide, Ultrafine dev charts, and Kodak Module 15:
 * Factor = 1.33^stops (+33% per stop pushed, /1.33 per stop pulled).
 */
fun pushPullFactor(pushPullStops: Int): Double {
    return 1.33.pow(pushPullStops.toDouble())
}

/**
 * Continuous rotary processor adjustment (Jobo / rotary drum).
 * Kodak XTOL J-109, Ilford, and Rollei datasheets specify a 10-15% time reduction (0.85x)
 * due to uninterrupted fluid agitation.
 */
fun rotaryAgitationFactor(isRotary: Boolean): Double {
    return if (isRotary) 0.85 else 1.0
}

/**
 * Calculate adjusted development time incorporating temperature curve,
 * push/pull multiplier, and optional rotary reduction.
 */
fun adjustedMinutes(
    entry: ChartEntry,
    temperatureC: Double,
    pushPullStops: Int,
    isRotary: Boolean = false
): Double {
    val tempFactor = temperatureCompensationFactor(temperatureC)
    val stopFactor = pushPullFactor(pushPullStops)
    val rotaryFactor = rotaryAgitationFactor(isRotary)
    return (entry.baseMinutes * tempFactor * stopFactor * rotaryFactor).coerceAtLeast(0.1)
}

fun formatDuration(minutes: Double): String {
    val seconds = (minutes * 60).roundToInt()
    return formatClock(seconds)
}

fun celsiusFrom(value: Float, unit: TemperatureUnit): Double =
    if (unit == TemperatureUnit.CELSIUS) value.toDouble() else (value - 32f) / 1.8

fun displayTemperature(celsius: Double, unit: TemperatureUnit): String =
    if (unit == TemperatureUnit.CELSIUS) "${formatFixed(celsius, 0)} °C"
    else "${formatFixed(celsius * 1.8 + 32, 0)} °F"
