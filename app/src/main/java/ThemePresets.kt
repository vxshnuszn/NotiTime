package com.example.notitime

import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp

internal val TextPrimary = Color(0xFFFFFFFF)
internal val TextMuted = Color(0xDCF0F0F8)

internal val GlassFillBrush = Brush.verticalGradient(
    colors = listOf(Color(0x1EFFFFFF), Color(0x0DFFFFFF))
)
internal val GlassDialSheenBrush = Brush.linearGradient(
    colors = listOf(Color(0x2AFFFFFF), Color(0x0DFFFFFF), Color(0x05FFFFFF), Color(0x14FFFFFF))
)
internal val GlassRecessedBrush = Brush.verticalGradient(
    colors = listOf(Color(0x28000000), Color(0x14000000))
)
internal val GlassBorderBrush = Brush.verticalGradient(
    colors = listOf(Color(0x48FFFFFF), Color(0x1AFFFFFF), Color(0x08FFFFFF))
)
internal val ButtonSpecularBrush = Brush.verticalGradient(
    colors = listOf(Color(0x44FFFFFF), Color(0x00FFFFFF))
)

internal val DockShape = RoundedCornerShape(36.dp)
internal val SheetShape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)
internal val SheetRowShape = RoundedCornerShape(22.dp)
internal val BannerShape = RoundedCornerShape(28.dp)

internal data class MeshPreset(
    val name: String,
    val pairLabel: String,
    val primary: Color,
    val secondary: Color,
    val bgTopLeft: Color,
    val bgMid: Color,
    val bgBottomRight: Color,
    val orbTopRight: Color,
    val orbBottomLeft: Color,
    val buttonStart: Color,
    val buttonEnd: Color,
    val onButton: Color = Color.White
)

internal data class AnimatedThemeColors(
    val accent: Color,
    val secondary: Color,
    val bgTopLeft: Color,
    val bgMid: Color,
    val bgBottomRight: Color,
    val orbTopRight: Color,
    val orbBottomLeft: Color,
    val buttonStart: Color,
    val buttonEnd: Color,
    val onButton: Color,
    val sheet: Color
)

internal val MeshPresets = listOf(
    MeshPreset(
        name = "Sky to Violet",
        pairLabel = "Sky Blue · Royal Blue · Violet",
        primary = Color(0xFF60A5FA),
        secondary = Color(0xFFC4B5FD),
        bgTopLeft = Color(0xFF2563EB),
        bgMid = Color(0xFF1D4ED8),
        bgBottomRight = Color(0xFF4C1D95),
        orbTopRight = Color(0xFF38BDF8),
        orbBottomLeft = Color(0xFF7C3AED),
        buttonStart = Color(0xFF3B82F6),
        buttonEnd = Color(0xFF7C3AED)
    ),
    MeshPreset(
        name = "Ocean Mist",
        pairLabel = "Aqua · Teal · Cerulean",
        primary = Color(0xFF2DD4BF),
        secondary = Color(0xFFA5F3FC),
        bgTopLeft = Color(0xFF0D9488),
        bgMid = Color(0xFF0369A1),
        bgBottomRight = Color(0xFF1E3A8A),
        orbTopRight = Color(0xFF22D3EE),
        orbBottomLeft = Color(0xFF2563EB),
        buttonStart = Color(0xFF14B8A6),
        buttonEnd = Color(0xFF0284C7)
    ),
    MeshPreset(
        name = "Rose Velvet",
        pairLabel = "Rose · Raspberry · Plum",
        primary = Color(0xFFFB7185),
        secondary = Color(0xFFFBCFE8),
        bgTopLeft = Color(0xFFBE123C),
        bgMid = Color(0xFF9D174D),
        bgBottomRight = Color(0xFF581C87),
        orbTopRight = Color(0xFFF43F5E),
        orbBottomLeft = Color(0xFF86198F),
        buttonStart = Color(0xFFE11D48),
        buttonEnd = Color(0xFFA21CAF)
    ),
    MeshPreset(
        name = "Lavender Dusk",
        pairLabel = "Periwinkle · Indigo · Orchid",
        primary = Color(0xFFA78BFA),
        secondary = Color(0xFFF5D0FE),
        bgTopLeft = Color(0xFF4338CA),
        bgMid = Color(0xFF5B21B6),
        bgBottomRight = Color(0xFF701A75),
        orbTopRight = Color(0xFF6366F1),
        orbBottomLeft = Color(0xFFC026D3),
        buttonStart = Color(0xFF6366F1),
        buttonEnd = Color(0xFFA855F7)
    ),
    MeshPreset(
        name = "Warm Ember",
        pairLabel = "Amber · Coral · Crimson",
        primary = Color(0xFFFB923C),
        secondary = Color(0xFFFDE68A),
        bgTopLeft = Color(0xFFD97706),
        bgMid = Color(0xFFEA580C),
        bgBottomRight = Color(0xFF881337),
        orbTopRight = Color(0xFFF59E0B),
        orbBottomLeft = Color(0xFFBE123C),
        buttonStart = Color(0xFFF97316),
        buttonEnd = Color(0xFFE11D48)
    ),
    MeshPreset(
        name = "Mint Lagoon",
        pairLabel = "Mint · Emerald · Teal",
        primary = Color(0xFF34D399),
        secondary = Color(0xFF99F6E4),
        bgTopLeft = Color(0xFF059669),
        bgMid = Color(0xFF0F766E),
        bgBottomRight = Color(0xFF155E75),
        orbTopRight = Color(0xFF10B981),
        orbBottomLeft = Color(0xFF0891B2),
        buttonStart = Color(0xFF10B981),
        buttonEnd = Color(0xFF0D9488)
    )
)

