package com.example.notitime

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat

class ScreenTimeService : Service() {

    private val silentChannelId = "notitime_live"
    private val alertChannelId = "notitime_alert"
    private val liveNotifId = 1

    private var alertIntervalMinutes = 60L
    private var lastAlertBlock = 0L

    private val updateTimer = Handler(Looper.getMainLooper())

    private val refreshTask = object : Runnable {
        override fun run() {
            updateNotification()
            updateTimer.postDelayed(this, 60_000L)
        }
    }

    private val revertToLiveTask = Runnable {
        val usedMinutes = getTodayScreenTimeMinutes(this)
        val notifManager = getSystemService(NotificationManager::class.java)
        notifManager.notify(liveNotifId, buildNotif(usedMinutes, isAlert = false))
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    updateTimer.removeCallbacks(refreshTask)
                    updateTimer.removeCallbacks(revertToLiveTask)
                }
                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT -> {
                    updateNotification()
                    updateTimer.removeCallbacks(refreshTask)
                    updateTimer.postDelayed(refreshTask, 60_000L)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val notifManager = getSystemService(NotificationManager::class.java)

        val silentChannel = NotificationChannel(
            silentChannelId,
            "Live Screen Time",
            NotificationManager.IMPORTANCE_LOW
        )
        val alertChannel = NotificationChannel(
            alertChannelId,
            "Interval Alerts",
            NotificationManager.IMPORTANCE_HIGH
        )

        notifManager.createNotificationChannel(silentChannel)
        notifManager.createNotificationChannel(alertChannel)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screenReceiver, filter)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prefs = getSharedPreferences("notitime_prefs", Context.MODE_PRIVATE)
        val savedInterval = prefs.getLong("interval_minutes", 60L)
        val chosenInterval = intent?.getLongExtra("interval_minutes", savedInterval) ?: savedInterval
        alertIntervalMinutes = chosenInterval.coerceAtLeast(1L)

        val usedMinutes = getTodayScreenTimeMinutes(this)
        lastAlertBlock = usedMinutes / alertIntervalMinutes

        val initialNotif = buildNotif(usedMinutes, isAlert = false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(liveNotifId, initialNotif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(liveNotifId, initialNotif)
        }

        isRunning = true
        updateTimer.removeCallbacks(refreshTask)
        updateTimer.removeCallbacks(revertToLiveTask)
        updateTimer.postDelayed(refreshTask, 60_000L)
        return START_STICKY
    }

    private fun updateNotification() {
        val usedMinutes = getTodayScreenTimeMinutes(this)
        val currentAlertBlock = usedMinutes / alertIntervalMinutes

        if (currentAlertBlock < lastAlertBlock) lastAlertBlock = 0L

        val notifManager = getSystemService(NotificationManager::class.java)
        updateTimer.removeCallbacks(revertToLiveTask)

        if (currentAlertBlock > lastAlertBlock) {
            lastAlertBlock = currentAlertBlock
            // Pop up "Time Check!" on the same ID
            notifManager.notify(liveNotifId, buildNotif(usedMinutes, isAlert = true))
            // Flip back to "Today's Screen Time" after 5 seconds
            updateTimer.postDelayed(revertToLiveTask, 5_000L)
        } else {
            notifManager.notify(liveNotifId, buildNotif(usedMinutes, isAlert = false))
        }
    }

    private fun buildNotif(usedMinutes: Long, isAlert: Boolean): Notification {
        val chosenChannel = if (isAlert) alertChannelId else silentChannelId
        val titleText = if (isAlert) "Time Check!" else "Today's Screen Time"

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, chosenChannel)
            .setContentTitle(titleText)
            .setContentText("${formatDuration(usedMinutes)} used")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(!isAlert)
            .build()
    }

    override fun onDestroy() {
        updateTimer.removeCallbacks(refreshTask)
        updateTimer.removeCallbacks(revertToLiveTask)
        unregisterReceiver(screenReceiver)
        isRunning = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        @Volatile
        var isRunning = false
    }
}