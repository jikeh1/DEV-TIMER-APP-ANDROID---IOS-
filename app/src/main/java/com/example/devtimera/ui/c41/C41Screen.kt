package com.example.devtimera.ui.c41

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.devtimera.AppSessions
import com.example.devtimera.TimerMode
import com.example.devtimera.domain.CineStillCs41Kinetics
import com.example.devtimera.shared.R as SharedR
import com.example.devtimera.ui.common.SendToWatchRow
import com.example.devtimera.ui.common.TimerOverlay

@Composable
fun C41Screen(onOpenUrl: (String) -> Unit) {
    val session = AppSessions.c41
    val currentStage = session.stage
    val remainingSeconds = session.timer.remainingSeconds
    val running = session.timer.running
    var resetDialogVisible by remember { mutableStateOf(false) }
    var maxRollsDialogVisible by remember { mutableStateOf(false) }

    // Reload the timer when the settings behind it change
    LaunchedEffect(session.stageIndex, session.stageSeconds) { session.syncTimer() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("CineStill CS41", style = MaterialTheme.typography.headlineLarge)
                Text("Color negative 2-bath powder kit timer", style = MaterialTheme.typography.bodyMedium)
            }
            IconButton(onClick = { maxRollsDialogVisible = true }) {
                Icon(painterResource(SharedR.drawable.ic_settings), contentDescription = "Kit Capacity Settings")
            }
        }

        BatchTrackerCard(session, onReset = { resetDialogVisible = true })
        ProcessSettingsCard(session)
        StageCard(session)
        StageTimer(session)
        SendToWatchRow(mode = TimerMode.C41, label = " Send Stage to Watch")

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onOpenUrl(CineStillCs41Kinetics.INSTRUCTIONS_URL) },
                modifier = Modifier.weight(1f)
            ) {
                Icon(painterResource(SharedR.drawable.ic_open_in_browser), contentDescription = null)
                Text(" CS41 PDF")
            }
            OutlinedButton(
                onClick = { onOpenUrl(CineStillCs41Kinetics.RICHARD_SUMILANG_URL) },
                modifier = Modifier.weight(1f)
            ) {
                Icon(painterResource(SharedR.drawable.ic_open_in_browser), contentDescription = null)
                Text(" Sumilang Chart")
            }
        }
    }

    if (resetDialogVisible) {
        ResetBatchDialog(
            onConfirm = {
                session.updateRolls(0)
                resetDialogVisible = false
            },
            onDismiss = { resetDialogVisible = false }
        )
    }

    if (maxRollsDialogVisible) {
        MaxRollsDialog(
            current = session.maxRolls,
            onSave = {
                session.updateMaxRolls(it)
                maxRollsDialogVisible = false
            },
            onDismiss = { maxRollsDialogVisible = false }
        )
    }

    session.blixNotice?.let { notice ->
        BlixFinishedDialog(notice, onDismiss = { session.blixNotice = null })
    }

    if (session.timerOverlayVisible) {
        TimerOverlay(
            remainingSeconds = remainingSeconds,
            running = running,
            onDismiss = { session.timerOverlayVisible = false },
            onToggle = { session.toggleTimer() },
            onReset = { session.resetTimer() },
            closeLabel = "Minimize",
            advice = currentStage.agitationAdvice,
            toggleWeight = 1.5f
        ) {
            Column {
                Text(currentStage.title, style = MaterialTheme.typography.titleLarge)
                Text("Roll #${session.rollsProcessed + 1} (${session.rollsProcessed} processed)", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
