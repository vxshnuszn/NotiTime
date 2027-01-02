package com.example.notitime

import android.Manifest
import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

object NotiTimePrefs {
    const val NAME = "notitime_prefs"
    const val ONBOARDING_PREFS_NAME = "onboarding_prefs"
    const val KEY_INTERVAL_MINUTES = "interval_minutes"
    const val KEY_DAILY_TARGET_MINUTES = "daily_target_minutes"
    const val KEY_IS_TRACKING = "is_tracking"
    const val KEY_IS_TARGET_ENABLED = "is_target_enabled"
    const val KEY_ONBOARDING_DONE = "onboarding_done"
    const val KEY_ACCENT_INDEX = "accent_index"
    const val KEY_WATCH_FACE_INDEX = "watch_face_index"
    const val KEY_REMINDER_DATE = "reminder_date"
    const val KEY_REMINDER_COUNT = "reminder_count"
    const val KEY_LAST_USED_DATE = "last_used_date"
    const val KEY_LAST_USED_MINUTES = "last_used_minutes"
    const val KEY_MILESTONE_CHECK_DATE = "milestone_check_date"
    const val KEY_LAST_STREAK_MILESTONE = "last_streak_milestone"
    const val KEY_LAST_NO_LONG_MILESTONE = "last_no_long_milestone"
    const val KEY_LAST_PICKUP_DROP_DATE = "last_pickup_drop_date"

    const val DEFAULT_INTERVAL_MINUTES = 60L
    const val MIN_INTERVAL_MINUTES = 1L
    const val MAX_INTERVAL_MINUTES = 99L * 60L + 59L

    const val DEFAULT_DAILY_TARGET_MINUTES = 180L
    const val MIN_DAILY_TARGET_MINUTES = 1L
    const val MAX_DAILY_TARGET_MINUTES = 24L * 60L

    fun clampInterval(minutes: Long): Long =
        minutes.coerceIn(MIN_INTERVAL_MINUTES, MAX_INTERVAL_MINUTES)

    fun clampTarget(minutes: Long): Long =
        minutes.coerceIn(MIN_DAILY_TARGET_MINUTES, MAX_DAILY_TARGET_MINUTES)
}

data class UsageInterval(
    val startMinuteOfDay: Float,
    val endMinuteOfDay: Float
)

data class TodayUsageData(
    val totalMinutes: Long,
    val intervals: List<UsageInterval>,
    val hasActiveSession: Boolean = false
)

data class SessionStats(
    val longestMinutes: Int,
    val averageMinutes: Long
)

fun computeSessionStats(
    mergedSessions: List<UsageInterval>,
    totalMinutes: Long
): SessionStats {
    val safeTotal = totalMinutes.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
    val longest = (mergedSessions.maxOfOrNull {
        (it.endMinuteOfDay - it.startMinuteOfDay).toInt().coerceAtLeast(0)
    } ?: 0).coerceIn(0, safeTotal)

    val realSessions = mergedSessions.filter {
        (it.endMinuteOfDay - it.startMinuteOfDay) >= 1f
    }
    val average = if (realSessions.isEmpty()) {
        0L
    } else {
        realSessions.map { it.endMinuteOfDay - it.startMinuteOfDay }
            .average()
            .roundToInt()
            .toLong()
    }
    return SessionStats(longestMinutes = longest, averageMinutes = average)
}

@Suppress("DEPRECATION")
fun hasUsageAccess(appContext: Context): Boolean {
    val appOps = appContext.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            appContext.packageName
        )
    } else {
        appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            appContext.packageName
        )
    }
    return mode == AppOpsManager.MODE_ALLOWED
}

fun hasNotificationPermission(appContext: Context): Boolean {
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
}

