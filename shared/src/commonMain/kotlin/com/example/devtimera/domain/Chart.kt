package com.example.devtimera.domain

data class ChartEntry(
    val film: String,
    val developer: String,
    val dilution: String,
    val baseMinutes: Double,
    val baseTemperatureC: Double = 20.0,
    val sourceUrl: String = DevelopmentChart.sourceUrl
)

/**
 * The development chart. Times live in src/main/resources/dev_chart.csv; edit them there.
 * An empty source_url means there is no datasheet on file for that row.
 */
object DevelopmentChart {
    const val sourceUrl = "https://www.digitaltruth.com/devchart.php"

    val entries: List<ChartEntry> by lazy { parseChart(readBundledChartCsv()) }
}

/** Reads the chart file: a header line, then one row per line. Fields cannot contain commas. */
fun parseChart(csv: String): List<ChartEntry> =
    csv.lines().drop(1).withIndex().filter { it.value.isNotBlank() }.map { (index, line) ->
        val fields = line.split(",").map { it.trim() }
        val minutes = fields.getOrNull(3)?.toDoubleOrNull()
        val temperature = fields.getOrNull(4)?.toDoubleOrNull()
        require(fields.size == 6 && minutes != null && temperature != null) {
            "dev_chart.csv line ${index + 2} is not valid: $line"
        }
        ChartEntry(
            film = fields[0],
            developer = fields[1],
            dilution = fields[2],
            baseMinutes = minutes,
            baseTemperatureC = temperature,
            sourceUrl = fields[5].ifEmpty { DevelopmentChart.sourceUrl }
        )
    }
