package com.example.devtimera.domain

import com.example.devtimera.AgitationSchedule

/**
 * Agitation Regimen Generator
 * Implements official protocols from Ilford, Kodak, Adox, and CineStill.
 */
fun getAgitationRegimen(developer: String, dilution: String, isRotary: Boolean): String {
    if (isRotary) {
        return "Rotary Agitation: Continuous gentle rotation (Jobo drum). 15% time reduction applied."
    }
    val devNorm = normalize(developer)
    val dilClean = dilution.replace(":", "+")

    return when {
        devNorm.contains("df96") ->
            "CineStill Df96 Monobath: Constant, continuous gentle tank agitation throughout development."
        devNorm.contains("rodinal") && dilClean.contains("1+100") ->
            "Rodinal Stand: Continuous agitation for first 60 seconds, 3 firm taps on counter, then complete stand development."
        devNorm.contains("rodinal") && dilClean.contains("1+50") ->
            "Rodinal Semi-Stand: Continuous agitation for first 30 seconds, then 1 gentle inversion every 60 seconds."
        devNorm.contains("ilford") || devNorm.contains("id11") || devNorm.contains("ddx") ->
            "Ilford Inversion Scheme: Continuous inversion for first 30 seconds, then 4 inversions during first 10 seconds of each subsequent minute."
        else ->
            "Kodak Small-Tank Scheme: Continuous gentle inversion for first 30 seconds, then 2 inversions every 30 seconds thereafter."
    }
}

/**
 * Calibrates watch agitation vibrations to the matching manufacturer datasheet schedule.
 * Initial continuous agitation (0–30s) needs no vibration; periodic cues start at the first rest-end mark.
 */
fun datasheetAgitationSchedule(developer: String, dilution: String, isRotary: Boolean): AgitationSchedule {
    if (isRotary) return AgitationSchedule(0, 0, "Rotary (Continuous)")
    val devNorm = normalize(developer)
    val dilClean = dilution.replace(":", "+")
    return when {
        devNorm.contains("df96") ->
            AgitationSchedule(0, 0, "Df96 (Continuous)")
        devNorm.contains("rodinal") && dilClean.contains("1+100") ->
            AgitationSchedule(60, 0, "Rodinal Stand (60s once)")
        devNorm.contains("rodinal") && dilClean.contains("1+50") ->
            AgitationSchedule(60, 60, "Rodinal 1+50 (60s / 60s)")
        devNorm.contains("ilford") || devNorm.contains("id11") || devNorm.contains("ddx") ||
            devNorm.contains("microphen") || devNorm.contains("perceptol") ->
            AgitationSchedule(60, 60, "Ilford Datasheet (60s / 60s)")
        else ->
            AgitationSchedule(60, 30, "Kodak Datasheet (60s / 30s)")
    }
}

/**
 * Ilford Archival Water-Saving Wash Sequence (3-Stage Inversion Method)
 * Documented in Ilford's "Reducing Wash Water" guide.
 */
val ILFORD_ARCHIVAL_WASH_STEPS = listOf(
    "Step 1: Fill tank with wash water at 20°C (matching process temperature), invert 5 times, drain completely.",
    "Step 2: Refill tank with fresh water, invert 10 times, drain completely.",
    "Step 3: Refill tank with fresh water, invert 20 times, drain completely. Add 1 drop of wetting agent (Kodak Photo-Flo or Ilfotol) and hang to dry."
)
