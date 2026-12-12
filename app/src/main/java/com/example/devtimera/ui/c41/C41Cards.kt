package com.example.devtimera.ui.c41

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.devtimera.domain.C41Stage
import com.example.devtimera.domain.CS41_TEMPERATURE_PRESETS
import com.example.devtimera.domain.CineStillCs41Kinetics
import com.example.devtimera.domain.formatDuration
import com.example.devtimera.shared.R as SharedR
import com.example.devtimera.timer.C41Session
import com.example.devtimera.ui.common.Selector
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
internal fun BatchTrackerCard(session: C41Session, onReset: () -> Unit) {
    val rollsProcessed = session.rollsProcessed
    val maxRolls = session.maxRolls
    val capacityRatio = (rollsProcessed.toFloat() / max(1, maxRolls)).coerceIn(0f, 1.2f)
    val animatedProgress by animateFloatAsState(targetValue = capacityRatio.coerceAtMost(1f), label = "capacity")
    val animatedColor by animateColorAsState(targetValue = capacityColor(rollsProcessed, maxRolls), label = "capacityColor")

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Chemical Batch Tracker", style = MaterialTheme.typography.labelLarge)
                    Text(
                        "Next: Roll #${rollsProcessed + 1}",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        "$rollsProcessed roll(s) previously processed",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    "$rollsProcessed / $maxRolls rolls",
                    style = MaterialTheme.typography.titleMedium,
                    color = animatedColor
                )
            }

            // Capacity bar (green -> yellow -> red)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp),
                    color = animatedColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Text(
                    CineStillCs41Kinetics.getCapacityStatus(rollsProcessed, maxRolls),
                    style = MaterialTheme.typography.bodySmall,
                    color = animatedColor
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { session.updateRolls(session.rollsProcessed - 1) },
                    enabled = rollsProcessed > 0,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("-1 Roll")
                }
                Button(
                    onClick = { session.updateRolls(session.rollsProcessed + 1) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("+1 Roll")
                }
                OutlinedButton(
                    onClick = onReset,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Reset")
                }
            }
        }
    }
}

/** Temperature preset and push / pull. */
@Composable
internal fun ProcessSettingsCard(session: C41Session) {
    val stops = session.stops
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Process Temperature", style = MaterialTheme.typography.titleMedium)
            Selector(
                "Developer Temperature",
                CS41_TEMPERATURE_PRESETS[session.presetIndex].label,
                CS41_TEMPERATURE_PRESETS.map { it.label }
            ) { chosen ->
                session.presetIndex = CS41_TEMPERATURE_PRESETS.indexOfFirst { it.label == chosen }
            }

            Text("Push / Pull Processing", style = MaterialTheme.typography.titleMedium)
            Text(
                when (stops) {
                    0 -> "Normal development (1.00×)"
                    1 -> "Push 1 stop (+30% dev time)"
                    2 -> "Push 2 stops (+70% dev time)"
                    3 -> "Push 3 stops (+100% dev time)"
                    -1 -> "Pull 1 stop (-20% dev time)"
                    -2 -> "Pull 2 stops (-35% dev time)"
                    else -> "Normal"
                },
                style = MaterialTheme.typography.bodyMedium
            )
            Slider(
                value = stops.toFloat(),
                onValueChange = { session.stops = it.roundToInt() },
                valueRange = -2f..3f,
                steps = 4
            )
        }
    }
}

/** Stage chips and the advice for the selected stage. */
@Composable
internal fun StageCard(session: C41Session) {
    val currentStage = session.stage
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("C-41 Process Sequence", style = MaterialTheme.typography.titleMedium)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                session.stages.forEachIndexed { index, stage ->
                    val shortLabel = when (stage) {
                        C41Stage.DEVELOPER -> "Dev"
                        C41Stage.BLIX -> "Blix"
                        C41Stage.WASH -> "Wash"
                        C41Stage.STABILIZER -> "Stab"
                    }
                    FilterChip(
                        selected = session.stageIndex == index,
                        onClick = { session.selectStage(index) },
                        label = {
                            Text(
                                shortLabel,
                                maxLines = 1,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Text(currentStage.title, style = MaterialTheme.typography.headlineSmall)
            Text(currentStage.tempAdvice, style = MaterialTheme.typography.bodyMedium)
            Text(
                currentStage.agitationAdvice,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )

            if (currentStage == C41Stage.DEVELOPER) {
                val rolls = session.rollsProcessed
                val percentExtension = ((1.02.pow(rolls.toDouble()) - 1.0) * 100.0).roundToInt()
                val baseSeconds = CS41_TEMPERATURE_PRESETS[session.presetIndex].baseDeveloperSeconds
                Text(
                    "Calculated for Roll #${rolls + 1}: ${formatDuration(session.developerSeconds / 60.0)} " +
                        "(Base ${formatDuration(baseSeconds / 60.0)} + $percentExtension% exhaustion compensation per CineStill instructions)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** The countdown, its buttons and stage navigation. */
@Composable
internal fun StageTimer(session: C41Session) {
    val currentStage = session.stage
    val running = session.timer.running

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { session.timerOverlayVisible = true }
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "${currentStage.title} Time",
                style = MaterialTheme.typography.labelLarge
            )
            Text(
                formatDuration(session.timer.remainingSeconds / 60.0),
                style = MaterialTheme.typography.displayLarge
            )
            Text(
                "Tap to enlarge for darkroom visibility",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            modifier = Modifier.weight(1.5f),
            onClick = {
                session.toggleTimer()
                if (session.timer.running) session.timerOverlayVisible = true
            }
        ) {
            Icon(painterResource(if (running) SharedR.drawable.ic_pause else SharedR.drawable.ic_play), contentDescription = null)
            Text(if (running) " Pause" else " Start ${currentStage.name.take(4)}")
        }
        OutlinedButton(
            modifier = Modifier.weight(1f),
            onClick = { session.resetTimer() }
        ) {
            Icon(painterResource(SharedR.drawable.ic_refresh), contentDescription = null)
            Text(" Reset")
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (session.stageIndex > 0) {
            OutlinedButton(
                modifier = Modifier.weight(1f),
                onClick = { session.selectStage(session.stageIndex - 1) }
            ) {
                Text("« Prev Stage")
            }
        }
        if (session.stageIndex < session.stages.size - 1) {
            OutlinedButton(
                modifier = Modifier.weight(1f),
                onClick = { session.selectStage(session.stageIndex + 1) }
            ) {
                Text("Next Stage »")
            }
        }
    }
}
