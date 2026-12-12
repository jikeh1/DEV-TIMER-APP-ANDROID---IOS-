package com.example.devtimera.ui.bw

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.devtimera.domain.AiFallbackResult
import com.example.devtimera.domain.ChartEntry
import com.example.devtimera.domain.TemperatureUnit
import com.example.devtimera.domain.displayTemperature
import com.example.devtimera.domain.formatDuration
import com.example.devtimera.shared.R as SharedR

@Composable
internal fun LookupSection(
    askingGemini: Boolean,
    inChart: Boolean,
    hasApiKey: Boolean,
    result: AiFallbackResult?,
    error: String?,
    onLookup: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    OutlinedButton(
        enabled = !askingGemini,
        onClick = onLookup,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            if (askingGemini) "Offline answer shown, asking Gemini…"
            else if (inChart) "Compare with the calculator" + if (hasApiKey) " and Gemini" else ""
            else if (hasApiKey) "Calculate development time with Gemini"
            else "Calculate development time"
        )
    }
    if (result != null) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (result.found) "${result.engine} result: ${formatDuration(result.developmentMinutes)}"
                    else "No reliable time found",
                    style = MaterialTheme.typography.titleMedium
                )
                Text("Confidence: ${result.confidence}")
                Text(result.notes)
                if (result.sourceUrl.isNotBlank()) {
                    OutlinedButton(
                        onClick = { onOpenUrl(result.sourceUrl) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(painterResource(SharedR.drawable.ic_open_in_browser), contentDescription = null)
                        Text(" View Datasheet / Source")
                    }
                }
            }
        }
    }
    if (error != null) {
        Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun DevelopmentTimeCard(
    entry: ChartEntry?,
    result: AiFallbackResult?,
    minutes: Double,
    hasTime: Boolean,
    isRotary: Boolean,
    unit: TemperatureUnit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Estimated development time", style = MaterialTheme.typography.labelLarge)
            Text(if (!hasTime) "--:--" else formatDuration(minutes), style = MaterialTheme.typography.displayMedium)
            if (entry != null) {
                Text("Base: ${entry.baseMinutes} min at ${entry.baseTemperatureC.toInt()} °C (Starter chart)")
                if (isRotary) {
                    Text("Continuous rotary -15% applied", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            } else if (result != null && result.found) {
                Text("${result.engine} (${result.confidence} confidence) for ${displayTemperature(result.temperatureC, unit)}")
            } else {
                Text("Not in the chart. Tap Calculate above.")
            }
        }
    }
}

@Composable
internal fun TimerControls(
    running: Boolean,
    canStart: Boolean,
    remainingSeconds: Int,
    isCurrent: Boolean,
    onToggle: () -> Unit,
    onReset: () -> Unit,
    onEnlarge: () -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Button(enabled = running || canStart, modifier = Modifier.weight(1f), onClick = onToggle) {
            Icon(painterResource(if (running) SharedR.drawable.ic_pause else SharedR.drawable.ic_play), contentDescription = null)
            Text(if (running) " Pause" else " Start")
        }
        OutlinedButton(onClick = onReset) {
            Icon(painterResource(SharedR.drawable.ic_refresh), contentDescription = null)
            Text(" Reset")
        }
    }
    if (remainingSeconds > 0) {
        Card(
            modifier = Modifier.fillMaxWidth().clickable { onEnlarge() }
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(if (isCurrent) "Timer" else "Timer (earlier settings)", style = MaterialTheme.typography.labelLarge)
                Text(
                    formatDuration(remainingSeconds / 60.0),
                    style = MaterialTheme.typography.headlineMedium
                )
            }
        }
    }
}
