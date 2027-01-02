package com.example.notitime

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal val HourAxisLabels = listOf("00", "06", "12", "18", "24")
private val CardinalHours = listOf(0 to "00", 6 to "06", 12 to "12", 18 to "18")
private val RibbonMarks = intArrayOf(3, 6, 9, 12, 15, 18, 21)
private val HorizonMarks = intArrayOf(6, 12, 18)
private val MatrixLegendAlphas = listOf(0.08f, 0.34f, 0.62f, 0.94f)

internal data class DialStyleOption(
    val name: String,
    val subtitle: String
)

internal val DialStyleOptions = listOf(
    DialStyleOption("Classic Dial", "Flat 24-hour face with hairline ticks"),
    DialStyleOption("Day Ribbon", "Hourly bars · 24-hour strip"),
    DialStyleOption("Horizon Arc", "Open semi-circular sweep from 00 to 24"),
    DialStyleOption("Hour Matrix", "4×6 heatmap with hour & minutes")
)

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun ModernChronoDial24h(
    intervals: List<UsageInterval>,
    hasActiveSession: Boolean,
    sessionCount: Int,
    totalMinutes: Long,
    nowMinutes: () -> Float,
    accentColor: Color,
    secondaryColor: Color = accentColor,
    drawProgress: () -> Float,
    styleIndex: Int = 0
) {
    val safeStyle = styleIndex.coerceIn(0, DialStyleOptions.lastIndex)
    val hourlyMinutes = remember(intervals) { computeHourlyMinutes(intervals) }
    val peakLabel = remember(hourlyMinutes) { formatPeakHour(hourlyMinutes) }
    val onScreenPct = formatDayOnScreenPct(totalMinutes)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(DockShape)
            .padding(horizontal = 18.dp, vertical = 18.dp)
    ) {
        AnimatedContent(
            targetState = safeStyle,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
            label = "watchFaceSwitch"
        ) { style ->
            when (style) {
                0 -> ClassicDialView(
                    intervals = intervals,
                    peakLabel = peakLabel,
                    onScreenPct = onScreenPct,
                    hasActiveSession = hasActiveSession,
                    sessionCount = sessionCount,
                    totalMinutes = totalMinutes,
                    nowMinutes = nowMinutes,
                    accentColor = accentColor,
                    drawProgress = drawProgress
                )
                1 -> DayRibbonView(
                    intervals = intervals,
                    hourlyMinutes = hourlyMinutes,
                    peakLabel = peakLabel,
                    onScreenPct = onScreenPct,
                    hasActiveSession = hasActiveSession,
                    sessionCount = sessionCount,
                    totalMinutes = totalMinutes,
                    nowMinutes = nowMinutes,
                    accentColor = accentColor,
                    drawProgress = drawProgress
                )
                2 -> HorizonArcView(
                    intervals = intervals,
                    peakLabel = peakLabel,
                    onScreenPct = onScreenPct,
                    hasActiveSession = hasActiveSession,
                    sessionCount = sessionCount,
                    totalMinutes = totalMinutes,
                    nowMinutes = nowMinutes,
                    accentColor = accentColor,
                    drawProgress = drawProgress
                )
                else -> HourMatrixView(
                    hourlyMinutes = hourlyMinutes,
                    peakLabel = peakLabel,
                    onScreenPct = onScreenPct,
                    hasActiveSession = hasActiveSession,
                    sessionCount = sessionCount,
                    totalMinutes = totalMinutes,
                    nowMinutes = nowMinutes,
                    accentColor = accentColor,
                    drawProgress = drawProgress
                )
            }
        }
    }
}

