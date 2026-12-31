package com.example.notitime

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private enum class MenuSheetPage {
    MENU,
    HISTORY,
    STYLES,
    GRADIENTS
}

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
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(text = description, color = TextMuted, fontSize = 12.sp)
        }
        Spacer(modifier = Modifier.width(12.dp))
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
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun GlassSheetRow(
    title: String,
    subtitle: String,
    trailing: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SheetRowShape)
            .background(GlassFillBrush)
            .border(0.85.dp, GlassBorderBrush, SheetRowShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 15.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(text = title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(text = subtitle, color = TextMuted, fontSize = 12.sp)
        }
        trailing()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotiTimeMenuSheet(
    sessions: List<UsageInterval>,
    selectedPresetIndex: Int,
    colors: AnimatedThemeColors,
    onSelectTheme: (Int) -> Unit,
    onDismiss: () -> Unit,
    selectedFaceIndex: Int = 0,
    onSelectFace: (Int) -> Unit = {}
) {
    val activePreset = MeshPresets[selectedPresetIndex]
    val activeFace = DialStyleOptions[selectedFaceIndex.coerceIn(0, DialStyleOptions.lastIndex)]
    var sheetPage by remember { mutableStateOf(MenuSheetPage.MENU) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = SheetShape,
        containerColor = colors.sheet,
        contentColor = TextPrimary
    ) {
        AnimatedContent(
            targetState = sheetPage,
            transitionSpec = {
                val forward = targetState != MenuSheetPage.MENU
                (fadeIn(tween(200)) + slideInHorizontally(tween(220)) { w ->
                    if (forward) w / 4 else -w / 4
                }) togetherWith (fadeOut(tween(160)) + slideOutHorizontally(tween(180)) { w ->
                    if (forward) -w / 4 else w / 4
                })
            },
            label = "sheetTransition"
        ) { page ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 6.dp)
                    .padding(bottom = 30.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (page) {
                    MenuSheetPage.MENU -> {
                        Text("Menu", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)

                        GlassSheetRow(
                            title = "History",
                            subtitle = "${sessions.size} sessions today",
                            trailing = {
                                Text(
                                    text = "View",
                                    color = colors.secondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            onClick = { sheetPage = MenuSheetPage.HISTORY }
                        )

                        GlassSheetRow(
                            title = "Display Style",
                            subtitle = "${activeFace.name} · ${activeFace.subtitle}",
                            trailing = {
                                Text(
                                    text = "Change",
                                    color = colors.secondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            onClick = { sheetPage = MenuSheetPage.STYLES }
                        )

                        GlassSheetRow(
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
                            onClick = { sheetPage = MenuSheetPage.GRADIENTS }
                        )
                    }

                    MenuSheetPage.HISTORY -> {
                        SheetSubpageHeader(
                            title = "History",
                            backColor = colors.secondary,
                            onBack = { sheetPage = MenuSheetPage.MENU }
                        )

                        if (sessions.isEmpty()) {
                            Text(
                                text = "No usage recorded yet today.",
                                color = TextMuted,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 360.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                sessions.asReversed().forEach { session ->
                                    val startMin = session.startMinuteOfDay.roundToInt().coerceIn(0, 1439)
                                    val endMin = session.endMinuteOfDay.roundToInt().coerceIn(startMin, 1439)
                                    val durationMin = endMin - startMin
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(SheetRowShape)
                                            .background(GlassFillBrush)
                                            .border(0.85.dp, GlassBorderBrush, SheetRowShape)
                                            .padding(horizontal = 18.dp, vertical = 13.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(colors.secondary)
                                            )
                                            Text(
                                                text = "${formatMinuteOfDay(startMin)} – ${formatMinuteOfDay(endMin)}",
                                                color = TextPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        Text(
                                            text = if (durationMin <= 0) "<1 min" else formatDurationApp(durationMin.toLong()),
                                            color = TextMuted,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    MenuSheetPage.STYLES -> {
                        SheetSubpageHeader(
                            title = "Display Style",
                            backColor = colors.secondary,
                            onBack = { sheetPage = MenuSheetPage.MENU }
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            DialStyleOptions.forEachIndexed { index, option ->
                                val isSelected = index == selectedFaceIndex
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(SheetRowShape)
                                        .background(if (isSelected) GlassRecessedBrush else GlassFillBrush)
                                        .border(
                                            width = if (isSelected) 1.dp else 0.85.dp,
                                            brush = if (isSelected) {
                                                Brush.horizontalGradient(listOf(colors.buttonStart, colors.secondary))
                                            } else {
                                                GlassBorderBrush
                                            },
                                            shape = SheetRowShape
                                        )
                                        .clickable { onSelectFace(index) }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(option.name, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                        Text(option.subtitle, color = TextMuted, fontSize = 11.5.sp)
                                    }
                                    if (isSelected) {
                                        Text(
                                            text = "Active",
                                            color = colors.secondary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    MenuSheetPage.GRADIENTS -> {
                        SheetSubpageHeader(
                            title = "Color Theme",
                            backColor = colors.secondary,
                            onBack = { sheetPage = MenuSheetPage.MENU }
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 420.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MeshPresets.forEachIndexed { index, theme ->
                                val isSelected = index == selectedPresetIndex
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(SheetRowShape)
                                        .background(if (isSelected) GlassRecessedBrush else GlassFillBrush)
                                        .border(
                                            width = if (isSelected) 1.dp else 0.85.dp,
                                            brush = if (isSelected) {
                                                Brush.horizontalGradient(listOf(theme.buttonStart, theme.secondary))
                                            } else {
                                                GlassBorderBrush
                                            },
                                            shape = SheetRowShape
                                        )
                                        .clickable { onSelectTheme(index) }
                                        .padding(horizontal = 16.dp, vertical = 13.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        GradientSwatchPill(
                                            colors = listOf(
                                                theme.bgTopLeft,
                                                theme.orbTopRight,
                                                theme.bgMid,
                                                theme.bgBottomRight
                                            )
                                        )
                                        Column {
                                            Text(theme.name, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                            Text(theme.pairLabel, color = TextMuted, fontSize = 11.5.sp)
                                        }
                                    }
                                    if (isSelected) {
                                        Text(
                                            text = "Active",
                                            color = theme.secondary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetSubpageHeader(
    title: String,
    backColor: Color,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(
            text = "Back",
            color = backColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onBack)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}