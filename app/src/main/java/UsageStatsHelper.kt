package com.example.notitime

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import java.time.LocalDate
import java.time.ZoneId

data class UsageInterval(
    val startMinuteOfDay: Float,
    val endMinuteOfDay: Float
)

data class TodayUsageData(
    val totalMinutes: Long,
    val intervals: List<UsageInterval>
)

@Suppress("DEPRECATION")
fun hasUsageAccess(appContext: Context): Boolean {
    val permissionChecker = appContext.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val permissionStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        permissionChecker.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            appContext.packageName
        )
    } else {
        permissionChecker.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            appContext.packageName
        )
    }
    return permissionStatus == AppOpsManager.MODE_ALLOWED
}

fun getTodayUsageData(appContext: Context): TodayUsageData {
    val usageReader = appContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    val midnightMillis = LocalDate.now()
        .atStartOfDay(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()
    val rightNow = System.currentTimeMillis()

    val eventLog = usageReader.queryEvents(midnightMillis, rightNow)
    val currentEvent = UsageEvents.Event()

    var totalMillis = 0L
    val intervals = mutableListOf<UsageInterval>()

    var sessionStart: Long? = null
    var activePackage: String? = null
    var activeClass: String? = null

    fun recordSession(endMillis: Long) {
        val start = sessionStart ?: return
        val duration = (endMillis - start).coerceAtLeast(0L)
        if (duration > 0L) {
            totalMillis += duration
            val startMin = ((start - midnightMillis) / 60_000f).coerceIn(0f, 1440f)
            val endMin = ((endMillis - midnightMillis) / 60_000f).coerceIn(0f, 1440f)
            if (endMin > startMin) {
                intervals.add(UsageInterval(startMin, endMin))
            }
        }
    }

    while (eventLog.hasNextEvent()) {
        eventLog.getNextEvent(currentEvent)

        when (currentEvent.eventType) {
            UsageEvents.Event.ACTIVITY_RESUMED -> {
                if (sessionStart != null) {
                    recordSession(currentEvent.timeStamp)
                }
                sessionStart = currentEvent.timeStamp
                activePackage = currentEvent.packageName
                activeClass = currentEvent.className
            }
            UsageEvents.Event.ACTIVITY_PAUSED,
            UsageEvents.Event.ACTIVITY_STOPPED -> {
                if (
                    sessionStart != null &&
                    currentEvent.packageName == activePackage &&
                    currentEvent.className == activeClass
                ) {
                    recordSession(currentEvent.timeStamp)
                    sessionStart = null
                    activePackage = null
                    activeClass = null
                }
            }
            UsageEvents.Event.SCREEN_NON_INTERACTIVE,
            UsageEvents.Event.KEYGUARD_SHOWN -> {
                if (sessionStart != null) {
                    recordSession(currentEvent.timeStamp)
                    sessionStart = null
                    activePackage = null
                    activeClass = null
                }
            }
        }
    }

    if (sessionStart != null) {
        recordSession(rightNow)
    }

    return TodayUsageData(
        totalMinutes = totalMillis / 60_000L,
        intervals = intervals
    )
}

fun getTodayScreenTimeMinutes(appContext: Context): Long {
    return getTodayUsageData(appContext).totalMinutes
}

// Compact format for notification shade ("1h 25m")
fun formatDuration(totalMinutes: Long): String {
    val hours = totalMinutes / 60L
    val mins = totalMinutes % 60L
    return when {
        hours > 0 && mins > 0 -> "${hours}h ${mins}m"
        hours > 0 -> "${hours}h"
        else -> "${mins}m"
    }
}

// Full format for inside the app ("1 hr 25 min")
fun formatDurationApp(totalMinutes: Long): String {
    val hours = totalMinutes / 60L
    val mins = totalMinutes % 60L
    return when {
        hours > 0 && mins > 0 -> "$hours hr $mins min"
        hours > 0 -> "$hours hr"
        else -> "$mins min"
    }
}