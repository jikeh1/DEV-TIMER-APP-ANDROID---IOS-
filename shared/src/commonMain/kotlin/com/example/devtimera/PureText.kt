package com.example.devtimera

import kotlin.math.abs

/*
 * Text helpers in plain Kotlin, so the shared code also compiles for iOS and watchOS.
 * They replace String.format, URLEncoder and URLDecoder.
 */

/** "mm:ss". Minutes grow past two digits when needed. */
fun formatClock(totalSeconds: Int): String =
    "${(totalSeconds / 60).toString().padStart(2, '0')}:${(totalSeconds % 60).toString().padStart(2, '0')}"

/** Like "%.Nf" with a '.' separator in every locale. Halves round away from zero. */
fun formatFixed(value: Double, decimals: Int): String {
    require(decimals >= 0 && !value.isNaN() && !value.isInfinite())
    val text = abs(value).toString()
    val mantissa = text.substringBefore('E')
    val exponent = text.substringAfter('E', "0").toInt()
    var digits = mantissa.replace(".", "")
    var point = mantissa.indexOf('.') + exponent
    if (point < 1) {
        digits = "0".repeat(1 - point) + digits
        point = 1
    }
    val keep = point + decimals
    digits = digits.padEnd(keep + 1, '0')
    val kept = digits.substring(0, keep).toCharArray()
    if (digits[keep] >= '5') {
        var i = kept.lastIndex
        while (i >= 0 && kept[i] == '9') kept[i--] = '0'
        if (i >= 0) kept[i] = kept[i] + 1 else point++
        digits = (if (i < 0) "1" else "") + kept.concatToString()
    } else {
        digits = kept.concatToString()
    }
    val sign = if (value.toRawBits() < 0) "-" else ""
    val whole = digits.substring(0, point)
    return if (decimals == 0) sign + whole else "$sign$whole.${digits.substring(point)}"
}

private const val HEX = "0123456789ABCDEF"

/** application/x-www-form-urlencoded in UTF-8, the same output as java.net.URLEncoder. */
internal fun formEncode(text: String): String = buildString {
    for (byte in text.encodeToByteArray()) {
        val code = byte.toInt() and 0xFF
        val c = code.toChar()
        when {
            c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in ".-*_" -> append(c)
            c == ' ' -> append('+')
            else -> append('%').append(HEX[code shr 4]).append(HEX[code and 0x0F])
        }
    }
}

/** Reverses [formEncode]. Throws IllegalArgumentException on a broken % escape. */
internal fun formDecode(text: String): String {
    val out = StringBuilder()
    val bytes = mutableListOf<Byte>()
    fun flush() {
        if (bytes.isNotEmpty()) {
            out.append(bytes.toByteArray().decodeToString())
            bytes.clear()
        }
    }
    var i = 0
    while (i < text.length) {
        val c = text[i]
        if (c == '%') {
            val high = HEX.indexOf(text.getOrElse(i + 1) { ' ' }.uppercaseChar())
            val low = HEX.indexOf(text.getOrElse(i + 2) { ' ' }.uppercaseChar())
            require(high >= 0 && low >= 0) { "Broken % escape in: $text" }
            bytes.add((high * 16 + low).toByte())
            i += 3
        } else {
            flush()
            out.append(if (c == '+') ' ' else c)
            i++
        }
    }
    flush()
    return out.toString()
}
