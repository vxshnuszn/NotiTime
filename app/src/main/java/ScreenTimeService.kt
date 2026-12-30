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
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import androidx.core.app.NotificationCompat
import java.time.LocalDate

class ScreenTimeService : Service() {

    private val silentChannelId = "notitime_live"
    private val alertChannelId = "notitime_alert"
    private val liveNotifId = 1

    private var alertIntervalMinutes = 60L
    private var lastAlertBlock = 0L

    private val prefs by lazy { getSharedPreferences("notitime_prefs", Context.MODE_PRIVATE) }
    private val updateTimer = Handler(Looper.getMainLooper())

    private val refreshTask = object : Runnable {
        override fun run() {
            updateNotification()
            updateTimer.postDelayed(this, 60_000L)
        }
    }

    private val revertToLiveTask = Runnable {
        if (!isRunning) return@Runnable
        val usedMinutes = getTodayScreenTimeMinutes(this)
        val notifManager = getSystemService(NotificationManager::class.java) ?: return@Runnable
        notifManager.notify(
            liveNotifId,
            buildNotif(usedMinutes, getTodayReminderCount(), isAlert = false)
        )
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

        notifManager?.createNotificationChannel(silentChannel)
        notifManager?.createNotificationChannel(alertChannel)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screenReceiver, filter)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val savedInterval = prefs.getLong("interval_minutes", 60L)
        val chosenInterval = intent?.getLongExtra("interval_minutes", savedInterval) ?: savedInterval
        alertIntervalMinutes = chosenInterval.coerceAtLeast(1L)

        val usedMinutes = getTodayScreenTimeMinutes(this)
        lastAlertBlock = usedMinutes / alertIntervalMinutes

        val initialNotif = buildNotif(usedMinutes, getTodayReminderCount(), isAlert = false)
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

        // Reset block counter after midnight rollover
        if (currentAlertBlock < lastAlertBlock) lastAlertBlock = 0L

        val notifManager = getSystemService(NotificationManager::class.java) ?: return
        updateTimer.removeCallbacks(revertToLiveTask)

        if (currentAlertBlock > lastAlertBlock) {
            lastAlertBlock = currentAlertBlock
            val reminderCount = incrementTodayReminderCount()

            notifManager.notify(
                liveNotifId,
                buildNotif(usedMinutes, reminderCount, isAlert = true)
            )
            updateTimer.postDelayed(revertToLiveTask, 5_000L)
        } else {
            notifManager.notify(
                liveNotifId,
                buildNotif(usedMinutes, getTodayReminderCount(), isAlert = false)
            )
        }
    }

    private fun getTodayReminderCount(): Int {
        val today = LocalDate.now().toString()
        val savedDate = prefs.getString("reminder_date", null)
        return if (savedDate == today) prefs.getInt("reminder_count", 0) else 0
    }

    private fun incrementTodayReminderCount(): Int {
        val today = LocalDate.now().toString()
        val newCount = getTodayReminderCount() + 1
        prefs.edit()
            .putString("reminder_date", today)
            .putInt("reminder_count", newCount)
            .apply()
        return newCount
    }

    private fun buildNotif(usedMinutes: Long, reminderCount: Int, isAlert: Boolean): Notification {
        val chosenChannel = if (isAlert) alertChannelId else silentChannelId
        val titleText = if (isAlert) "Time Check!" else "Today's Screen Time"
        val timeLabel = if (reminderCount == 1) "time" else "times"

        val durationText = formatDuration(usedMinutes)
        val styledBody = SpannableString(durationText).apply {
            setSpan(
                StyleSpan(Typeface.BOLD),
                0,
                durationText.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }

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
            .setContentText(styledBody)
            .setSubText("Reminded $reminderCount $timeLabel")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(!isAlert)
            .build()
    }

    override fun onDestroy() {
        isRunning = false
        updateTimer.removeCallbacks(refreshTask)
        updateTimer.removeCallbacks(revertToLiveTask)
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: IllegalArgumentException) {
            // Receiver was already unregistered or never registered
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        @Volatile
        var isRunning = false
    }
}