package com.example.devtimera

import kotlin.test.Test
import kotlin.test.assertEquals

class PureTextTest {
    @Test
    fun clockPadsBothParts() {
        assertEquals("00:05", formatClock(5))
        assertEquals("09:45", formatClock(585))
        assertEquals("120:00", formatClock(7200))
    }

    @Test
    fun fixedRoundsHalvesUp() {
        assertEquals("1.01", formatFixed(1.005, 2))
        assertEquals("10.00", formatFixed(9.999, 2))
        assertEquals("21", formatFixed(20.5, 0))
        assertEquals("0.00", formatFixed(0.0001, 2))
    }

    @Test
    fun formEncodingRoundTrips() {
        val text = "D-76 (1:1) • 20 °C & 50% + more = 🎞"
        assertEquals(text, formDecode(formEncode(text)))
        assertEquals("a+b%26c%3Dd", formEncode("a b&c=d"))
    }
}
