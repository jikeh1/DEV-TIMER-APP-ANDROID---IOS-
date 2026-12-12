package com.example.devtimera.ui.bw

import android.content.Context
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.devtimera.AppSessions
import com.example.devtimera.TimerMode
import com.example.devtimera.data.queryDirectGemini
import com.example.devtimera.domain.DevelopmentChart
import com.example.devtimera.domain.adjustedMinutes
import com.example.devtimera.domain.availableDevelopers
import com.example.devtimera.domain.availableFilms
import com.example.devtimera.domain.calculatePhotographicTime
import com.example.devtimera.domain.celsiusFrom
import com.example.devtimera.domain.datasheetAgitationSchedule
import com.example.devtimera.domain.dilutionsFor
import com.example.devtimera.domain.displayTemperature
import com.example.devtimera.domain.getAgitationRegimen
import com.example.devtimera.shared.R as SharedR
import com.example.devtimera.timer.BwTimerSpec
import com.example.devtimera.ui.common.Selector
import com.example.devtimera.ui.common.SendToWatchRow
import com.example.devtimera.ui.common.TimerOverlay
import kotlin.math.roundToInt

@Composable
fun BwScreen(onOpenUrl: (String) -> Unit) {
    val entries = DevelopmentChart.entries
    val session = AppSessions.bw
    var settingsOpen by remember { mutableStateOf(false) }
    var washGuideVisible by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("devtimer_prefs", Context.MODE_PRIVATE) }
    var geminiApiKey by remember { mutableStateOf(prefs.getString("gemini_api_key", "") ?: "") }

    val film = session.selectedFilm
    val developer = session.selectedDeveloper
    val availableDilutions = remember(film, developer) { dilutionsFor(film, developer) }
    val dilution = session.selectedDilution.takeIf { it in availableDilutions }
        ?: availableDilutions.firstOrNull() ?: "1:1"
    LaunchedEffect(film, developer) {
        if (session.selectedDilution !in availableDilutions) {
            session.selectedDilution = availableDilutions.firstOrNull() ?: "1:1"
        }
    }
    val entry = entries.find { it.film == film && it.developer == developer && it.dilution == dilution }
    val unit = session.unit
    val stops = session.stops
    val isRotary = session.isRotary
    val temperatureC = celsiusFrom(session.temperature, unit)
    // Temperature is rounded so that switching between °C and °F does not count as a change
    val selectionKey = listOf<Any>(film, developer, dilution, (temperatureC * 10).roundToInt(), stops, isRotary)
    // A result for other settings is never shown or timed
    val aiResult = session.latestAiResult.takeIf { session.aiKey == selectionKey }
    val minutes = entry?.let { adjustedMinutes(it, temperatureC, stops, isRotary) }
        ?: aiResult?.takeIf { it.found }?.developmentMinutes
        ?: 0.0
    val hasDevelopmentTime = entry != null || aiResult?.found == true

    val remainingSeconds = session.timer.remainingSeconds
    val running = session.timer.running
    val timerSeconds = if (hasDevelopmentTime) (minutes * 60).roundToInt() else 0
    val agitationText = getAgitationRegimen(developer, dilution, isRotary)
    val datasheetSchedule = datasheetAgitationSchedule(developer, dilution, isRotary)
    LaunchedEffect(selectionKey, timerSeconds, agitationText, datasheetSchedule, unit) {
        session.updateSpec(
            BwTimerSpec(
                key = selectionKey,
                title = film,
                subtitle = "$developer ($dilution) • ${displayTemperature(temperatureC, unit)}",
                agitation = agitationText,
                durationSeconds = timerSeconds,
                datasheetSchedule = datasheetSchedule
            )
        )
    }
    fun resetTimer() = session.resetTimer(selectionKey, timerSeconds)
    fun toggleTimer() = session.toggleTimer(selectionKey, timerSeconds)

    fun startLookup() {
        // The lambdas use the values of this moment, so later changes do not alter a lookup in progress
        val apiKey = geminiApiKey.trim()
        session.lookup(
            key = selectionKey,
            offline = { calculatePhotographicTime(film, developer, dilution, temperatureC, stops, isRotary) },
            online = if (apiKey.isBlank()) null else {
                { queryDirectGemini(apiKey, film, developer, dilution, temperatureC, stops, isRotary) }
            }
        )
    }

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
            Column {
                Text("B&W Dev Timer", style = MaterialTheme.typography.headlineLarge)
                Text("Black & white film chemistry calculator", style = MaterialTheme.typography.bodyMedium)
            }
            IconButton(onClick = { settingsOpen = true }) {
                Icon(painterResource(SharedR.drawable.ic_settings), contentDescription = "Settings")
            }
        }

        Selector("Film stock", film, availableFilms) { session.selectedFilm = it }
        Selector("Developer", developer, availableDevelopers) { chosen ->
            session.selectedDeveloper = chosen
            session.selectedDilution = entries
                .firstOrNull { it.film == film && it.developer == chosen }
                ?.dilution
                ?: ""
        }
        Selector("Dilution", dilution, availableDilutions) { session.selectedDilution = it }

        TemperatureCard(session, temperatureC)
        AgitationCard(session, developer, dilution)
        PushPullCard(session)

        LookupSection(
            askingGemini = session.aiLoading && session.aiKey == selectionKey,
            inChart = entry != null,
            hasApiKey = geminiApiKey.isNotBlank(),
            result = aiResult,
            error = session.aiError.takeIf { session.aiKey == selectionKey },
            onLookup = { startLookup() },
            onOpenUrl = onOpenUrl
        )

        DevelopmentTimeCard(entry, aiResult, minutes, hasDevelopmentTime, isRotary, unit)

        TimerControls(
            running = running,
            canStart = hasDevelopmentTime,
            remainingSeconds = remainingSeconds,
            isCurrent = session.timerKey == selectionKey,
            onToggle = {
                toggleTimer()
                if (session.timer.running) session.timerOverlayVisible = true
            },
            onReset = { resetTimer() },
            onEnlarge = { session.timerOverlayVisible = true }
        )

        SendToWatchRow(mode = TimerMode.BW, enabled = hasDevelopmentTime)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { onOpenUrl(entry?.sourceUrl ?: DevelopmentChart.sourceUrl) },
                modifier = Modifier.weight(1f)
            ) {
                Icon(painterResource(SharedR.drawable.ic_open_in_browser), contentDescription = null)
                Text(if (entry != null) " Primary Datasheet" else " Massive Dev Chart")
            }
            OutlinedButton(
                onClick = { washGuideVisible = true },
                modifier = Modifier.weight(1f)
            ) {
                Icon(painterResource(SharedR.drawable.ic_info), contentDescription = null)
                Text(" Archival Wash")
            }
        }

        Text(
            "Sources: Official Kodak, Ilford, Foma, Fujifilm, Rollei, Adox & CineStill datasheets, Covington HC-110, RH Designs ProcessMaster II, Belinda Jiao, and Digitaltruth.",
            style = MaterialTheme.typography.bodySmall
        )
    }

    if (settingsOpen) {
        AiSettingsDialog(
            apiKey = geminiApiKey,
            onApiKeyChange = {
                geminiApiKey = it
                prefs.edit().putString("gemini_api_key", it).apply()
            },
            onDismiss = { settingsOpen = false }
        )
    }

    if (washGuideVisible) {
        WashGuideDialog(onDismiss = { washGuideVisible = false })
    }

    if (session.timerOverlayVisible && (hasDevelopmentTime || remainingSeconds > 0)) {
        TimerOverlay(
            remainingSeconds = remainingSeconds,
            running = running,
            onDismiss = { session.timerOverlayVisible = false },
            onToggle = { toggleTimer() },
            onReset = { resetTimer() },
            closeLabel = "Close",
            timeLabel = "Remaining time"
        )
    }
}
