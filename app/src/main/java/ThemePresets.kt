package com.example.notitime

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

internal val TextPrimary = Color(0xFFFFFFFF)
internal val TextMuted = Color(0xE0EEF4FC)

// Clean, non-smoky frosted tint layered over the live blurred backdrop
internal val GlassFillBrush = Brush.verticalGradient(
    0.00f to Color(0x26FFFFFF),
    0.24f to Color(0x12FFFFFF),
    0.76f to Color(0x0BFFFFFF),
    1.00f to Color(0x1BFFFFFF)
)

internal val GlassDialSheenBrush = Brush.linearGradient(
    0.00f to Color(0x24FFFFFF),
    0.35f to Color(0x0DFFFFFF),
    0.75f to Color(0x08FFFFFF),
    1.00f to Color(0x1BFFFFFF)
)

internal val GlassRecessedBrush = Brush.verticalGradient(
    0.00f to Color(0x18000000),
    0.55f to Color(0x0A000000),
    1.00f to Color(0x16FFFFFF)
)

// Thin specular glass rim
internal val GlassBorderBrush = Brush.verticalGradient(
    0.00f to Color(0x94FFFFFF),
    0.22f to Color(0x30FFFFFF),
    0.65f to Color(0x18FFFFFF),
    1.00f to Color(0x5AFFFFFF)
)

internal val ButtonSpecularBrush = Brush.verticalGradient(
    0.00f to Color(0xB8FFFFFF),
    0.35f to Color(0x38FFFFFF),
    0.78f to Color(0x1CFFFFFF),
    1.00f to Color(0x6EFFFFFF)
)

// Brighter milky-frosted pill for active controls (Start / Update)
internal val ActiveGlassPillBrush = Brush.verticalGradient(
    0.00f to Color(0x59FFFFFF),
    0.42f to Color(0x33FFFFFF),
    0.85f to Color(0x26FFFFFF),
    1.00f to Color(0x3DFFFFFF)
)

internal val ActiveGlassPillBorderBrush = Brush.verticalGradient(
    0.00f to Color(0xC2FFFFFF),
    0.28f to Color(0x47FFFFFF),
    0.74f to Color(0x2BFFFFFF),
    1.00f to Color(0x7AFFFFFF)
)

internal val SubtleDividerColor = Color(0x2DFFFFFF)

internal val DockShape = RoundedCornerShape(34.dp)
internal val SheetShape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)
internal val SheetRowShape = RoundedCornerShape(22.dp)
internal val BannerShape = RoundedCornerShape(28.dp)

internal class BlurredBackdropState(
    val layer: GraphicsLayer,
    val isBlurSupported: Boolean
) {
    var originInRoot by mutableStateOf(Offset.Zero)
    var hasContent = false
}

internal val LocalBlurredBackdrop = staticCompositionLocalOf<BlurredBackdropState?> { null }

/**
 * Renders real-time blurred translucency from MeshBackground behind this composable.
 * Falls back cleanly to a frosted translucent tint on Android 11 and below.
 */
internal fun Modifier.liquidGlass(
    shape: Shape,
    tint: Brush = GlassFillBrush,
    border: Brush = GlassBorderBrush,
    borderWidth: Dp = 0.85.dp
): Modifier = composed {
    val backdrop = LocalBlurredBackdrop.current
    var positionInRoot by remember { mutableStateOf(Offset.Zero) }

    this
        .onGloballyPositioned { coords ->
            positionInRoot = coords.positionInRoot()
        }
        .clip(shape)
        .drawBehind {
            if (backdrop != null && backdrop.isBlurSupported && backdrop.hasContent) {
                translate(
                    left = backdrop.originInRoot.x - positionInRoot.x,
                    top = backdrop.originInRoot.y - positionInRoot.y
                ) {
                    drawLayer(backdrop.layer)
                }
            }
            drawRect(brush = tint)
        }
        .border(borderWidth, border, shape)
}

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
    val onButton: Color = Color.White,
    val orbCenter: Color = primary,
    val orbCorner: Color = orbBottomLeft
)

internal data class AnimatedThemeColors(
    val accent: Color,
    val secondary: Color,
    val bgTopLeft: Color,
    val bgMid: Color,
    val bgBottomRight: Color,
    val orbTopRight: Color,
    val orbBottomLeft: Color,
    val orbCenter: Color,
    val orbCorner: Color,
    val buttonStart: Color,
    val buttonEnd: Color,
    val onButton: Color,
    val sheet: Color
)

