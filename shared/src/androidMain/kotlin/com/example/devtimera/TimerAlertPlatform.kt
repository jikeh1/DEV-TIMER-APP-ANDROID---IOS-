package com.example.devtimera

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

private const val CHANNEL_ID = "timer_finished"
private const val EXTRA_ID = "timer_id"
private const val EXTRA_MESSAGE = "timer_message"
private val VIBRATION = longArrayOf(0, 600, 300, 600, 300, 600)
private val INVERSION_VIBRATION = longArrayOf(0, 180, 90, 180)

private fun openAppIntent(context: Context): PendingIntent {
    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        ?: Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName)
    launch.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
    return PendingIntent.getActivity(
        context,
        0,
        launch,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

class AndroidTimerAlarm(private val context: Context, private val id: Int) : TimerAlarm {
    private val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun alarmIntent(message: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        id,
        Intent(context, TimerAlarmReceiver::class.java)
            .putExtra(EXTRA_ID, id)
            .putExtra(EXTRA_MESSAGE, message),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    override fun schedule(delayMs: Long, message: String) {
        NotificationManagerCompat.from(context).cancel(id)
        val at = System.currentTimeMillis() + delayMs
        val operation = alarmIntent(message)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
            alarms.setAlarmClock(AlarmManager.AlarmClockInfo(at, openAppIntent(context)), operation)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
        }
    }

    override fun cancel() {
        alarms.cancel(alarmIntent(""))
    }
}

class TimerAlarmReceiver : BroadcastReceiver() {
    @SuppressLint("MissingPermission") // areNotificationsEnabled() is false without the permission
    override fun onReceive(context: Context, intent: Intent) {
        vibrateAlert(context)
        val notifications = NotificationManagerCompat.from(context)
        if (!notifications.areNotificationsEnabled()) {
            playFallbackTone()
            return
        }
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Timer finished", NotificationManager.IMPORTANCE_HIGH)
            channel.setSound(sound, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
            channel.enableVibration(true)
            channel.vibrationPattern = VIBRATION
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Time is up")
            .setContentText(intent.getStringExtra(EXTRA_MESSAGE))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setSound(sound, AudioManager.STREAM_ALARM) // Android 7; newer versions use the channel
            .setVibrate(VIBRATION)
            .setContentIntent(openAppIntent(context))
            .setAutoCancel(true)
            .build()
        notifications.notify(intent.getIntExtra(EXTRA_ID, 0), notification)
    }

    @Suppress("DEPRECATION")
    private fun vibrateAlert(context: Context) = vibratePattern(context, VIBRATION)

    private fun playFallbackTone() {
        try {
            val tone = ToneGenerator(AudioManager.STREAM_ALARM, ToneGenerator.MAX_VOLUME)
            tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 2000)
            Handler(Looper.getMainLooper()).postDelayed({ tone.release() }, 2500)
        } catch (_: RuntimeException) {
            // Some devices cannot create a tone generator; vibration still runs
        }
    }
}

/** Short double-pulse haptic cue used on the watch every 30s for film inversion agitation. */
fun vibrateInversionCue(context: Context) = vibratePattern(context, INVERSION_VIBRATION)

@Suppress("DEPRECATION")
private fun vibratePattern(context: Context, pattern: LongArray) {
    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
    } else {
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
    } else {
        vibrator.vibrate(pattern, -1)
    }
}

@Composable
fun KeepScreenOn(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, enabled) {
        view.keepScreenOn = enabled
        onDispose { view.keepScreenOn = false }
    }
}
