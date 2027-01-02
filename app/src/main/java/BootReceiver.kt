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

        try {
            ContextCompat.startForegroundService(
                context,
                Intent(context, ScreenTimeService::class.java)
            )
        } catch (_: Exception) {
            // MainActivity will restart tracking on next open
        }
    }
}