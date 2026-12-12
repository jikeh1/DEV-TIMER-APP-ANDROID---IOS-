package com.example.devtimera.wear

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ProgressIndicatorDefaults
import androidx.wear.compose.material3.Text
import com.example.devtimera.AgitationSchedule
import com.example.devtimera.KeepScreenOn
import com.example.devtimera.TimerMode
import com.example.devtimera.TimerSyncPayload
import com.example.devtimera.formatSeconds
import com.example.devtimera.shared.R as SharedR

private val WatchColorScheme = ColorScheme(
    primary = Color(0xFF90CAF9),
    onPrimary = Color(0xFF0A1929),
    secondary = Color(0xFF81C784),
    onSecondary = Color(0xFF0B2410),
    background = Color.Black,
    onBackground = Color(0xFFF3F4F6),
    surfaceContainer = Color(0xFF1C1E24),
    onSurface = Color(0xFFF3F4F6),
    onSurfaceVariant = Color(0xFF9CA3AF),
    error = Color(0xFFEF9A9A)
)

class WearMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WatchTimerSession.init(this)
        if (savedInstanceState == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
        }
        setContent {
            MaterialTheme(colorScheme = WatchColorScheme) {
                WearDevTimerApp()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        WatchTimerSession.startListening()
    }

    override fun onStop() {
        WatchTimerSession.stopListening()
        super.onStop()
    }
}

@Composable
private fun WearDevTimerApp() {
    val payload = WatchTimerSession.activePayload
    val remainingSeconds = WatchTimerSession.timer.remainingSeconds
    val running = WatchTimerSession.timer.running
    val finished = WatchTimerSession.finishedBanner
    val connected = WatchTimerSession.phoneConnected
    val buzzEnabled = WatchTimerSession.agitationBuzzEnabled
    val schedule = WatchTimerSession.currentSchedule()

    KeepScreenOn(running)

    if (payload == null) {
        WaitingForPhoneScreen(connected = connected)
        return
    }

    val total = payload.durationSeconds.coerceAtLeast(1)
    val progress = (remainingSeconds.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val accentColor = when {
        finished -> Color(0xFF81C784)
        payload.mode == TimerMode.C41 -> Color(0xFF66BB6A)
        else -> Color(0xFF90CAF9)
    }
    val pagerState = rememberPagerState(pageCount = { 2 })

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        CircularProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxSize()
                .padding(2.dp),
            colors = ProgressIndicatorDefaults.colors(
                indicatorColor = accentColor,
                trackColor = Color(0xFF1E2027)
            ),
            strokeWidth = 4.dp
        )

        VerticalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            if (page == 0) {
                MinimalTimerFace(
                    payload = payload,
                    remainingSeconds = remainingSeconds,
                    running = running,
                    finished = finished,
                    buzzEnabled = buzzEnabled,
                    schedule = schedule,
                    accentColor = accentColor
                )
            } else {
                TimerDetailsPage(
                    payload = payload,
                    buzzEnabled = buzzEnabled,
                    schedule = schedule,
                    connected = connected,
                    accentColor = accentColor
                )
            }
        }
    }
}

/** Page 0: Minimal, zero-scroll timer view centered inside the circular display. */
@Composable
private fun MinimalTimerFace(
    payload: TimerSyncPayload,
    remainingSeconds: Int,
    running: Boolean,
    finished: Boolean,
    buzzEnabled: Boolean,
    schedule: AgitationSchedule,
    accentColor: Color
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = payload.title,
            color = Color(0xFFB8C0CC),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = if (finished && remainingSeconds == 0) "DONE" else formatSeconds(remainingSeconds),
            color = accentColor,
            style = TextStyle(
                fontSize = 42.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircleIconButton(
                drawableRes = if (running) SharedR.drawable.ic_pause else SharedR.drawable.ic_play,
                contentDescription = if (running) "Pause" else "Start",
                containerColor = accentColor,
                contentColor = Color.Black,
                onClick = { WatchTimerSession.toggleWatchTimer() }
            )
            CircleIconButton(
                drawableRes = SharedR.drawable.ic_refresh,
                contentDescription = "Reset",
                containerColor = Color(0xFF23262F),
                contentColor = Color.White,
                onClick = { WatchTimerSession.resetWatchTimer() }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = if (buzzEnabled && schedule.isActive) "${schedule.formatCompact()} • ↓" else "details ↓",
            color = Color(0xFF6B7280),
            fontSize = 10.sp,
            textAlign = TextAlign.Center
        )
    }
}

/** Page 1: Scrollable details, agitation instructions, and +/- timing calibration on wrist. */
@Composable
private fun TimerDetailsPage(
    payload: TimerSyncPayload,
    buzzEnabled: Boolean,
    schedule: AgitationSchedule,
    connected: Boolean,
    accentColor: Color
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = if (payload.mode == TimerMode.C41) "C-41" else "B&W",
            color = accentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = payload.subtitle,
            color = Color.White,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
        if (payload.agitation.isNotBlank()) {
            Text(
                text = payload.agitation,
                color = Color(0xFF90CAF9),
                fontSize = 11.sp,
                textAlign = TextAlign.Center
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(20.dp))
                .background(if (buzzEnabled) Color(0xFF1F3325) else Color(0xFF1E2027))
                .clickable { WatchTimerSession.setAgitationBuzz(!buzzEnabled) }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (buzzEnabled) "Buzz: ON (${schedule.formatCompact()})" else "Buzz: OFF",
                color = if (buzzEnabled) Color(0xFF81C784) else Color(0xFFB8C0CC),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
        }
        if (buzzEnabled) {
            WatchStepAdjustRow(
                label = "First",
                valueText = if (schedule.firstBuzzSeconds == 0) "Off" else "${schedule.firstBuzzSeconds}s",
                onMinus = { WatchTimerSession.adjustFirstBuzz(-5) },
                onPlus = { WatchTimerSession.adjustFirstBuzz(5) }
            )
            WatchStepAdjustRow(
                label = "Every",
                valueText = if (schedule.intervalSeconds == 0) "Once" else "${schedule.intervalSeconds}s",
                onMinus = { WatchTimerSession.adjustInterval(-5) },
                onPlus = { WatchTimerSession.adjustInterval(5) }
            )
        }
        Text(
            text = if (connected) "Synced with phone" else "Standalone on watch",
            color = Color(0xFF6B7280),
            fontSize = 10.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun WatchStepAdjustRow(
    label: String,
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(0.92f),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Color(0xFF23262F))
                .clickable(onClick = onMinus),
            contentAlignment = Alignment.Center
        ) {
            Text("-5", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(
            text = "$label: $valueText",
            color = Color(0xFFD1D5DB),
            fontSize = 11.sp,
            textAlign = TextAlign.Center
        )
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Color(0xFF23262F))
                .clickable(onClick = onPlus),
            contentAlignment = Alignment.Center
        ) {
            Text("+5", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun CircleIconButton(
    drawableRes: Int,
    contentDescription: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(containerColor)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(drawableRes),
            contentDescription = contentDescription,
            tint = contentColor,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun WaitingForPhoneScreen(connected: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(SharedR.drawable.ic_watch),
            contentDescription = null,
            tint = Color(0xFF90CAF9),
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Dev Timer",
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (connected) "Tap Send to Watch on phone" else "Open app on phone to send timer",
            color = Color(0xFF9CA3AF),
            fontSize = 11.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF23262F))
                .clickable { WatchTimerSession.fetchLatestFromPhone() }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(SharedR.drawable.ic_sync),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
            Text("Sync", color = Color.White, fontSize = 12.sp)
        }
    }
}
