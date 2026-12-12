package com.example.devtimera.domain

import com.example.devtimera.formatFixed
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

// ==============================================================================
// Alias & Equivalence Engine (Dorkroom & Darkroom Solutions)
// Maps rebranded films (Arista EDU, Kosmo, CineStill) and chemical equivalents
// ==============================================================================

internal fun normalize(s: String): String = s.lowercase().replace(Regex("[^a-z0-9]"), "")

data class AliasResolution(
    val canonicalName: String,
    val note: String? = null
)

fun resolveFilmAlias(film: String): AliasResolution {
    val norm = normalize(film)
    return when {
        norm.contains("arista") && norm.contains("100") ->
            AliasResolution("Fomapan 100 Classic", "Arista EDU Ultra 100 is identical Fomapan 100 emulsion (Darkroom Solutions & Dorkroom mapping).")
        norm.contains("arista") && norm.contains("200") ->
            AliasResolution("Fomapan 200 Creative", "Arista EDU Ultra 200 is identical Fomapan 200 emulsion.")
        norm.contains("arista") && norm.contains("400") ->
            AliasResolution("Fomapan 400 Action", "Arista EDU Ultra 400 is identical Fomapan 400 emulsion.")
        norm.contains("kosmo") || norm.contains("holga100") ->
            AliasResolution("Fomapan 100 Classic", "Kosmo Foto Mono 100 is coated on Fomapan 100 emulsion.")
        norm.contains("holga400") ->
            AliasResolution("Fomapan 400 Action", "Holga 400 uses Fomapan 400 emulsion.")
        (norm.contains("bwxx") || norm.contains("doublex") || norm.contains("5222")) && !norm.contains("kodak") ->
            AliasResolution("Kodak Double-X 5222", "CineStill BwXX is repackaged Kodak Eastman Double-X 5222 motion picture film.")
        norm.contains("retro80s") ->
            AliasResolution("Rollei Retro 80S", "Rollei Retro 80S is Agfa Gevaert Aviphot Pan 80 aviation film stock.")
        norm.contains("acros") ->
            AliasResolution("Fujifilm Neopan 100 Acros II", "Fujifilm Neopan 100 Acros II with super-fine grain technology.")
        norm.contains("chs100") ->
            AliasResolution("ADOX CHS 100 II", "ADOX CHS 100 II classic cubic emulsion.")
        norm.contains("retropan") ->
            AliasResolution("Foma Retropan 320", "Foma Retropan 320 Soft specialty pictorial film.")
        else -> AliasResolution(film, null)
    }
}

fun resolveDeveloperAlias(dev: String): AliasResolution {
    val norm = normalize(dev)
    return when {
        norm.contains("id11") || norm.contains("fomadonp") || norm.contains("l76") ->
            AliasResolution("Kodak D-76", "Ilford ID-11 and Fomadon P are chemically identical Elon/hydroquinone formulas to Kodak D-76.")
        norm.contains("ilfotechc") || norm.contains("l110") ->
            AliasResolution("Kodak HC-110", "Ilfotec HC and LegacyPro L-110 share identical dilution and time curves with Kodak HC-110.")
        norm.contains("adonal") || norm.contains("fomadonr09") || norm.contains("r09") || norm.contains("blazinal") ->
            AliasResolution("Rodinal", "Adonal, Blazinal, and Fomadon R09 One Shot are exact historical Rodinal (p-aminophenol) formulas.")
        norm.contains("xt3") || norm.contains("ecopro") ->
            AliasResolution("Kodak XTOL", "Adox XT-3 is an ascorbic acid / phenidone drop-in replacement for Kodak XTOL.")
        norm.contains("ddx") ->
            AliasResolution("Ilford Ilfotec DD-X", "Ilford Ilfotec DD-X liquid developer optimized for tabular and fine grain films.")
        norm.contains("microphen") ->
            AliasResolution("Ilford Microphen", "Ilford Microphen speed-increasing fine grain developer.")
        norm.contains("perceptol") ->
            AliasResolution("Ilford Perceptol", "Ilford Perceptol ultra-fine grain developer (comparable to classic Kodak Microdol-X).")
        norm.contains("df96") ->
            AliasResolution("CineStill Df96", "CineStill Df96 monobath (developer + rapid fixer combined in a single processing step).")
        else -> AliasResolution(dev, null)
    }
}

