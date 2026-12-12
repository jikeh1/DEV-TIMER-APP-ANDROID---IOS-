package com.example.devtimera.domain

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.Foundation.NSBundle
import platform.Foundation.NSError
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.stringWithContentsOfFile

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual internal fun readBundledChartCsv(): String {
    val path = checkNotNull(NSBundle.mainBundle.pathForResource("dev_chart", ofType = "csv")) {
        "dev_chart.csv is missing from the app bundle"
    }
    return memScoped {
        val errorPtr = alloc<ObjCObjectVar<NSError?>>()
        val content = NSString.stringWithContentsOfFile(
            path = path,
            encoding = NSUTF8StringEncoding,
            error = errorPtr.ptr
        ) as? String
        checkNotNull(content) {
            "Failed to read dev_chart.csv from $path: ${errorPtr.value?.localizedDescription ?: "unknown error"}"
        }
    }
}