internal val MeshPresets = listOf(
    MeshPreset(
        name = "Prism Midnight",
        pairLabel = "Deep Teal · Ocean · Cyan",
        primary = Color(0xFF38BDF8),
        secondary = Color(0xFF5EEAD4),
        bgTopLeft = Color(0xFF04101A),
        bgMid = Color(0xFF0A2E45),
        bgBottomRight = Color(0xFF060E18),
        orbTopRight = Color(0xFF0EA5E9),
        orbBottomLeft = Color(0xFF1D4ED8),
        buttonStart = Color(0xFF0284C7),
        buttonEnd = Color(0xFF0D9488),
        orbCenter = Color(0xFF0C5B78),
        orbCorner = Color(0xFF6D28D9)
    ),
    MeshPreset(
        name = "Sky to Violet",
        pairLabel = "Cobalt · Royal · Violet",
        primary = Color(0xFF60A5FA),
        secondary = Color(0xFFC4B5FD),
        bgTopLeft = Color(0xFF061026),
        bgMid = Color(0xFF0F2B6B),
        bgBottomRight = Color(0xFF12062B),
        orbTopRight = Color(0xFF0EA5E9),
        orbBottomLeft = Color(0xFF7C3AED),
        buttonStart = Color(0xFF2563EB),
        buttonEnd = Color(0xFF7C3AED),
        orbCenter = Color(0xFF1D4ED8),
        orbCorner = Color(0xFFA855F7)
    ),
    MeshPreset(
        name = "Obsidian Glass",
        pairLabel = "Carbon · Slate · Ice",
        primary = Color(0xFF94A3B8),
        secondary = Color(0xFFE2E8F0),
        bgTopLeft = Color(0xFF06070A),
        bgMid = Color(0xFF131926),
        bgBottomRight = Color(0xFF040507),
        orbTopRight = Color(0xFF475569),
        orbBottomLeft = Color(0xFF1E293B),
        buttonStart = Color(0xFF475569),
        buttonEnd = Color(0xFF1E293B),
        orbCenter = Color(0xFF334155),
        orbCorner = Color(0xFF64748B)
    ),
    MeshPreset(
        name = "Aurora Borealis",
        pairLabel = "Emerald · Teal · Indigo",
        primary = Color(0xFF34D399),
        secondary = Color(0xFF67E8F9),
        bgTopLeft = Color(0xFF031412),
        bgMid = Color(0xFF073B3A),
        bgBottomRight = Color(0xFF0B1026),
        orbTopRight = Color(0xFF10B981),
        orbBottomLeft = Color(0xFF2563EB),
        buttonStart = Color(0xFF059669),
        buttonEnd = Color(0xFF0284C7),
        orbCenter = Color(0xFF0F766E),
        orbCorner = Color(0xFF06B6D4)
    ),
    MeshPreset(
        name = "Sunset Mirage",
        pairLabel = "Crimson · Coral · Twilight",
        primary = Color(0xFFFB7185),
        secondary = Color(0xFFFDE68A),
        bgTopLeft = Color(0xFF160510),
        bgMid = Color(0xFF4B1124),
        bgBottomRight = Color(0xFF140520),
        orbTopRight = Color(0xFFF97316),
        orbBottomLeft = Color(0xFF9333EA),
        buttonStart = Color(0xFFE11D48),
        buttonEnd = Color(0xFF9333EA),
        orbCenter = Color(0xFFBE123C),
        orbCorner = Color(0xFFEA580C)
    ),
    MeshPreset(
        name = "Cyber Neon",
        pairLabel = "Magenta · Electric Blue · Void",
        primary = Color(0xFF38BDF8),
        secondary = Color(0xFFF472B6),
        bgTopLeft = Color(0xFF070412),
        bgMid = Color(0xFF1C0C3E),
        bgBottomRight = Color(0xFF040A16),
        orbTopRight = Color(0xFFEC4899),
        orbBottomLeft = Color(0xFF0284C7),
        buttonStart = Color(0xFFDB2777),
        buttonEnd = Color(0xFF2563EB),
        orbCenter = Color(0xFF6D28D9),
        orbCorner = Color(0xFF06B6D4)
    ),
    MeshPreset(
        name = "Oceanic Abyss",
        pairLabel = "Trench Navy · Aqua · Sapphire",
        primary = Color(0xFF22D3EE),
        secondary = Color(0xFFA5F3FC),
        bgTopLeft = Color(0xFF020B17),
        bgMid = Color(0xFF072E4E),
        bgBottomRight = Color(0xFF041226),
        orbTopRight = Color(0xFF06B6D4),
        orbBottomLeft = Color(0xFF1D4ED8),
        buttonStart = Color(0xFF0891B2),
        buttonEnd = Color(0xFF1D4ED8),
        orbCenter = Color(0xFF0369A1),
        orbCorner = Color(0xFF38BDF8)
    ),
    MeshPreset(
        name = "Crimson Velvet",
        pairLabel = "Burgundy · Ruby · Dark Plum",
        primary = Color(0xFFFDA4AF),
        secondary = Color(0xFFFBCFE8),
        bgTopLeft = Color(0xFF12030A),
        bgMid = Color(0xFF3F091F),
        bgBottomRight = Color(0xFF160524),
        orbTopRight = Color(0xFFE11D48),
        orbBottomLeft = Color(0xFF86198F),
        buttonStart = Color(0xFFBE123C),
        buttonEnd = Color(0xFF7E22CE),
        orbCenter = Color(0xFF881337),
        orbCorner = Color(0xFFC026D3)
    ),
    MeshPreset(
        name = "Golden Dusk",
        pairLabel = "Amber · Copper · Espresso",
        primary = Color(0xFFFBBF24),
        secondary = Color(0xFFFEF3C7),
        bgTopLeft = Color(0xFF120804),
        bgMid = Color(0xFF3D1A08),
        bgBottomRight = Color(0xFF12090D),
        orbTopRight = Color(0xFFF59E0B),
        orbBottomLeft = Color(0xFF9A3412),
        buttonStart = Color(0xFFD97706),
        buttonEnd = Color(0xFFEA580C),
        orbCenter = Color(0xFFB45309),
        orbCorner = Color(0xFFDC2626)
    ),
    MeshPreset(
        name = "Emerald Forest",
        pairLabel = "Pine · Jade · Deep Teal",
        primary = Color(0xFF6EE7B7),
        secondary = Color(0xFFCCFBF1),
        bgTopLeft = Color(0xFF03110B),
        bgMid = Color(0xFF083526),
        bgBottomRight = Color(0xFF051116),
        orbTopRight = Color(0xFF059669),
        orbBottomLeft = Color(0xFF0D9488),
        buttonStart = Color(0xFF059669),
        buttonEnd = Color(0xFF0F766E),
        orbCenter = Color(0xFF065F46),
        orbCorner = Color(0xFF10B981)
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
    val orbCenter by animateColorAsState(preset.orbCenter, tween(480, easing = FastOutSlowInEasing), label = "orbCenter")
    val orbCorner by animateColorAsState(preset.orbCorner, tween(480, easing = FastOutSlowInEasing), label = "orbCorner")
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
        orbCenter = orbCenter,
        orbCorner = orbCorner,
        buttonStart = buttonStart,
        buttonEnd = buttonEnd,
        onButton = onButton,
        sheet = lerp(bgBottomRight, Color(0xFF04060B), 0.35f).copy(alpha = 0.72f)
    )
}

