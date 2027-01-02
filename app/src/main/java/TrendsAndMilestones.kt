package com.example.notitime

import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

private const val HEATMAP_WEEKS = 12
private const val NO_LONG_SESSION_LIMIT_MIN = 30
private const val MIN_TRACKED_DAYS_PER_WEEK = 4
private const val PICKUP_DROP_THRESHOLD_PCT = 10
private const val MORNING_CHECK_HOUR = 5

private val STREAK_MILESTONES = listOf(3, 7, 14, 30, 60, 100)
private val NO_LONG_MILESTONES = listOf(5, 10, 14, 21, 30, 60)
private val HeatmapDayLabels = listOf("M", "", "W", "", "F", "", "S")

private val HeatmapSpanFormatter = DateTimeFormatter.ofPattern("MMM d")
private val OverTargetSoft = Color(0x66FF8A80)
private val OverTargetStrong = Color(0x99FF6B6B)
private val OverTargetText = Color(0xFFFF9B91)
private val CellShape = RoundedCornerShape(4.dp)
private val LegendDotShape = RoundedCornerShape(3.dp)

data class WeeklyPickupComparison(
    val recentAvgPerDay: Float,
    val prevAvgPerDay: Float,
    val recentTrackedDays: Int,
    val prevTrackedDays: Int,
    val changePct: Int // negative = fewer pickups
)

data class TrendsSummary(
    val underTargetStreak: Int,
    val noLongSessionStreak: Int,
    val weeklyPickups: WeeklyPickupComparison?,
    val gridStartMonday: LocalDate,
    val daysUnderInWindow: Int,
    val trackedDaysInWindow: Int
)

fun hasTrackedDayData(record: DailyRecord?): Boolean =
    record != null && (record.totalMinutes > 0L || record.intervals.isNotEmpty())

fun effectiveTargetMinutes(record: DailyRecord, fallbackTargetMinutes: Long): Long =
    if (record.targetMinutes > 0L) record.targetMinutes else fallbackTargetMinutes

private fun longestMergedSessionMinutes(record: DailyRecord): Int =
    computeSessionStats(mergeCloseIntervals(record.intervals), record.totalMinutes).longestMinutes

fun computeTrendsSummary(
    recordsByDate: Map<LocalDate, DailyRecord>,
    today: LocalDate,
    fallbackTargetMinutes: Long
): TrendsSummary {
    var underStreak = 0
    var cursor = today.minusDays(1)
    while (true) {
        val rec = recordsByDate[cursor]
        if (!hasTrackedDayData(rec)) break
        val target = effectiveTargetMinutes(rec!!, fallbackTargetMinutes)
        if (rec.totalMinutes <= target) {
            underStreak++
            cursor = cursor.minusDays(1)
        } else {
            break
        }
    }

    var noLongStreak = 0
    cursor = today.minusDays(1)
    while (true) {
        val rec = recordsByDate[cursor]
        if (!hasTrackedDayData(rec) || rec!!.intervals.isEmpty()) break
        if (longestMergedSessionMinutes(rec) <= NO_LONG_SESSION_LIMIT_MIN) {
            noLongStreak++
            cursor = cursor.minusDays(1)
        } else {
            break
        }
    }

    var recentPickups = 0
    var recentDays = 0
    for (d in 1L..7L) {
        val rec = recordsByDate[today.minusDays(d)]
        if (hasTrackedDayData(rec) && rec!!.intervals.isNotEmpty()) {
            recentPickups += mergeCloseIntervals(rec.intervals).size
            recentDays++
        }
    }

    var prevPickups = 0
    var prevDays = 0
    for (d in 8L..14L) {
        val rec = recordsByDate[today.minusDays(d)]
        if (hasTrackedDayData(rec) && rec!!.intervals.isNotEmpty()) {
            prevPickups += mergeCloseIntervals(rec.intervals).size
            prevDays++
        }
    }

    val weeklyPickups = if (recentDays >= MIN_TRACKED_DAYS_PER_WEEK && prevDays >= MIN_TRACKED_DAYS_PER_WEEK) {
        val recentAvg = recentPickups.toDouble() / recentDays
        val prevAvg = prevPickups.toDouble() / prevDays
        if (prevAvg > 0.0) {
            val pct = (((recentAvg - prevAvg) / prevAvg) * 100.0).roundToInt()
            WeeklyPickupComparison(
                recentAvgPerDay = recentAvg.toFloat(),
                prevAvgPerDay = prevAvg.toFloat(),
                recentTrackedDays = recentDays,
                prevTrackedDays = prevDays,
                changePct = pct
            )
        } else {
            null
        }
    } else {
        null
    }

    val currentWeekMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val gridStart = currentWeekMonday.minusWeeks((HEATMAP_WEEKS - 1).toLong())
    var trackedInWindow = 0
    var underInWindow = 0
    var day = gridStart
    while (!day.isAfter(today)) {
        val rec = recordsByDate[day]
        if (hasTrackedDayData(rec)) {
            trackedInWindow++
            if (rec!!.totalMinutes <= effectiveTargetMinutes(rec, fallbackTargetMinutes)) {
                underInWindow++
            }
        }
        day = day.plusDays(1)
    }

    return TrendsSummary(
        underTargetStreak = underStreak,
        noLongSessionStreak = noLongStreak,
        weeklyPickups = weeklyPickups,
        gridStartMonday = gridStart,
        daysUnderInWindow = underInWindow,
        trackedDaysInWindow = trackedInWindow
    )
}

