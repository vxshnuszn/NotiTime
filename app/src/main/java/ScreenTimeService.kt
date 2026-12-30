package com.example.notitime

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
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
            val usedMinutes = getTodayScreenTimeMinutes(this@ScreenTimeService)
            val currentAlertBlock = usedMinutes / alertIntervalMinutes

            if (currentAlertBlock < lastAlertBlock) lastAlertBlock = 0L

            val shouldAlert = currentAlertBlock > lastAlertBlock
            if (shouldAlert) {
                lastAlertBlock = currentAlertBlock
            }

            val notifManager = getSystemService(NotificationManager::class.java)
            notifManager.notify(liveNotifId, buildNotif(usedMinutes, shouldAlert))

            updateTimer.postDelayed(this, 60_000L)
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
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val chosenInterval = intent?.getLongExtra("interval_minutes", 60L) ?: 60L
        alertIntervalMinutes = chosenInterval.coerceAtLeast(1L)

        val usedMinutes = getTodayScreenTimeMinutes(this)
        lastAlertBlock = usedMinutes / alertIntervalMinutes

        startForeground(liveNotifId, buildNotif(usedMinutes, shouldAlert = false))
        updateTimer.removeCallbacks(refreshTask)
        updateTimer.postDelayed(refreshTask, 60_000L)
        return START_STICKY
    }

    private fun buildNotif(usedMinutes: Long, shouldAlert: Boolean): Notification {
        val chosenChannel = if (shouldAlert) alertChannelId else silentChannelId
        val titleText = if (shouldAlert) "Time Check!" else "Today's Screen Time"

        return NotificationCompat.Builder(this, chosenChannel)
            .setContentTitle(titleText)
            .setContentText("$usedMinutes min used")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setOngoing(true)
            .setOnlyAlertOnce(!shouldAlert)
            .build()
    }

    override fun onDestroy() {
        updateTimer.removeCallbacks(refreshTask)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}