// Films whose name has a catalog number, or no number, where the ISO should be.
private val FILM_ISO_OVERRIDES = mapOf("kodakdoublex5222" to 250, "cinestillbwxx" to 250)

fun filmIso(film: String): Int =
    FILM_ISO_OVERRIDES[normalize(film)]
        ?: Regex("(\\d{2,4})").find(film)?.value?.toInt()
        ?: 400

/**
 * Dilution Scaling Engine
 * Curated from:
 * - Covington Innovations Kodak HC-110 Unofficial Resource (Dilutions A through H)
 * - Christopher Crawford tested dilution factors (T-Max Developer 1+4 vs 1+7)
 * - Tim Layton Rodinal dilution curves (1+25, 1+50, 1+100 semi-stand)
 * - Kodak XTOL (J-109) & D-76 (J-78) dilution guidelines
 *
 * Each table holds relative development times for one developer family.
 */
private val HC110_FACTORS = mapOf(
    "a" to 0.50, "1+15" to 0.50,
    "b" to 1.00, "1+31" to 1.00,
    "c" to 0.70, "1+19" to 0.70,
    "d" to 1.25, "1+39" to 1.25,
    "e" to 1.50, "1+47" to 1.50,
    "f" to 2.30, "1+79" to 2.30,
    "g" to 3.50, "1+119" to 3.50,
    "h" to 2.00, "1+63" to 2.00
)
private val RODINAL_FACTORS = mapOf("1+25" to 1.0, "1+50" to 1.85, "1+100" to 3.70)
private val TMAX_FACTORS = mapOf("1+4" to 1.0, "1+7" to 1.50)
private val XTOL_FACTORS = mapOf("stock" to 1.0, "1+1" to 1.35, "1+2" to 1.755, "1+3" to 2.2275)
private val D76_FACTORS = mapOf("stock" to 1.0, "1+1" to 1.40, "1+3" to 2.31)

/** Returns null when there is no published rule for this developer and pair of dilutions. */
private fun scaleDilution(baseMinutes: Double, baseDil: String, targetDil: String, devName: String): Double? {
    val from = baseDil.lowercase().replace(":", "+").trim()
    val to = targetDil.lowercase().replace(":", "+").trim()
    if (from == to) return baseMinutes

    val dev = normalize(devName)
    val factors = when {
        dev.contains("hc110") || dev.contains("ilfotechc") -> HC110_FACTORS
        dev.contains("rodinal") -> RODINAL_FACTORS
        dev.contains("tmaxdev") -> TMAX_FACTORS
        dev.contains("xtol") -> XTOL_FACTORS
        dev.contains("d76") || dev.contains("id11") -> D76_FACTORS
        else -> return null
    }
    val fromFactor = factors[from] ?: return null
    val toFactor = factors[to] ?: return null
    return baseMinutes * toFactor / fromFactor
}

// ==============================================================================
// Built-In Offline Photographic Chemistry Kinetics Engine
// Computes development times locally with zero network connection required
// ==============================================================================

