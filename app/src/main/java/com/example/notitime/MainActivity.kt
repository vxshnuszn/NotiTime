package com.example.notitime

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BlurMaskFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.notitime.ui.theme.NotiTimeTheme
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val TextPrimary = Color(0xFFFFFFFF)
private val TextMuted = Color(0xDCF0F0F8)

private val GlassFillBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0x1EFFFFFF),
        Color(0x0DFFFFFF)
    )
)

// Subtle diagonal reflection for the watch crystal
private val GlassDialSheenBrush = Brush.linearGradient(
    colors = listOf(
        Color(0x2AFFFFFF),
        Color(0x0DFFFFFF),
        Color(0x05FFFFFF),
        Color(0x14FFFFFF)
    )
)

private val GlassRecessedBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0x28000000),
        Color(0x14000000)
    )
)

private val GlassBorderBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0x48FFFFFF),
        Color(0x1AFFFFFF),
        Color(0x08FFFFFF)
    )
)

private val ButtonSpecularBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0x44FFFFFF),
        Color(0x00FFFFFF)
    )
)

private val DockShape = RoundedCornerShape(36.dp)
private val SheetShape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)
private val SheetRowShape = RoundedCornerShape(22.dp)
private val BannerShape = RoundedCornerShape(28.dp)

private data class MeshPreset(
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

private val MeshPresets = listOf(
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

private enum class MenuSheetPage {
    MENU,
    HISTORY,
    GRADIENTS
}

class MainActivity : ComponentActivity() {

    private var isUsageAllowed by mutableStateOf(false)
    private var isNotifAllowed by mutableStateOf(false)
    private var isBatteryUnrestricted by mutableStateOf(true)
    private var usageData by mutableStateOf(TodayUsageData(0L, emptyList(), false))
    private var alertHoursInput by mutableStateOf("1")
    private var alertMinutesInput by mutableStateOf("0")
    private var savedIntervalMinutes by mutableLongStateOf(60L)
    private var isTracking by mutableStateOf(false)
    private var reminderCount by mutableIntStateOf(0)
    private var selectedAccentIndex by mutableIntStateOf(0)
    private var greeting by mutableStateOf("")
    private var todayLabel by mutableStateOf("")
    private var currentTimeMinutes by mutableFloatStateOf(0f)
    private var lastCheckedDate by mutableStateOf(LocalDate.now().toString())

    @Volatile
    private var isRefreshingUsage = false

    private val refreshHandler = Handler(Looper.getMainLooper())
    private val bgExecutor = Executors.newSingleThreadExecutor()

    // 1-second tick so the "now" needle and active usage arc advance smoothly in real time
    private val liveClockTask = object : Runnable {
        override fun run() {
            val today = LocalDate.now().toString()
            if (today != lastCheckedDate) {
                lastCheckedDate = today
                refreshDashboardData()
            } else {
                refreshClockLabels()
            }
            refreshHandler.postDelayed(this, 1_000L)
        }
    }

    // 5-second background poll for UsageStatsManager & reminder count while app is open
    private val liveRefreshTask = object : Runnable {
        override fun run() {
            refreshDashboardData()
            refreshHandler.postDelayed(this, 5_000L)
        }
    }

    private val askNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        isNotifAllowed = granted
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("notitime_prefs", Context.MODE_PRIVATE)
        val savedTotalMinutes = prefs.getLong("interval_minutes", 60L).coerceIn(1L, 99L * 60L + 59L)
        savedIntervalMinutes = savedTotalMinutes
        alertHoursInput = (savedTotalMinutes / 60L).toString()
        alertMinutesInput = (savedTotalMinutes % 60L).toString()
        isTracking = prefs.getBoolean("is_tracking", false)
        selectedAccentIndex = prefs.getInt("accent_index", 0).coerceIn(0, MeshPresets.lastIndex)
        refreshClockLabels()

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            val focusManager = LocalFocusManager.current
            val keyboardController = LocalSoftwareKeyboardController.current

            val preset = MeshPresets[selectedAccentIndex]
            val accentColor by animateColorAsState(
                targetValue = preset.primary,
                animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                label = "accentPrimary"
            )
            val secondaryColor by animateColorAsState(
                targetValue = preset.secondary,
                animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                label = "accentSecondary"
            )
            val bgTopLeft by animateColorAsState(
                targetValue = preset.bgTopLeft,
                animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
                label = "bgTopLeft"
            )
            val bgMid by animateColorAsState(
                targetValue = preset.bgMid,
                animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
                label = "bgMid"
            )
            val bgBottomRight by animateColorAsState(
                targetValue = preset.bgBottomRight,
                animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
                label = "bgBottomRight"
            )
            val orbTopRight by animateColorAsState(
                targetValue = preset.orbTopRight,
                animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
                label = "orbTopRight"
            )
            val orbBottomLeft by animateColorAsState(
                targetValue = preset.orbBottomLeft,
                animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
                label = "orbBottomLeft"
            )
            val buttonStart by animateColorAsState(
                targetValue = preset.buttonStart,
                animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
                label = "buttonStart"
            )
            val buttonEnd by animateColorAsState(
                targetValue = preset.buttonEnd,
                animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
                label = "buttonEnd"
            )
            val onButtonColor by animateColorAsState(
                targetValue = preset.onButton,
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                label = "onButton"
            )
            val sheetColor = lerp(bgBottomRight, Color(0xFF0E0E14), 0.35f).copy(alpha = 0.96f)

            var showMenuSheet by remember { mutableStateOf(false) }
            var sheetPage by remember { mutableStateOf(MenuSheetPage.MENU) }

            val mergedSessions = remember(usageData.intervals) {
                mergeCloseIntervals(usageData.intervals)
            }
            val longestSessionMin = remember(mergedSessions, usageData.totalMinutes) {
                val maxFromSessions = mergedSessions.maxOfOrNull {
                    (it.endMinuteOfDay - it.startMinuteOfDay).toInt().coerceAtLeast(0)
                } ?: 0
                maxFromSessions.coerceIn(0, usageData.totalMinutes.toInt().coerceAtLeast(0))
            }
            val averageSessionMin = remember(mergedSessions, usageData.totalMinutes) {
                if (mergedSessions.isEmpty() || usageData.totalMinutes <= 0L) {
                    0L
                } else {
                    usageData.totalMinutes / mergedSessions.size
                }
            }

            // Play the sweep intro once when sessions first load
            val drawProgress = remember { Animatable(0f) }
            var hasAnimatedDial by remember { mutableStateOf(false) }
            LaunchedEffect(mergedSessions.isNotEmpty()) {
                if (mergedSessions.isNotEmpty() && !hasAnimatedDial) {
                    drawProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing)
                    )
                    hasAnimatedDial = true
                }
            }

            NotiTimeTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val baseShader = LinearGradient(
                                0f,
                                0f,
                                size.width,
                                size.height,
                                intArrayOf(
                                    bgTopLeft.toArgb(),
                                    bgMid.toArgb(),
                                    bgBottomRight.toArgb()
                                ),
                                floatArrayOf(0f, 0.50f, 1f),
                                Shader.TileMode.CLAMP
                            )
                            val basePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                                shader = baseShader
                            }

                            val orb1Shader = RadialGradient(
                                size.width * 0.96f,
                                size.height * 0.14f,
                                size.width * 0.98f,
                                intArrayOf(
                                    orbTopRight.copy(alpha = 0.58f).toArgb(),
                                    orbTopRight.copy(alpha = 0.0f).toArgb()
                                ),
                                floatArrayOf(0f, 1f),
                                Shader.TileMode.CLAMP
                            )
                            val orb1Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                                shader = orb1Shader
                            }

                            val orb2Shader = RadialGradient(
                                size.width * 0.08f,
                                size.height * 0.86f,
                                size.width * 1.05f,
                                intArrayOf(
                                    orbBottomLeft.copy(alpha = 0.62f).toArgb(),
                                    orbBottomLeft.copy(alpha = 0.0f).toArgb()
                                ),
                                floatArrayOf(0f, 1f),
                                Shader.TileMode.CLAMP
                            )
                            val orb2Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                                shader = orb2Shader
                            }

                            onDrawBehind {
                                val nc = drawContext.canvas.nativeCanvas
                                nc.drawRect(0f, 0f, size.width, size.height, basePaint)
                                nc.drawRect(0f, 0f, size.width, size.height, orb1Paint)
                                nc.drawRect(0f, 0f, size.width, size.height, orb2Paint)
                            }
                        }
                ) {
                    Scaffold(
                        containerColor = Color.Transparent,
                        modifier = Modifier.fillMaxSize()
                    ) { innerPadding ->
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = maxHeight)
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 20.dp, vertical = 18.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                // Top group: Header + Permissions + 2×2 Stat Pills
                                Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = todayLabel,
                                                color = TextMuted,
                                                fontSize = 11.sp,
                                                letterSpacing = 1.4.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = greeting,
                                                color = TextPrimary,
                                                fontSize = 31.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = (-0.5).sp
                                            )
                                            Text(
                                                text = when {
                                                    isTracking && isUsageAllowed && isNotifAllowed ->
                                                        "Tracking active · every ${formatDurationApp(savedIntervalMinutes)}"
                                                    isTracking ->
                                                        "Tracking paused · permission required"
                                                    else ->
                                                        "Tracking paused"
                                                },
                                                color = TextMuted,
                                                fontSize = 13.sp
                                            )
                                        }

                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .padding(top = 12.dp)
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(GlassFillBrush)
                                                .border(0.65.dp, GlassBorderBrush, CircleShape)
                                                .clickable {
                                                    sheetPage = MenuSheetPage.MENU
                                                    showMenuSheet = true
                                                }
                                        ) {
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                                horizontalAlignment = Alignment.End
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(17.dp)
                                                        .height(1.8.dp)
                                                        .clip(CircleShape)
                                                        .background(TextPrimary)
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .width(11.dp)
                                                        .height(1.8.dp)
                                                        .clip(CircleShape)
                                                        .background(TextPrimary)
                                                )
                                            }
                                        }
                                    }

                                    if (!isUsageAllowed ||
                                        (!isNotifAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ||
                                        !isBatteryUnrestricted
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            if (!isUsageAllowed) {
                                                GlassPermissionBanner(
                                                    title = "Usage Access",
                                                    description = "Needed to map today's phone activity.",
                                                    buttonText = "Grant",
                                                    buttonStart = buttonStart,
                                                    buttonEnd = buttonEnd,
                                                    onButtonColor = onButtonColor,
                                                    onClick = { openUsageAccessSettings() }
                                                )
                                            }
                                            if (!isNotifAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                GlassPermissionBanner(
                                                    title = "Notifications",
                                                    description = "Needed for the persistent bar and alerts.",
                                                    buttonText = "Allow",
                                                    buttonStart = buttonStart,
                                                    buttonEnd = buttonEnd,
                                                    onButtonColor = onButtonColor,
                                                    onClick = {
                                                        askNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                    }
                                                )
                                            }
                                            if (!isBatteryUnrestricted) {
                                                GlassPermissionBanner(
                                                    title = "Background Battery",
                                                    description = "Set to Unrestricted so One UI doesn't kill tracking.",
                                                    buttonText = "Allow",
                                                    buttonStart = buttonStart,
                                                    buttonEnd = buttonEnd,
                                                    onButtonColor = onButtonColor,
                                                    onClick = { openBatterySettings() }
                                                )
                                            }
                                        }
                                    }

                                    if (isUsageAllowed) {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                StatPill(
                                                    label = "Total Time",
                                                    value = formatDurationApp(usageData.totalMinutes),
                                                    dotColor = secondaryColor,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                StatPill(
                                                    label = "Longest",
                                                    value = if (longestSessionMin > 0) formatDurationApp(longestSessionMin.toLong()) else "0 min",
                                                    dotColor = accentColor,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                StatPill(
                                                    label = "Avg Session",
                                                    value = if (averageSessionMin > 0) formatDurationApp(averageSessionMin) else "0 min",
                                                    dotColor = Color(0xE6FFFFFF),
                                                    modifier = Modifier.weight(1f)
                                                )
                                                StatPill(
                                                    label = "Reminders",
                                                    value = "$reminderCount ${if (reminderCount == 1) "time" else "times"}",
                                                    dotColor = secondaryColor,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Middle centerpiece: Precision Chronograph 24-Hour Dial
                                if (isUsageAllowed) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 18.dp)
                                    ) {
                                        ModernChronoDial24h(
                                            intervals = mergedSessions,
                                            hasActiveSession = usageData.hasActiveSession,
                                            sessionCount = mergedSessions.size,
                                            totalMinutes = usageData.totalMinutes,
                                            nowMinutes = { currentTimeMinutes },
                                            accentColor = accentColor,
                                            secondaryColor = secondaryColor,
                                            drawProgress = { drawProgress.value }
                                        )
                                    }
                                }

                                // Bottom anchored Concentric Glass Control Dock
                                if (isUsageAllowed && isNotifAllowed) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(DockShape)
                                            .background(GlassFillBrush)
                                            .border(0.65.dp, GlassBorderBrush, DockShape)
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = "REMINDER INTERVAL",
                                            color = TextMuted,
                                            fontSize = 10.sp,
                                            letterSpacing = 1.6.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(start = 10.dp, top = 2.dp)
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            GlassPillInput(
                                                value = alertHoursInput,
                                                unit = "hr",
                                                maxDigits = 2,
                                                onValueChange = { alertHoursInput = it },
                                                accentColor = secondaryColor,
                                                modifier = Modifier.weight(1f)
                                            )
                                            GlassPillInput(
                                                value = alertMinutesInput,
                                                unit = "min",
                                                maxDigits = 3,
                                                onValueChange = { alertMinutesInput = it },
                                                accentColor = secondaryColor,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(50.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        Brush.horizontalGradient(
                                                            colors = listOf(buttonStart, buttonEnd)
                                                        )
                                                    )
                                                    .border(0.65.dp, ButtonSpecularBrush, CircleShape)
                                                    .clickable {
                                                        focusManager.clearFocus()
                                                        keyboardController?.hide()

                                                        val hours = alertHoursInput.toLongOrNull() ?: 0L
                                                        val mins = alertMinutesInput.toLongOrNull() ?: 0L
                                                        val interval = (hours * 60L + mins).coerceIn(1L, 99L * 60L + 59L)

                                                        savedIntervalMinutes = interval
                                                        alertHoursInput = (interval / 60L).toString()
                                                        alertMinutesInput = (interval % 60L).toString()

                                                        prefs.edit()
                                                            .putLong("interval_minutes", interval)
                                                            .putBoolean("is_tracking", true)
                                                            .apply()
                                                        isTracking = true

                                                        val serviceIntent = Intent(
                                                            this@MainActivity,
                                                            ScreenTimeService::class.java
                                                        ).putExtra("interval_minutes", interval)
                                                        try {
                                                            ContextCompat.startForegroundService(
                                                                this@MainActivity,
                                                                serviceIntent
                                                            )
                                                        } catch (_: Exception) {
                                                            // Service will retry on next foreground resume
                                                        }
                                                    }
                                            ) {
                                                Text(
                                                    text = if (isTracking) "Update" else "Start",
                                                    color = onButtonColor,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }

                                            AnimatedVisibility(
                                                visible = isTracking,
                                                enter = fadeIn(tween(200)) + expandHorizontally(tween(240)),
                                                exit = fadeOut(tween(150)) + shrinkHorizontally(tween(200))
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .height(50.dp)
                                                        .clip(CircleShape)
                                                        .background(GlassRecessedBrush)
                                                        .border(0.65.dp, GlassBorderBrush, CircleShape)
                                                        .clickable {
                                                            focusManager.clearFocus()
                                                            keyboardController?.hide()
                                                            stopService(
                                                                Intent(
                                                                    this@MainActivity,
                                                                    ScreenTimeService::class.java
                                                                )
                                                            )
                                                            prefs.edit().putBoolean("is_tracking", false).apply()
                                                            isTracking = false
                                                        }
                                                        .padding(horizontal = 24.dp)
                                                ) {
                                                    Text(
                                                        text = "Stop",
                                                        color = TextPrimary,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Translucent Bottom Sheet: History & Multi-color Theme Picker
                        if (showMenuSheet) {
                            ModalBottomSheet(
                                onDismissRequest = { showMenuSheet = false },
                                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                                shape = SheetShape,
                                containerColor = sheetColor,
                                contentColor = TextPrimary
                            ) {
                                AnimatedContent(
                                    targetState = sheetPage,
                                    transitionSpec = {
                                        val forward = targetState != MenuSheetPage.MENU
                                        (fadeIn(tween(200)) + slideInHorizontally(tween(220)) { w ->
                                            if (forward) w / 4 else -w / 4
                                        }) togetherWith
                                                (fadeOut(tween(160)) + slideOutHorizontally(tween(180)) { w ->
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
                                                Text(
                                                    text = "Menu",
                                                    color = TextPrimary,
                                                    fontSize = 20.sp,
                                                    fontWeight = FontWeight.Bold
                                                )

                                                GlassSheetRow(
                                                    title = "History",
                                                    subtitle = "${mergedSessions.size} sessions today",
                                                    trailing = {
                                                        Text(
                                                            text = "View",
                                                            color = secondaryColor,
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    },
                                                    onClick = { sheetPage = MenuSheetPage.HISTORY }
                                                )

                                                GlassSheetRow(
                                                    title = "Color Theme",
                                                    subtitle = "${preset.name} · ${preset.pairLabel}",
                                                    trailing = {
                                                        GradientSwatchPill(
                                                            colors = listOf(
                                                                preset.bgTopLeft,
                                                                preset.orbTopRight,
                                                                preset.bgMid,
                                                                preset.bgBottomRight
                                                            )
                                                        )
                                                    },
                                                    onClick = { sheetPage = MenuSheetPage.GRADIENTS }
                                                )
                                            }

                                            MenuSheetPage.HISTORY -> {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "History",
                                                        color = TextPrimary,
                                                        fontSize = 20.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Text(
                                                        text = "Back",
                                                        color = secondaryColor,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .clickable { sheetPage = MenuSheetPage.MENU }
                                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }

                                                if (mergedSessions.isEmpty()) {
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
                                                        mergedSessions.asReversed().forEach { session ->
                                                            val startMinRounded = session.startMinuteOfDay
                                                                .roundToInt()
                                                                .coerceIn(0, 1439)
                                                            val endMinRounded = session.endMinuteOfDay
                                                                .roundToInt()
                                                                .coerceIn(startMinRounded, 1439)
                                                            val durationMin = endMinRounded - startMinRounded
                                                            Row(
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .clip(SheetRowShape)
                                                                    .background(GlassFillBrush)
                                                                    .border(0.65.dp, GlassBorderBrush, SheetRowShape)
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
                                                                            .background(secondaryColor)
                                                                    )
                                                                    Text(
                                                                        text = "${formatMinuteOfDay(startMinRounded.toFloat())} – ${formatMinuteOfDay(endMinRounded.toFloat())}",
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

                                            MenuSheetPage.GRADIENTS -> {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "Color Theme",
                                                        color = TextPrimary,
                                                        fontSize = 20.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Text(
                                                        text = "Back",
                                                        color = secondaryColor,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .clickable { sheetPage = MenuSheetPage.MENU }
                                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }

                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(max = 420.dp)
                                                        .verticalScroll(rememberScrollState()),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    MeshPresets.forEachIndexed { index, theme ->
                                                        val isSelected = index == selectedAccentIndex
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clip(SheetRowShape)
                                                                .background(
                                                                    if (isSelected) GlassRecessedBrush else GlassFillBrush
                                                                )
                                                                .border(
                                                                    width = if (isSelected) 1.dp else 0.65.dp,
                                                                    brush = if (isSelected) {
                                                                        Brush.horizontalGradient(
                                                                            listOf(theme.buttonStart, theme.secondary)
                                                                        )
                                                                    } else {
                                                                        GlassBorderBrush
                                                                    },
                                                                    shape = SheetRowShape
                                                                )
                                                                .clickable {
                                                                    selectedAccentIndex = index
                                                                    prefs.edit().putInt("accent_index", index).apply()
                                                                }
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
                                                                    Text(
                                                                        text = theme.name,
                                                                        color = TextPrimary,
                                                                        fontSize = 14.sp,
                                                                        fontWeight = FontWeight.SemiBold
                                                                    )
                                                                    Text(
                                                                        text = theme.pairLabel,
                                                                        color = TextMuted,
                                                                        fontSize = 11.5.sp
                                                                    )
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
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshDashboardData()

        if (isTracking && isUsageAllowed && isNotifAllowed && !ScreenTimeService.isRunning) {
            val prefs = getSharedPreferences("notitime_prefs", Context.MODE_PRIVATE)
            val interval = prefs.getLong("interval_minutes", 60L).coerceIn(1L, 99L * 60L + 59L)
            val serviceIntent = Intent(this, ScreenTimeService::class.java)
                .putExtra("interval_minutes", interval)
            try {
                ContextCompat.startForegroundService(this, serviceIntent)
            } catch (_: Exception) {
                // Skip silently if system restricts background start during transition
            }
        }

        refreshHandler.removeCallbacks(liveClockTask)
        refreshHandler.postDelayed(liveClockTask, 1_000L)

        refreshHandler.removeCallbacks(liveRefreshTask)
        refreshHandler.postDelayed(liveRefreshTask, 5_000L)
    }

    override fun onPause() {
        refreshHandler.removeCallbacks(liveClockTask)
        refreshHandler.removeCallbacks(liveRefreshTask)
        super.onPause()
    }

    override fun onDestroy() {
        refreshHandler.removeCallbacksAndMessages(null)
        bgExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun openUsageAccessSettings() {
        try {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        } catch (_: Exception) {
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:$packageName")
                    )
                )
            } catch (_: Exception) {
                // No compatible settings screen available
            }
        }
    }

    private fun openBatterySettings() {
        val reqIntent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:$packageName")
        )
        try {
            startActivity(reqIntent)
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: Exception) {
                try {
                    startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:$packageName")
                        )
                    )
                } catch (_: Exception) {
                    // No compatible settings screen available
                }
            }
        }
    }

    private fun refreshDashboardData() {
        refreshClockLabels()

        val prefs = getSharedPreferences("notitime_prefs", Context.MODE_PRIVATE)
        val today = LocalDate.now().toString()
        lastCheckedDate = today
        val savedDate = prefs.getString("reminder_date", null)
        reminderCount = if (savedDate == today) prefs.getInt("reminder_count", 0) else 0

        val usageAllowed = hasUsageAccess(this)
        isUsageAllowed = usageAllowed
        if (!usageAllowed) {
            usageData = TodayUsageData(0L, emptyList(), false)
        } else if (!isRefreshingUsage && !bgExecutor.isShutdown) {
            isRefreshingUsage = true
            val appCtx = applicationContext
            try {
                bgExecutor.execute {
                    val fresh = try {
                        getTodayUsageData(appCtx)
                    } finally {
                        isRefreshingUsage = false
                    }
                    refreshHandler.post {
                        if (!isFinishing && !isDestroyed && isUsageAllowed) {
                            usageData = fresh
                        }
                    }
                }
            } catch (_: RejectedExecutionException) {
                isRefreshingUsage = false
            }
        }

        isNotifAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED

        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        isBatteryUnrestricted = powerManager?.isIgnoringBatteryOptimizations(packageName) ?: true
    }

    private fun refreshClockLabels() {
        val now = LocalTime.now()
        currentTimeMinutes = now.hour * 60f + now.minute + now.second / 60f
        greeting = when (now.hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..20 -> "Good evening"
            else -> "Good night"
        }
        todayLabel = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM")).uppercase()
    }
}

@Composable
private fun GradientSwatchPill(colors: List<Color>) {
    Box(
        modifier = Modifier
            .width(46.dp)
            .height(20.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(colors = colors))
            .border(0.6.dp, Color(0x50FFFFFF), CircleShape)
    )
}

@Composable
private fun StatPill(
    label: String,
    value: String,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        modifier = modifier
            .clip(CircleShape)
            .background(GlassFillBrush)
            .border(0.65.dp, GlassBorderBrush, CircleShape)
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
private fun ModernChronoDial24h(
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
                            val isCardinal = hour % 6 == 0
                            val rad = (90f + hour * 15f) * PI / 180.0
                            val pos = Offset(
                                x = center.x + (labelRadius * cos(rad)).toFloat(),
                                y = center.y + (labelRadius * sin(rad)).toFloat()
                            )
                            val layout = textMeasurer.measure(
                                label,
                                if (isCardinal) majorStyle else minorStyle
                            )
                            layout to Offset(
                                x = pos.x - layout.size.width / 2f,
                                y = pos.y - layout.size.height / 2f
                            )
                        }

                        onDrawBehind {
                            val currentNowMin = nowMinutes().coerceIn(0f, 1440f)

                            // Machined double bezel rings
                            drawCircle(
                                color = Color(0x34FFFFFF),
                                radius = outerBezelR,
                                center = center,
                                style = Stroke(width = 0.7.dp.toPx())
                            )
                            drawCircle(
                                color = Color(0x18FFFFFF),
                                radius = outerBezelR - 2.5.dp.toPx(),
                                center = center,
                                style = Stroke(width = 0.55.dp.toPx())
                            )

                            // Cardinal outer lume pips on the bezel (12, 6, 12, 6)
                            for (q in 0 until 4) {
                                val rad = (90f + q * 90f) * PI / 180.0
                                val pipPos = Offset(
                                    x = center.x + ((outerBezelR + 2.8.dp.toPx()) * cos(rad)).toFloat(),
                                    y = center.y + ((outerBezelR + 2.8.dp.toPx()) * sin(rad)).toFloat()
                                )
                                drawCircle(
                                    color = Color(0xC8FFFFFF),
                                    radius = 1.6.dp.toPx(),
                                    center = pipPos
                                )
                            }

                            // Clean translucent glass track
                            drawArc(
                                color = Color(0x18FFFFFF),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = trackWidth)
                            )

                            // Inner chamfer hairline framing track channel
                            drawCircle(
                                color = Color(0x2AFFFFFF),
                                radius = ringRadius - trackWidth / 2f - 0.8.dp.toPx(),
                                center = center,
                                style = Stroke(width = 0.55.dp.toPx())
                            )

                            // Flush luminous usage segments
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
                                            topLeft.x,
                                            topLeft.y,
                                            topLeft.x + arcSize.width,
                                            topLeft.y + arcSize.height,
                                            90f + startOffsetDeg,
                                            sweep,
                                            false,
                                            glowPaint
                                        )
                                        drawArc(
                                            brush = arcBrush,
                                            startAngle = 90f + startOffsetDeg,
                                            sweepAngle = sweep,
                                            useCenter = false,
                                            topLeft = topLeft,
                                            size = arcSize,
                                            style = Stroke(width = trackWidth, cap = StrokeCap.Butt)
                                        )
                                    }
                                }
                            }

                            // Clean "now" marker straddling the outer usage track
                            val nowRad = (90f + (currentNowMin / 1440f) * 360f) * PI / 180.0
                            val trackInnerEdge = ringRadius - trackWidth / 2f - 2.dp.toPx()
                            val trackOuterEdge = ringRadius + trackWidth / 2f + 2.dp.toPx()
                            val nowInner = Offset(
                                x = center.x + (trackInnerEdge * cos(nowRad)).toFloat(),
                                y = center.y + (trackInnerEdge * sin(nowRad)).toFloat()
                            )
                            val nowOuter = Offset(
                                x = center.x + (trackOuterEdge * cos(nowRad)).toFloat(),
                                y = center.y + (trackOuterEdge * sin(nowRad)).toFloat()
                            )
                            drawLine(
                                color = Color(0x66000000),
                                start = nowInner,
                                end = nowOuter,
                                strokeWidth = 3.8.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = TextPrimary,
                                start = nowInner,
                                end = nowOuter,
                                strokeWidth = 1.8.dp.toPx(),
                                cap = StrokeCap.Round
                            )

                            // Precision chronograph indices (double batons at cardinals)
                            for (i in 0 until 96) {
                                val rad = (90f + (i / 96f) * 360f) * PI / 180.0
                                val isCardinal = i % 24 == 0
                                val isQuarter = i % 12 == 0
                                val isHour = i % 4 == 0

                                if (isCardinal) {
                                    val batonLen = 12.dp.toPx()
                                    val perpAngle = rad + PI / 2.0
                                    val halfGap = 1.8.dp.toPx()
                                    for (side in listOf(-1f, 1f)) {
                                        val offsetX = (cos(perpAngle) * halfGap * side).toFloat()
                                        val offsetY = (sin(perpAngle) * halfGap * side).toFloat()
                                        val start = Offset(
                                            x = center.x + (tickOuter * cos(rad)).toFloat() + offsetX,
                                            y = center.y + (tickOuter * sin(rad)).toFloat() + offsetY
                                        )
                                        val end = Offset(
                                            x = center.x + ((tickOuter - batonLen) * cos(rad)).toFloat() + offsetX,
                                            y = center.y + ((tickOuter - batonLen) * sin(rad)).toFloat() + offsetY
                                        )
                                        drawLine(
                                            color = TextPrimary,
                                            start = start,
                                            end = end,
                                            strokeWidth = 1.3.dp.toPx(),
                                            cap = StrokeCap.Round
                                        )
                                    }
                                } else {
                                    val tickLen = when {
                                        isQuarter -> 8.5.dp.toPx()
                                        isHour -> 5.5.dp.toPx()
                                        else -> 2.8.dp.toPx()
                                    }
                                    val start = Offset(
                                        x = center.x + (tickOuter * cos(rad)).toFloat(),
                                        y = center.y + (tickOuter * sin(rad)).toFloat()
                                    )
                                    val end = Offset(
                                        x = center.x + ((tickOuter - tickLen) * cos(rad)).toFloat(),
                                        y = center.y + ((tickOuter - tickLen) * sin(rad)).toFloat()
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

                            // Ultra-fine open framing ring
                            drawCircle(
                                color = Color(0x16FFFFFF),
                                radius = labelRadius - 14.dp.toPx(),
                                center = center,
                                style = Stroke(width = 0.55.dp.toPx())
                            )

                            // Cached 1–12 numerals
                            hourLabels.forEach { (layout, topLeftPos) ->
                                drawText(textLayoutResult = layout, topLeft = topLeftPos)
                            }
                        }
                    }
            )

            // Simple open center readout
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

@Composable
private fun GlassPillInput(
    value: String,
    unit: String,
    maxDigits: Int = 2,
    onValueChange: (String) -> Unit,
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
            .height(50.dp)
            .clip(CircleShape)
            .background(GlassRecessedBrush)
            .border(0.65.dp, GlassBorderBrush, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) { focusRequester.requestFocus() }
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
                fontWeight = FontWeight.SemiBold
            ),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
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
            .border(0.65.dp, GlassBorderBrush, SheetRowShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 15.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = TextMuted,
                fontSize = 12.sp
            )
        }
        trailing()
    }
}

@Composable
private fun GlassPermissionBanner(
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
            .clip(BannerShape)
            .background(GlassFillBrush)
            .border(0.65.dp, GlassBorderBrush, BannerShape)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = description,
                color = TextMuted,
                fontSize = 12.sp
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(buttonStart, buttonEnd)))
                .border(0.65.dp, ButtonSpecularBrush, CircleShape)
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

private fun mergeCloseIntervals(raw: List<UsageInterval>): List<UsageInterval> {
    if (raw.isEmpty()) return emptyList()
    val sorted = raw.sortedBy { it.startMinuteOfDay }
    val merged = mutableListOf(sorted.first())
    for (i in 1 until sorted.size) {
        val current = sorted[i]
        val last = merged.last()
        if (current.startMinuteOfDay - last.endMinuteOfDay <= 0.05f) {
            merged[merged.lastIndex] = last.copy(
                endMinuteOfDay = maxOf(last.endMinuteOfDay, current.endMinuteOfDay)
            )
        } else {
            merged.add(current)
        }
    }
    return merged
}

private fun formatMinuteOfDay(minuteOfDay: Float): String {
    val totalMin = minuteOfDay.roundToInt().coerceIn(0, 1439)
    val hour24 = totalMin / 60
    val min = totalMin % 60
    val period = if (hour24 < 12) "AM" else "PM"
    val hour12 = when {
        hour24 == 0 -> 12
        hour24 > 12 -> hour24 - 12
        else -> hour24
    }
    return "$hour12:${min.toString().padStart(2, '0')} $period"
}