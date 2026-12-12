package com.example.devtimera.ui.c41

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.devtimera.TimerMode
import com.example.devtimera.shared.R as SharedR
import com.example.devtimera.timer.BlixNotice
import com.example.devtimera.ui.common.WatchCompanionSettingsSection

@Composable
internal fun ResetBatchDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reset Chemical Batch?") },
        text = {
            Text("This resets the processed rolls counter back to 0. Do this only when mixing a brand-new CS41 powder kit working solution.")
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                onClick = onConfirm
            ) {
                Text("Reset to 0")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
internal fun MaxRollsDialog(current: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var input by remember { mutableStateOf(current.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kit & Watch Settings") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("CineStill rates the 1-quart kit for up to 24 rolls. You can set a lower target (e.g. 16 or 20) if storing chemicals longer.")
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.filter { char -> char.isDigit() } },
                    label = { Text("Max Rolls (Default: 24)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                WatchCompanionSettingsSection(mode = TimerMode.C41)
            }
        },
        confirmButton = {
            Button(onClick = { onSave(input.toIntOrNull() ?: 24) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
internal fun BlixFinishedDialog(notice: BlixNotice, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(SharedR.drawable.ic_check_circle), contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(if (notice.rollCounted) "Development Cycle Finished!" else "Blix Finished") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (notice.rollCounted) "Roll counter automatically incremented: Roll #${notice.rollNumber} has been logged."
                    else "No roll was counted because the Developer timer did not finish first. Use +1 Roll if this was a real roll.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "Proceed to Final Wash (3 min) and Stabilizer (1 min).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Continue to Wash")
            }
        }
    )
}
