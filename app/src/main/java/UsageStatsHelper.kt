package com.example.notitime

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import java.time.LocalDate
import java.time.ZoneId

fun hasUsageAccess(appContext: Context): Boolean {
    val permissionChecker = appContext.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val permissionStatus = permissionChecker.checkOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS,
        Process.myUid(),
        appContext.packageName
    )
    return permissionStatus == AppOpsManager.MODE_ALLOWED
}

fun getTodayScreenTimeMinutes(appContext: Context): Long {
    val usageReader = appContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    val midnightTime = LocalDate.now()
        .atStartOfDay(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()
    val rightNow = System.currentTimeMillis()

    val eventLog = usageReader.queryEvents(midnightTime, rightNow)
    val currentEvent = UsageEvents.Event()

    var totalMillis = 0L
    var sessionStart: Long? = null
    var activePackage: String? = null
    var activeClass: String? = null

    while (eventLog.hasNextEvent()) {
        eventLog.getNextEvent(currentEvent)

        when (currentEvent.eventType) {
            UsageEvents.Event.ACTIVITY_RESUMED -> {
                if (sessionStart != null) {
                    totalMillis += (currentEvent.timeStamp - sessionStart).coerceAtLeast(0L)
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
                    totalMillis += (currentEvent.timeStamp - sessionStart).coerceAtLeast(0L)
                    sessionStart = null
                    activePackage = null
                    activeClass = null
                }
            }
            UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
                if (sessionStart != null) {
                    totalMillis += (currentEvent.timeStamp - sessionStart).coerceAtLeast(0L)
                    sessionStart = null
                    activePackage = null
                    activeClass = null
                }
            }
        }
    }

    if (sessionStart != null) {
        totalMillis += (rightNow - sessionStart).coerceAtLeast(0L)
    }

    return totalMillis / 60_000L
}

fun formatDuration(totalMinutes: Long): String {
    val hours = totalMinutes / 60L
    val mins = totalMinutes % 60L
    return when {
        hours > 0 && mins > 0 -> "${hours}h ${mins}m"
        hours > 0 -> "${hours}h"
        else -> "${mins}m"
    }
}