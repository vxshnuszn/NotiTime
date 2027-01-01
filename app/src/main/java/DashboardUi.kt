package com.example.notitime

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val PastDayRowFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")
private val PastDayTitleFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy")
private val PastDayShortFormatter = DateTimeFormatter.ofPattern("d MMM")

@Composable
internal fun StatPill(
    label: String,
    value: String,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        modifier = modifier
            .liquidGlass(CircleShape)
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Column {
            Text(
                text = label,
                color = TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                color = TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }
    }
}

@Composable
internal fun ElapsedDayRow(
    totalMinutes: Long,
    elapsedMinutes: Float,
    colors: AnimatedThemeColors,
    modifier: Modifier = Modifier
) {
    val safeTotal = totalMinutes.coerceAtLeast(0L)
    val elapsedMin = elapsedMinutes.toLong().coerceIn(0L, 1440L)
    val soFarPct = if (elapsedMin <= 0L) {
        0
    } else {
        ((safeTotal.toFloat() / elapsedMin.toFloat()) * 100f)
            .roundToInt()
            .coerceIn(0, 100)
    }
    val title = if (elapsedMin < 1L) {
        "Just past 12 AM"
    } else {
        "12 AM–${formatMinuteOfDay(elapsedMin.toInt().coerceIn(0, 1439))} (now)"
    }
    val subtitle = if (elapsedMin < 1L) {
        "Screen time resets at midnight"
    } else {
        "Time on screen"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlass(BannerShape)
            .padding(horizontal = 18.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(colors.accent)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Text(
                text = subtitle,
                color = TextMuted.copy(alpha = 0.80f),
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = "$soFarPct%",
            color = colors.accent,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
    }
}

@Composable
internal fun ReminderResponseCard(
    stats: ReminderResponseStats,
    totalReminders: Int,
    accentColor: Color,
    secondaryColor: Color,
    isRemindersEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val pctText = stats.responseRatePct?.let { "$it%" } ?: "—"
    val evalWord = if (stats.evaluatedCount == 1) "alert" else "alerts"
    val pendingWord = if (stats.pendingCount == 1) "alert" else "alerts"
    val untrackedCount = (totalReminders - stats.evaluatedCount - stats.pendingCount).coerceAtLeast(0)
    val untrackedWord = if (untrackedCount == 1) "alert" else "alerts"
    val untrackedSuffix = if (untrackedCount > 0) " · $untrackedCount untracked" else ""
    val statusText = when {
        stats.evaluatedCount > 0 && stats.pendingCount > 0 ->
            "${stats.respondedCount} of ${stats.evaluatedCount} $evalWord made you pause · ${stats.pendingCount} waiting$untrackedSuffix"
        stats.evaluatedCount > 0 ->
            "${stats.respondedCount} of ${stats.evaluatedCount} $evalWord led to a 5+ min break$untrackedSuffix"
        stats.pendingCount > 0 ->
            "${stats.pendingCount} $pendingWord waiting — checking if you stay off for 5 min$untrackedSuffix"
        untrackedCount > 0 ->
            "$untrackedCount earlier $untrackedWord didn't have matching timestamps yet"
        !isRemindersEnabled ->
            "Reminders are off — enable Reminder Interval in Settings to track this"
        else ->
            "No alerts scored yet today"
    }
    val progress = if (stats.evaluatedCount > 0) {
        (stats.respondedCount.toFloat() / stats.evaluatedCount.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlass(DockShape)
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "Reminder response",
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Counts when you lock your phone within 2 min of an alert and stay off for 5+ min.",
                    color = TextMuted.copy(alpha = 0.78f),
                    fontSize = 11.5.sp,
                    lineHeight = 15.5.sp
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = pctText,
                    color = if (stats.responseRatePct != null) secondaryColor else TextMuted,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                if (stats.responseRatePct != null) {
                    Text(
                        text = "paused",
                        color = TextMuted.copy(alpha = 0.72f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(Color(0x1EFFFFFF))
            ) {
                if (progress > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                }
            }
            Text(
                text = statusText,
                color = TextMuted.copy(alpha = 0.74f),
                fontSize = 11.sp,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color(0x22FFFFFF))
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = "Avg time to lock",
                    color = TextMuted.copy(alpha = 0.76f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = formatLockDelay(stats.avgLockSeconds),
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                Text(
                    text = "After an alert fires",
                    color = TextMuted.copy(alpha = 0.58f),
                    fontSize = 10.sp
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = "Avg break length",
                    color = TextMuted.copy(alpha = 0.76f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = formatGapDuration(stats.avgBreakMinutes),
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                Text(
                    text = "Time spent off screen",
                    color = TextMuted.copy(alpha = 0.58f),
                    fontSize = 10.sp
                )
            }
        }
    }
}

private fun formatLockDelay(seconds: Int?): String {
    if (seconds == null) return "—"
    if (seconds < 60) return "${seconds}s"
    val m = seconds / 60
    val s = seconds % 60
    return if (s == 0) "${m}m" else "${m}m ${s}s"
}

@Composable
internal fun GlassToggleSwitch(
    checked: Boolean,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 3.dp,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "thumbOffset"
    )
    val trackTint by animateColorAsState(
        targetValue = if (checked) accentColor.copy(alpha = 0.50f) else Color(0x20FFFFFF),
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "trackTint"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) Color.White else Color(0xC2FFFFFF),
        animationSpec = tween(200),
        label = "thumbColor"
    )

    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .width(50.dp)
            .height(28.dp)
            .clip(CircleShape)
            .background(trackTint)
            .border(0.85.dp, GlassBorderBrush, CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) }
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(22.dp)
                .clip(CircleShape)
                .background(thumbColor)
        )
    }
}

@Composable
internal fun GlassPillInput(
    value: String,
    unit: String,
    maxDigits: Int = 2,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit = {},
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .height(48.dp)
            .liquidGlass(
                shape = CircleShape,
                tint = GlassRecessedBrush
            )
            .clickable(interactionSource = interactionSource, indication = null) {
                focusRequester.requestFocus()
            }
            .padding(horizontal = 20.dp)
    ) {
        BasicTextField(
            value = value,
            onValueChange = { raw ->
                onValueChange(raw.filter { ch -> ch.isDigit() }.take(maxDigits))
            },
            singleLine = true,
            textStyle = TextStyle(
                color = TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    onDone()
                }
            ),
            cursorBrush = SolidColor(accentColor),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .focusRequester(focusRequester),
            decorationBox = { innerTextField ->
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier.fillMaxSize()
                ) {
                    innerTextField()
                }
            }
        )
        Text(
            text = unit,
            color = TextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
internal fun GlassPermissionBanner(
    title: String,
    description: String,
    buttonText: String,
    buttonStart: Color,
    buttonEnd: Color,
    onButtonColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(BannerShape)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(text = description, color = TextMuted, fontSize = 12.sp)
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(buttonStart, buttonEnd)))
                .border(0.9.dp, ButtonSpecularBrush, CircleShape)
                .clickable(onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 9.dp)
        ) {
            Text(
                text = buttonText,
                color = onButtonColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
internal fun SettingsTabContent(
    isTracking: Boolean,
    onToggleTracking: (Boolean) -> Unit,
    alertHoursInput: String,
    alertMinutesInput: String,
    savedIntervalMinutes: Long,
    onAlertHoursChange: (String) -> Unit,
    onAlertMinutesChange: (String) -> Unit,
    onAlertDone: () -> Unit,
    onSelectAlertPreset: (Long) -> Unit,
    isTargetEnabled: Boolean,
    onToggleTarget: (Boolean) -> Unit,
    targetHoursInput: String,
    targetMinutesInput: String,
    savedTargetMinutes: Long,
    onTargetHoursChange: (String) -> Unit,
    onTargetMinutesChange: (String) -> Unit,
    onTargetDone: () -> Unit,
    onSelectTargetPreset: (Long) -> Unit,
    selectedFaceIndex: Int,
    onSelectFace: (Int) -> Unit,
    selectedPresetIndex: Int,
    onSelectTheme: (Int) -> Unit,
    savedPastDates: List<LocalDate>,
    onSelectPastDate: (LocalDate) -> Unit,
    colors: AnimatedThemeColors,
    isUsageAllowed: Boolean,
    isNotifAllowed: Boolean,
    isBatteryUnrestricted: Boolean,
    onRequestUsageAccess: () -> Unit,
    onRequestNotifPermission: () -> Unit,
    onRequestBatteryUnrestricted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val safeFaceIndex = selectedFaceIndex.coerceIn(0, DialStyleOptions.lastIndex)
    val safePresetIndex = selectedPresetIndex.coerceIn(0, MeshPresets.lastIndex)
    val activeFace = DialStyleOptions[safeFaceIndex]
    val activePreset = MeshPresets[safePresetIndex]

    var showReminder by remember { mutableStateOf(false) }
    var showTarget by remember { mutableStateOf(false) }
    var showStyles by remember { mutableStateOf(false) }
    var showThemes by remember { mutableStateOf(false) }
    var showPastHistory by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    val today = LocalDate.now()
    val yesterday = today.minusDays(1)
    val recentSavedDates = remember(savedPastDates, yesterday) {
        savedPastDates.filter { it.isBefore(yesterday) }.take(4)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Reminder Interval card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(DockShape)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            GlassSettingRow(
                title = "Reminder Interval",
                subtitle = if (isTracking) {
                    "Every ${formatDurationApp(savedIntervalMinutes)} · Tap to edit"
                } else {
                    "Off · Tap to set time"
                },
                trailing = {
                    GlassToggleSwitch(
                        checked = isTracking,
                        accentColor = colors.secondary,
                        onCheckedChange = { enable ->
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            onToggleTracking(enable)
                        }
                    )
                },
                onClick = {
                    showReminder = !showReminder
                    if (showReminder) {
                        showTarget = false
                        showStyles = false
                        showThemes = false
                        showPastHistory = false
                    }
                }
            )

            AnimatedVisibility(
                visible = showReminder,
                enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(180))
            ) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color(0x22FFFFFF))
                    )
                    DurationPresetRow(
                        presetsMinutes = ReminderIntervalPresets,
                        selectedMinutes = savedIntervalMinutes,
                        accentColor = colors.secondary,
                        onSelect = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            onSelectAlertPreset(it)
                        }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GlassPillInput(
                            value = alertHoursInput,
                            unit = "hr",
                            maxDigits = 2,
                            onValueChange = onAlertHoursChange,
                            onDone = onAlertDone,
                            accentColor = colors.secondary,
                            modifier = Modifier.weight(1f)
                        )
                        GlassPillInput(
                            value = alertMinutesInput,
                            unit = "min",
                            maxDigits = 3,
                            onValueChange = onAlertMinutesChange,
                            onDone = onAlertDone,
                            accentColor = colors.secondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Daily Target card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(DockShape)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            GlassSettingRow(
                title = "Daily Target",
                subtitle = if (isTargetEnabled) {
                    "${formatDurationApp(savedTargetMinutes)} / day · Tap to edit"
                } else {
                    "Off · Tap to set goal"
                },
                trailing = {
                    GlassToggleSwitch(
                        checked = isTargetEnabled,
                        accentColor = colors.accent,
                        onCheckedChange = { enable ->
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            onToggleTarget(enable)
                        }
                    )
                },
                onClick = {
                    showTarget = !showTarget
                    if (showTarget) {
                        showReminder = false
                        showStyles = false
                        showThemes = false
                        showPastHistory = false
                    }
                }
            )

            AnimatedVisibility(
                visible = showTarget,
                enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(180))
            ) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color(0x22FFFFFF))
                    )
                    DurationPresetRow(
                        presetsMinutes = DailyTargetPresets,
                        selectedMinutes = savedTargetMinutes,
                        accentColor = colors.accent,
                        onSelect = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            onSelectTargetPreset(it)
                        }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GlassPillInput(
                            value = targetHoursInput,
                            unit = "hr",
                            maxDigits = 2,
                            onValueChange = onTargetHoursChange,
                            onDone = onTargetDone,
                            accentColor = colors.accent,
                            modifier = Modifier.weight(1f)
                        )
                        GlassPillInput(
                            value = targetMinutesInput,
                            unit = "min",
                            maxDigits = 3,
                            onValueChange = onTargetMinutesChange,
                            onDone = onTargetDone,
                            accentColor = colors.accent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(DockShape)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            GlassSettingRow(
                title = "Display Style",
                subtitle = "${activeFace.name} · ${activeFace.subtitle}",
                trailing = {
                    Text(
                        text = if (showStyles) "Hide" else "Change",
                        color = colors.secondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                },
                onClick = {
                    showStyles = !showStyles
                    if (showStyles) {
                        showReminder = false
                        showTarget = false
                        showThemes = false
                        showPastHistory = false
                    }
                }
            )

            AnimatedVisibility(
                visible = showStyles,
                enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(180))
            ) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color(0x22FFFFFF))
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    DialStyleOptions.forEachIndexed { index, option ->
                        GlassOptionRow(
                            title = option.name,
                            subtitle = option.subtitle,
                            isSelected = index == safeFaceIndex,
                            selectedBorderBrush = Brush.horizontalGradient(
                                listOf(colors.buttonStart, colors.secondary)
                            ),
                            activeLabelColor = colors.secondary,
                            onClick = { onSelectFace(index) }
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(DockShape)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            GlassSettingRow(
                title = "Color Theme",
                subtitle = "${activePreset.name} · ${activePreset.pairLabel}",
                trailing = {
                    GradientSwatchPill(
                        colors = listOf(
                            activePreset.bgTopLeft,
                            activePreset.orbTopRight,
                            activePreset.bgMid,
                            activePreset.bgBottomRight
                        )
                    )
                },
                onClick = {
                    showThemes = !showThemes
                    if (showThemes) {
                        showReminder = false
                        showTarget = false
                        showStyles = false
                        showPastHistory = false
                    }
                }
            )

            AnimatedVisibility(
                visible = showThemes,
                enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(180))
            ) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color(0x22FFFFFF))
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    MeshPresets.forEachIndexed { index, theme ->
                        GlassOptionRow(
                            title = theme.name,
                            subtitle = theme.pairLabel,
                            isSelected = index == safePresetIndex,
                            selectedBorderBrush = Brush.horizontalGradient(
                                listOf(theme.buttonStart, theme.secondary)
                            ),
                            activeLabelColor = theme.secondary,
                            leading = {
                                GradientSwatchPill(
                                    colors = listOf(
                                        theme.bgTopLeft,
                                        theme.orbTopRight,
                                        theme.bgMid,
                                        theme.bgBottomRight
                                    )
                                )
                            },
                            onClick = { onSelectTheme(index) }
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(DockShape)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            GlassSettingRow(
                title = "Past History",
                subtitle = if (savedPastDates.isEmpty()) {
                    "View any past day's sessions & stats"
                } else {
                    "${savedPastDates.size} saved ${if (savedPastDates.size == 1) "day" else "days"} · Pick a date"
                },
                trailing = {
                    Text(
                        text = if (showPastHistory) "Hide" else "Browse",
                        color = colors.secondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                },
                onClick = {
                    showPastHistory = !showPastHistory
                    if (showPastHistory) {
                        showReminder = false
                        showTarget = false
                        showStyles = false
                        showThemes = false
                    }
                }
            )

            AnimatedVisibility(
                visible = showPastHistory,
                enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(180))
            ) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color(0x22FFFFFF))
                    )
                    Spacer(modifier = Modifier.height(2.dp))

                    GlassOptionRow(
                        title = "Yesterday",
                        subtitle = yesterday.format(PastDayRowFormatter),
                        isSelected = false,
                        selectedBorderBrush = Brush.horizontalGradient(
                            listOf(colors.buttonStart, colors.secondary)
                        ),
                        activeLabelColor = colors.secondary,
                        onClick = {
                            showPastHistory = false
                            onSelectPastDate(yesterday)
                        }
                    )

                    recentSavedDates.forEach { savedDate ->
                        GlassOptionRow(
                            title = savedDate.format(PastDayRowFormatter),
                            subtitle = "Saved on device",
                            isSelected = false,
                            selectedBorderBrush = Brush.horizontalGradient(
                                listOf(colors.buttonStart, colors.secondary)
                            ),
                            activeLabelColor = colors.secondary,
                            onClick = {
                                showPastHistory = false
                                onSelectPastDate(savedDate)
                            }
                        )
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .clip(CircleShape)
                            .background(Brush.horizontalGradient(listOf(colors.buttonStart, colors.buttonEnd)))
                            .border(0.9.dp, ButtonSpecularBrush, CircleShape)
                            .clickable { showDatePicker = true }
                            .padding(horizontal = 18.dp, vertical = 11.dp)
                    ) {
                        Text(
                            text = "Choose date from calendar",
                            color = colors.onButton,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(DockShape)
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "PERMISSIONS",
                color = TextMuted,
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontWeight = FontWeight.SemiBold
            )

            PermissionStatusRow(
                title = "Usage Access",
                subtitle = if (isUsageAllowed) "Enabled for today's sessions" else "Required to track screen time",
                isGranted = isUsageAllowed,
                grantedLabel = "Active",
                actionLabel = "Grant",
                colors = colors,
                onClick = onRequestUsageAccess
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                PermissionStatusRow(
                    title = "Notifications",
                    subtitle = if (isNotifAllowed) "Persistent bar, alerts & milestones" else "Required for reminders",
                    isGranted = isNotifAllowed,
                    grantedLabel = "Active",
                    actionLabel = "Allow",
                    colors = colors,
                    onClick = onRequestNotifPermission
                )
            }

            PermissionStatusRow(
                title = "Background Battery",
                subtitle = if (isBatteryUnrestricted) "Unrestricted background run" else "Restricting may stop tracking",
                isGranted = isBatteryUnrestricted,
                grantedLabel = "Unrestricted",
                actionLabel = "Allow",
                colors = colors,
                onClick = onRequestBatteryUnrestricted
            )
        }
    }

    if (showDatePicker) {
        PastDatePickerDialog(
            colors = colors,
            onDismiss = { showDatePicker = false },
            onDatePicked = { picked ->
                showDatePicker = false
                showPastHistory = false
                onSelectPastDate(picked)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PastDatePickerDialog(
    colors: AnimatedThemeColors,
    onDismiss: () -> Unit,
    onDatePicked: (LocalDate) -> Unit
) {
    val today = remember { LocalDate.now() }
    val yesterdayUtcMillis = remember(today) {
        today.minusDays(1)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
    }
    val pastDatesOnly = remember(today) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val candidate = Instant.ofEpochMilli(utcTimeMillis)
                    .atZone(ZoneOffset.UTC)
                    .toLocalDate()
                return candidate.isBefore(today)
            }

            override fun isSelectableYear(year: Int): Boolean = year <= today.year
        }
    }
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = yesterdayUtcMillis,
        initialDisplayedMonthMillis = yesterdayUtcMillis,
        yearRange = (today.year - 5)..today.year,
        selectableDates = pastDatesOnly
    )
    val pickerBg = Color(0xFF0E1726)
    val pickerColors = DatePickerDefaults.colors(
        containerColor = pickerBg,
        titleContentColor = TextMuted,
        headlineContentColor = TextPrimary,
        weekdayContentColor = TextMuted,
        subheadContentColor = TextPrimary,
        navigationContentColor = TextPrimary,
        yearContentColor = TextPrimary,
        disabledYearContentColor = TextMuted.copy(alpha = 0.35f),
        currentYearContentColor = colors.secondary,
        selectedYearContentColor = colors.onButton,
        selectedYearContainerColor = colors.accent,
        dayContentColor = TextPrimary,
        disabledDayContentColor = TextMuted.copy(alpha = 0.32f),
        selectedDayContentColor = colors.onButton,
        selectedDayContainerColor = colors.accent,
        todayContentColor = colors.secondary,
        todayDateBorderColor = colors.secondary,
        dividerColor = Color(0x22FFFFFF)
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        colors = DatePickerDefaults.colors(containerColor = pickerBg),
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = datePickerState.selectedDateMillis ?: return@TextButton
                    val picked = Instant.ofEpochMilli(millis)
                        .atZone(ZoneOffset.UTC)
                        .toLocalDate()
                    if (picked.isBefore(today)) {
                        onDatePicked(picked)
                    }
                }
            ) {
                Text(
                    text = "View",
                    color = colors.secondary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Cancel",
                    color = TextMuted
                )
            }
        }
    ) {
        CompositionLocalProvider(LocalContentColor provides TextPrimary) {
            DatePicker(
                state = datePickerState,
                colors = pickerColors
            )
        }
    }
}

