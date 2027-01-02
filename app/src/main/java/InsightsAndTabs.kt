package com.example.notitime

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.roundToInt

enum class AppTab(val label: String) {
    HOME("Home"),
    INSIGHTS("Insights"),
    HISTORY("History"),
    SETTINGS("Settings")
}

data class DurationBucket(
    val label: String,
    val count: Int
)

data class PickupInsights(
    val totalPickups: Int,
    val pickupsPerHour: IntArray,
    val mostFrequentPickupHour: Int?,
    val mostFrequentPickupCount: Int,
    val avgGapMinutes: Float?,
    val longestGapMinutes: Float?,
    val durationBuckets: List<DurationBucket>
)

data class ReminderResponseStats(
    val evaluatedCount: Int,
    val respondedCount: Int,
    val pendingCount: Int,
    val avgLockSeconds: Int?,
    val avgBreakMinutes: Float?
) {
    val responseRatePct: Int?
        get() = if (evaluatedCount > 0) {
            ((respondedCount.toFloat() / evaluatedCount.toFloat()) * 100f).roundToInt()
        } else {
            null
        }
}

private const val LOCK_WINDOW_MIN = 2f
private const val MIN_BREAK_MIN = 5f

private val InsightBarFracs = floatArrayOf(0.40f, 0.74f, 0.54f)
private val HistoryRowFracs = floatArrayOf(0.25f, 0.50f, 0.75f)
private val BucketTileShape = RoundedCornerShape(16.dp)
private val DividerColor = Color(0x22FFFFFF)

fun computeReminderResponseStats(
    reminderTimes: List<Float>,
    rawIntervals: List<UsageInterval>,
    nowMinuteOfDay: Float?,
    hasActiveSession: Boolean,
    preMerged: List<UsageInterval>? = null
): ReminderResponseStats {
    if (reminderTimes.isEmpty() || (rawIntervals.isEmpty() && preMerged.isNullOrEmpty())) {
        return ReminderResponseStats(0, 0, 0, null, null)
    }

    val merged = preMerged ?: mergeCloseIntervals(rawIntervals)
    if (merged.isEmpty()) {
        return ReminderResponseStats(0, 0, 0, null, null)
    }

    var evaluated = 0
    var responded = 0
    var pending = 0
    var lockSecSum = 0L
    var breakMinSum = 0.0

    for (rawFiredAt in reminderTimes) {
        val firedAt = rawFiredAt.coerceIn(0f, 1440f)
        val sessionIdx = merged.indexOfLast { iv ->
            firedAt >= iv.startMinuteOfDay - 1f && firedAt <= iv.endMinuteOfDay + 1f
        }
        if (sessionIdx < 0) continue

        val session = merged[sessionIdx]
        val nowMin = nowMinuteOfDay
        val isActiveNow = hasActiveSession && nowMin != null && sessionIdx == merged.lastIndex
        val lockDelayMin = (session.endMinuteOfDay - firedAt).coerceAtLeast(0f)

        if (isActiveNow) {
            val elapsedSinceAlert = (nowMin - firedAt).coerceAtLeast(0f)
            if (elapsedSinceAlert <= LOCK_WINDOW_MIN) pending++ else evaluated++
            continue
        }

        if (lockDelayMin > LOCK_WINDOW_MIN) {
            evaluated++
            continue
        }

        val nextSession = merged.getOrNull(sessionIdx + 1)
        if (nextSession != null) {
            val breakMin = (nextSession.startMinuteOfDay - session.endMinuteOfDay).coerceAtLeast(0f)
            evaluated++
            if (breakMin >= MIN_BREAK_MIN) {
                responded++
                lockSecSum += (lockDelayMin * 60f).roundToInt()
                breakMinSum += breakMin
            }
        } else {
            val refEnd = nowMin ?: 1440f
            val offSoFar = (refEnd - session.endMinuteOfDay).coerceAtLeast(0f)
            if (offSoFar >= MIN_BREAK_MIN) {
                evaluated++
                responded++
                lockSecSum += (lockDelayMin * 60f).roundToInt()
                breakMinSum += offSoFar
            } else {
                pending++
            }
        }
    }

    return ReminderResponseStats(
        evaluatedCount = evaluated,
        respondedCount = responded,
        pendingCount = pending,
        avgLockSeconds = if (responded > 0) (lockSecSum.toFloat() / responded).roundToInt() else null,
        avgBreakMinutes = if (responded > 0) (breakMinSum / responded).toFloat() else null
    )
}

