package com.example.notitime

import android.Manifest
import android.content.Context
import android.content.Intent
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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.notitime.ui.theme.NotiTimeTheme
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

private val DateHeaderFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM")

class MainActivity : ComponentActivity() {

    private val prefs by lazy { getSharedPreferences(NotiTimePrefs.NAME, Context.MODE_PRIVATE) }

    private var isUsageAllowed by mutableStateOf(false)
    private var isNotifAllowed by mutableStateOf(false)
    private var isBatteryUnrestricted by mutableStateOf(true)
    private var usageData by mutableStateOf(TodayUsageData(0L, emptyList(), false))
    private var alertHoursInput by mutableStateOf("1")
    private var alertMinutesInput by mutableStateOf("0")
    private var savedIntervalMinutes by mutableLongStateOf(NotiTimePrefs.DEFAULT_INTERVAL_MINUTES)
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val savedTotal = NotiTimePrefs.clampInterval(
            prefs.getLong(NotiTimePrefs.KEY_INTERVAL_MINUTES, NotiTimePrefs.DEFAULT_INTERVAL_MINUTES)
        )
        savedIntervalMinutes = savedTotal
        alertHoursInput = (savedTotal / 60L).toString()
        alertMinutesInput = (savedTotal % 60L).toString()
        isTracking = prefs.getBoolean(NotiTimePrefs.KEY_IS_TRACKING, false)
        selectedAccentIndex = prefs.getInt(NotiTimePrefs.KEY_ACCENT_INDEX, 0).coerceIn(0, MeshPresets.lastIndex)
        refreshClockLabels()

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            val focusManager = LocalFocusManager.current
            val keyboardController = LocalSoftwareKeyboardController.current
            val colors = rememberAnimatedTheme(MeshPresets[selectedAccentIndex])