fun getUsageDataForDate(appContext: Context, date: LocalDate): TodayUsageData {
    val usageReader = appContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
    val keyguardManager = appContext.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager

    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    if (date.isAfter(today)) return TodayUsageData(0L, emptyList(), false)
    val isToday = date == today

    val dayStartMillis = date.atStartOfDay(zone).toInstant().toEpochMilli()
    val dayEndMillis = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val rightNow = System.currentTimeMillis()
    val effectiveEndMillis = if (isToday) rightNow else minOf(dayEndMillis, rightNow)
    if (effectiveEndMillis <= dayStartMillis) return TodayUsageData(0L, emptyList(), false)

    val lookbackStart = dayStartMillis - 24L * 60L * 60_000L

    val eventLog = try {
        usageReader.queryEvents(lookbackStart, effectiveEndMillis)
    } catch (_: SecurityException) {
        return TodayUsageData(0L, emptyList(), false)
    } ?: return TodayUsageData(0L, emptyList(), false)

    val event = UsageEvents.Event()
    val intervals = mutableListOf<UsageInterval>()

    var totalMillis = 0L
    var sessionStart: Long? = null
    var isScreenOn = false
    var isLocked = false

    fun recordSession(endMillis: Long): Boolean {
        val rawStart = sessionStart ?: return false
        val start = maxOf(rawStart, dayStartMillis)
        val end = minOf(endMillis, effectiveEndMillis)
        val duration = (end - start).coerceAtLeast(0L)
        if (duration < 2_000L) return false

        val startMin = ((start - dayStartMillis) / 60_000f).coerceIn(0f, 1440f)
        val endMin = ((end - dayStartMillis) / 60_000f).coerceIn(0f, 1440f)
        if (endMin <= startMin) return false

        totalMillis += duration
        intervals.add(UsageInterval(startMin, endMin))
        return true
    }

    fun syncState(timestamp: Long) {
        val shouldCount = isScreenOn && !isLocked
        if (shouldCount && sessionStart == null) {
            sessionStart = timestamp
        } else if (!shouldCount && sessionStart != null) {
            recordSession(timestamp)
            sessionStart = null
        }
    }

    while (eventLog.hasNextEvent()) {
        eventLog.getNextEvent(event)
        val ts = minOf(event.timeStamp, effectiveEndMillis)
        val pkg = event.packageName.orEmpty()
        val isLockscreenSurface = pkg.isEmpty() ||
                pkg == "com.android.systemui" ||
                pkg == "com.samsung.android.app.aodservice"

        when (event.eventType) {
            UsageEvents.Event.SCREEN_INTERACTIVE -> {
                isScreenOn = true
                if (!keyguardManager.isKeyguardSecure) isLocked = false
                syncState(ts)
            }
            UsageEvents.Event.SCREEN_NON_INTERACTIVE,
            UsageEvents.Event.DEVICE_SHUTDOWN -> {
                isScreenOn = false
                syncState(ts)
            }
            UsageEvents.Event.DEVICE_STARTUP -> {
                sessionStart = null
                isScreenOn = false
                isLocked = keyguardManager.isKeyguardSecure
            }
            UsageEvents.Event.KEYGUARD_SHOWN -> {
                isLocked = true
                syncState(ts)
            }
            UsageEvents.Event.KEYGUARD_HIDDEN -> {
                isLocked = false
                syncState(ts)
            }
            UsageEvents.Event.ACTIVITY_RESUMED -> {
                if (!isLockscreenSurface) {
                    isScreenOn = true
                    isLocked = false
                    syncState(ts)
                }
            }
            UsageEvents.Event.USER_INTERACTION -> {
                if (isScreenOn && !isLockscreenSurface) {
                    isLocked = false
                    syncState(ts)
                }
            }
        }
    }

    val hasActiveSession = if (isToday) {
        val isCurrentlyActive = powerManager.isInteractive && !keyguardManager.isKeyguardLocked
        isCurrentlyActive && sessionStart != null && recordSession(rightNow)
    } else {
        if (sessionStart != null) {
            recordSession(effectiveEndMillis)
        }
        false
    }

    return TodayUsageData(totalMillis / 60_000L, intervals, hasActiveSession)
}

fun getTodayUsageData(appContext: Context): TodayUsageData =
    getUsageDataForDate(appContext, LocalDate.now())

fun loadDayHistory(appContext: Context, date: LocalDate): DailyRecord? {
    val saved = DailyHistoryStore.loadDay(appContext, date)
    if (!hasUsageAccess(appContext)) return saved

    val queried = getUsageDataForDate(appContext, date)
    if (saved == null && queried.intervals.isEmpty() && queried.totalMinutes == 0L) {
        return null
    }

    val candidate = DailyRecord(
        date = date,
        totalMinutes = queried.totalMinutes,
        reminderCount = saved?.reminderCount ?: 0,
        intervals = queried.intervals,
        reminderTimes = saved?.reminderTimes.orEmpty(),
        targetMinutes = saved?.targetMinutes ?: 0L
    )
    return if (candidate.totalMinutes > 0L || candidate.intervals.isNotEmpty() || saved != null) {
        DailyHistoryStore.saveDay(appContext, candidate)
    } else {
        saved
    }
}

fun mergeCloseIntervals(raw: List<UsageInterval>): List<UsageInterval> {
    if (raw.isEmpty()) return emptyList()
    val sorted = raw.sortedBy { it.startMinuteOfDay }
    val merged = mutableListOf(sorted.first())
    for (i in 1 until sorted.size) {
        val current = sorted[i]
        val last = merged.last()
        if (current.startMinuteOfDay - last.endMinuteOfDay <= 0.05f) {
            merged[merged.lastIndex] = last.copy(
                endMinuteOfDay = maxOf(last.endMinuteOfDay, current.endMinuteOfDay)
            )
        } else {
            merged.add(current)
        }
    }
    return merged
}

fun formatDuration(totalMinutes: Long): String {
    val h = totalMinutes / 60L
    val m = totalMinutes % 60L
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}

fun formatDurationApp(totalMinutes: Long): String {
    val h = totalMinutes / 60L
    val m = totalMinutes % 60L
    return when {
        h > 0 && m > 0 -> "$h hr $m min"
        h > 0 -> "$h hr"
        else -> "$m min"
    }
}

fun formatMinuteOfDay(minuteOfDay: Int): String {
    val totalMin = minuteOfDay.coerceIn(0, 1439)
    val hour24 = totalMin / 60
    val min = totalMin % 60
    val period = if (hour24 < 12) "AM" else "PM"
    val hour12 = when {
        hour24 == 0 -> 12
        hour24 > 12 -> hour24 - 12
        else -> hour24
    }
    return "$hour12:${min.toString().padStart(2, '0')} $period"
}