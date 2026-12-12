package com.example.devtimera.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.devtimera.AgitationBuzzPreset
import com.example.devtimera.AppSessions
import com.example.devtimera.TimerMode
import com.example.devtimera.shared.R as SharedR

/** Shared "Send to Watch" button, hidden when no watch is paired or when disabled in Settings. */
@Composable
fun SendToWatchRow(mode: TimerMode, enabled: Boolean = true, label: String = " Send to Watch") {
    if (!AppSessions.watchConnected || !AppSessions.showWatchControls) return
    OutlinedButton(
        enabled = enabled,
        onClick = { AppSessions.sendToWatch(mode, openWatch = true) },
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(painterResource(SharedR.drawable.ic_watch), contentDescription = null)
        Text(label)
    }
    AppSessions.wearStatus?.let { status ->
        Text(
            status,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

/** Shared Watch Companion calibration UI used by both B&W and Color C-41 Settings dialogs. */
@Composable
fun WatchCompanionSettingsSection(mode: TimerMode) {
    val config = AppSessions.configFor(mode)
    val schedule = AppSessions.resolvedScheduleFor(mode)
    val buzzEnabled = AppSessions.agitationBuzzEnabled

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Watch Companion", style = MaterialTheme.typography.titleMedium)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Show Send to Watch button",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = AppSessions.showWatchControls,
                onCheckedChange = { AppSessions.updateShowWatchControls(it) }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Watch agitation vibration",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = buzzEnabled,
                onCheckedChange = { AppSessions.updateAgitationBuzzEnabled(it) }
            )
        }

        if (buzzEnabled) {
            Selector(
                label = if (mode == TimerMode.BW) "B&W Agitation Vibration Preset" else "C-41 Agitation Vibration Preset",
                selectedValue = config.preset.title,
                values = AgitationBuzzPreset.entries.map { it.title }
            ) { chosen ->
                AgitationBuzzPreset.entries.firstOrNull { it.title == chosen }?.let {
                    AppSessions.setAgitationPreset(mode, it)
                }
            }

            Text(
                "Active (${schedule.label}): ${schedule.formatSummary()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )

            StepperAdjustmentRow(
                label = "First buzz",
                valueText = if (schedule.firstBuzzSeconds == 0) "Off" else "${schedule.firstBuzzSeconds}s",
                onAdjust = { delta -> AppSessions.adjustFirstBuzz(mode, delta) }
            )

            StepperAdjustmentRow(
                label = "Repeat every",
                valueText = if (schedule.intervalSeconds == 0) "Once" else "${schedule.intervalSeconds}s",
                onAdjust = { delta -> AppSessions.adjustInterval(mode, delta) }
            )
        }

        Text(
            if (AppSessions.watchConnected) "Wear OS watch detected." else "No watch connected (Send to Watch is hidden).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun StepperAdjustmentRow(
    label: String,
    valueText: String,
    onAdjust: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(valueText, style = MaterialTheme.typography.labelLarge)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(-15 to "-15s", -5 to "-5s", 5 to "+5s", 15 to "+15s").forEach { (delta, text) ->
                OutlinedButton(
                    onClick = { onAdjust(delta) },
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) {
                    Text(text, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
