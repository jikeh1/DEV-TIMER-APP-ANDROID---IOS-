package com.example.devtimera.domain

actual internal fun readBundledChartCsv(): String {
    val stream = checkNotNull(DevelopmentChart::class.java.classLoader?.getResourceAsStream("dev_chart.csv")) {
        "dev_chart.csv is missing from the app"
    }
    return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
}
