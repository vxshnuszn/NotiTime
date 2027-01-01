package com.example.notitime

import android.app.AlarmManager
import android.app.KeyguardManager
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
import java.time.LocalTime
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class ScreenTimeService : Service() {

    private val silentChannelId = "notitime_live_v3"
    private val alertChannelId = "notitime_alert_v2"
    private val liveNotifId = 1
    private val alertNotifId = 2

    private var alertIntervalMinutes = NotiTimePrefs.DEFAULT_INTERVAL_MINUTES
    private var lastAlertBlock = 0L
    private var lastAlertDate = LocalDate.now().toString()
    private var hasSeededAlertBlock = false
    private var lastShownMinutes = -1L
    private var lastShownReminders = -1
    private var lastShownSessionMinutes = -2L

    @Volatile
    private var lastBackfilledDate: LocalDate? = null

    @Volatile
    private var isServiceDestroyed = false

    @Volatile
    private var isQueryInFlight = false

    private val prefs by lazy { getSharedPreferences(NotiTimePrefs.NAME, Context.MODE_PRIVATE) }
    private val updateTimer = Handler(Looper.getMainLooper())
    private val bgExecutor = Executors.newSingleThreadExecutor()

    private val refreshTask = Runnable {
        updateNotification()
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> updateTimer.removeCallbacks(refreshTask)
                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT -> {
                    updateNotification()
                    scheduleFallbackRefresh()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val notifManager = getSystemService(NotificationManager::class.java)
        notifManager?.deleteNotificationChannel("notitime_live")
        notifManager?.deleteNotificationChannel("notitime_live_v2")
        notifManager?.deleteNotificationChannel("notitime_alert")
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
            NotificationChannel(
                alertChannelId,
                "Interval Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts when screen time crosses your reminder interval"
                enableVibration(true)
                enableLights(true)
                setShowBadge(true)
            }
        )
        MilestoneChecker.ensureChannel(applicationContext)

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
        val isInteractive = getSystemService(PowerManager::class.java)?.isInteractive ?: true

        if (isRepost && (isRunning || !isTrackingEnabled)) {
            val today = LocalDate.now().toString()
            val isSameDay = prefs.getString(NotiTimePrefs.KEY_LAST_USED_DATE, null) == today
            val cached = if (isSameDay) {
                prefs.getLong(NotiTimePrefs.KEY_LAST_USED_MINUTES, 0L).coerceAtLeast(0L)
            } else {
                0L
            }
            val cachedSession = if (isSameDay && isInteractive) {
                prefs.getLong(KEY_LAST_SESSION_MINUTES, -1L)
            } else {
                -1L
            }
            val reminders = getTodayReminderCount(today)
            val hasAccess = hasUsageAccess(this)
            val notif = if (hasAccess) {
                buildNotif(cached, reminders, cachedSession, isAlert = false)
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
            lastShownSessionMinutes = if (hasAccess) cachedSession else -2L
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
        val isSameDay = prefs.getString(NotiTimePrefs.KEY_LAST_USED_DATE, null) == today
        val passedMinutes = intent?.getLongExtra("initial_minutes", -1L) ?: -1L
        val cachedMinutes = if (passedMinutes >= 0L) {
            passedMinutes
        } else if (isSameDay) {
            prefs.getLong(NotiTimePrefs.KEY_LAST_USED_MINUTES, 0L).coerceAtLeast(0L)
        } else {
            0L
        }
        val cachedSession = if (isSameDay && isInteractive) {
            prefs.getLong(KEY_LAST_SESSION_MINUTES, -1L)
        } else {
            -1L
        }

        val initialReminders = getTodayReminderCount(today)
        val hasAccess = hasUsageAccess(this)
        val initialNotif = if (hasAccess) {
            buildNotif(cachedMinutes, initialReminders, cachedSession, isAlert = false)
        } else {
            buildPermissionMissingNotif()
        }
        promoteToForeground(initialNotif)

        if (hasAccess) {
            lastShownMinutes = cachedMinutes
            lastShownReminders = initialReminders
            lastShownSessionMinutes = cachedSession
        } else {
            lastShownMinutes = -1L
            lastShownReminders = -1
            lastShownSessionMinutes = -2L
        }

        isServiceDestroyed = false
        isRunning = true
        updateNotification()
        scheduleFallbackRefresh()
        return START_STICKY
    }

    private fun promoteToForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(liveNotifId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(liveNotifId, notification)
        }
    }

    private fun isTargetEnabled(): Boolean =
        prefs.getBoolean(NotiTimePrefs.KEY_IS_TARGET_ENABLED, false)

    private fun getCurrentTargetMinutes(): Long =
        if (isTargetEnabled()) {
            NotiTimePrefs.clampTarget(
                prefs.getLong(
                    NotiTimePrefs.KEY_DAILY_TARGET_MINUTES,
                    NotiTimePrefs.DEFAULT_DAILY_TARGET_MINUTES
                )
            )
        } else {
            0L
        }

    private fun nextRefreshDelayMs(usedMinutes: Long): Long {
        if (alertIntervalMinutes <= 0L || usedMinutes < 0L) return 60_000L
        val nextMilestone = ((usedMinutes / alertIntervalMinutes) + 1L) * alertIntervalMinutes
        val minutesLeft = nextMilestone - usedMinutes
        return if (minutesLeft <= 2L) 15_000L else 60_000L
    }

    private fun scheduleNextRefresh(usedMinutes: Long) {
        updateTimer.removeCallbacks(refreshTask)
        val isInteractive = getSystemService(PowerManager::class.java)?.isInteractive ?: true
        if (isInteractive && !isServiceDestroyed) {
            updateTimer.postDelayed(refreshTask, nextRefreshDelayMs(usedMinutes))
        }
    }

    private fun scheduleFallbackRefresh() {
        updateTimer.removeCallbacks(refreshTask)
        val isInteractive = getSystemService(PowerManager::class.java)?.isInteractive ?: true
        if (isInteractive && !isServiceDestroyed) {
            updateTimer.postDelayed(refreshTask, 60_000L)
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
                val result = try {
                    if (hasUsageAccess(appCtx)) {
                        val todayDate = LocalDate.now()
                        if (lastBackfilledDate != todayDate) {
                            lastBackfilledDate = todayDate
                            loadDayHistory(appCtx, todayDate.minusDays(1))
                        }
                        val data = getTodayUsageData(appCtx)
                        val remindersNow = getTodayReminderCount(todayDate.toString())
                        val currentTarget = getCurrentTargetMinutes()
                        if (data.totalMinutes > 0L || data.intervals.isNotEmpty() || remindersNow > 0) {
                            DailyHistoryStore.saveDay(
                                appCtx,
                                DailyRecord(
                                    date = todayDate,
                                    totalMinutes = data.totalMinutes,
                                    reminderCount = remindersNow,
                                    intervals = data.intervals,
                                    targetMinutes = currentTarget
                                )
                            )
                        }
                        MilestoneChecker.maybeCheckMorningMilestones(appCtx, todayDate)
                        Triple(todayDate, data, computeCurrentSessionMinutes(data))
                    } else {
                        null
                    }
                } finally {
                    isQueryInFlight = false
                }
                updateTimer.post {
                    if (isServiceDestroyed) return@post
                    val notifManager = getSystemService(NotificationManager::class.java) ?: return@post
                    if (result == null) {
                        showPermissionMissingNotif()
                        return@post
                    }
                    applyUsageUpdate(notifManager, result.first, result.second, result.third)
                }
            }
        } catch (_: RejectedExecutionException) {
            isQueryInFlight = false
        }
    }

    private fun persistDayAsync(
        date: LocalDate,
        totalMinutes: Long,
        reminderCount: Int,
        intervals: List<UsageInterval>,
        reminderTimes: List<Float> = emptyList(),
        targetMinutes: Long = getCurrentTargetMinutes()
    ) {
        if (bgExecutor.isShutdown) return
        val appCtx = applicationContext
        try {
            bgExecutor.execute {
                DailyHistoryStore.saveDay(
                    appCtx,
                    DailyRecord(date, totalMinutes, reminderCount, intervals, reminderTimes, targetMinutes)
                )
            }
        } catch (_: RejectedExecutionException) {
            // Shutting down
        }
    }

    private fun computeCurrentSessionMinutes(usageData: TodayUsageData): Long {
        if (!usageData.hasActiveSession || usageData.intervals.isEmpty()) return -1L
        val active = mergeCloseIntervals(usageData.intervals).maxByOrNull { it.endMinuteOfDay }
            ?: return -1L
        return (active.endMinuteOfDay - active.startMinuteOfDay)
            .toLong()
            .coerceIn(0L, usageData.totalMinutes.coerceAtLeast(0L))
    }

    private fun showPermissionMissingNotif() {
        lastShownMinutes = -1L
        lastShownReminders = -1
        lastShownSessionMinutes = -2L
        getSystemService(NotificationManager::class.java)
            ?.notify(liveNotifId, buildPermissionMissingNotif())
        scheduleFallbackRefresh()
    }

    private fun applyUsageUpdate(
        notifManager: NotificationManager,
        todayDate: LocalDate,
        data: TodayUsageData,
        sessionMinutes: Long
    ) {
        val usedMinutes = data.totalMinutes
        val today = todayDate.toString()
        val prevUsedDate = prefs.getString(NotiTimePrefs.KEY_LAST_USED_DATE, null)
        val prevUsedMinutes = if (prevUsedDate == today) {
            prefs.getLong(NotiTimePrefs.KEY_LAST_USED_MINUTES, 0L).coerceAtLeast(0L)
        } else {
            0L
        }

        if (prevUsedDate != today ||
            prefs.getLong(NotiTimePrefs.KEY_LAST_USED_MINUTES, -1L) != usedMinutes ||
            prefs.getLong(KEY_LAST_SESSION_MINUTES, -2L) != sessionMinutes
        ) {
            prefs.edit()
                .putString(NotiTimePrefs.KEY_LAST_USED_DATE, today)
                .putLong(NotiTimePrefs.KEY_LAST_USED_MINUTES, usedMinutes)
                .putLong(KEY_LAST_SESSION_MINUTES, sessionMinutes)
                .apply()
        }

        val currentAlertBlock = usedMinutes / alertIntervalMinutes

        if (today != lastAlertDate) {
            lastAlertDate = today
            lastAlertBlock = currentAlertBlock
            hasSeededAlertBlock = true
            persistAlertState(today, lastAlertBlock)
            notifyLiveIfChanged(notifManager, usedMinutes, getTodayReminderCount(today), sessionMinutes)
            scheduleNextRefresh(usedMinutes)
            return
        }

        if (!hasSeededAlertBlock) {
            val savedAlertDate = prefs.getString(KEY_LAST_ALERT_DATE, null)
            val savedAlertInterval = prefs.getLong(KEY_LAST_ALERT_INTERVAL, -1L)
            hasSeededAlertBlock = true
            if (savedAlertDate == today && savedAlertInterval == alertIntervalMinutes) {
                lastAlertBlock = prefs.getLong(KEY_LAST_ALERT_BLOCK, 0L)
            } else {
                lastAlertBlock = maxOf(usedMinutes, prevUsedMinutes) / alertIntervalMinutes
                persistAlertState(today, lastAlertBlock)
                notifyLiveIfChanged(notifManager, usedMinutes, getTodayReminderCount(today), sessionMinutes)
                scheduleNextRefresh(usedMinutes)
                return
            }
        }

        if (currentAlertBlock > lastAlertBlock && currentAlertBlock > 0L) {
            val isInteractive = getSystemService(PowerManager::class.java)?.isInteractive == true
            val isUnlocked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false
            if (!isInteractive || !isUnlocked) {
                notifyLiveIfChanged(notifManager, usedMinutes, getTodayReminderCount(today), sessionMinutes)
                scheduleNextRefresh(usedMinutes)
                return
            }

            lastAlertBlock = currentAlertBlock
            persistAlertState(today, lastAlertBlock)
            val milestoneMinutes = currentAlertBlock * alertIntervalMinutes
            val reminderCount = incrementTodayReminderCount(today)

            val now = LocalTime.now()
            val scoredTimes = listOf(
                (now.hour * 60f + now.minute + now.second / 60f).coerceIn(0f, 1440f)
            )
            persistDayAsync(
                date = todayDate,
                totalMinutes = usedMinutes,
                reminderCount = reminderCount,
                intervals = data.intervals,
                reminderTimes = scoredTimes
            )

            notifyLiveIfChanged(notifManager, usedMinutes, reminderCount, sessionMinutes)
            notifManager.notify(
                alertNotifId,
                buildNotif(
                    usedMinutes = usedMinutes,
                    reminderCount = reminderCount,
                    sessionMinutes = sessionMinutes,
                    isAlert = true,
                    milestoneMinutes = milestoneMinutes
                )
            )
        } else {
            notifyLiveIfChanged(notifManager, usedMinutes, getTodayReminderCount(today), sessionMinutes)
        }

        scheduleNextRefresh(usedMinutes)
    }

    private fun persistAlertState(today: String, block: Long) {
        prefs.edit()
            .putString(KEY_LAST_ALERT_DATE, today)
            .putLong(KEY_LAST_ALERT_INTERVAL, alertIntervalMinutes)
            .putLong(KEY_LAST_ALERT_BLOCK, block)
            .apply()
    }

    private fun notifyLiveIfChanged(
        notifManager: NotificationManager,
        usedMinutes: Long,
        reminderCount: Int,
        sessionMinutes: Long
    ) {
        if (usedMinutes == lastShownMinutes &&
            reminderCount == lastShownReminders &&
            sessionMinutes == lastShownSessionMinutes
        ) return
        lastShownMinutes = usedMinutes
        lastShownReminders = reminderCount
        lastShownSessionMinutes = sessionMinutes
        notifManager.notify(
            liveNotifId,
            buildNotif(usedMinutes, reminderCount, sessionMinutes, isAlert = false)
        )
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

    private fun buildNotif(
        usedMinutes: Long,
        reminderCount: Int,
        sessionMinutes: Long,
        isAlert: Boolean,
        milestoneMinutes: Long = usedMinutes
    ): Notification {
        val chosenChannel = if (isAlert) alertChannelId else silentChannelId
        val durationText = formatDuration(usedMinutes)
        val titleText = if (isAlert) {
            "${formatDuration(milestoneMinutes)} reached"
        } else {
            "Screen Time · $durationText"
        }
        val contentText = if (isAlert) {
            if (sessionMinutes >= 0L) {
                "Current session ${formatDuration(sessionMinutes)} · Reminders - $reminderCount"
            } else {
                "Reminders - $reminderCount"
            }
        } else {
            val timeLabel = if (reminderCount == 1) "time" else "times"
            if (sessionMinutes >= 0L) {
                "Current session ${formatDuration(sessionMinutes)} · Reminded $reminderCount $timeLabel"
            } else {
                "Reminded $reminderCount $timeLabel"
            }
        }

        return NotificationCompat.Builder(this, chosenChannel)
            .setContentTitle(titleText)
            .setContentText(contentText)
            .setSmallIcon(R.drawable.ic_notitime)
            .setContentIntent(openAppPendingIntent())
            .setPriority(if (isAlert) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
            .setOngoing(!isAlert)
            .setAutoCancel(isAlert)
            .setSilent(!isAlert)
            .setOnlyAlertOnce(!isAlert)
            .apply {
                if (isAlert) {
                    setCategory(NotificationCompat.CATEGORY_REMINDER)
                    setDefaults(NotificationCompat.DEFAULT_ALL)
                } else {
                    setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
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
        private const val KEY_LAST_SESSION_MINUTES = "last_session_minutes"
        private const val KEY_LAST_ALERT_DATE = "last_alert_date"
        private const val KEY_LAST_ALERT_INTERVAL = "last_alert_interval"
        private const val KEY_LAST_ALERT_BLOCK = "last_alert_block"

        @Volatile
        var isRunning = false
    }
}