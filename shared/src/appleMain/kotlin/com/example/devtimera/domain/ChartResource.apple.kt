package com.example.devtimera.domain

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSBundle
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.stringWithContentsOfFile

@OptIn(ExperimentalForeignApi::class)
actual internal fun readBundledChartCsv(): String {
    val path = checkNotNull(NSBundle.mainBundle.pathForResource("dev_chart", ofType = "csv")) {
        "dev_chart.csv is missing from the app bundle"
    }
    return checkNotNull(NSString.stringWithContentsOfFile(path, encoding = NSUTF8StringEncoding, error = null)) {
        "Failed to read dev_chart.csv from $path"
    }
}