fun computePickupInsights(
    rawIntervals: List<UsageInterval>,
    preMerged: List<UsageInterval>? = null
): PickupInsights {
    val merged = preMerged ?: mergeCloseIntervals(rawIntervals)
    val pickupsPerHour = IntArray(24)

    var lt1 = 0
    var b1to5 = 0
    var b5to15 = 0
    var b15to30 = 0
    var b30Plus = 0

    for (iv in merged) {
        val startHour = (iv.startMinuteOfDay / 60f).toInt().coerceIn(0, 23)
        pickupsPerHour[startHour]++

        val durationMin = (iv.endMinuteOfDay - iv.startMinuteOfDay).coerceAtLeast(0f)
        when {
            durationMin < 1f -> lt1++
            durationMin < 5f -> b1to5++
            durationMin < 15f -> b5to15++
            durationMin < 30f -> b15to30++
            else -> b30Plus++
        }
    }

    var bestHour: Int? = null
    var bestCount = 0
    for (h in 0..23) {
        if (pickupsPerHour[h] > bestCount) {
            bestCount = pickupsPerHour[h]
            bestHour = h
        }
    }

    var gapSum = 0.0
    var gapCount = 0
    var maxGap = 0f
    for (i in 1 until merged.size) {
        val gap = (merged[i].startMinuteOfDay - merged[i - 1].endMinuteOfDay).coerceAtLeast(0f)
        gapSum += gap
        gapCount++
        if (gap > maxGap) maxGap = gap
    }

    return PickupInsights(
        totalPickups = merged.size,
        pickupsPerHour = pickupsPerHour,
        mostFrequentPickupHour = bestHour,
        mostFrequentPickupCount = bestCount,
        avgGapMinutes = if (gapCount > 0) (gapSum / gapCount).toFloat() else null,
        longestGapMinutes = if (gapCount > 0) maxGap else null,
        durationBuckets = listOf(
            DurationBucket("< 1 min", lt1),
            DurationBucket("1–5 min", b1to5),
            DurationBucket("5–15 min", b5to15),
            DurationBucket("15–30 min", b15to30),
            DurationBucket("30+ min", b30Plus)
        )
    )
}

