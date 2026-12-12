package com.example.devtimera.ui.bw

import com.example.devtimera.domain.DevelopmentChart

// What the dropdowns offer: everything in the chart, plus common products that are not in it.

private val STANDARD_FILMS = listOf(
    "Kodak Tri-X 400", "Kodak T-Max 100", "Kodak T-Max 400", "Kodak T-Max P3200", "Kodak Plus-X 125",
    "Kodak Double-X 5222", "Ilford HP5 Plus 400", "Ilford FP4 Plus 125", "Ilford Delta 100",
    "Ilford Delta 400", "Ilford Delta 3200", "Ilford Pan F Plus 50", "Ilford SFX 200",
    "Fujifilm Neopan 100 Acros II", "Fomapan 100 Classic", "Fomapan 200 Creative", "Fomapan 400 Action",
    "Foma Retropan 320", "Kentmere 100", "Kentmere 400", "Rollei RPX 100", "Rollei RPX 400",
    "Rollei Retro 80S", "ADOX CHS 100 II", "Agfa APX 100", "Agfa APX 400", "Arista EDU Ultra 100",
    "Arista EDU Ultra 200", "Arista EDU Ultra 400", "Kosmo Foto Mono 100", "Bergger Pancro 400",
    "JCH Streetpan 400", "CineStill BwXX"
)

private val STANDARD_DEVELOPERS = listOf(
    "Kodak D-76", "Ilford ID-11", "Kodak HC-110", "Kodak XTOL", "Rodinal", "Ilford Ilfotec DD-X",
    "Ilford Ilfotec HC", "Kodak T-Max Dev", "Adox XT-3", "Fomadon P", "Fomadon R09",
    "Rollei RHS", "CineStill Df96", "Ilford Microphen", "Ilford Perceptol", "Bergger Berspeed", "F76+"
)

private val COMMON_DILUTIONS = listOf(
    "Stock", "1:1", "1:2", "1:3", "1:4", "1:7", "1:9", "1:15", "1:19", "1:25", "1:31", "1:39",
    "1:47", "1:50", "1:63", "1:79", "1:100", "A", "B", "C", "D", "E", "F", "H"
)

// Built once, not on every screen update
internal val availableFilms: List<String> by lazy {
    (DevelopmentChart.entries.map { it.film } + STANDARD_FILMS).distinct().sorted()
}

internal val availableDevelopers: List<String> by lazy {
    (DevelopmentChart.entries.map { it.developer } + STANDARD_DEVELOPERS).distinct().sorted()
}

/** The chart's dilutions for this pair, or the common ones when the chart has none. */
internal fun dilutionsFor(film: String, developer: String): List<String> =
    DevelopmentChart.entries
        .filter { it.film == film && it.developer == developer }
        .map { it.dilution }
        .distinct()
        .ifEmpty { COMMON_DILUTIONS }
