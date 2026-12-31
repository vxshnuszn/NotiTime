package com.example.notitime

import android.app.AlarmManager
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
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import java.time.LocalDate
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class ScreenTimeService : Service() {

    private val silentChannelId = "notitime_live_v3"
    private val alertChannelId = "notitime_alert"
    private val liveNotifId = 1
    private val alertNotifId = 2

    private var alertIntervalMinutes = NotiTimePrefs.DEFAULT_INTERVAL_MINUTES
    private var lastAlertBlock = 0L
    private var lastAlertDate = LocalDate.now().toString()
    private var hasSeededAlertBlock = false
    private var lastShownMinutes = -1L
    private var lastShownReminders = -1

    @Volatile
    private var isServiceDestroyed = false

    @Volatile
    private var isQueryInFlight = false

    private val prefs by lazy { getSharedPreferences(NotiTimePrefs.NAME, Context.MODE_PRIVATE) }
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
                Intent.ACTION_SCREEN_OFF -> updateTimer.removeCallbacks(refreshTask)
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
        notifManager?.deleteNotificationChannel("notitime_live")
        notifManager?.deleteNotificationChannel("notitime_live_v2")
        notifManager?.createNotificationChannel(
            NotificationChannel(
                silentChannelId,
                "Live Screen Time",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
            }
        )
        notifManager?.createNotificationChannel(
            NotificationChannel(alertChannelId, "Interval Alerts", NotificationManager.IMPORTANCE_HIGH)
        )

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screenReceiver, filter)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val isRepost = intent?.action == ACTION_REPOST_LIVE
        val isTrackingEnabled = prefs.getBoolean(NotiTimePrefs.KEY_IS_TRACKING, false)
        if (isRepost && (isRunning || !isTrackingEnabled)) {
            val today = LocalDate.now().toString()
            val cached = if (prefs.getString(NotiTimePrefs.KEY_LAST_USED_DATE, null) == today) {
                prefs.getLong(NotiTimePrefs.KEY_LAST_USED_MINUTES, 0L).coerceAtLeast(0L)
            } else {
                0L
            }
            val reminders = getTodayReminderCount(today)
            val hasAccess = hasUsageAccess(this)
            val notif = if (hasAccess) {
                buildNotif(cached, reminders, isAlert = false)
            } else {
                buildPermissionMissingNotif()
            }
            promoteToForeground(notif)
            if (!isRunning) {
                stopSelf()
                return START_NOT_STICKY
            }
            lastShownMinutes = if (hasAccess) cached else -1L
            lastShownReminders = if (hasAccess) reminders else -1
            return START_STICKY
        }

        val savedInterval = prefs.getLong(
            NotiTimePrefs.KEY_INTERVAL_MINUTES,
            NotiTimePrefs.DEFAULT_INTERVAL_MINUTES
        )
        val chosenInterval = intent?.getLongExtra(NotiTimePrefs.KEY_INTERVAL_MINUTES, savedInterval)
            ?: savedInterval
        alertIntervalMinutes = NotiTimePrefs.clampInterval(chosenInterval)
        hasSeededAlertBlock = false

        val today = LocalDate.now().toString()
        lastAlertDate = today
        val passedMinutes = intent?.getLongExtra("initial_minutes", -1L) ?: -1L
        val cachedMinutes = if (passedMinutes >= 0L) {
            passedMinutes
        } else if (prefs.getString(NotiTimePrefs.KEY_LAST_USED_DATE, null) == today) {
            prefs.getLong(NotiTimePrefs.KEY_LAST_USED_MINUTES, 0L).coerceAtLeast(0L)
        } else {
            0L
        }

        val initialReminders = getTodayReminderCount(today)
        val hasAccess = hasUsageAccess(this)
        val initialNotif = if (hasAccess) {
            buildNotif(cachedMinutes, initialReminders, isAlert = false)
        } else {
            buildPermissionMissingNotif()
        }
        promoteToForeground(initialNotif)

        if (hasAccess) {
            lastShownMinutes = cachedMinutes
            lastShownReminders = initialReminders
        } else {
            lastShownMinutes = -1L
            lastShownReminders = -1
        }

        isServiceDestroyed = false
        isRunning = true
        updateNotification()

        updateTimer.removeCallbacks(refreshTask)
        val isInteractive = getSystemService(PowerManager::class.java)?.isInteractive ?: true
        if (isInteractive) {
            updateTimer.postDelayed(refreshTask, 60_000L)
        }
        return START_STICKY
    }

    private fun promoteToForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(liveNotifId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(liveNotifId, notification)
        }
    }

    private fun updateNotification() {
        if (isServiceDestroyed) return
        val appCtx = applicationContext
        if (!hasUsageAccess(appCtx)) {
            showPermissionMissingNotif()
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
                        showPermissionMissingNotif()
                        return@post
                    }
                    applyUsageUpdate(notifManager, usedMinutes)
                }
            }
        } catch (_: RejectedExecutionException) {
            isQueryInFlight = false
        }
    }

    private fun showPermissionMissingNotif() {
        lastShownMinutes = -1L
        lastShownReminders = -1
        getSystemService(NotificationManager::class.java)
            ?.notify(liveNotifId, buildPermissionMissingNotif())
    }

    private fun applyUsageUpdate(notifManager: NotificationManager, usedMinutes: Long) {
        val today = LocalDate.now().toString()
        // Reset strictly on date change so buffer dips never cause false reminders
        if (today != lastAlertDate) {
            lastAlertDate = today
            lastAlertBlock = 0L
        }

        if (prefs.getString(NotiTimePrefs.KEY_LAST_USED_DATE, null) != today ||
            prefs.getLong(NotiTimePrefs.KEY_LAST_USED_MINUTES, -1L) != usedMinutes
        ) {
            prefs.edit()
                .putString(NotiTimePrefs.KEY_LAST_USED_DATE, today)
                .putLong(NotiTimePrefs.KEY_LAST_USED_MINUTES, usedMinutes)
                .apply()
        }

        val currentAlertBlock = usedMinutes / alertIntervalMinutes
        if (!hasSeededAlertBlock) {
            lastAlertBlock = currentAlertBlock
            hasSeededAlertBlock = true
            notifyLiveIfChanged(notifManager, usedMinutes, getTodayReminderCount(today))
            return
        }

        if (currentAlertBlock > lastAlertBlock) {
            lastAlertBlock = currentAlertBlock
            val reminderCount = incrementTodayReminderCount(today)

            notifyLiveIfChanged(notifManager, usedMinutes, reminderCount)
            notifManager.notify(alertNotifId, buildNotif(usedMinutes, reminderCount, isAlert = true))
            updateTimer.removeCallbacks(clearAlertTask)
            updateTimer.postDelayed(clearAlertTask, 5_000L)
        } else {
            notifyLiveIfChanged(notifManager, usedMinutes, getTodayReminderCount(today))
        }
    }

    private fun notifyLiveIfChanged(
        notifManager: NotificationManager,
        usedMinutes: Long,
        reminderCount: Int
    ) {
        if (usedMinutes == lastShownMinutes && reminderCount == lastShownReminders) return
        lastShownMinutes = usedMinutes
        lastShownReminders = reminderCount
        notifManager.notify(liveNotifId, buildNotif(usedMinutes, reminderCount, isAlert = false))
    }

    private fun getTodayReminderCount(today: String): Int {
        val savedDate = prefs.getString(NotiTimePrefs.KEY_REMINDER_DATE, null)
        return if (savedDate == today) prefs.getInt(NotiTimePrefs.KEY_REMINDER_COUNT, 0) else 0
    }

    private fun incrementTodayReminderCount(today: String): Int {
        val newCount = getTodayReminderCount(today) + 1
        prefs.edit()
            .putString(NotiTimePrefs.KEY_REMINDER_DATE, today)
            .putInt(NotiTimePrefs.KEY_REMINDER_COUNT, newCount)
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

    private fun repostLiveIntent(): PendingIntent {
        val intent = Intent(this, ScreenTimeService::class.java).apply {
            action = ACTION_REPOST_LIVE
        }
        return PendingIntent.getForegroundService(
            this,
            99,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildPermissionMissingNotif(): Notification {
        return NotificationCompat.Builder(this, silentChannelId)
            .setContentTitle("Usage access needed")
            .setContentText("Open NotiTime to re-enable Usage Access")
            .setSmallIcon(R.drawable.ic_notitime)
            .setContentIntent(openAppPendingIntent())
            .setDeleteIntent(repostLiveIntent())
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun buildNotif(usedMinutes: Long, reminderCount: Int, isAlert: Boolean): Notification {
        val chosenChannel = if (isAlert) alertChannelId else silentChannelId
        val durationText = formatDuration(usedMinutes)
        val titleText = if (isAlert) "$durationText today" else "Screen Time · $durationText"
        val timeLabel = if (reminderCount == 1) "time" else "times"

        return NotificationCompat.Builder(this, chosenChannel)
            .setContentTitle(titleText)
            .setContentText("Reminded $reminderCount $timeLabel")
            .setSmallIcon(R.drawable.ic_notitime)
            .setContentIntent(openAppPendingIntent())
            .setPriority(if (isAlert) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setOngoing(!isAlert)
            .setAutoCancel(isAlert)
            .setSilent(!isAlert)
            .setOnlyAlertOnce(!isAlert)
            .apply {
                if (isAlert) {
                    setTimeoutAfter(5_000L)
                } else {
                    setDeleteIntent(repostLiveIntent())
                }
            }
            .build()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (prefs.getBoolean(NotiTimePrefs.KEY_IS_TRACKING, false) &&
            hasUsageAccess(this) &&
            hasNotificationPermission(this)
        ) {
            val interval = NotiTimePrefs.clampInterval(
                prefs.getLong(NotiTimePrefs.KEY_INTERVAL_MINUTES, NotiTimePrefs.DEFAULT_INTERVAL_MINUTES)
            )
            val restartIntent = Intent(applicationContext, ScreenTimeService::class.java)
                .putExtra(NotiTimePrefs.KEY_INTERVAL_MINUTES, interval)
            val pi = PendingIntent.getForegroundService(
                applicationContext,
                100,
                restartIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            try {
                getSystemService(AlarmManager::class.java)?.set(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + 1_000L,
                    pi
                )
            } catch (_: Exception) {
                // OS blocked reschedule
            }
        }
        super.onTaskRemoved(rootIntent)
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
            // Already unregistered
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_REPOST_LIVE = "com.example.notitime.REPOST_LIVE"

        @Volatile
        var isRunning = false
    }
}