@Composable
fun FloatingBottomTabBar(
    selectedTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(CircleShape)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) accentColor.copy(alpha = 0.22f) else Color.Transparent,
                    animationSpec = tween(180),
                    label = "tabBg"
                )
                val borderColor by animateColorAsState(
                    targetValue = if (isSelected) accentColor.copy(alpha = 0.48f) else Color.Transparent,
                    animationSpec = tween(180),
                    label = "tabBorder"
                )
                val fgColor by animateColorAsState(
                    targetValue = if (isSelected) TextPrimary else TextMuted.copy(alpha = 0.72f),
                    animationSpec = tween(180),
                    label = "tabFg"
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(bgColor)
                        .border(0.8.dp, borderColor, CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelectTab(tab) }
                        )
                        .padding(vertical = 9.dp)
                ) {
                    TabIcon(
                        tab = tab,
                        color = if (isSelected) accentColor else fgColor,
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = tab.label,
                        color = fgColor,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun TabIcon(
    tab: AppTab,
    color: Color,
    modifier: Modifier = Modifier
) {
    val homePath = remember { Path() }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.65.dp.toPx()

        when (tab) {
            AppTab.HOME -> {
                homePath.reset()
                homePath.moveTo(w * 0.14f, h * 0.47f)
                homePath.lineTo(w * 0.50f, h * 0.16f)
                homePath.lineTo(w * 0.86f, h * 0.47f)
                homePath.moveTo(w * 0.24f, h * 0.41f)
                homePath.lineTo(w * 0.24f, h * 0.82f)
                homePath.lineTo(w * 0.76f, h * 0.82f)
                homePath.lineTo(w * 0.76f, h * 0.41f)
                homePath.moveTo(w * 0.42f, h * 0.82f)
                homePath.lineTo(w * 0.42f, h * 0.58f)
                homePath.lineTo(w * 0.58f, h * 0.58f)
                homePath.lineTo(w * 0.58f, h * 0.82f)
                drawPath(
                    path = homePath,
                    color = color,
                    style = Stroke(
                        width = stroke,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            AppTab.INSIGHTS -> {
                val barW = w * 0.19f
                val cr = CornerRadius(barW / 2f, barW / 2f)
                val bottom = h * 0.86f
                for (i in InsightBarFracs.indices) {
                    val x = when (i) {
                        0 -> w * 0.14f
                        1 -> (w - barW) / 2f
                        else -> w * 0.86f - barW
                    }
                    val bh = h * InsightBarFracs[i]
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, bottom - bh),
                        size = Size(barW, bh),
                        cornerRadius = cr
                    )
                }
            }

            AppTab.HISTORY -> {
                val dotR = 1.5.dp.toPx()
                for (frac in HistoryRowFracs) {
                    val y = h * frac
                    drawCircle(
                        color = color,
                        radius = dotR,
                        center = Offset(w * 0.18f, y)
                    )
                    drawLine(
                        color = color,
                        start = Offset(w * 0.36f, y),
                        end = Offset(w * 0.86f, y),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }
            }

            AppTab.SETTINGS -> {
                val y1 = h * 0.32f
                val y2 = h * 0.68f
                drawLine(color, Offset(w * 0.14f, y1), Offset(w * 0.86f, y1), stroke, StrokeCap.Round)
                drawCircle(color, 2.7.dp.toPx(), Offset(w * 0.66f, y1))
                drawLine(color, Offset(w * 0.14f, y2), Offset(w * 0.86f, y2), stroke, StrokeCap.Round)
                drawCircle(color, 2.7.dp.toPx(), Offset(w * 0.34f, y2))
            }
        }
    }
}

@Composable
fun InsightsTabContent(
    insights: PickupInsights,
    accentColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier,
    dayLabel: String = "today"
) {
    val isToday = dayLabel == "today"
    val peakHourLabel = insights.mostFrequentPickupHour?.let { formatHourStart(it) } ?: "—"
    val peakSubLabel = insights.mostFrequentPickupHour?.let { h ->
        val pWord = if (insights.mostFrequentPickupCount == 1) "pickup" else "pickups"
        "${formatHourRange(h)} · ${insights.mostFrequentPickupCount} $pWord"
    } ?: "No pickups yet"

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            InsightStatPill(
                label = "Peak Hour",
                value = peakHourLabel,
                subtitle = peakSubLabel,
                dotColor = accentColor,
                modifier = Modifier.weight(1f)
            )
            InsightStatPill(
                label = "Total Pickups",
                value = insights.totalPickups.toString(),
                subtitle = if (isToday) "Unlocks today" else "Unlocks that day",
                dotColor = secondaryColor,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            InsightStatPill(
                label = "Avg Gap",
                value = formatGapDuration(insights.avgGapMinutes),
                subtitle = "Between sessions",
                dotColor = Color(0xE6FFFFFF),
                modifier = Modifier.weight(1f)
            )
            InsightStatPill(
                label = "Longest Gap",
                value = formatGapDuration(insights.longestGapMinutes),
                subtitle = if (isToday) "Time away today" else "Longest break",
                dotColor = accentColor,
                modifier = Modifier.weight(1f)
            )
        }

        PickupsPerHourCard(
            insights = insights,
            accentColor = accentColor,
            footerSuffix = if (isToday) "today" else "on $dayLabel"
        )

        DurationBucketsCard(
            buckets = insights.durationBuckets,
            totalPickups = insights.totalPickups,
            accentColor = accentColor
        )
    }
}

@Composable
private fun InsightStatPill(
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
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
private fun PickupsPerHourCard(
    insights: PickupInsights,
    accentColor: Color,
    footerSuffix: String = "today"
) {
    val maxCount = (insights.pickupsPerHour.maxOrNull() ?: 0).coerceAtLeast(1)
    val peakHour = insights.mostFrequentPickupHour
    val peakFooter = peakHour?.let { h ->
        "Peak · ${formatHourRange(h)} (${insights.mostFrequentPickupCount})"
    } ?: "Peak · —"
    val totalWord = if (insights.totalPickups == 1) "pickup" else "pickups"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(DockShape)
            .padding(horizontal = 18.dp, vertical = 18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Pickups per hour",
                color = TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Max $maxCount / hr",
                color = TextMuted.copy(alpha = 0.72f),
                fontSize = 11.sp,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
        ) {
            val w = size.width
            val h = size.height
            val gap = 3.5.dp.toPx()
            val barW = ((w - gap * 23f) / 24f).coerceAtLeast(2f)
            val corner = CornerRadius(minOf(barW / 2f, 3.dp.toPx()), minOf(barW / 2f, 3.dp.toPx()))

            drawLine(
                color = Color(0x18FFFFFF),
                start = Offset(0f, 0f),
                end = Offset(w, 0f),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = Color(0x18FFFFFF),
                start = Offset(0f, h / 2f),
                end = Offset(w, h / 2f),
                strokeWidth = 1.dp.toPx()
            )

            for (hour in 0..23) {
                val count = insights.pickupsPerHour[hour]
                val x = hour * (barW + gap)
                if (count == 0) {
                    val baseH = 3.dp.toPx()
                    drawRoundRect(
                        color = Color(0x1EFFFFFF),
                        topLeft = Offset(x, h - baseH),
                        size = Size(barW, baseH),
                        cornerRadius = corner
                    )
                } else {
                    val frac = count.toFloat() / maxCount.toFloat()
                    val barH = max(6.dp.toPx(), h * frac)
                    drawRoundRect(
                        color = if (hour == peakHour) accentColor else Color(0xD9FFFFFF),
                        topLeft = Offset(x, h - barH),
                        size = Size(barW, barH),
                        cornerRadius = corner
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            HourAxisLabels.forEach { hour ->
                Text(
                    text = hour,
                    color = TextMuted.copy(alpha = 0.72f),
                    fontSize = 10.sp,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(DividerColor)
        )
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = peakFooter,
                color = TextMuted.copy(alpha = 0.80f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Text(
                text = "${insights.totalPickups} $totalWord $footerSuffix",
                color = TextMuted.copy(alpha = 0.72f),
                fontSize = 11.sp,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }
    }
}

@Composable
private fun DurationBucketsCard(
    buckets: List<DurationBucket>,
    totalPickups: Int,
    accentColor: Color
) {
    val maxBucket = buckets.maxOfOrNull { it.count } ?: 0
    val topRow = buckets.take(3)
    val bottomRow = buckets.drop(3)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(DockShape)
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Session lengths",
                color = TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "$totalPickups total",
                color = TextMuted.copy(alpha = 0.72f),
                fontSize = 11.sp,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            topRow.forEach { bucket ->
                DurationBucketTile(
                    bucket = bucket,
                    totalPickups = totalPickups,
                    isPeak = maxBucket > 0 && bucket.count == maxBucket,
                    accentColor = accentColor,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (bottomRow.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                bottomRow.forEach { bucket ->
                    DurationBucketTile(
                        bucket = bucket,
                        totalPickups = totalPickups,
                        isPeak = maxBucket > 0 && bucket.count == maxBucket,
                        accentColor = accentColor,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun DurationBucketTile(
    bucket: DurationBucket,
    totalPickups: Int,
    isPeak: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val pct = if (totalPickups > 0) {
        ((bucket.count.toFloat() / totalPickups) * 100f).roundToInt()
    } else {
        0
    }

    Column(
        modifier = modifier
            .clip(BucketTileShape)
            .background(if (isPeak) accentColor.copy(alpha = 0.16f) else Color(0x0EFFFFFF))
            .border(
                width = if (isPeak) 0.9.dp else 0.7.dp,
                color = if (isPeak) accentColor.copy(alpha = 0.55f) else Color(0x1EFFFFFF),
                shape = BucketTileShape
            )
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = bucket.count.toString(),
            color = TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
        Text(
            text = bucket.label,
            color = TextMuted.copy(alpha = 0.86f),
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "$pct%",
            color = if (isPeak) accentColor else TextMuted.copy(alpha = 0.62f),
            fontSize = 10.sp,
            fontWeight = if (isPeak) FontWeight.SemiBold else FontWeight.Normal,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
    }
}

@Composable
fun HistoryTabContent(
    intervals: List<UsageInterval>,
    accentColor: Color,
    modifier: Modifier = Modifier,
    emptyMessage: String = "No sessions recorded today yet.",
    preMerged: List<UsageInterval>? = null
) {
    val sessions = remember(intervals, preMerged) {
        (preMerged ?: mergeCloseIntervals(intervals)).sortedByDescending { it.startMinuteOfDay }
    }

    if (sessions.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .liquidGlass(DockShape)
                .padding(vertical = 36.dp, horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = emptyMessage,
                color = TextMuted,
                fontSize = 13.sp
            )
        }
        return
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlass(DockShape)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            itemsIndexed(
                items = sessions,
                key = { _, iv -> "${iv.startMinuteOfDay}_${iv.endMinuteOfDay}" }
            ) { index, iv ->
                val durationMin = (iv.endMinuteOfDay - iv.startMinuteOfDay).coerceAtLeast(0f)
                val durationLabel = if (durationMin < 1f) {
                    "<1 min"
                } else {
                    formatDurationApp(durationMin.toLong())
                }
                val rangeLabel = "${formatMinuteOfDay(iv.startMinuteOfDay.toInt())} – ${
                    formatMinuteOfDay(iv.endMinuteOfDay.toInt())
                }"

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 13.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(if (index == 0) accentColor else Color(0x38FFFFFF))
                            )
                            Text(
                                text = rangeLabel,
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                        Text(
                            text = durationLabel,
                            color = TextMuted.copy(alpha = 0.88f),
                            fontSize = 13.sp,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }

                    if (index < sessions.lastIndex) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                                .height(1.dp)
                                .background(DividerColor)
                        )
                    }
                }
            }
        }
    }
}

private fun formatHourStart(hour: Int): String {
    val h = hour.coerceIn(0, 23)
    val period = if (h < 12) "AM" else "PM"
    val h12 = when {
        h == 0 -> 12
        h > 12 -> h - 12
        else -> h
    }
    return "$h12 $period"
}

private fun formatHourRange(hour: Int): String {
    val start = hour.coerceIn(0, 23)
    val end = (start + 1) % 24
    fun h12(h: Int) = when {
        h == 0 -> 12
        h > 12 -> h - 12
        else -> h
    }
    val pStart = if (start < 12) "AM" else "PM"
    val pEnd = if (end < 12) "AM" else "PM"
    return if (pStart == pEnd) {
        "${h12(start)}–${h12(end)} $pStart"
    } else {
        "${h12(start)} $pStart–${h12(end)} $pEnd"
    }
}

internal fun formatGapDuration(minutes: Float?): String {
    if (minutes == null) return "—"
    if (minutes < 1f) return "<1 min"
    return formatDurationApp(minutes.roundToInt().toLong())
}