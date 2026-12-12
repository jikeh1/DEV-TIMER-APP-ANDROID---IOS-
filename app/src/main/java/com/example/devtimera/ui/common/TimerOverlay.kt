package com.example.devtimera.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.devtimera.KeepScreenOn
import com.example.devtimera.domain.formatDuration
import com.example.devtimera.shared.R as SharedR

/** Full-screen countdown, large enough to read across a darkroom. */
@Composable
fun TimerOverlay(
    remainingSeconds: Int,
    running: Boolean,
    onDismiss: () -> Unit,
    onToggle: () -> Unit,
    onReset: () -> Unit,
    closeLabel: String,
    timeLabel: String? = null,
    advice: String? = null,
    toggleWeight: Float = 1f,
    header: @Composable () -> Unit = {}
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        KeepScreenOn(true)
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) { header() }
                    OutlinedButton(onClick = onDismiss) {
                        Text(closeLabel)
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (timeLabel != null) {
                        Text(timeLabel, style = MaterialTheme.typography.headlineSmall)
                    }
                    Text(
                        formatDuration(remainingSeconds / 60.0),
                        style = MaterialTheme.typography.displayLarge
                    )
                    if (advice != null) {
                        Text(
                            advice,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        modifier = Modifier.weight(toggleWeight),
                        onClick = onToggle
                    ) {
                        Icon(
                            painterResource(if (running) SharedR.drawable.ic_pause else SharedR.drawable.ic_play),
                            contentDescription = null
                        )
                        Text(if (running) " Pause" else " Resume")
                    }
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = onReset
                    ) {
                        Icon(painterResource(SharedR.drawable.ic_refresh), contentDescription = null)
                        Text(" Reset")
                    }
                }
            }
        }
    }
}
