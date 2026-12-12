package com.example.devtimera.domain

data class AiFallbackResult(
    val found: Boolean,
    val developmentMinutes: Double,
    val temperatureC: Double,
    val dilution: String,
    val notes: String,
    val confidence: String,
    val sourceUrl: String,
    val engine: String = "Gemini"
)
