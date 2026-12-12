package com.example.devtimera.ui.bw

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.devtimera.domain.TemperatureUnit
import com.example.devtimera.domain.displayTemperature
import com.example.devtimera.domain.getAgitationRegimen
import com.example.devtimera.timer.BwSession
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun TemperatureCard(session: BwSession, temperatureC: Double) {
    val unit = session.unit
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Temperature", modifier = Modifier.weight(1f))
                FilterChip(selected = unit == TemperatureUnit.CELSIUS, onClick = {
                    if (session.unit != TemperatureUnit.CELSIUS) session.temperature = (session.temperature - 32f) / 1.8f
                    session.unit = TemperatureUnit.CELSIUS
                }, label = { Text("°C") })
                Spacer(Modifier.padding(3.dp))
                FilterChip(selected = unit == TemperatureUnit.FAHRENHEIT, onClick = {
                    if (session.unit != TemperatureUnit.FAHRENHEIT) session.temperature = session.temperature * 1.8f + 32f
                    session.unit = TemperatureUnit.FAHRENHEIT
                }, label = { Text("°F") })
            }
            Text(displayTemperature(temperatureC, unit), style = MaterialTheme.typography.titleLarge)
            Slider(
                value = session.temperature,
                onValueChange = { session.temperature = it },
                valueRange = if (unit == TemperatureUnit.CELSIUS) 10f..30f else 50f..86f
            )
        }
    }
}

/** Rotary (Jobo) versus manual inversion. */
@Composable
internal fun AgitationCard(session: BwSession, developer: String, dilution: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Continuous Rotary Agitation (Jobo)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Applies 15% time reduction (0.85×) per Kodak XTOL J-109 & Rollei specs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = session.isRotary, onCheckedChange = { session.isRotary = it })
            }
            Text(
                getAgitationRegimen(developer, dilution, session.isRotary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
internal fun PushPullCard(session: BwSession) {
    val stops = session.stops
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Push / pull", style = MaterialTheme.typography.titleMedium)
            Text(if (stops == 0) "Normal development" else "${if (stops > 0) "Push" else "Pull"} ${abs(stops)} stop(s)")
            Slider(
                value = stops.toFloat(),
                onValueChange = { session.stops = it.roundToInt() },
                valueRange = -2f..2f,
                steps = 3
            )
        }
    }
}