@Composable
internal fun rememberAnimatedTheme(preset: MeshPreset): AnimatedThemeColors {
    val accent by animateColorAsState(preset.primary, tween(420, easing = FastOutSlowInEasing), label = "accent")
    val secondary by animateColorAsState(preset.secondary, tween(420, easing = FastOutSlowInEasing), label = "secondary")
    val bgTopLeft by animateColorAsState(preset.bgTopLeft, tween(480, easing = FastOutSlowInEasing), label = "bgTopLeft")
    val bgMid by animateColorAsState(preset.bgMid, tween(480, easing = FastOutSlowInEasing), label = "bgMid")
    val bgBottomRight by animateColorAsState(preset.bgBottomRight, tween(480, easing = FastOutSlowInEasing), label = "bgBottomRight")
    val orbTopRight by animateColorAsState(preset.orbTopRight, tween(480, easing = FastOutSlowInEasing), label = "orbTopRight")
    val orbBottomLeft by animateColorAsState(preset.orbBottomLeft, tween(480, easing = FastOutSlowInEasing), label = "orbBottomLeft")
    val buttonStart by animateColorAsState(preset.buttonStart, tween(400, easing = FastOutSlowInEasing), label = "buttonStart")
    val buttonEnd by animateColorAsState(preset.buttonEnd, tween(400, easing = FastOutSlowInEasing), label = "buttonEnd")
    val onButton by animateColorAsState(preset.onButton, tween(300, easing = FastOutSlowInEasing), label = "onButton")

    return AnimatedThemeColors(
        accent = accent,
        secondary = secondary,
        bgTopLeft = bgTopLeft,
        bgMid = bgMid,
        bgBottomRight = bgBottomRight,
        orbTopRight = orbTopRight,
        orbBottomLeft = orbBottomLeft,
        buttonStart = buttonStart,
        buttonEnd = buttonEnd,
        onButton = onButton,
        sheet = lerp(bgBottomRight, Color(0xFF0E0E14), 0.35f).copy(alpha = 0.96f)
    )
}

@Composable
internal fun MeshBackground(
    colors: AnimatedThemeColors,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                val basePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, size.width, size.height,
                        intArrayOf(
                            colors.bgTopLeft.toArgb(),
                            colors.bgMid.toArgb(),
                            colors.bgBottomRight.toArgb()
                        ),
                        floatArrayOf(0f, 0.50f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                val orb1Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                    shader = RadialGradient(
                        size.width * 0.96f, size.height * 0.14f, size.width * 0.98f,
                        intArrayOf(
                            colors.orbTopRight.copy(alpha = 0.58f).toArgb(),
                            colors.orbTopRight.copy(alpha = 0f).toArgb()
                        ),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                val orb2Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                    shader = RadialGradient(
                        size.width * 0.08f, size.height * 0.86f, size.width * 1.05f,
                        intArrayOf(
                            colors.orbBottomLeft.copy(alpha = 0.62f).toArgb(),
                            colors.orbBottomLeft.copy(alpha = 0f).toArgb()
                        ),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }

                onDrawBehind {
                    val nc = drawContext.canvas.nativeCanvas
                    nc.drawRect(0f, 0f, size.width, size.height, basePaint)
                    nc.drawRect(0f, 0f, size.width, size.height, orb1Paint)
                    nc.drawRect(0f, 0f, size.width, size.height, orb2Paint)
                }
            }
    ) {
        content()
    }
}

@Composable
internal fun GradientSwatchPill(colors: List<Color>) {
    Box(
        modifier = Modifier
            .width(46.dp)
            .height(20.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(colors = colors))
            .border(0.6.dp, Color(0x50FFFFFF), CircleShape)
    )
}