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
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class ScreenTimeService : Service() {

    private val silentChannelId = "notitime_live"
    private val alertChannelId = "notitime_alert"
    private val liveNotifId = 1
    private val alertNotifId = 2

    private var alertIntervalMinutes = 60L
    private var lastAlertBlock = 0L
    private var hasSeededAlertBlock = false

    @Volatile
    private var isServiceDestroyed = false

    @Volatile
    private var isQueryInFlight = false

    private val prefs by lazy { getSharedPreferences("notitime_prefs", Context.MODE_PRIVATE) }
    private val updateTimer = Handler(Looper.getMainLooper())
    private val bgExecutor = Executors.newSingleThreadExecutor()

    private val refreshTask = object : Runnable {
        override fun run() {
            updateNotification()
            updateTimer.postDelayed(this, 60_000L)
        }
    }

    private val clearAlertTask = Runnable {
        getSystemService(NotificationManager::class.java)?.cancel(alertNotifId)
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    updateTimer.removeCallbacks(refreshTask)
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
        alertIntervalMinutes = chosenInterval.coerceIn(1L, 99L * 60L + 59L)
        hasSeededAlertBlock = false

        val today = LocalDate.now().toString()
        val cachedMinutes = if (prefs.getString("last_used_date", null) == today) {
            prefs.getLong("last_used_minutes", 0L).coerceAtLeast(0L)
        } else {
            0L
        }

        val initialNotif = if (hasUsageAccess(this)) {
            buildNotif(cachedMinutes, getTodayReminderCount(), isAlert = false)
        } else {
            buildPermissionMissingNotif()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(liveNotifId, initialNotif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(liveNotifId, initialNotif)
        }

        isServiceDestroyed = false
        isRunning = true
        updateNotification()
        updateTimer.removeCallbacks(refreshTask)
        updateTimer.postDelayed(refreshTask, 60_000L)
        return START_STICKY
    }

    private fun updateNotification() {
        if (isServiceDestroyed) return
        val appCtx = applicationContext
        if (!hasUsageAccess(appCtx)) {
            getSystemService(NotificationManager::class.java)
                ?.notify(liveNotifId, buildPermissionMissingNotif())
            return
        }

        if (isQueryInFlight || bgExecutor.isShutdown) return
        isQueryInFlight = true
        try {
            bgExecutor.execute {
                val usedMinutes = try {
                    if (hasUsageAccess(appCtx)) getTodayScreenTimeMinutes(appCtx) else null
                } finally {
                    isQueryInFlight = false
                }
                updateTimer.post {
                    if (isServiceDestroyed) return@post
                    val notifManager = getSystemService(NotificationManager::class.java) ?: return@post
                    if (usedMinutes == null) {
                        notifManager.notify(liveNotifId, buildPermissionMissingNotif())
                        return@post
                    }
                    applyUsageUpdate(notifManager, usedMinutes)
                }
            }
        } catch (_: RejectedExecutionException) {
            isQueryInFlight = false
        }
    }

    private fun applyUsageUpdate(notifManager: NotificationManager, usedMinutes: Long) {
        val today = LocalDate.now().toString()
        if (prefs.getString("last_used_date", null) != today ||
            prefs.getLong("last_used_minutes", -1L) != usedMinutes
        ) {
            prefs.edit()
                .putString("last_used_date", today)
                .putLong("last_used_minutes", usedMinutes)
                .apply()
        }

        val currentAlertBlock = usedMinutes / alertIntervalMinutes
        if (!hasSeededAlertBlock) {
            lastAlertBlock = currentAlertBlock
            hasSeededAlertBlock = true
            notifManager.notify(
                liveNotifId,
                buildNotif(usedMinutes, getTodayReminderCount(), isAlert = false)
            )
            return
        }

        // Reset block counter after midnight rollover
        if (currentAlertBlock < lastAlertBlock) lastAlertBlock = 0L

        if (currentAlertBlock > lastAlertBlock) {
            lastAlertBlock = currentAlertBlock
            val reminderCount = incrementTodayReminderCount()

            notifManager.notify(
                liveNotifId,
                buildNotif(usedMinutes, reminderCount, isAlert = false)
            )
            notifManager.notify(
                alertNotifId,
                buildNotif(usedMinutes, reminderCount, isAlert = true)
            )
            updateTimer.removeCallbacks(clearAlertTask)
            updateTimer.postDelayed(clearAlertTask, 5_000L)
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

    private fun openAppPendingIntent(): PendingIntent {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildPermissionMissingNotif(): Notification {
        return NotificationCompat.Builder(this, silentChannelId)
            .setContentTitle("Usage access needed")
            .setContentText("Open NotiTime to re-enable Usage Access")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentIntent(openAppPendingIntent())
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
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

        val builder = NotificationCompat.Builder(this, chosenChannel)
            .setContentTitle(titleText)
            .setContentText(styledBody)
            .setSubText("Reminded $reminderCount $timeLabel")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentIntent(openAppPendingIntent())
            .setPriority(if (isAlert) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
            .setOngoing(!isAlert)
            .setAutoCancel(isAlert)
            .setOnlyAlertOnce(!isAlert)

        if (isAlert) {
            builder.setTimeoutAfter(5_000L)
        }

        return builder.build()
    }

    override fun onDestroy() {
        isServiceDestroyed = true
        isRunning = false
        updateTimer.removeCallbacksAndMessages(null)
        bgExecutor.shutdownNow()
        getSystemService(NotificationManager::class.java)?.cancel(alertNotifId)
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