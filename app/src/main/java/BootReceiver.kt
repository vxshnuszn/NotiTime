package com.example.notitime

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return

        val prefs = context.getSharedPreferences(NotiTimePrefs.NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(NotiTimePrefs.KEY_IS_TRACKING, false)) return
        if (!hasUsageAccess(context) || !hasNotificationPermission(context)) return

        val rawInterval = prefs.getLong(
            NotiTimePrefs.KEY_INTERVAL_MINUTES,
            NotiTimePrefs.DEFAULT_INTERVAL_MINUTES
        )
        val interval = NotiTimePrefs.clampInterval(rawInterval)
        val serviceIntent = Intent(context, ScreenTimeService::class.java)
            .putExtra(NotiTimePrefs.KEY_INTERVAL_MINUTES, interval)
        try {
            ContextCompat.startForegroundService(context, serviceIntent)
        } catch (_: Exception) {
            // MainActivity will restart tracking on next open
        }
    }
}