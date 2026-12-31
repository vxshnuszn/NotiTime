package com.example.notitime

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.graphics.SweepGradient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
internal fun ModernChronoDial24h(
    intervals: List<UsageInterval>,
    hasActiveSession: Boolean,
    sessionCount: Int,
    totalMinutes: Long,
    nowMinutes: () -> Float,
    accentColor: Color,
    secondaryColor: Color,
    drawProgress: () -> Float
) {
    val sessionLabel = if (sessionCount == 1) "session" else "sessions"
    val textMeasurer = rememberTextMeasurer()

    val dayPercentText = remember(totalMinutes) {
        val pct = (totalMinutes / 1440f) * 100f
        when {
            totalMinutes <= 0L -> "0% of the day"
            pct < 1f -> "<1% of the day"
            else -> "${pct.roundToInt()}% of the day"
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .widthIn(max = 322.dp)
            .fillMaxWidth()
            .aspectRatio(1f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 6.dp, top = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(4.5.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.92f))
            )
            Text(
                text = "AM",
                color = TextMuted.copy(alpha = 0.92f),
                fontSize = 10.sp,
                letterSpacing = 1.8.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 6.dp, top = 6.dp)
        ) {
            Text(
                text = "PM",
                color = TextMuted.copy(alpha = 0.92f),
                fontSize = 10.sp,
                letterSpacing = 1.8.sp,
                fontWeight = FontWeight.SemiBold
            )
            Box(
                modifier = Modifier
                    .size(4.5.dp)
                    .clip(CircleShape)
                    .background(secondaryColor.copy(alpha = 0.92f))
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(GlassDialSheenBrush)
                .border(0.75.dp, GlassBorderBrush, CircleShape)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val trackWidth = 7.dp.toPx()
                        val ringRadius = size.minDimension / 2f - 20.dp.toPx()
                        val topLeft = Offset(center.x - ringRadius, center.y - ringRadius)
                        val arcSize = Size(ringRadius * 2f, ringRadius * 2f)
                        val outerBezelR = ringRadius + trackWidth / 2f + 6.dp.toPx()
                        val tickOuter = ringRadius - 12.dp.toPx()
                        val labelRadius = tickOuter - 24.dp.toPx()

                        val arcBrush = Brush.sweepGradient(
                            colors = listOf(accentColor, secondaryColor, accentColor),
                            center = center
                        )
                        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            style = Paint.Style.STROKE
                            strokeWidth = trackWidth
                            strokeCap = Paint.Cap.BUTT
                            maskFilter = BlurMaskFilter(4.5.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                            shader = SweepGradient(
                                center.x,
                                center.y,
                                intArrayOf(
                                    accentColor.copy(alpha = 0.42f).toArgb(),
                                    secondaryColor.copy(alpha = 0.46f).toArgb(),
                                    accentColor.copy(alpha = 0.42f).toArgb()
                                ),
                                null
                            )
                        }

                        val majorStyle = TextStyle(
                            color = TextPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val minorStyle = TextStyle(
                            color = Color(0xB0FFFFFF),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        val hourLabels = (0 until 24).map { hour ->
                            val label = when {
                                hour == 0 || hour == 12 -> "12"
                                hour < 12 -> hour.toString()
                                else -> (hour - 12).toString()
                            }
                            val rad = (90f + hour * 15f) * PI / 180.0
                            val pos = Offset(
                                x = center.x + (labelRadius * cos(rad)).toFloat(),
                                y = center.y + (labelRadius * sin(rad)).toFloat()
                            )
                            val layout = textMeasurer.measure(
                                label,
                                if (hour % 6 == 0) majorStyle else minorStyle
                            )
                            layout to Offset(
                                x = pos.x - layout.size.width / 2f,
                                y = pos.y - layout.size.height / 2f
                            )
                        }

                        onDrawBehind {
                            val currentNowMin = nowMinutes().coerceIn(0f, 1440f)

                            // Double bezel rings
                            drawCircle(Color(0x34FFFFFF), outerBezelR, center, style = Stroke(0.7.dp.toPx()))
                            drawCircle(Color(0x18FFFFFF), outerBezelR - 2.5.dp.toPx(), center, style = Stroke(0.55.dp.toPx()))

                            // Cardinal outer pips (12, 6, 12, 6)
                            for (q in 0 until 4) {
                                val rad = (90f + q * 90f) * PI / 180.0
                                val pipPos = Offset(
                                    x = center.x + ((outerBezelR + 2.8.dp.toPx()) * cos(rad)).toFloat(),
                                    y = center.y + ((outerBezelR + 2.8.dp.toPx()) * sin(rad)).toFloat()
                                )
                                drawCircle(Color(0xC8FFFFFF), 1.6.dp.toPx(), pipPos)
                            }

                            // Translucent track & inner hairline
                            drawArc(
                                color = Color(0x18FFFFFF),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(trackWidth)
                            )
                            drawCircle(
                                color = Color(0x2AFFFFFF),
                                radius = ringRadius - trackWidth / 2f - 0.8.dp.toPx(),
                                center = center,
                                style = Stroke(0.55.dp.toPx())
                            )

                            // Usage segments
                            val maxSweepAngle = drawProgress().coerceIn(0f, 1f) * 360f
                            intervals.forEachIndexed { index, session ->
                                val isLiveTail = hasActiveSession && index == intervals.lastIndex
                                val safeStart = session.startMinuteOfDay.coerceIn(0f, 1440f)
                                val rawEnd = if (isLiveTail) {
                                    maxOf(session.endMinuteOfDay, currentNowMin)
                                } else {
                                    session.endMinuteOfDay
                                }
                                val safeEnd = rawEnd.coerceIn(safeStart, 1440f)
                                val startOffsetDeg = (safeStart / 1440f) * 360f
                                if (startOffsetDeg < maxSweepAngle) {
                                    val rawSweep = ((safeEnd - safeStart) / 1440f) * 360f
                                    val clampedEnd = (startOffsetDeg + rawSweep.coerceAtLeast(0.5f))
                                        .coerceAtMost(minOf(maxSweepAngle, 360f))
                                    val sweep = clampedEnd - startOffsetDeg
                                    if (sweep > 0f) {
                                        drawContext.canvas.nativeCanvas.drawArc(
                                            topLeft.x, topLeft.y,
                                            topLeft.x + arcSize.width, topLeft.y + arcSize.height,
                                            90f + startOffsetDeg, sweep, false, glowPaint
                                        )
                                        drawArc(
                                            brush = arcBrush,
                                            startAngle = 90f + startOffsetDeg,
                                            sweepAngle = sweep,
                                            useCenter = false,
                                            topLeft = topLeft,
                                            size = arcSize,
                                            style = Stroke(trackWidth, cap = StrokeCap.Butt)
                                        )
                                    }
                                }
                            }

                            // "Now" marker
                            val nowRad = (90f + (currentNowMin / 1440f) * 360f) * PI / 180.0
                            val trackInnerEdge = ringRadius - trackWidth / 2f - 2.dp.toPx()
                            val trackOuterEdge = ringRadius + trackWidth / 2f + 2.dp.toPx()
                            val nowInner = Offset(
                                center.x + (trackInnerEdge * cos(nowRad)).toFloat(),
                                center.y + (trackInnerEdge * sin(nowRad)).toFloat()
                            )
                            val nowOuter = Offset(
                                center.x + (trackOuterEdge * cos(nowRad)).toFloat(),
                                center.y + (trackOuterEdge * sin(nowRad)).toFloat()
                            )
                            drawLine(Color(0x66000000), nowInner, nowOuter, 3.8.dp.toPx(), StrokeCap.Round)
                            drawLine(TextPrimary, nowInner, nowOuter, 1.8.dp.toPx(), StrokeCap.Round)

                            // Chronograph tick marks
                            for (i in 0 until 96) {
                                val rad = (90f + (i / 96f) * 360f) * PI / 180.0
                                if (i % 24 == 0) {
                                    val batonLen = 12.dp.toPx()
                                    val perpAngle = rad + PI / 2.0
                                    val halfGap = 1.8.dp.toPx()
                                    for (side in listOf(-1f, 1f)) {
                                        val ox = (cos(perpAngle) * halfGap * side).toFloat()
                                        val oy = (sin(perpAngle) * halfGap * side).toFloat()
                                        val start = Offset(
                                            center.x + (tickOuter * cos(rad)).toFloat() + ox,
                                            center.y + (tickOuter * sin(rad)).toFloat() + oy
                                        )
                                        val end = Offset(
                                            center.x + ((tickOuter - batonLen) * cos(rad)).toFloat() + ox,
                                            center.y + ((tickOuter - batonLen) * sin(rad)).toFloat() + oy
                                        )
                                        drawLine(TextPrimary, start, end, 1.3.dp.toPx(), StrokeCap.Round)
                                    }
                                } else {
                                    val isQuarter = i % 12 == 0
                                    val isHour = i % 4 == 0
                                    val tickLen = when {
                                        isQuarter -> 8.5.dp.toPx()
                                        isHour -> 5.5.dp.toPx()
                                        else -> 2.8.dp.toPx()
                                    }
                                    val start = Offset(
                                        center.x + (tickOuter * cos(rad)).toFloat(),
                                        center.y + (tickOuter * sin(rad)).toFloat()
                                    )
                                    val end = Offset(
                                        center.x + ((tickOuter - tickLen) * cos(rad)).toFloat(),
                                        center.y + ((tickOuter - tickLen) * sin(rad)).toFloat()
                                    )
                                    drawLine(
                                        color = when {
                                            isQuarter -> Color(0xE0FFFFFF)
                                            isHour -> Color(0xA6FFFFFF)
                                            else -> Color(0x32FFFFFF)
                                        },
                                        start = start,
                                        end = end,
                                        strokeWidth = when {
                                            isQuarter -> 1.35.dp.toPx()
                                            isHour -> 0.95.dp.toPx()
                                            else -> 0.65.dp.toPx()
                                        },
                                        cap = StrokeCap.Round
                                    )
                                }
                            }

                            drawCircle(Color(0x16FFFFFF), labelRadius - 14.dp.toPx(), center, style = Stroke(0.55.dp.toPx()))
                            hourLabels.forEach { (layout, topLeftPos) ->
                                drawText(textLayoutResult = layout, topLeft = topLeftPos)
                            }
                        }
                    }
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "$sessionCount",
                    color = TextPrimary,
                    fontSize = 56.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = (-1).sp,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                Text(
                    text = sessionLabel.uppercase(),
                    color = TextMuted,
                    fontSize = 10.sp,
                    letterSpacing = 2.2.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = dayPercentText,
                    color = secondaryColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}