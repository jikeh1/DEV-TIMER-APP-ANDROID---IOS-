package com.example.devtimera

import com.example.devtimera.domain.C41Stage
import com.example.devtimera.domain.ChartEntry
import com.example.devtimera.domain.DevelopmentChart
import com.example.devtimera.domain.TemperatureUnit
import com.example.devtimera.domain.adjustedMinutes
import com.example.devtimera.domain.calculatePhotographicTime
import com.example.devtimera.domain.celsiusFrom
import com.example.devtimera.domain.datasheetAgitationSchedule
import com.example.devtimera.domain.filmIso
import com.example.devtimera.domain.parseChart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DevelopmentTest {
    private val entry = ChartEntry("Test film", "Test developer", "Stock", 10.0)

    @Test
    fun baseConditionsKeepBaseTime() {
        assertEquals(10.0, adjustedMinutes(entry, 20.0, 0), 0.001)
    }

    @Test
    fun warmerTemperatureShortensTime() {
        assertTrue(adjustedMinutes(entry, 24.0, 0) < entry.baseMinutes)
    }

    @Test
    fun pushIncreasesAndPullDecreasesTime() {
        assertTrue(adjustedMinutes(entry, 20.0, 1) > entry.baseMinutes)
        assertTrue(adjustedMinutes(entry, 20.0, -1) < entry.baseMinutes)
    }

    @Test
    fun fahrenheitConversionPreservesTwentyCelsius() {
        assertEquals(20.0, celsiusFrom(68f, TemperatureUnit.FAHRENHEIT), 0.001)
    }

    @Test
    fun chartLinesAreReadIntoSeparateFields() {
        val rows = parseChart("header\nTest film,F76+,1:9,10.5,20.0,\n")
        assertEquals(listOf(ChartEntry("Test film", "F76+", "1:9", 10.5)), rows)
    }

    @Test(expected = IllegalArgumentException::class)
    fun badChartLinesAreRejected() {
        parseChart("header\nTest film,F76+,1:9,ten,20.0,")
    }

    @Test
    fun chartHasNoDuplicatesOrImpossibleTimes() {
        val rows = DevelopmentChart.entries
        assertTrue(rows.size >= 120)
        assertEquals(rows.size, rows.distinctBy { Triple(it.film, it.developer, it.dilution) }.size)
        assertTrue(rows.all { it.baseMinutes > 0 })
    }

    private fun lookup(film: String, developer: String, dilution: String) =
        calculatePhotographicTime(film, developer, dilution, 20.0, 0)

    @Test
    fun everyChartRowReturnsItsOwnTime() {
        DevelopmentChart.entries.forEach {
            val result = lookup(it.film, it.developer, it.dilution)
            assertEquals("${it.film} / ${it.developer} ${it.dilution}", it.baseMinutes, result.developmentMinutes, 0.006)
        }
    }

    @Test
    fun stockIsADilutionNotPartOfTheDeveloperName() {
        assertTrue(DevelopmentChart.entries.none { it.developer.endsWith(" Stock") })
        val triXInD76 = DevelopmentChart.entries
            .filter { it.film == "Kodak Tri-X 400" && it.developer == "Kodak D-76" }
            .map { it.dilution }
        assertEquals(listOf("Stock", "1:1"), triXInD76)
    }

    @Test
    fun catalogNumberIsNotReadAsFilmSpeed() {
        assertEquals(250, filmIso("Kodak Double-X 5222"))
        assertEquals(3200, filmIso("Kodak T-Max P3200"))
    }

    @Test
    fun filmsOwnId11DataBeatsAnotherFilmsD76Data() {
        // Pan F has only ID-11 data, so D-76 (equivalent) must use it
        assertEquals(8.5, lookup("Ilford Pan F Plus 50", "Kodak D-76", "1:1").developmentMinutes, 0.006)
        assertEquals(8.5 / 1.4, lookup("Ilford Pan F Plus 50", "Ilford ID-11", "Stock").developmentMinutes, 0.006)
    }

    @Test
    fun noScalingRuleMeansNoTime() {
        assertFalse(lookup("Agfa APX 100", "Rodinal", "1:9").found)
        assertFalse(lookup("Agfa APX 100", "Rodinal", "Stock").found)
        assertFalse(lookup("Kodak Tri-X 400", "Made-up developer", "1:1").found)
    }

    @Test
    fun estimatesFromAnotherFilmAreLowConfidence() {
        val result = lookup("Kodak Plus-X 125", "Kodak XTOL", "1:1")
        assertTrue(result.found)
        assertEquals("low", result.confidence)
    }

    @Test
    fun shortDeveloperNamesStillMatchTheChart() {
        assertEquals(6.5, lookup("Ilford HP5 Plus 400", "Microphen", "Stock").developmentMinutes, 0.006)
    }

    @Test
    fun strongerDilutionNeverTakesLonger() {
        val weakestLast = listOf("Stock", "1:1", "1:2", "1:3", "1:4", "1:7", "1:9", "1:15", "1:19",
            "1:25", "1:31", "1:39", "1:47", "1:50", "1:63", "1:79", "1:100")
        val films = DevelopmentChart.entries.map { it.film }.distinct()
        val developers = DevelopmentChart.entries.map { it.developer }.distinct()
        films.forEach { film ->
            developers.forEach { developer ->
                val times = weakestLast.map { lookup(film, developer, it) }
                    .filter { it.found }.map { it.developmentMinutes }
                assertEquals("$film / $developer", times.sorted(), times)
            }
        }
    }

    @Test
    fun datasheetAgitationCalibratesBwAndC41() {
        val ilford = datasheetAgitationSchedule("Ilford ID-11", "1:1", false)
        assertEquals(60, ilford.firstBuzzSeconds)
        assertEquals(60, ilford.intervalSeconds)

        val kodak = datasheetAgitationSchedule("Kodak D-76", "Stock", false)
        assertEquals(60, kodak.firstBuzzSeconds)
        assertEquals(30, kodak.intervalSeconds)

        val rotary = datasheetAgitationSchedule("Ilford ID-11", "1:1", true)
        assertEquals(0, rotary.firstBuzzSeconds)

        val c41Dev = C41Stage.DEVELOPER.datasheetAgitationSchedule()
        assertEquals(30, c41Dev.firstBuzzSeconds)
        assertEquals(30, c41Dev.intervalSeconds)
    }
}