@Composable
private fun ClassicDialView(
    intervals: List<UsageInterval>,
    peakLabel: String,
    onScreenPct: Int,
    hasActiveSession: Boolean,
    sessionCount: Int,
    totalMinutes: Long,
    nowMinutes: () -> Float,
    accentColor: Color,
    drawProgress: () -> Float
) {
    val labelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color(0xBDFFFFFF).toArgb()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            Canvas(modifier = Modifier.size(268.dp)) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = size.minDimension / 2f
                val progress = drawProgress().coerceIn(0f, 1f)
                val nowMin = nowMinutes().coerceIn(0f, 1440f)

                for (step in 0 until 48) {
                    val isHour = step % 2 == 0
                    val hour = step / 2
                    val isCardinal = isHour && (hour % 6 == 0)
                    val angleRad = Math.toRadians(-90.0 + (step / 48.0) * 360.0)
                    val outerR = r * 0.98f
                    val innerR = when {
                        isCardinal -> r * 0.89f
                        isHour -> r * 0.925f
                        else -> r * 0.95f
                    }
                    drawLine(
                        color = when {
                            isCardinal -> Color(0xE6FFFFFF)
                            isHour -> Color(0x66FFFFFF)
                            else -> Color(0x28FFFFFF)
                        },
                        start = Offset(
                            cx + (cos(angleRad) * innerR).toFloat(),
                            cy + (sin(angleRad) * innerR).toFloat()
                        ),
                        end = Offset(
                            cx + (cos(angleRad) * outerR).toFloat(),
                            cy + (sin(angleRad) * outerR).toFloat()
                        ),
                        strokeWidth = when {
                            isCardinal -> 1.8.dp.toPx()
                            isHour -> 1.dp.toPx()
                            else -> 0.7.dp.toPx()
                        },
                        cap = StrokeCap.Round
                    )
                }

                val targetTextSize = 11.5.sp.toPx()
                if (labelPaint.textSize != targetTextSize) {
                    labelPaint.textSize = targetTextSize
                }
                val numOffset = targetTextSize * 0.35f
                val numR = r * 0.79f
                for ((hour, label) in CardinalHours) {
                    val angleRad = Math.toRadians(-90.0 + (hour / 24.0) * 360.0)
                    val tx = cx + (cos(angleRad) * numR).toFloat()
                    val ty = cy + (sin(angleRad) * numR).toFloat() + numOffset
                    drawContext.canvas.nativeCanvas.drawText(label, tx, ty, labelPaint)
                }

                val arcR = r * 0.64f
                val arcTopLeft = Offset(cx - arcR, cy - arcR)
                val arcSize = Size(arcR * 2f, arcR * 2f)
                val arcStrokeWidth = 9.5.dp.toPx()

                drawCircle(
                    color = Color(0x14FFFFFF),
                    radius = arcR,
                    center = Offset(cx, cy),
                    style = Stroke(width = arcStrokeWidth)
                )

                for (iv in intervals) {
                    val start = iv.startMinuteOfDay.coerceIn(0f, 1440f)
                    val end = iv.endMinuteOfDay.coerceIn(start, 1440f)
                    if (end <= start) continue
                    val startDeg = -90f + (start / 1440f) * 360f
                    val rawSweep = ((end - start) / 1440f) * 360f
                    val sweep = max(rawSweep, 1.8f) * progress
                    if (sweep > 0.2f) {
                        drawArc(
                            color = Color(0xE6FFFFFF),
                            startAngle = startDeg,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = arcStrokeWidth, cap = StrokeCap.Round)
                        )
                    }
                }

                val nowRad = Math.toRadians(-90.0 + (nowMin / 1440.0) * 360.0)
                val handEndR = r * 0.87f
                val tailR = r * 0.14f
                drawLine(
                    color = accentColor,
                    start = Offset(
                        cx - (cos(nowRad) * tailR).toFloat(),
                        cy - (sin(nowRad) * tailR).toFloat()
                    ),
                    end = Offset(
                        cx + (cos(nowRad) * handEndR).toFloat(),
                        cy + (sin(nowRad) * handEndR).toFloat()
                    ),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )

                drawCircle(color = accentColor, radius = 4.2.dp.toPx(), center = Offset(cx, cy))
                drawCircle(color = Color(0xFF0A111D), radius = 1.8.dp.toPx(), center = Offset(cx, cy))
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.offset(y = 38.dp)
            ) {
                Text(
                    text = formatDurationApp(totalMinutes),
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                SessionCaptionRow(sessionCount, hasActiveSession, accentColor)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        CardDivider()
        Spacer(modifier = Modifier.height(12.dp))
        CardFooterRow(
            leftLabel = "Peak · $peakLabel",
            rightLabel = "$onScreenPct% of 24h on screen"
        )
    }
}

