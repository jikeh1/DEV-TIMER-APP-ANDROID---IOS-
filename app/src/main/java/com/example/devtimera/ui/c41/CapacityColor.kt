package com.example.devtimera.ui.c41

import androidx.compose.ui.graphics.Color
import kotlin.math.max

/** Fresh green, then warning yellow and orange, then exhausted red. */
internal fun capacityColor(rollsProcessed: Int, maxRolls: Int): Color {
    val ratio = (rollsProcessed.toFloat() / max(1, maxRolls)).coerceIn(0f, 1.2f)
    return when {
        ratio <= 0.40f -> Color(0xFF4CAF50)
        ratio <= 0.70f -> Color(0xFFFFC107)
        ratio < 1.00f -> Color(0xFFFF9800)
        else -> Color(0xFFF44336)
    }
}