@Composable
internal fun PastDayHistoryDialog(
    date: LocalDate,
    record: DailyRecord?,
    isLoading: Boolean,
    hasUsageAccess: Boolean,
    colors: AnimatedThemeColors,
    onDismiss: () -> Unit
) {
    var selectedSection by remember(date) { mutableIntStateOf(0) } // 0 = Sessions, 1 = Insights
    val fullDateTitle = remember(date) { date.format(PastDayTitleFormatter) }
    val shortDateLabel = remember(date) { date.format(PastDayShortFormatter) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        MeshBackground(colors = colors) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "PAST DAY",
                            color = TextMuted,
                            fontSize = 11.sp,
                            letterSpacing = 1.4.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = fullDateTitle,
                            color = TextPrimary,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.4).sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(GlassRecessedBrush)
                            .border(0.85.dp, GlassBorderBrush, CircleShape)
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = "Back to Today",
                            color = colors.secondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(DockShape)
                                .padding(horizontal = 20.dp, vertical = 36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Loading history…",
                                color = TextMuted,
                                fontSize = 13.sp
                            )
                        }
                    }

                    record == null || (record.totalMinutes == 0L && record.intervals.isEmpty()) -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(DockShape)
                                .padding(horizontal = 22.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "No data available for $shortDateLabel",
                                color = TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = if (hasUsageAccess) {
                                    "Android only retains raw events for a few days. Days tracked by NotiTime are saved permanently."
                                } else {
                                    "Grant Usage Access to look up recent days that haven't been saved locally yet."
                                },
                                color = TextMuted,
                                fontSize = 12.5.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    else -> {
                        val mergedSessions = remember(record.intervals) {
                            mergeCloseIntervals(record.intervals)
                        }
                        val insights = remember(record.intervals) {
                            computePickupInsights(record.intervals)
                        }
                        val longestSessionMin = remember(mergedSessions, record.totalMinutes) {
                            val maxFromSessions = mergedSessions.maxOfOrNull {
                                (it.endMinuteOfDay - it.startMinuteOfDay).toInt().coerceAtLeast(0)
                            } ?: 0
                            maxFromSessions.coerceIn(0, record.totalMinutes.toInt().coerceAtLeast(0))
                        }
                        val averageSessionMin = remember(mergedSessions) {
                            val realSessions = mergedSessions.filter {
                                (it.endMinuteOfDay - it.startMinuteOfDay) >= 1f
                            }
                            if (realSessions.isEmpty()) 0L
                            else realSessions
                                .map { (it.endMinuteOfDay - it.startMinuteOfDay) }
                                .average()
                                .roundToInt()
                                .toLong()
                        }

                        Text(
                            text = "${mergedSessions.size} ${if (mergedSessions.size == 1) "session" else "sessions"} recorded",
                            color = TextMuted,
                            fontSize = 13.sp
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                                StatPill(
                                    label = "Total Time",
                                    value = formatDurationApp(record.totalMinutes),
                                    dotColor = colors.secondary,
                                    modifier = Modifier.weight(1f)
                                )
                                StatPill(
                                    label = "Longest",
                                    value = formatDurationApp(longestSessionMin.toLong()),
                                    dotColor = colors.accent,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                                StatPill(
                                    label = "Avg Session",
                                    value = formatDurationApp(averageSessionMin),
                                    dotColor = Color(0xE6FFFFFF),
                                    modifier = Modifier.weight(1f)
                                )
                                StatPill(
                                    label = "Reminders",
                                    value = "${record.reminderCount} ${if (record.reminderCount == 1) "time" else "times"}",
                                    dotColor = colors.secondary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(CircleShape)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("Sessions", "Insights").forEachIndexed { idx, label ->
                                val isSelected = selectedSection == idx
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) colors.accent.copy(alpha = 0.24f) else Color.Transparent
                                        )
                                        .border(
                                            width = 0.8.dp,
                                            color = if (isSelected) colors.accent.copy(alpha = 0.50f) else Color.Transparent,
                                            shape = CircleShape
                                        )
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) { selectedSection = idx }
                                        .padding(vertical = 9.dp)
                                ) {
                                    Text(
                                        text = label,
                                        color = if (isSelected) TextPrimary else TextMuted,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                }
                            }
                        }

                        if (selectedSection == 0) {
                            HistoryTabContent(
                                intervals = record.intervals,
                                accentColor = colors.accent,
                                emptyMessage = "No sessions recorded for this day.",
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState())
                                    .padding(bottom = 12.dp)
                            ) {
                                InsightsTabContent(
                                    insights = insights,
                                    accentColor = colors.accent,
                                    secondaryColor = colors.secondary,
                                    dayLabel = shortDateLabel
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassSettingRow(
    title: String,
    subtitle: String,
    trailing: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SheetRowShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = TextMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        trailing()
    }
}

@Composable
private fun GlassOptionRow(
    title: String,
    subtitle: String,
    isSelected: Boolean,
    selectedBorderBrush: Brush,
    activeLabelColor: Color,
    leading: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SheetRowShape)
            .background(if (isSelected) GlassRecessedBrush else GlassFillBrush)
            .border(
                width = if (isSelected) 1.dp else 0.75.dp,
                brush = if (isSelected) selectedBorderBrush else GlassBorderBrush,
                shape = SheetRowShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (leading != null) {
                leading()
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = TextMuted,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (isSelected) {
            Text(
                text = "Active",
                color = activeLabelColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
internal fun PermissionStatusRow(
    title: String,
    subtitle: String,
    isGranted: Boolean,
    grantedLabel: String,
    actionLabel: String,
    colors: AnimatedThemeColors,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = TextMuted.copy(alpha = 0.78f),
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isGranted) {
            Text(
                text = grantedLabel,
                color = colors.secondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(colors.buttonStart, colors.buttonEnd)))
                    .border(0.9.dp, ButtonSpecularBrush, CircleShape)
                    .clickable(onClick = onClick)
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            ) {
                Text(
                    text = actionLabel,
                    color = colors.onButton,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}