@Composable
private fun DayRibbonView(
    intervals: List<UsageInterval>,
    hourlyMinutes: FloatArray,
    peakLabel: String,
    onScreenPct: Int,
    hasActiveSession: Boolean,
    sessionCount: Int,
    totalMinutes: Long,
    nowMinutes: () -> Float,
    accentColor: Color,
    drawProgress: () -> Float
) {
    val currentHour by remember(nowMinutes) {
        derivedStateOf { (nowMinutes().coerceIn(0f, 1440f) / 60f).toInt().coerceIn(0, 23) }
    }
    val trackPath = remember { Path() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = formatDurationApp(totalMinutes),
                color = TextPrimary,
                fontSize = 40.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = (-1).sp,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Box(modifier = Modifier.padding(bottom = 10.dp)) {
                SessionCaptionRow(sessionCount, hasActiveSession, accentColor)
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp)
        ) {
            val w = size.width
            val h = size.height
            val gap = 3.5.dp.toPx()
            val barW = ((w - gap * 23f) / 24f).coerceAtLeast(2f)
            val corner = CornerRadius(min(barW / 2f, 3.dp.toPx()), min(barW / 2f, 3.dp.toPx()))
            val progress = drawProgress().coerceIn(0f, 1f)

            drawLine(
                color = Color(0x14FFFFFF),
                start = Offset(0f, 0f),
                end = Offset(w, 0f),
                strokeWidth = 0.6.dp.toPx()
            )
            drawLine(
                color = Color(0x14FFFFFF),
                start = Offset(0f, h / 2f),
                end = Offset(w, h / 2f),
                strokeWidth = 0.6.dp.toPx()
            )

            for (hour in 0..23) {
                val mins = hourlyMinutes[hour]
                val x = hour * (barW + gap)
                val isCurrent = hour == currentHour
                if (mins < 0.5f) {
                    val baseH = 3.dp.toPx()
                    drawRoundRect(
                        color = if (isCurrent) accentColor.copy(alpha = 0.72f) else Color(0x1EFFFFFF),
                        topLeft = Offset(x, h - baseH),
                        size = Size(barW, baseH),
                        cornerRadius = corner
                    )
                } else {
                    val frac = (mins / 60f).coerceIn(0f, 1f) * progress
                    val barH = max(6.dp.toPx(), h * frac)
                    drawRoundRect(
                        color = if (isCurrent) accentColor else Color(0xD9FFFFFF),
                        topLeft = Offset(x, h - barH),
                        size = Size(barW, barH),
                        cornerRadius = corner
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
        ) {
            val w = size.width
            val h = size.height
            val trackH = 20.dp.toPx()
            val trackTop = (h - trackH) / 2f
            val trackRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            val progress = drawProgress().coerceIn(0f, 1f)
            val nowMin = nowMinutes().coerceIn(0f, 1440f)
            val edge = 2.dp.toPx()
            val nowX = if (w > edge * 2f) ((nowMin / 1440f) * w).coerceIn(edge, w - edge) else w / 2f

            trackPath.reset()
            trackPath.addRoundRect(
                RoundRect(
                    rect = Rect(0f, trackTop, w, trackTop + trackH),
                    cornerRadius = trackRadius
                )
            )

            clipPath(trackPath) {
                drawRect(
                    color = Color(0x14FFFFFF),
                    topLeft = Offset(0f, trackTop),
                    size = Size(w, trackH)
                )
                drawRect(
                    color = Color(0x1AFFFFFF),
                    topLeft = Offset(0f, trackTop),
                    size = Size(nowX, trackH)
                )
                for (markHour in RibbonMarks) {
                    val mx = (markHour / 24f) * w
                    drawLine(
                        color = Color(0x24FFFFFF),
                        start = Offset(mx, trackTop),
                        end = Offset(mx, trackTop + trackH),
                        strokeWidth = 0.7.dp.toPx()
                    )
                }
                val minBandW = 1.5.dp.toPx()
                for (iv in intervals) {
                    val start = iv.startMinuteOfDay.coerceIn(0f, 1440f)
                    val end = iv.endMinuteOfDay.coerceIn(start, 1440f)
                    if (end <= start) continue
                    val startX = (start / 1440f) * w
                    val rawW = ((end - start) / 1440f) * w
                    val bandW = max(rawW, minBandW) * progress
                    if (bandW > 0.4f && startX < w) {
                        drawRect(
                            color = Color(0xECFFFFFF),
                            topLeft = Offset(startX, trackTop),
                            size = Size(min(bandW, w - startX), trackH)
                        )
                    }
                }
            }

            drawPath(
                path = trackPath,
                color = Color(0x36FFFFFF),
                style = Stroke(width = 0.75.dp.toPx())
            )
            drawLine(
                color = accentColor,
                start = Offset(nowX, 3.dp.toPx()),
                end = Offset(nowX, h - 2.dp.toPx()),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = accentColor,
                radius = 2.6.dp.toPx(),
                center = Offset(nowX, 3.dp.toPx())
            )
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

        Spacer(modifier = Modifier.height(16.dp))
        CardDivider()
        Spacer(modifier = Modifier.height(12.dp))
        CardFooterRow(
            leftLabel = "Peak · $peakLabel",
            rightLabel = "$onScreenPct% of 24h on screen"
        )
    }
}

@Composable
private fun HorizonArcView(
    intervals: List<UsageInterval>,
    peakLabel: String,
    onScreenPct: Int,
    hasActiveSession: Boolean,
    sessionCount: Int,
    totalMinutes: Long,
    nowMinutes: () -> Float,
    accentColor: Color,
    drawProgress: () -> Float
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Box(
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier
                .fillMaxWidth()
                .height(198.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(188.dp)
                    .align(Alignment.TopCenter)
            ) {
                val cx = size.width / 2f
                val cy = size.height - 16.dp.toPx()
                val arcR = min(cx - 18.dp.toPx(), cy - 16.dp.toPx()).coerceAtLeast(1f)
                val arcTopLeft = Offset(cx - arcR, cy - arcR)
                val arcSize = Size(arcR * 2f, arcR * 2f)
                val progress = drawProgress().coerceIn(0f, 1f)
                val nowMin = nowMinutes().coerceIn(0f, 1440f)

                for (hour in HorizonMarks) {
                    val rad = Math.toRadians(180.0 + (hour / 24.0) * 180.0)
                    drawLine(
                        color = Color(0x45FFFFFF),
                        start = Offset(
                            cx + (cos(rad) * (arcR - 11.dp.toPx())).toFloat(),
                            cy + (sin(rad) * (arcR - 11.dp.toPx())).toFloat()
                        ),
                        end = Offset(
                            cx + (cos(rad) * (arcR + 11.dp.toPx())).toFloat(),
                            cy + (sin(rad) * (arcR + 11.dp.toPx())).toFloat()
                        ),
                        strokeWidth = 1.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                drawArc(
                    color = Color(0x36FFFFFF),
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )

                for (iv in intervals) {
                    val start = iv.startMinuteOfDay.coerceIn(0f, 1440f)
                    val end = iv.endMinuteOfDay.coerceIn(start, 1440f)
                    if (end <= start) continue
                    val startDeg = 180f + (start / 1440f) * 180f
                    val rawSweep = ((end - start) / 1440f) * 180f
                    val sweep = max(rawSweep, 1.5f) * progress
                    if (sweep > 0.2f) {
                        drawArc(
                            color = Color(0xE6FFFFFF),
                            startAngle = startDeg,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }

                val nowRad = Math.toRadians(180.0 + (nowMin / 1440.0) * 180.0)
                drawLine(
                    color = accentColor,
                    start = Offset(
                        cx + (cos(nowRad) * (arcR - 13.dp.toPx())).toFloat(),
                        cy + (sin(nowRad) * (arcR - 13.dp.toPx())).toFloat()
                    ),
                    end = Offset(
                        cx + (cos(nowRad) * (arcR + 13.dp.toPx())).toFloat(),
                        cy + (sin(nowRad) * (arcR + 13.dp.toPx())).toFloat()
                    ),
                    strokeWidth = 2.4.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(bottom = 24.dp)
            ) {
                Text(
                    text = formatDurationApp(totalMinutes),
                    color = TextPrimary,
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = (-0.8).sp,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                SessionCaptionRow(sessionCount, hasActiveSession, accentColor)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .align(Alignment.BottomCenter),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "00",
                    color = TextMuted.copy(alpha = 0.72f),
                    fontSize = 10.sp,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                Text(
                    text = "24",
                    color = TextMuted.copy(alpha = 0.72f),
                    fontSize = 10.sp,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        CardDivider()
        Spacer(modifier = Modifier.height(12.dp))
        CardFooterRow(
            leftLabel = "Peak · $peakLabel",
            rightLabel = "$onScreenPct% of 24h on screen"
        )
    }
}

@Composable
private fun HourMatrixView(
    hourlyMinutes: FloatArray,
    peakLabel: String,
    onScreenPct: Int,
    hasActiveSession: Boolean,
    sessionCount: Int,
    totalMinutes: Long,
    nowMinutes: () -> Float,
    accentColor: Color,
    drawProgress: () -> Float
) {
    val currentHour by remember(nowMinutes) {
        derivedStateOf { (nowMinutes().coerceIn(0f, 1440f) / 60f).toInt().coerceIn(0, 23) }
    }
    val cellShape = remember { RoundedCornerShape(10.dp) }
    val legendShape = remember { RoundedCornerShape(3.dp) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = formatDurationApp(totalMinutes),
                color = TextPrimary,
                fontSize = 36.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = (-0.8).sp,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Box(modifier = Modifier.padding(bottom = 9.dp)) {
                SessionCaptionRow(sessionCount, hasActiveSession, accentColor)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            for (row in 0..3) {
                val baseHour = row * 6
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (col in 0..5) {
                        val hour = baseHour + col
                        val mins = hourlyMinutes[hour]
                        val norm = (mins / 45f).coerceIn(0f, 1f)
                        val isNowHour = hour == currentHour
                        val isLightCell by remember(mins, norm, drawProgress) {
                            derivedStateOf {
                                if (mins < 0.25f) {
                                    false
                                } else {
                                    (0.08f + (0.18f + norm * 0.68f) * drawProgress().coerceIn(0f, 1f)) >= 0.45f
                                }
                            }
                        }
                        val hourTextColor = when {
                            isLightCell -> Color(0xD90A111D)
                            isNowHour -> Color(0xEBFFFFFF)
                            else -> Color(0xA6FFFFFF)
                        }
                        val minTextColor = if (isLightCell) Color(0xB30A111D) else Color(0xCCFFFFFF)
                        val minsLabel = when {
                            mins < 0.25f -> null
                            mins < 1f -> "<1m"
                            else -> "${mins.roundToInt().coerceAtMost(60)}m"
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(cellShape)
                                .drawBehind {
                                    val alpha = if (mins < 0.25f) {
                                        0.08f
                                    } else {
                                        0.08f + (0.18f + norm * 0.68f) * drawProgress().coerceIn(0f, 1f)
                                    }
                                    drawRect(Color.White.copy(alpha = alpha))
                                }
                                .border(
                                    width = if (isNowHour) 1.8.dp else 0.6.dp,
                                    color = if (isNowHour) accentColor else Color(0x28FFFFFF),
                                    shape = cellShape
                                )
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                Text(
                                    text = hour.toString().padStart(2, '0'),
                                    color = hourTextColor,
                                    fontSize = 11.sp,
                                    lineHeight = 12.sp,
                                    fontWeight = if (isNowHour || minsLabel != null) {
                                        FontWeight.SemiBold
                                    } else {
                                        FontWeight.Medium
                                    },
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                                if (minsLabel != null) {
                                    Text(
                                        text = minsLabel,
                                        color = minTextColor,
                                        fontSize = 9.sp,
                                        lineHeight = 10.sp,
                                        style = TextStyle(fontFeatureSettings = "tnum")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text("0m", color = TextMuted.copy(alpha = 0.62f), fontSize = 10.sp)
                MatrixLegendAlphas.forEach { alpha ->
                    Box(
                        modifier = Modifier
                            .size(width = 14.dp, height = 8.dp)
                            .clip(legendShape)
                            .background(Color.White.copy(alpha = alpha))
                            .border(0.5.dp, Color(0x26FFFFFF), legendShape)
                    )
                }
                Text("45m+", color = TextMuted.copy(alpha = 0.62f), fontSize = 10.sp)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        CardDivider()
        Spacer(modifier = Modifier.height(12.dp))
        CardFooterRow(
            leftLabel = "Peak · $peakLabel",
            rightLabel = "$onScreenPct% of 24h on screen"
        )
    }
}

@Composable
private fun CardDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Color(0x22FFFFFF))
    )
}

@Composable
private fun CardFooterRow(
    leftLabel: String,
    rightLabel: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = leftLabel,
            color = TextMuted.copy(alpha = 0.80f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
        Text(
            text = rightLabel,
            color = TextMuted.copy(alpha = 0.72f),
            fontSize = 11.sp,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
    }
}

@Composable
private fun SessionCaptionRow(
    sessionCount: Int,
    hasActiveSession: Boolean,
    accentColor: Color
) {
    val label = if (sessionCount == 1) "session" else "sessions"
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (hasActiveSession) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
        }
        Text(
            text = sessionCount.toString(),
            color = TextMuted.copy(alpha = 0.84f),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
        Text(
            text = label,
            color = TextMuted.copy(alpha = 0.76f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun formatDayOnScreenPct(totalMinutes: Long): Int =
    ((totalMinutes.coerceAtLeast(0L) / 1440f) * 100f).roundToInt().coerceIn(0, 100)

private fun formatPeakHour(hourlyMinutes: FloatArray): String {
    var bestHour = 0
    var bestMins = 0f
    for (h in hourlyMinutes.indices) {
        if (hourlyMinutes[h] > bestMins) {
            bestMins = hourlyMinutes[h]
            bestHour = h
        }
    }
    if (bestMins < 0.5f) return "—"
    return "${bestHour.toString().padStart(2, '0')}:00 (${bestMins.roundToInt()}m)"
}

private fun computeHourlyMinutes(intervals: List<UsageInterval>): FloatArray {
    val buckets = FloatArray(24)
    for (iv in intervals) {
        val start = iv.startMinuteOfDay.coerceIn(0f, 1440f)
        val end = iv.endMinuteOfDay.coerceIn(start, 1440f)
        if (end <= start) continue
        val firstHour = (start / 60f).toInt().coerceIn(0, 23)
        val lastHour = ((end - 0.001f) / 60f).toInt().coerceIn(firstHour, 23)
        for (h in firstHour..lastHour) {
            val hStart = h * 60f
            val hEnd = (h + 1) * 60f
            val overlap = min(end, hEnd) - max(start, hStart)
            if (overlap > 0f) buckets[h] += overlap
        }
    }
    return buckets
}