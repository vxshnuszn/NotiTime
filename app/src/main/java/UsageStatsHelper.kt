package com.example.notitime

import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.util.Log
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class UsageInterval(
    val startMinuteOfDay: Float,
    val endMinuteOfDay: Float
)

data class TodayUsageData(
    val totalMinutes: Long,
    val intervals: List<UsageInterval>,
    val hasActiveSession: Boolean = false
)

@Suppress("DEPRECATION")
fun hasUsageAccess(appContext: Context): Boolean {
    val appOps = appContext.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), appContext.packageName)
    } else {
        appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), appContext.packageName)
    }
    return mode == AppOpsManager.MODE_ALLOWED
}

fun getTodayUsageData(appContext: Context): TodayUsageData {
    val usageReader = appContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
    val keyguardManager = appContext.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager

    val zone = ZoneId.systemDefault()
    val timeFmt = DateTimeFormatter.ofPattern("HH:mm:ss")
    val midnightMillis = LocalDate.now().atStartOfDay(zone).toInstant().toEpochMilli()
    val rightNow = System.currentTimeMillis()
    val lookbackStart = midnightMillis - 48L * 60L * 60_000L

    val eventLog = try {
        usageReader.queryEvents(lookbackStart, rightNow)
    } catch (_: SecurityException) {
        return TodayUsageData(0L, emptyList(), false)
    } ?: return TodayUsageData(0L, emptyList(), false)

    val event = UsageEvents.Event()
    val recent = ArrayDeque<String>()
    val intervals = mutableListOf<UsageInterval>()

    var eventCount = 0
    var totalMillis = 0L
    var sessionStart: Long? = null
    var isScreenOn = false
    var isLocked = false

    fun recordSession(endMillis: Long): Boolean {
        val rawStart = sessionStart ?: return false
        val start = maxOf(rawStart, midnightMillis)
        val end = minOf(endMillis, rightNow)
        val duration = (end - start).coerceAtLeast(0L)
        if (duration < 2_000L) return false

        val startMin = ((start - midnightMillis) / 60_000f).coerceIn(0f, 1440f)
        val endMin = ((end - midnightMillis) / 60_000f).coerceIn(0f, 1440f)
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
        eventCount++

        val ts = currentTimeSafe(event.timeStamp, rightNow)
        val pkg = event.packageName.orEmpty()
        val isLockscreenSurface = pkg.isEmpty() ||
                pkg == "com.android.systemui" ||
                pkg == "com.samsung.android.app.aodservice"

        val label = when (event.eventType) {
            UsageEvents.Event.SCREEN_INTERACTIVE -> {
                isScreenOn = true
                if (!keyguardManager.isKeyguardSecure) isLocked = false
                syncState(ts)
                "ON"
            }
            UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
                isScreenOn = false
                syncState(ts)
                "OFF"
            }
            UsageEvents.Event.DEVICE_SHUTDOWN -> {
                isScreenOn = false
                syncState(ts)
                "SHUTDOWN"
            }
            UsageEvents.Event.DEVICE_STARTUP -> {
                sessionStart = null
                isScreenOn = false
                isLocked = keyguardManager.isKeyguardSecure
                "BOOT"
            }
            UsageEvents.Event.KEYGUARD_SHOWN -> {
                isLocked = true
                syncState(ts)
                "LOCK"
            }
            UsageEvents.Event.KEYGUARD_HIDDEN -> {
                isLocked = false
                syncState(ts)
                "UNLOCK"
            }
            UsageEvents.Event.ACTIVITY_RESUMED -> {
                if (!isLockscreenSurface) {
                    isScreenOn = true
                    isLocked = false
                    syncState(ts)
                }
                "RESUME:${pkg.substringAfterLast('.')}"
            }
            UsageEvents.Event.USER_INTERACTION -> {
                if (isScreenOn && !isLockscreenSurface) {
                    isLocked = false
                    syncState(ts)
                }
                null
            }
            else -> null
        }

        if (label != null) {
            if (recent.size >= 8) recent.removeFirst()
            recent.addLast("$label@${timeFmt.format(Instant.ofEpochMilli(ts).atZone(zone))}")
        }
    }

    val isCurrentlyActive = powerManager.isInteractive && !keyguardManager.isKeyguardLocked
    val hasActiveSession = isCurrentlyActive && sessionStart != null && recordSession(rightNow)

    Log.d(
        "NotiTimeDebug",
        "events=$eventCount interactive=${powerManager.isInteractive} locked=${keyguardManager.isKeyguardLocked} " +
                "-> ${totalMillis / 60_000L}m (${intervals.size} intervals, active=$hasActiveSession) last=$recent"
    )

    return TodayUsageData(totalMillis / 60_000L, intervals, hasActiveSession)
}

private fun currentTimeSafe(eventTs: Long, now: Long): Long = minOf(eventTs, now)

fun getTodayScreenTimeMinutes(appContext: Context): Long = getTodayUsageData(appContext).totalMinutes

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