            var showMenuSheet by remember { mutableStateOf(false) }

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
                if (mergedSessions.isEmpty() || usageData.totalMinutes <= 0L) 0L
                else usageData.totalMinutes / mergedSessions.size
            }

            val drawProgress = remember { Animatable(0f) }
            var hasAnimatedDial by remember { mutableStateOf(false) }
            LaunchedEffect(mergedSessions.isNotEmpty()) {
                if (mergedSessions.isNotEmpty() && !hasAnimatedDial) {
                    drawProgress.animateTo(1f, tween(850, easing = FastOutSlowInEasing))
                    hasAnimatedDial = true
                }
            }

            NotiTimeTheme {
                MeshBackground(colors = colors) {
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
                                // Header + Permission Banners + 2x2 Stats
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
                                                .clickable { showMenuSheet = true }
                                        ) {
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                                horizontalAlignment = Alignment.End
                                            ) {
                                                Box(Modifier.width(17.dp).height(1.8.dp).clip(CircleShape).background(TextPrimary))
                                                Box(Modifier.width(11.dp).height(1.8.dp).clip(CircleShape).background(TextPrimary))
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
                                                    buttonStart = colors.buttonStart,
                                                    buttonEnd = colors.buttonEnd,
                                                    onButtonColor = colors.onButton,
                                                    onClick = ::openUsageAccessSettings
                                                )
                                            }
                                            if (!isNotifAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                GlassPermissionBanner(
                                                    title = "Notifications",
                                                    description = "Needed for the persistent bar and alerts.",
                                                    buttonText = "Allow",
                                                    buttonStart = colors.buttonStart,
                                                    buttonEnd = colors.buttonEnd,
                                                    onButtonColor = colors.onButton,
                                                    onClick = { askNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
                                                )
                                            }
                                            if (!isBatteryUnrestricted) {
                                                GlassPermissionBanner(
                                                    title = "Background Battery",
                                                    description = "Set to Unrestricted so One UI doesn't kill tracking.",
                                                    buttonText = "Allow",
                                                    buttonStart = colors.buttonStart,
                                                    buttonEnd = colors.buttonEnd,
                                                    onButtonColor = colors.onButton,
                                                    onClick = ::openBatterySettings
                                                )
                                            }
                                        }
                                    }

                                    if (isUsageAllowed) {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                                                StatPill(
                                                    label = "Total Time",
                                                    value = formatDurationApp(usageData.totalMinutes),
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
                                                    value = "$reminderCount ${if (reminderCount == 1) "time" else "times"}",
                                                    dotColor = colors.secondary,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }

                                // 24-Hour Dial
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
                                            accentColor = colors.accent,
                                            secondaryColor = colors.secondary,
                                            drawProgress = { drawProgress.value }
                                        )
                                    }
                                }

                                // Interval Controls Dock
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
                                                accentColor = colors.secondary,
                                                modifier = Modifier.weight(1f)
                                            )
                                            GlassPillInput(
                                                value = alertMinutesInput,
                                                unit = "min",
                                                maxDigits = 3,
                                                onValueChange = { alertMinutesInput = it },
                                                accentColor = colors.secondary,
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
                                                    .background(Brush.horizontalGradient(listOf(colors.buttonStart, colors.buttonEnd)))
                                                    .border(0.65.dp, ButtonSpecularBrush, CircleShape)
                                                    .clickable {
                                                        focusManager.clearFocus()
                                                        keyboardController?.hide()

                                                        val hours = alertHoursInput.toLongOrNull() ?: 0L
                                                        val mins = alertMinutesInput.toLongOrNull() ?: 0L
                                                        val interval = NotiTimePrefs.clampInterval(hours * 60L + mins)

                                                        savedIntervalMinutes = interval
                                                        alertHoursInput = (interval / 60L).toString()
                                                        alertMinutesInput = (interval % 60L).toString()

                                                        prefs.edit()
                                                            .putLong(NotiTimePrefs.KEY_INTERVAL_MINUTES, interval)
                                                            .putBoolean(NotiTimePrefs.KEY_IS_TRACKING, true)
                                                            .apply()
                                                        isTracking = true
                                                        startTrackingService(interval)
                                                    }
                                            ) {
                                                Text(
                                                    text = if (isTracking) "Update" else "Start",
                                                    color = colors.onButton,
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
                                                            stopService(Intent(this@MainActivity, ScreenTimeService::class.java))
                                                            prefs.edit().putBoolean(NotiTimePrefs.KEY_IS_TRACKING, false).apply()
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

                        if (showMenuSheet) {
                            NotiTimeMenuSheet(
                                sessions = mergedSessions,
                                selectedPresetIndex = selectedAccentIndex,
                                colors = colors,
                                onSelectTheme = { index ->
                                    selectedAccentIndex = index
                                    prefs.edit().putInt(NotiTimePrefs.KEY_ACCENT_INDEX, index).apply()
                                },
                                onDismiss = { showMenuSheet = false }
                            )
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
            val interval = NotiTimePrefs.clampInterval(
                prefs.getLong(NotiTimePrefs.KEY_INTERVAL_MINUTES, NotiTimePrefs.DEFAULT_INTERVAL_MINUTES)
            )
            startTrackingService(interval)
        }

        refreshHandler.removeCallbacks(liveClockTask)
        refreshHandler.postDelayed(liveClockTask, 1_000L)

        refreshHandler.removeCallbacks(liveRefreshTask)
        refreshHandler.postDelayed(liveRefreshTask, 5_000L)
    }

    override fun onPause() {
        refreshHandler.removeCallbacks(liveClockTask)
        refreshHandler.removeCallbacks(liveRefreshTask)
        if (usageData.hasActiveSession) {
            usageData = usageData.copy(hasActiveSession = false)
        }
        super.onPause()
    }

    override fun onDestroy() {
        refreshHandler.removeCallbacksAndMessages(null)
        bgExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun startTrackingService(intervalMinutes: Long) {
        val intent = Intent(this, ScreenTimeService::class.java)
            .putExtra(NotiTimePrefs.KEY_INTERVAL_MINUTES, intervalMinutes)
        try {
            ContextCompat.startForegroundService(this, intent)
        } catch (_: Exception) {
            // Will retry on next foreground resume
        }
    }

    private fun openUsageAccessSettings() {
        tryStartActivity(
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        )
    }

    private fun openBatterySettings() {
        tryStartActivity(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")),
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        )
    }

    private fun tryStartActivity(vararg intents: Intent) {
        for (intent in intents) {
            try {
                startActivity(intent)
                return
            } catch (_: Exception) {
                // Try next fallback
            }
        }
    }

    private fun refreshDashboardData() {
        refreshClockLabels()

        val today = LocalDate.now().toString()
        lastCheckedDate = today
        val savedDate = prefs.getString(NotiTimePrefs.KEY_REMINDER_DATE, null)
        reminderCount = if (savedDate == today) prefs.getInt(NotiTimePrefs.KEY_REMINDER_COUNT, 0) else 0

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

        isNotifAllowed = hasNotificationPermission(this)
        isBatteryUnrestricted = getSystemService(PowerManager::class.java)
            ?.isIgnoringBatteryOptimizations(packageName) ?: true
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
        todayLabel = LocalDate.now().format(DateHeaderFormatter).uppercase()
    }
}