object MilestoneChecker {
    const val CHANNEL_ID = "notitime_milestones"
    private const val GROUP_KEY = "notitime_milestone_group"
    private const val NOTIF_ID_STREAK = 3
    private const val NOTIF_ID_NO_LONG = 4
    private const val NOTIF_ID_PICKUPS = 5
    private val lock = Any()

    fun ensureChannel(appContext: Context) {
        val nm = appContext.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Milestones & Streaks",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Daily morning check for screen-time streaks and weekly improvements"
                setShowBadge(true)
            }
        )
    }

    fun maybeCheckMorningMilestones(appContext: Context, today: LocalDate = LocalDate.now()) {
        if (LocalDate.now() != today || LocalTime.now().hour < MORNING_CHECK_HOUR) return
        val isInteractive = appContext.getSystemService(PowerManager::class.java)?.isInteractive == true
        val isUnlocked = appContext.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false
        if (!isInteractive || !isUnlocked) return
        if (!hasUsageAccess(appContext) || !hasNotificationPermission(appContext)) return

        val prefs = appContext.getSharedPreferences(NotiTimePrefs.NAME, Context.MODE_PRIVATE)
        val todayStr = today.toString()

        synchronized(lock) {
            if (prefs.getString(NotiTimePrefs.KEY_MILESTONE_CHECK_DATE, null) == todayStr) return

            ensureChannel(appContext)
            val isTargetEnabled = prefs.getBoolean(NotiTimePrefs.KEY_IS_TARGET_ENABLED, false)
            val fallbackTarget = NotiTimePrefs.clampTarget(
                prefs.getLong(
                    NotiTimePrefs.KEY_DAILY_TARGET_MINUTES,
                    NotiTimePrefs.DEFAULT_DAILY_TARGET_MINUTES
                )
            )
            val recordsByDate = DailyHistoryStore.loadAllRecords(appContext).associateBy { it.date }
            val summary = computeTrendsSummary(recordsByDate, today, fallbackTarget)
            val nm = appContext.getSystemService(NotificationManager::class.java)
            val editor = prefs.edit().putString(NotiTimePrefs.KEY_MILESTONE_CHECK_DATE, todayStr)

            // 1. Consecutive days under daily target (only when Daily Target is enabled)
            if (isTargetEnabled) {
                val lastStreak = prefs.getInt(NotiTimePrefs.KEY_LAST_STREAK_MILESTONE, 0)
                val hitStreak = STREAK_MILESTONES.lastOrNull { it <= summary.underTargetStreak }
                if (hitStreak == null || hitStreak < lastStreak) {
                    val resetTo = hitStreak ?: 0
                    if (lastStreak != resetTo) {
                        editor.putInt(NotiTimePrefs.KEY_LAST_STREAK_MILESTONE, resetTo)
                    }
                } else if (hitStreak > lastStreak) {
                    editor.putInt(NotiTimePrefs.KEY_LAST_STREAK_MILESTONE, hitStreak)
                    nm?.notify(
                        NOTIF_ID_STREAK,
                        buildMilestoneNotification(
                            appContext = appContext,
                            title = "$hitStreak-day streak",
                            body = "Under your ${formatDuration(fallbackTarget)} daily target for $hitStreak straight days."
                        )
                    )
                }
            }

            // 2. Consecutive days without a session > 30 min
            val lastNoLong = prefs.getInt(NotiTimePrefs.KEY_LAST_NO_LONG_MILESTONE, 0)
            val hitNoLong = NO_LONG_MILESTONES.lastOrNull { it <= summary.noLongSessionStreak }
            if (hitNoLong == null || hitNoLong < lastNoLong) {
                val resetTo = hitNoLong ?: 0
                if (lastNoLong != resetTo) {
                    editor.putInt(NotiTimePrefs.KEY_LAST_NO_LONG_MILESTONE, resetTo)
                }
            } else if (hitNoLong > lastNoLong) {
                editor.putInt(NotiTimePrefs.KEY_LAST_NO_LONG_MILESTONE, hitNoLong)
                nm?.notify(
                    NOTIF_ID_NO_LONG,
                    buildMilestoneNotification(
                        appContext = appContext,
                        title = "$hitNoLong days focused",
                        body = "No session over $NO_LONG_SESSION_LIMIT_MIN min for $hitNoLong consecutive days."
                    )
                )
            }

            // 3. Reduced pickups vs previous 7 days (at most once every 7 days)
            val weekly = summary.weeklyPickups
            if (weekly != null && weekly.changePct <= -PICKUP_DROP_THRESHOLD_PCT) {
                val lastDrop = prefs.getString(NotiTimePrefs.KEY_LAST_PICKUP_DROP_DATE, null)
                    ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                val cooledDown = lastDrop == null || ChronoUnit.DAYS.between(lastDrop, today) >= 7L
                if (cooledDown) {
                    editor.putString(NotiTimePrefs.KEY_LAST_PICKUP_DROP_DATE, todayStr)
                    val dropPct = -weekly.changePct
                    val recent = weekly.recentAvgPerDay.roundToInt()
                    val prev = weekly.prevAvgPerDay.roundToInt()
                    nm?.notify(
                        NOTIF_ID_PICKUPS,
                        buildMilestoneNotification(
                            appContext = appContext,
                            title = "Fewer pickups this week",
                            body = "Down $dropPct% vs last week ($recent vs $prev/day)."
                        )
                    )
                }
            }

            editor.apply()
        }
    }

    private fun buildMilestoneNotification(
        appContext: Context,
        title: String,
        body: String
    ) = NotificationCompat.Builder(appContext, CHANNEL_ID)
        .setContentTitle(title)
        .setContentText(body)
        .setSmallIcon(R.drawable.ic_notitime)
        .setContentIntent(
            PendingIntent.getActivity(
                appContext,
                200,
                Intent(appContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setAutoCancel(true)
        .setGroup(GROUP_KEY)
        .setCategory(NotificationCompat.CATEGORY_STATUS)
        .build()
}

@Composable
fun TrendsTabContent(
    recordsByDate: Map<LocalDate, DailyRecord>,
    today: LocalDate,
    isTargetEnabled: Boolean,
    targetMinutes: Long,
    accentColor: Color,
    secondaryColor: Color,
    onSelectPastDate: (LocalDate) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val summary = remember(recordsByDate, today, targetMinutes) {
        computeTrendsSummary(recordsByDate, today, targetMinutes)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isTargetEnabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StreakPill(
                    label = "Target streak",
                    value = "${summary.underTargetStreak}d",
                    subtitle = "Under ${formatDuration(targetMinutes)}",
                    dotColor = accentColor,
                    modifier = Modifier.weight(1f)
                )
                StreakPill(
                    label = "Short sessions",
                    value = "${summary.noLongSessionStreak}d",
                    subtitle = "No session > ${NO_LONG_SESSION_LIMIT_MIN}m",
                    dotColor = secondaryColor,
                    modifier = Modifier.weight(1f)
                )
            }

            StreakHeatmapCard(
                gridStartMonday = summary.gridStartMonday,
                today = today,
                recordsByDate = recordsByDate,
                fallbackTargetMinutes = targetMinutes,
                daysUnder = summary.daysUnderInWindow,
                trackedDays = summary.trackedDaysInWindow,
                accentColor = accentColor,
                onSelectPastDate = onSelectPastDate
            )
        } else {
            StreakPill(
                label = "Short sessions",
                value = "${summary.noLongSessionStreak}d",
                subtitle = "No session > ${NO_LONG_SESSION_LIMIT_MIN}m",
                dotColor = secondaryColor,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(DockShape)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Daily target is off",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Turn it on in Settings to unlock your streak & 12-week heatmap.",
                        color = TextMuted.copy(alpha = 0.78f),
                        fontSize = 12.sp
                    )
                }
                Text(
                    text = "Settings",
                    color = secondaryColor,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(secondaryColor.copy(alpha = 0.14f))
                        .border(0.8.dp, secondaryColor.copy(alpha = 0.45f), CircleShape)
                        .clickable(onClick = onOpenSettings)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        WeeklyPickupsCard(
            weekly = summary.weeklyPickups,
            secondaryColor = secondaryColor
        )
    }
}

@Composable
private fun StreakPill(
    label: String,
    value: String,
    subtitle: String,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .liquidGlass(CircleShape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = TextMuted.copy(alpha = 0.80f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                color = TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Text(
                text = subtitle,
                color = TextMuted.copy(alpha = 0.65f),
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StreakHeatmapCard(
    gridStartMonday: LocalDate,
    today: LocalDate,
    recordsByDate: Map<LocalDate, DailyRecord>,
    fallbackTargetMinutes: Long,
    daysUnder: Int,
    trackedDays: Int,
    accentColor: Color,
    onSelectPastDate: (LocalDate) -> Unit
) {
    val spanLabel = remember(gridStartMonday, today) {
        "${gridStartMonday.format(HeatmapSpanFormatter)} – ${today.format(HeatmapSpanFormatter)}"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(DockShape)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = "12-week streak map",
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = spanLabel,
                    color = TextMuted.copy(alpha = 0.72f),
                    fontSize = 11.sp
                )
            }
            Text(
                text = if (trackedDays > 0) "$daysUnder / $trackedDays under" else "No days yet",
                color = TextMuted.copy(alpha = 0.85f),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (row in 0..6) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = HeatmapDayLabels[row],
                        color = TextMuted.copy(alpha = 0.62f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.width(12.dp)
                    )
                    for (col in 0 until HEATMAP_WEEKS) {
                        val cellDate = gridStartMonday.plusDays((col * 7 + row).toLong())
                        val isFuture = cellDate.isAfter(today)
                        val isToday = cellDate == today
                        val record = if (isFuture) null else recordsByDate[cellDate]

                        if (isFuture) {
                            Spacer(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                            )
                        } else {
                            val cellColor = heatmapCellColor(
                                record = record,
                                fallbackTargetMinutes = fallbackTargetMinutes,
                                accentColor = accentColor
                            )
                            val borderColor = when {
                                isToday -> Color(0xCCFFFFFF)
                                !hasTrackedDayData(record) -> Color(0x22FFFFFF)
                                else -> Color.Transparent
                            }
                            val borderWidth = if (isToday) 1.2.dp else 0.6.dp

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(CellShape)
                                    .background(cellColor)
                                    .border(borderWidth, borderColor, CellShape)
                                    .clickable(
                                        enabled = cellDate.isBefore(today),
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = { onSelectPastDate(cellDate) }
                                    )
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tap any past square",
                color = TextMuted.copy(alpha = 0.62f),
                fontSize = 10.5.sp
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendSwatch(Color(0x14FFFFFF), "None", border = Color(0x28FFFFFF))
                LegendSwatch(OverTargetSoft, "Over")
                LegendSwatch(accentColor.copy(alpha = 0.45f), "Under")
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(LegendDotShape)
                        .background(accentColor.copy(alpha = 0.92f))
                )
            }
        }
    }
}

private fun heatmapCellColor(
    record: DailyRecord?,
    fallbackTargetMinutes: Long,
    accentColor: Color
): Color {
    if (!hasTrackedDayData(record)) return Color(0x12FFFFFF)
    val total = record!!.totalMinutes
    val target = effectiveTargetMinutes(record, fallbackTargetMinutes).coerceAtLeast(1L)
    if (total > target) {
        return if (total > (target * 1.25f)) OverTargetStrong else OverTargetSoft
    }
    val ratio = total.toFloat() / target.toFloat()
    return when {
        ratio <= 0.50f -> accentColor.copy(alpha = 0.92f)
        ratio <= 0.80f -> accentColor.copy(alpha = 0.66f)
        else -> accentColor.copy(alpha = 0.42f)
    }
}

@Composable
private fun LegendSwatch(
    color: Color,
    label: String,
    border: Color = Color.Transparent
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(LegendDotShape)
                .background(color)
                .border(0.6.dp, border, LegendDotShape)
        )
        Text(
            text = label,
            color = TextMuted.copy(alpha = 0.66f),
            fontSize = 10.sp
        )
    }
}

@Composable
private fun WeeklyPickupsCard(
    weekly: WeeklyPickupComparison?,
    secondaryColor: Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(DockShape)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Weekly pickups",
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Last 7 days vs prior 7 days",
                    color = TextMuted.copy(alpha = 0.72f),
                    fontSize = 11.sp
                )
            }
            if (weekly != null) {
                val badgeText = when {
                    weekly.changePct < 0 -> "${weekly.changePct}%"
                    weekly.changePct > 0 -> "+${weekly.changePct}%"
                    else -> "Same"
                }
                val badgeColor = when {
                    weekly.changePct <= -PICKUP_DROP_THRESHOLD_PCT -> secondaryColor
                    weekly.changePct > 0 -> OverTargetText
                    else -> TextMuted
                }
                Text(
                    text = badgeText,
                    color = badgeColor,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            } else {
                Text(
                    text = "—",
                    color = TextMuted,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (weekly != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Last 7 days (${weekly.recentTrackedDays}d)",
                        color = TextMuted.copy(alpha = 0.70f),
                        fontSize = 11.sp
                    )
                    Text(
                        text = "${weekly.recentAvgPerDay.roundToInt()} / day",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Prior 7 days (${weekly.prevTrackedDays}d)",
                        color = TextMuted.copy(alpha = 0.70f),
                        fontSize = 11.sp
                    )
                    Text(
                        text = "${weekly.prevAvgPerDay.roundToInt()} / day",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }
        } else {
            Text(
                text = "Needs at least $MIN_TRACKED_DAYS_PER_WEEK tracked days in each of the last two weeks.",
                color = TextMuted.copy(alpha = 0.72f),
                fontSize = 12.sp
            )
        }
    }
}