@Composable
internal fun MeshBackground(
    colors: AnimatedThemeColors,
    content: @Composable () -> Unit
) {
    val isBlurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val blurredLayer = rememberGraphicsLayer()
    val backdropState = remember(blurredLayer, isBlurSupported) {
        BlurredBackdropState(layer = blurredLayer, isBlurSupported = isBlurSupported)
    }

    CompositionLocalProvider(LocalBlurredBackdrop provides backdropState) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    backdropState.originInRoot = coords.positionInRoot()
                }
                .drawWithCache {
                    val w = size.width.coerceAtLeast(1f)
                    val h = size.height.coerceAtLeast(1f)
                    val blurPx = 16.dp.toPx()

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        blurredLayer.renderEffect = RenderEffect.createBlurEffect(
                            blurPx,
                            blurPx,
                            Shader.TileMode.CLAMP
                        ).asComposeRenderEffect()
                    }

                    val basePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                        shader = LinearGradient(
                            0f, 0f, w, h,
                            intArrayOf(
                                colors.bgTopLeft.toArgb(),
                                colors.bgMid.toArgb(),
                                colors.bgBottomRight.toArgb()
                            ),
                            floatArrayOf(0f, 0.48f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    val orbTopPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                        shader = RadialGradient(
                            w * 0.90f, h * 0.14f, w * 0.95f,
                            intArrayOf(
                                colors.orbTopRight.copy(alpha = 0.72f).toArgb(),
                                colors.orbTopRight.copy(alpha = 0.26f).toArgb(),
                                colors.orbTopRight.copy(alpha = 0f).toArgb()
                            ),
                            floatArrayOf(0f, 0.45f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    val orbCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                        shader = RadialGradient(
                            w * 0.48f, h * 0.48f, w * 0.82f,
                            intArrayOf(
                                colors.orbCenter.copy(alpha = 0.52f).toArgb(),
                                colors.orbCenter.copy(alpha = 0.18f).toArgb(),
                                colors.orbCenter.copy(alpha = 0f).toArgb()
                            ),
                            floatArrayOf(0f, 0.50f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    val orbBottomPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                        shader = RadialGradient(
                            w * 0.12f, h * 0.82f, w * 0.96f,
                            intArrayOf(
                                colors.orbBottomLeft.copy(alpha = 0.68f).toArgb(),
                                colors.orbBottomLeft.copy(alpha = 0.22f).toArgb(),
                                colors.orbBottomLeft.copy(alpha = 0f).toArgb()
                            ),
                            floatArrayOf(0f, 0.44f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    val orbCornerPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                        shader = RadialGradient(
                            w * 0.96f, h * 0.90f, w * 0.72f,
                            intArrayOf(
                                colors.orbCorner.copy(alpha = 0.50f).toArgb(),
                                colors.orbCorner.copy(alpha = 0.16f).toArgb(),
                                colors.orbCorner.copy(alpha = 0f).toArgb()
                            ),
                            floatArrayOf(0f, 0.48f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }

                    // Soft-edged luminous discs crossing behind card borders so the Gaussian blur shows clearly
                    fun discPaint(cx: Float, cy: Float, r: Float, inner: Color, outer: Color) =
                        Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                            shader = RadialGradient(
                                cx, cy, r,
                                intArrayOf(
                                    inner.copy(alpha = 0.44f).toArgb(),
                                    outer.copy(alpha = 0.30f).toArgb(),
                                    outer.copy(alpha = 0f).toArgb()
                                ),
                                floatArrayOf(0f, 0.74f, 1f),
                                Shader.TileMode.CLAMP
                            )
                        }

                    val d1 = Triple(w * 0.16f, h * 0.24f, w * 0.16f)
                    val d2 = Triple(w * 0.84f, h * 0.27f, w * 0.13f)
                    val d3 = Triple(w * 0.15f, h * 0.76f, w * 0.19f)
                    val d4 = Triple(w * 0.86f, h * 0.86f, w * 0.15f)
                    val discPaint1 = discPaint(d1.first, d1.second, d1.third, colors.secondary, colors.orbTopRight)
                    val discPaint2 = discPaint(d2.first, d2.second, d2.third, colors.accent, colors.orbCorner)
                    val discPaint3 = discPaint(d3.first, d3.second, d3.third, colors.orbCorner, colors.orbBottomLeft)
                    val discPaint4 = discPaint(d4.first, d4.second, d4.third, colors.secondary, colors.orbTopRight)

                    val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                        shader = RadialGradient(
                            w * 0.50f, h * 0.48f, h * 0.78f,
                            intArrayOf(
                                Color.Transparent.toArgb(),
                                Color(0x38020408).toArgb()
                            ),
                            floatArrayOf(0.58f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }

                    val drawScene: (Canvas) -> Unit = { nc ->
                        nc.drawRect(0f, 0f, w, h, basePaint)
                        nc.drawRect(0f, 0f, w, h, orbTopPaint)
                        nc.drawRect(0f, 0f, w, h, orbCenterPaint)
                        nc.drawRect(0f, 0f, w, h, orbBottomPaint)
                        nc.drawRect(0f, 0f, w, h, orbCornerPaint)
                        nc.drawCircle(d1.first, d1.second, d1.third, discPaint1)
                        nc.drawCircle(d2.first, d2.second, d2.third, discPaint2)
                        nc.drawCircle(d3.first, d3.second, d3.third, discPaint3)
                        nc.drawCircle(d4.first, d4.second, d4.third, discPaint4)
                        nc.drawRect(0f, 0f, w, h, vignettePaint)
                    }

                    onDrawBehind {
                        if (isBlurSupported) {
                            blurredLayer.record(
                                density = this,
                                layoutDirection = layoutDirection,
                                size = IntSize(w.toInt(), h.toInt())
                            ) {
                                drawScene(drawContext.canvas.nativeCanvas)
                            }
                            backdropState.hasContent = true
                        }
                        drawScene(drawContext.canvas.nativeCanvas)
                    }
                }
        ) {
            content()
        }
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
            .border(0.75.dp, Color(0x66FFFFFF), CircleShape)
    )
}