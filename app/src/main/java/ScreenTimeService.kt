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
import android.os.PowerManager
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
        notifManager?.createNotificationChannel(
            NotificationChannel(silentChannelId, "Live Screen Time", NotificationManager.IMPORTANCE_LOW)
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
        val savedInterval = prefs.getLong(
            NotiTimePrefs.KEY_INTERVAL_MINUTES,
            NotiTimePrefs.DEFAULT_INTERVAL_MINUTES
        )
        val chosenInterval = intent?.getLongExtra(NotiTimePrefs.KEY_INTERVAL_MINUTES, savedInterval)
            ?: savedInterval
        alertIntervalMinutes = NotiTimePrefs.clampInterval(chosenInterval)
        hasSeededAlertBlock = false
        lastShownMinutes = -1L
        lastShownReminders = -1

        val today = LocalDate.now().toString()
        lastAlertDate = today
        val cachedMinutes = if (prefs.getString(NotiTimePrefs.KEY_LAST_USED_DATE, null) == today) {
            prefs.getLong(NotiTimePrefs.KEY_LAST_USED_MINUTES, 0L).coerceAtLeast(0L)
        } else {
            0L
        }

        val initialNotif = if (hasUsageAccess(this)) {
            buildNotif(cachedMinutes, getTodayReminderCount(today), isAlert = false)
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
        val isInteractive = getSystemService(PowerManager::class.java)?.isInteractive ?: true
        if (isInteractive) {
            updateTimer.postDelayed(refreshTask, 60_000L)
        }
        return START_STICKY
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
            setSpan(StyleSpan(Typeface.BOLD), 0, durationText.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        return NotificationCompat.Builder(this, chosenChannel)
            .setContentTitle(titleText)
            .setContentText(styledBody)
            .setSubText("Reminded $reminderCount $timeLabel")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentIntent(openAppPendingIntent())
            .setPriority(if (isAlert) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
            .setOngoing(!isAlert)
            .setAutoCancel(isAlert)
            .setOnlyAlertOnce(!isAlert)
            .apply { if (isAlert) setTimeoutAfter(5_000L) }
            .build()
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
        @Volatile
        var isRunning = false
    }
}