fun calculatePhotographicTime(
    film: String,
    developer: String,
    dilution: String,
    temperatureC: Double,
    pushPullStops: Int,
    isRotary: Boolean = false
): AiFallbackResult {
    val filmResolution = resolveFilmAlias(film)
    val devResolution = resolveDeveloperAlias(developer)
    val canonicalFilm = filmResolution.canonicalName
    val canonicalDev = devResolution.canonicalName
    val targetDil = if (dilution.isBlank()) "1:1" else dilution.replace("+", ":").trim()

    // Names to search, best first. Data for the exact product always beats an equivalent's.
    val filmNames = buildList {
        add(film)
        add(canonicalFilm)
        if (normalize(canonicalFilm) == "kodakdoublex5222") add("CineStill BwXX")
    }.map(::normalize).distinct()
    val devNames = buildList {
        add(developer)
        add(canonicalDev)
        if (normalize(canonicalDev) == "kodakd76") add("Ilford ID-11")
    }.map(::normalize).distinct()

    fun rows(filmName: String?) = devNames.flatMap { dev ->
        DevelopmentChart.entries.filter {
            (filmName == null || normalize(it.film) == filmName) && normalize(it.developer) == dev
        }
    }
    val sameFilm = filmNames.flatMap { rows(it) }

    var baseMinutes: Double? = null
    var confidence = "low"
    var originNote = ""
    var citedSource = DevelopmentChart.sourceUrl

    // 1. This film (or the same emulsion) at this dilution
    val exact = sameFilm.firstOrNull { it.dilution.equals(targetDil, ignoreCase = true) }
    if (exact != null) {
        baseMinutes = exact.baseMinutes
        citedSource = exact.sourceUrl
        val isSameProduct = normalize(exact.film) == normalize(film) &&
            normalize(exact.developer) == normalize(developer)
        val hasDatasheet = exact.sourceUrl != DevelopmentChart.sourceUrl
        confidence = if (isSameProduct && hasDatasheet) "high" else "medium"
        originNote = "Chart time for ${exact.film} in ${exact.developer} (${exact.dilution})" +
            if (hasDatasheet) "." else ", with no datasheet on file."
    }

    // 2. This film at another dilution
    if (baseMinutes == null) {
        for (ref in sameFilm) {
            baseMinutes = scaleDilution(ref.baseMinutes, ref.dilution, targetDil, canonicalDev) ?: continue
            confidence = "medium"
            citedSource = ref.sourceUrl
            originNote = "Scaled dilution from ${ref.film} in ${ref.developer} ${ref.dilution} (${ref.baseMinutes} min base)."
            break
        }
    }

    // 3. Another film in this developer, scaled for speed. Only when this film has no data of its own.
    if (baseMinutes == null && sameFilm.isEmpty()) {
        val targetIso = filmIso(canonicalFilm)
        for (ref in rows(null)) {
            val isoScale = (targetIso.toDouble() / filmIso(ref.film)).pow(0.15)
            baseMinutes = scaleDilution(ref.baseMinutes * isoScale, ref.dilution, targetDil, canonicalDev) ?: continue
            citedSource = ref.sourceUrl
            originNote = "Rough estimate from a different film (${ref.film} in ${ref.developer}), " +
                "scaled for ISO $targetIso. Test before using on important film."
            break
        }
    }

    val aliasDetails = listOfNotNull(filmResolution.note, devResolution.note).joinToString(" ")
    val base = baseMinutes ?: return AiFallbackResult(
        found = false,
        developmentMinutes = 0.0,
        temperatureC = temperatureC,
        dilution = targetDil,
        notes = "No chart data or scaling rule for $film in $developer at $targetDil. Check the developer's datasheet.",
        confidence = "low",
        sourceUrl = DevelopmentChart.sourceUrl,
        engine = "Offline engine"
    )

    // Apply Mathematical Compensations
    val tempFactor = temperatureCompensationFactor(temperatureC)
    val stopFactor = pushPullFactor(pushPullStops)
    val rotaryFactor = rotaryAgitationFactor(isRotary)

    val finalMinutes = ((base * tempFactor * stopFactor * rotaryFactor * 100.0).roundToInt()) / 100.0
    val safeMinutes = max(0.5, finalMinutes)

    val notes = buildString {
        if (aliasDetails.isNotBlank()) append(aliasDetails).append(" ")
        append(originNote).append(" ")
        append(getAgitationRegimen(canonicalDev, targetDil, isRotary)).append(" ")
        append("Base: ${formatFixed(base, 2)}m at 20°C, adjusted for ${temperatureC.toInt()}°C (Factor ${formatFixed(tempFactor, 2)}) and ")
        append(if (pushPullStops >= 0) "+$pushPullStops" else "$pushPullStops").append(" stop(s)")
        if (isRotary) append(" [Rotary active: -15% time]")
        append(" (Offline Chemistry Engine).")
    }

    return AiFallbackResult(
        found = true,
        developmentMinutes = safeMinutes,
        temperatureC = temperatureC,
        dilution = targetDil,
        notes = notes,
        confidence = confidence,
        sourceUrl = citedSource,
        engine = "Offline engine"
    )
}
