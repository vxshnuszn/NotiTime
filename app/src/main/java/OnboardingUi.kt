package com.example.notitime

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val ReminderIntervalPresets = listOf(15L, 30L, 45L, 60L, 120L)
internal val DailyTargetPresets = listOf(60L, 120L, 180L, 240L, 300L, 360L)

private val PresetChipShape = RoundedCornerShape(999.dp)

@Composable
internal fun DurationPresetRow(
    presetsMinutes: List<Long>,
    selectedMinutes: Long,
    accentColor: Color,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        presetsMinutes.forEach { mins ->
            val isSelected = mins == selectedMinutes
            val label = if (mins < 60L) "${mins}m" else "${mins / 60L}h"
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(PresetChipShape)
                    .background(
                        if (isSelected) accentColor.copy(alpha = 0.24f) else Color(0x12FFFFFF)
                    )
                    .border(
                        width = if (isSelected) 1.dp else 0.7.dp,
                        color = if (isSelected) accentColor.copy(alpha = 0.65f) else Color(0x22FFFFFF),
                        shape = PresetChipShape
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelect(mins) }
                    .padding(vertical = 9.dp)
            ) {
                Text(
                    text = label,
                    color = if (isSelected) TextPrimary else TextMuted,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}

@Composable
internal fun OnboardingSlideshow(
    alertHoursInput: String,
    alertMinutesInput: String,
    selectedIntervalMinutes: Long,
    onAlertHoursChange: (String) -> Unit,
    onAlertMinutesChange: (String) -> Unit,
    onSelectAlertPreset: (Long) -> Unit,
    targetHoursInput: String,
    targetMinutesInput: String,
    selectedTargetMinutes: Long,
    onTargetHoursChange: (String) -> Unit,
    onTargetMinutesChange: (String) -> Unit,
    onSelectTargetPreset: (Long) -> Unit,
    selectedFaceIndex: Int,
    onSelectFace: (Int) -> Unit,
    selectedPresetIndex: Int,
    onSelectTheme: (Int) -> Unit,
    isUsageAllowed: Boolean,
    isNotifAllowed: Boolean,
    isBatteryUnrestricted: Boolean,
    onRequestUsageAccess: () -> Unit,
    onRequestNotifPermission: () -> Unit,
    onRequestBatteryUnrestricted: () -> Unit,
    colors: AnimatedThemeColors,
    onFinish: (enableReminders: Boolean, enableTarget: Boolean) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var step by rememberSaveable { mutableIntStateOf(0) }
    var chosenReminders by rememberSaveable { mutableStateOf(false) }
    var chosenTarget by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = step > 0) {
        focusManager.clearFocus()
        keyboardController?.hide()
        step -= 1
    }

    val rawAlert = (alertHoursInput.toLongOrNull() ?: 0L) * 60L + (alertMinutesInput.toLongOrNull() ?: 0L)
    val previewInterval = if (rawAlert > 0L) NotiTimePrefs.clampInterval(rawAlert) else selectedIntervalMinutes

    val rawTarget = (targetHoursInput.toLongOrNull() ?: 0L) * 60L + (targetMinutesInput.toLongOrNull() ?: 0L)
    val previewTarget = if (rawTarget > 0L) NotiTimePrefs.clampTarget(rawTarget) else selectedTargetMinutes

    val safeFaceIndex = selectedFaceIndex.coerceIn(0, DialStyleOptions.lastIndex)
    val safePresetIndex = selectedPresetIndex.coerceIn(0, MeshPresets.lastIndex)

    MeshBackground(colors = colors) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(3) { idx ->
                        val active = idx == step
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(if (active) 24.dp else 6.dp)
                                .clip(CircleShape)
                                .background(if (active) colors.accent else Color(0x36FFFFFF))
                        )
                    }
                }
                if (step > 0) {
                    Text(
                        text = "Back",
                        color = colors.secondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                step -= 1
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                } else {
                    Text(
                        text = "NOTITIME",
                        color = TextMuted,
                        fontSize = 11.sp,
                        letterSpacing = 1.6.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally(tween(260)) { if (forward) it else -it } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(220)) { if (forward) -it else it } + fadeOut(tween(160)))
                },
                label = "onboardingSlide"
            ) { currentStep ->
                when (currentStep) {
                    0 -> Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "STEP 1 OF 3",
                                color = colors.secondary,
                                fontSize = 11.sp,
                                letterSpacing = 1.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Reminder Interval",
                                color = TextPrimary,
                                fontSize = 30.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.5).sp
                            )
                            Text(
                                text = "Keep a live screen-time bar in your notification shade and get a gentle nudge each time you cross your interval.",
                                color = TextMuted,
                                fontSize = 14.sp,
                                lineHeight = 20.sp
                            )
                        }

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
                                    text = "ALERT EVERY",
                                    color = TextMuted,
                                    fontSize = 10.sp,
                                    letterSpacing = 1.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = formatDurationApp(previewInterval),
                                    color = colors.secondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                            DurationPresetRow(
                                presetsMinutes = ReminderIntervalPresets,
                                selectedMinutes = previewInterval,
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
                                    accentColor = colors.secondary,
                                    modifier = Modifier.weight(1f)
                                )
                                GlassPillInput(
                                    value = alertMinutesInput,
                                    unit = "min",
                                    maxDigits = 3,
                                    onValueChange = onAlertMinutesChange,
                                    accentColor = colors.secondary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Text(
                            text = "Don't need it right now? You can enable or change this anytime in Settings.",
                            color = TextMuted.copy(alpha = 0.72f),
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    1 -> Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "STEP 2 OF 3",
                                color = colors.accent,
                                fontSize = 11.sp,
                                letterSpacing = 1.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Daily Screen-Time Target",
                                color = TextPrimary,
                                fontSize = 30.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.5).sp
                            )
                            Text(
                                text = "Set a daily goal to unlock your 12-week streak heatmap and morning milestone notifications.",
                                color = TextMuted,
                                fontSize = 14.sp,
                                lineHeight = 20.sp
                            )
                        }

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
                                    text = "DAILY GOAL",
                                    color = TextMuted,
                                    fontSize = 10.sp,
                                    letterSpacing = 1.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${formatDurationApp(previewTarget)} / day",
                                    color = colors.accent,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                            DurationPresetRow(
                                presetsMinutes = DailyTargetPresets,
                                selectedMinutes = previewTarget,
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
                                    accentColor = colors.accent,
                                    modifier = Modifier.weight(1f)
                                )
                                GlassPillInput(
                                    value = targetMinutesInput,
                                    unit = "min",
                                    maxDigits = 3,
                                    onValueChange = onTargetMinutesChange,
                                    accentColor = colors.accent,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Text(
                            text = "Don't need it right now? You can enable or change this anytime in Settings.",
                            color = TextMuted.copy(alpha = 0.72f),
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    else -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "STEP 3 OF 3",
                                color = colors.secondary,
                                fontSize = 11.sp,
                                letterSpacing = 1.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Permissions & Look",
                                color = TextPrimary,
                                fontSize = 30.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.5).sp
                            )
                            Text(
                                text = "Allow access for live tracking, then pick your dial style and theme.",
                                color = TextMuted,
                                fontSize = 14.sp,
                                lineHeight = 20.sp
                            )
                        }

                        // Permissions card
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
                                    subtitle = when {
                                        isNotifAllowed -> "Persistent bar, alerts & milestones"
                                        chosenReminders || chosenTarget -> "Needed for alerts & milestones"
                                        else -> "Needed if you turn on reminders"
                                    },
                                    isGranted = isNotifAllowed,
                                    grantedLabel = "Active",
                                    actionLabel = "Allow",
                                    colors = colors,
                                    onClick = onRequestNotifPermission
                                )
                            }
                            PermissionStatusRow(
                                title = "Background Battery",
                                subtitle = if (isBatteryUnrestricted) "Unrestricted background run" else "Prevents OS from stopping tracking",
                                isGranted = isBatteryUnrestricted,
                                grantedLabel = "Unrestricted",
                                actionLabel = "Allow",
                                colors = colors,
                                onClick = onRequestBatteryUnrestricted
                            )
                        }

                        // Appearance card (Display Style + Color Theme)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(DockShape)
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "DISPLAY STYLE",
                                        color = TextMuted,
                                        fontSize = 10.sp,
                                        letterSpacing = 1.6.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = DialStyleOptions[safeFaceIndex].subtitle,
                                        color = TextMuted.copy(alpha = 0.72f),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    DialStyleOptions.forEachIndexed { idx, option ->
                                        val isSelected = idx == safeFaceIndex
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .clip(PresetChipShape)
                                                .background(
                                                    if (isSelected) colors.accent.copy(alpha = 0.24f) else Color(0x12FFFFFF)
                                                )
                                                .border(
                                                    width = if (isSelected) 1.dp else 0.7.dp,
                                                    color = if (isSelected) colors.accent.copy(alpha = 0.65f) else Color(0x22FFFFFF),
                                                    shape = PresetChipShape
                                                )
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null
                                                ) { onSelectFace(idx) }
                                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = option.name,
                                                color = if (isSelected) TextPrimary else TextMuted,
                                                fontSize = 12.sp,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(Color(0x22FFFFFF))
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "COLOR THEME",
                                        color = TextMuted,
                                        fontSize = 10.sp,
                                        letterSpacing = 1.6.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = MeshPresets[safePresetIndex].pairLabel,
                                        color = TextMuted.copy(alpha = 0.72f),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MeshPresets.forEachIndexed { idx, theme ->
                                        val isSelected = idx == safePresetIndex
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                            modifier = Modifier
                                                .clip(PresetChipShape)
                                                .background(
                                                    if (isSelected) theme.secondary.copy(alpha = 0.22f) else Color(0x12FFFFFF)
                                                )
                                                .border(
                                                    width = if (isSelected) 1.dp else 0.7.dp,
                                                    color = if (isSelected) theme.secondary.copy(alpha = 0.65f) else Color(0x22FFFFFF),
                                                    shape = PresetChipShape
                                                )
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null
                                                ) { onSelectTheme(idx) }
                                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(12.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        Brush.linearGradient(
                                                            listOf(
                                                                theme.bgTopLeft,
                                                                theme.orbTopRight,
                                                                theme.bgMid,
                                                                theme.bgBottomRight
                                                            )
                                                        )
                                                    )
                                                    .border(0.6.dp, Color(0x44FFFFFF), CircleShape)
                                            )
                                            Text(
                                                text = theme.name,
                                                color = if (isSelected) TextPrimary else TextMuted,
                                                fontSize = 12.sp,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Text(
                            text = "You can grant permissions or change style anytime in Settings.",
                            color = TextMuted.copy(alpha = 0.72f),
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(colors.buttonStart, colors.buttonEnd)))
                        .border(0.9.dp, ButtonSpecularBrush, CircleShape)
                        .clickable {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            when (step) {
                                0 -> {
                                    chosenReminders = true
                                    step = 1
                                }
                                1 -> {
                                    chosenTarget = true
                                    step = 2
                                }
                                else -> onFinish(chosenReminders, chosenTarget)
                            }
                        }
                        .padding(vertical = 15.dp)
                ) {
                    Text(
                        text = when (step) {
                            0 -> "Use Reminder Interval"
                            1 -> "Use Daily Target"
                            else -> "Get Started"
                        },
                        color = colors.onButton,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (step < 2) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(Color(0x12FFFFFF))
                            .border(0.8.dp, GlassBorderBrush, CircleShape)
                            .clickable {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                if (step == 0) {
                                    chosenReminders = false
                                    step = 1
                                } else {
                                    chosenTarget = false
                                    step = 2
                                }
                            }
                            .padding(vertical = 14.dp)
                    ) {
                        Text(
                            text = "Skip for now",
                            color = TextMuted,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}