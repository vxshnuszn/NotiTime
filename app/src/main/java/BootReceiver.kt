package com.example.notitime

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return

        val prefs = context.getSharedPreferences("notitime_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("is_tracking", false)) return
        if (!hasUsageAccess(context)) return

        val notifAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        if (!notifAllowed) return

        val interval = prefs.getLong("interval_minutes", 60L).coerceIn(1L, 99L * 60L + 59L)
        val serviceIntent = Intent(context, ScreenTimeService::class.java)
            .putExtra("interval_minutes", interval)
        try {
            ContextCompat.startForegroundService(context, serviceIntent)
        } catch (_: Exception) {
            // MainActivity will restart tracking on next open
        }
    }
}