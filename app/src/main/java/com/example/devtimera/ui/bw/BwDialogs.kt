package com.example.devtimera.ui.bw

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.devtimera.TimerMode
import com.example.devtimera.data.testGeminiApiKey
import com.example.devtimera.domain.ILFORD_ARCHIVAL_WASH_STEPS
import com.example.devtimera.ui.common.WatchCompanionSettingsSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun AiSettingsDialog(apiKey: String, onApiKeyChange: (String) -> Unit, onDismiss: () -> Unit) {
    var testStatus by remember { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Settings", style = MaterialTheme.typography.titleLarge)
                Text(
                    "DevTimer works offline using its built-in chart and calculator. You can add a Gemini API key to ask Google's AI as well.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = onApiKeyChange,
                    label = { Text("Gemini API Key (optional)") },
                    supportingText = {
                        if (apiKey.isNotBlank()) {
                            val preview = if (apiKey.length > 12) "${apiKey.take(6)}...${apiKey.takeLast(6)}" else apiKey
                            Text("Key saved: $preview (${apiKey.length} chars)")
                        } else {
                            Text("Paste key from Google AI Studio (starts with AQ. or AIza)")
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                testStatus?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (it.startsWith("Success")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        enabled = apiKey.isNotBlank(),
                        onClick = {
                            coroutineScope.launch {
                                testStatus = "Verifying Gemini key with Google..."
                                val (_, message) = withContext(Dispatchers.IO) { testGeminiApiKey(apiKey) }
                                testStatus = message
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Test key")
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Done")
                    }
                }
                WatchCompanionSettingsSection(mode = TimerMode.BW)
            }
        }
    }
}

@Composable
internal fun WashGuideDialog(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Ilford Archival Wash Method", style = MaterialTheme.typography.titleLarge)
                Text(
                    "This 3-stage inversion sequence achieves archival permanence while conserving water:",
                    style = MaterialTheme.typography.bodySmall
                )
                ILFORD_ARCHIVAL_WASH_STEPS.forEach { step ->
                    Text("• $step", style = MaterialTheme.typography.bodyMedium)
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Close")
                }
            }
        }
    }
}
