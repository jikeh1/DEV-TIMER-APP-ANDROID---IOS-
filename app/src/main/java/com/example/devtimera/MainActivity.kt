package com.example.devtimera

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.devtimera.ui.bw.BwScreen
import com.example.devtimera.ui.c41.C41Screen
import com.example.devtimera.ui.theme.DevTimerATheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppSessions.init(this)
        // Needed on Android 13+ for the "time is up" alert
        if (savedInstanceState == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        setContent {
            DevTimerATheme(darkTheme = true, dynamicColor = false) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainAppScaffold { url -> openUrl(url) }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AppSessions.refreshWatchConnection()
    }

    // Settings such as film or temperature do not trigger a timer sync, so save them on leaving
    override fun onStop() {
        AppSessions.saveSessions()
        super.onStop()
    }

    private fun openUrl(url: String) {
        val target = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
    }
}

@Composable
fun MainAppScaffold(onOpenUrl: (String) -> Unit) {
    val context = LocalContext.current
    val navPrefs = remember { context.getSharedPreferences("devtimer_nav_prefs", Context.MODE_PRIVATE) }
    var selectedTab by remember { mutableIntStateOf(navPrefs.getInt("selected_tab", 0)) }

    KeepScreenOn(AppSessions.bw.timer.running || AppSessions.c41.timer.running)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
    ) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth()
        ) {
            listOf("B&W Developer", "Color C-41 (CS41)").forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = {
                        selectedTab = index
                        navPrefs.edit().putInt("selected_tab", index).apply()
                    },
                    text = { Text(title) }
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (selectedTab == 0) {
                BwScreen(onOpenUrl)
            } else {
                C41Screen(onOpenUrl)
            }
        }
    }
}
