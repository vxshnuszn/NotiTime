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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.notitime.ui.theme.NotiTimeTheme
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import kotlin.math.roundToInt

private val DateHeaderFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM")

class MainActivity : ComponentActivity() {

    private val prefs by lazy { getSharedPreferences(NotiTimePrefs.NAME, Context.MODE_PRIVATE) }

    private var isOnboardingDone by mutableStateOf(true)
    private var isUsageAllowed by mutableStateOf(false)
    private var isNotifAllowed by mutableStateOf(false)
    private var isBatteryUnrestricted by mutableStateOf(true)
    private var usageData by mutableStateOf(TodayUsageData(0L, emptyList(), false))
    private var alertHoursInput by mutableStateOf("1")
    private var alertMinutesInput by mutableStateOf("0")
    private var savedIntervalMinutes by mutableLongStateOf(NotiTimePrefs.DEFAULT_INTERVAL_MINUTES)
    private var targetHoursInput by mutableStateOf("3")
    private var targetMinutesInput by mutableStateOf("0")
    private var savedTargetMinutes by mutableLongStateOf(NotiTimePrefs.DEFAULT_DAILY_TARGET_MINUTES)
    private var isTracking by mutableStateOf(false)
    private var isTargetEnabled by mutableStateOf(false)
    private var reminderCount by mutableIntStateOf(0)
    private var todayReminderTimes by mutableStateOf<List<Float>>(emptyList())
    private var selectedAccentIndex by mutableIntStateOf(0)
    private var selectedFaceIndex by mutableIntStateOf(0)
    private var greeting by mutableStateOf("")
    private var todayLabel by mutableStateOf("")
    private var currentTimeMinutes by mutableFloatStateOf(0f)
    private var lastCheckedDate by mutableStateOf(LocalDate.now().toString())

    private var savedPastDates by mutableStateOf<List<LocalDate>>(emptyList())
    private var pastRecordsByDate by mutableStateOf(emptyMap<LocalDate, DailyRecord>())
    private var viewingPastDate by mutableStateOf<LocalDate?>(null)
    private var pastDayRecord by mutableStateOf<DailyRecord?>(null)
    private var isLoadingPastDay by mutableStateOf(false)

    @Volatile
    private var lastBackfilledDate: LocalDate? = null

    @Volatile
    private var lastPastRecordsDate: LocalDate? = null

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
        if (granted) refreshDashboardData()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val alreadyDone = prefs.getBoolean(NotiTimePrefs.KEY_ONBOARDING_DONE, false)
        val alreadySeen = prefs.getBoolean(KEY_ONBOARDING_SEEN, false)
        val wasOnboardingActive = savedInstanceState?.getBoolean(STATE_ONBOARDING_ACTIVE, false) ?: false

        isOnboardingDone = when {
            alreadyDone -> true
            wasOnboardingActive -> false
            alreadySeen -> {
                prefs.edit().putBoolean(NotiTimePrefs.KEY_ONBOARDING_DONE, true).commit()
                true
            }
            else -> {
                prefs.edit().putBoolean(KEY_ONBOARDING_SEEN, true).commit()
                false
            }
        }

        val savedTotal = NotiTimePrefs.clampInterval(
            prefs.getLong(NotiTimePrefs.KEY_INTERVAL_MINUTES, NotiTimePrefs.DEFAULT_INTERVAL_MINUTES)
        )
        savedIntervalMinutes = savedTotal
        alertHoursInput = (savedTotal / 60L).toString()
        alertMinutesInput = (savedTotal % 60L).toString()

        val savedTarget = NotiTimePrefs.clampTarget(
            prefs.getLong(
                NotiTimePrefs.KEY_DAILY_TARGET_MINUTES,
                NotiTimePrefs.DEFAULT_DAILY_TARGET_MINUTES
            )
        )
        savedTargetMinutes = savedTarget
        targetHoursInput = (savedTarget / 60L).toString()
        targetMinutesInput = (savedTarget % 60L).toString()

        isTracking = prefs.getBoolean(NotiTimePrefs.KEY_IS_TRACKING, false)
        isTargetEnabled = prefs.getBoolean(NotiTimePrefs.KEY_IS_TARGET_ENABLED, false)

        val defaultAccentIndex = MeshPresets.indexOfFirst {
            it.name.equals("Oceanic Bliss", ignoreCase = true)
        }.takeIf { it >= 0 } ?: 0
        val defaultFaceIndex = DialStyleOptions.indexOfFirst {
            it.name.equals("Hour Matrix", ignoreCase = true)
        }.takeIf { it >= 0 } ?: 0

        selectedAccentIndex = prefs.getInt(NotiTimePrefs.KEY_ACCENT_INDEX, defaultAccentIndex)
            .coerceIn(0, MeshPresets.lastIndex)
        selectedFaceIndex = prefs.getInt("watch_face_index", defaultFaceIndex)
            .coerceIn(0, DialStyleOptions.lastIndex)
        refreshClockLabels()

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            val focusManager = LocalFocusManager.current
            val keyboardController = LocalSoftwareKeyboardController.current
            val colors = rememberAnimatedTheme(MeshPresets[selectedAccentIndex.coerceIn(0, MeshPresets.lastIndex)])
            val isKeyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0

            var selectedTab by rememberSaveable { mutableStateOf(AppTab.HOME) }
            var insightsSection by rememberSaveable { mutableIntStateOf(0) } // 0 = Today, 1 = Trends

            LaunchedEffect(alertHoursInput, alertMinutesInput) {
                val hours = alertHoursInput.toLongOrNull() ?: 0L
                val mins = alertMinutesInput.toLongOrNull() ?: 0L
                val rawTotal = hours * 60L + mins
                if (rawTotal <= 0L) return@LaunchedEffect
                val clamped = NotiTimePrefs.clampInterval(rawTotal)
                if (clamped == savedIntervalMinutes) return@LaunchedEffect
                delay(900L)
                savedIntervalMinutes = clamped
                prefs.edit().putLong(NotiTimePrefs.KEY_INTERVAL_MINUTES, clamped).apply()
                if (isTracking && isOnboardingDone) startTrackingService(clamped)
            }

            LaunchedEffect(targetHoursInput, targetMinutesInput) {
                val hours = targetHoursInput.toLongOrNull() ?: 0L
                val mins = targetMinutesInput.toLongOrNull() ?: 0L
                val rawTotal = hours * 60L + mins
                if (rawTotal <= 0L) return@LaunchedEffect
                val clamped = NotiTimePrefs.clampTarget(rawTotal)
                if (clamped == savedTargetMinutes) return@LaunchedEffect
                delay(900L)
                savedTargetMinutes = clamped
                prefs.edit().putLong(NotiTimePrefs.KEY_DAILY_TARGET_MINUTES, clamped).apply()
                if (isTargetEnabled && isOnboardingDone) persistTodayTarget(clamped)
            }

            NotiTimeTheme {
                if (!isOnboardingDone) {
                    OnboardingSlideshow(
                        alertHoursInput = alertHoursInput,
                        alertMinutesInput = alertMinutesInput,
                        selectedIntervalMinutes = savedIntervalMinutes,
                        onAlertHoursChange = { alertHoursInput = it },
                        onAlertMinutesChange = { alertMinutesInput = it },
                        onSelectAlertPreset = ::selectAlertPreset,
                        targetHoursInput = targetHoursInput,
                        targetMinutesInput = targetMinutesInput,
                        selectedTargetMinutes = savedTargetMinutes,
                        onTargetHoursChange = { targetHoursInput = it },
                        onTargetMinutesChange = { targetMinutesInput = it },
                        onSelectTargetPreset = ::selectTargetPreset,
                        selectedFaceIndex = selectedFaceIndex,
                        onSelectFace = { index ->
                            selectedFaceIndex = index
                            prefs.edit().putInt("watch_face_index", index).apply()
                        },
                        selectedPresetIndex = selectedAccentIndex,
                        onSelectTheme = { index ->
                            selectedAccentIndex = index
                            prefs.edit().putInt(NotiTimePrefs.KEY_ACCENT_INDEX, index).apply()
                        },
                        isUsageAllowed = isUsageAllowed,
                        isNotifAllowed = isNotifAllowed,
                        isBatteryUnrestricted = isBatteryUnrestricted,
                        onRequestUsageAccess = ::openUsageAccessSettings,
                        onRequestNotifPermission = {
                            askNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        },
                        onRequestBatteryUnrestricted = ::openBatterySettings,
                        colors = colors,
                        onFinish = ::completeOnboarding
                    )
                    return@NotiTimeTheme
                }

                val todayDate = remember(lastCheckedDate) { LocalDate.parse(lastCheckedDate) }
                val allRecordsByDate = remember(
                    pastRecordsByDate,
                    todayDate,
                    usageData.totalMinutes,
                    usageData.intervals,
                    reminderCount,
                    todayReminderTimes,
                    isTargetEnabled,
                    savedTargetMinutes
                ) {
                    val map = HashMap<LocalDate, DailyRecord>(pastRecordsByDate.size + 1)
                    map.putAll(pastRecordsByDate)
                    if (usageData.totalMinutes > 0L || usageData.intervals.isNotEmpty() || reminderCount > 0) {
                        map[todayDate] = DailyRecord(
                            date = todayDate,
                            totalMinutes = usageData.totalMinutes,
                            reminderCount = reminderCount,
                            intervals = usageData.intervals,
                            reminderTimes = todayReminderTimes,
                            targetMinutes = if (isTargetEnabled) savedTargetMinutes else 0L
                        )
                    }
                    map
                }

                val mergedSessions = remember(usageData.intervals) {
                    mergeCloseIntervals(usageData.intervals)
                }
                val insights = remember(usageData.intervals) {
                    computePickupInsights(usageData.intervals)
                }
                val evalMinute = (currentTimeMinutes * 2f).roundToInt() / 2f
                val responseStats = remember(
                    todayReminderTimes,
                    usageData.intervals,
                    evalMinute,
                    usageData.hasActiveSession
                ) {
                    computeReminderResponseStats(
                        reminderTimes = todayReminderTimes,
                        rawIntervals = usageData.intervals,
                        nowMinuteOfDay = evalMinute,
                        hasActiveSession = usageData.hasActiveSession
                    )
                }
                val longestSessionMin = remember(mergedSessions, usageData.totalMinutes) {
                    val maxFromSessions = mergedSessions.maxOfOrNull {
                        (it.endMinuteOfDay - it.startMinuteOfDay).toInt().coerceAtLeast(0)
                    } ?: 0
                    maxFromSessions.coerceIn(0, usageData.totalMinutes.toInt().coerceAtLeast(0))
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

                val drawProgress = remember { Animatable(0f) }
                var hasAnimatedDial by remember { mutableStateOf(false) }
                LaunchedEffect(mergedSessions.isNotEmpty()) {
                    if (mergedSessions.isNotEmpty() && !hasAnimatedDial) {
                        drawProgress.animateTo(1f, tween(850, easing = FastOutSlowInEasing))
                        hasAnimatedDial = true
                    }
                }

                val needsNotifBanner = !isNotifAllowed &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        (isTracking || isTargetEnabled)
                val needsBatteryBanner = !isBatteryUnrestricted && isTracking

                MeshBackground(colors = colors) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                            label = "tabTransition",
                            modifier = Modifier.fillMaxSize()
                        ) { tab ->
                            when (tab) {
                                AppTab.HOME -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .statusBarsPadding()
                                            .verticalScroll(rememberScrollState())
                                            .padding(horizontal = 16.dp)
                                            .navigationBarsPadding()
                                            .padding(top = 14.dp, bottom = 104.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = "TODAY · $todayLabel",
                                                color = TextMuted,
                                                fontSize = 11.sp,
                                                letterSpacing = 1.4.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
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
                                                        "Reminders active · every ${formatDurationApp(savedIntervalMinutes)}"
                                                    isTracking ->
                                                        "Reminders paused · permission required"
                                                    else ->
                                                        "Live dashboard · reminders off"
                                                },
                                                color = TextMuted,
                                                fontSize = 13.sp
                                            )
                                        }

                                        if (!isUsageAllowed || needsNotifBanner || needsBatteryBanner) {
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
                                                if (needsNotifBanner) {
                                                    GlassPermissionBanner(
                                                        title = "Notifications",
                                                        description = "Needed for the persistent bar, alerts & milestones.",
                                                        buttonText = "Allow",
                                                        buttonStart = colors.buttonStart,
                                                        buttonEnd = colors.buttonEnd,
                                                        onButtonColor = colors.onButton,
                                                        onClick = { askNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
                                                    )
                                                }
                                                if (needsBatteryBanner) {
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
                                                ElapsedDayRow(
                                                    totalMinutes = usageData.totalMinutes,
                                                    elapsedMinutes = currentTimeMinutes,
                                                    colors = colors
                                                )
                                            }

                                            ModernChronoDial24h(
                                                intervals = mergedSessions,
                                                hasActiveSession = usageData.hasActiveSession,
                                                sessionCount = mergedSessions.size,
                                                totalMinutes = usageData.totalMinutes,
                                                nowMinutes = { currentTimeMinutes },
                                                accentColor = colors.accent,
                                                secondaryColor = colors.secondary,
                                                drawProgress = { drawProgress.value },
                                                styleIndex = selectedFaceIndex
                                            )

                                            ReminderResponseCard(
                                                stats = responseStats,
                                                totalReminders = reminderCount,
                                                accentColor = colors.accent,
                                                secondaryColor = colors.secondary,
                                                isRemindersEnabled = isTracking
                                            )
                                        }
                                    }
                                }

                                AppTab.INSIGHTS -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .statusBarsPadding()
                                            .verticalScroll(rememberScrollState())
                                            .padding(horizontal = 16.dp)
                                            .navigationBarsPadding()
                                            .padding(top = 14.dp, bottom = 104.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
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
                                                text = "Insights",
                                                color = TextPrimary,
                                                fontSize = 31.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = (-0.5).sp
                                            )
                                            Text(
                                                text = when {
                                                    insightsSection == 0 ->
                                                        "${insights.totalPickups} ${if (insights.totalPickups == 1) "pickup" else "pickups"} today"
                                                    isTargetEnabled ->
                                                        "Daily target · ${formatDurationApp(savedTargetMinutes)}"
                                                    else ->
                                                        "Streaks & weekly trends"
                                                },
                                                color = TextMuted,
                                                fontSize = 13.sp
                                            )
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .liquidGlass(CircleShape)
                                                .padding(4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            listOf("Today", "Trends").forEachIndexed { idx, label ->
                                                val isSelected = insightsSection == idx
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
                                                        ) { insightsSection = idx }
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

                                        if (insightsSection == 0) {
                                            if (!isUsageAllowed) {
                                                GlassPermissionBanner(
                                                    title = "Usage Access",
                                                    description = "Grant access to view pickups and session insights.",
                                                    buttonText = "Grant",
                                                    buttonStart = colors.buttonStart,
                                                    buttonEnd = colors.buttonEnd,
                                                    onButtonColor = colors.onButton,
                                                    onClick = ::openUsageAccessSettings
                                                )
                                            } else {
                                                InsightsTabContent(
                                                    insights = insights,
                                                    accentColor = colors.accent,
                                                    secondaryColor = colors.secondary
                                                )
                                            }
                                        } else {
                                            TrendsTabContent(
                                                recordsByDate = allRecordsByDate,
                                                today = todayDate,
                                                isTargetEnabled = isTargetEnabled,
                                                targetMinutes = savedTargetMinutes,
                                                accentColor = colors.accent,
                                                secondaryColor = colors.secondary,
                                                onSelectPastDate = ::openPastDate,
                                                onOpenSettings = { selectedTab = AppTab.SETTINGS }
                                            )
                                        }
                                    }
                                }

                                AppTab.HISTORY -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .statusBarsPadding()
                                            .padding(horizontal = 16.dp)
                                            .padding(top = 14.dp)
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
                                                text = "History",
                                                color = TextPrimary,
                                                fontSize = 31.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = (-0.5).sp
                                            )
                                            Text(
                                                text = "${mergedSessions.size} ${if (mergedSessions.size == 1) "session" else "sessions"} recorded",
                                                color = TextMuted,
                                                fontSize = 13.sp
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(14.dp))

                                        if (!isUsageAllowed) {
                                            GlassPermissionBanner(
                                                title = "Usage Access",
                                                description = "Grant access to see today's session history.",
                                                buttonText = "Grant",
                                                buttonStart = colors.buttonStart,
                                                buttonEnd = colors.buttonEnd,
                                                onButtonColor = colors.onButton,
                                                onClick = ::openUsageAccessSettings
                                            )
                                        } else {
                                            HistoryTabContent(
                                                intervals = usageData.intervals,
                                                accentColor = colors.accent,
                                                modifier = Modifier
                                                    .weight(1f, fill = false)
                                                    .navigationBarsPadding()
                                                    .padding(bottom = 98.dp)
                                            )
                                        }
                                    }
                                }

                                AppTab.SETTINGS -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .statusBarsPadding()
                                            .verticalScroll(rememberScrollState())
                                            .padding(horizontal = 16.dp)
                                            .navigationBarsPadding()
                                            .padding(top = 14.dp, bottom = 104.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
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
                                                text = "Settings",
                                                color = TextPrimary,
                                                fontSize = 31.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = (-0.5).sp
                                            )
                                            Text(
                                                text = "Reminders, target, styles, history & permissions",
                                                color = TextMuted,
                                                fontSize = 13.sp
                                            )
                                        }

                                        SettingsTabContent(
                                            isTracking = isTracking,
                                            onToggleTracking = ::setTrackingEnabled,
                                            alertHoursInput = alertHoursInput,
                                            alertMinutesInput = alertMinutesInput,
                                            savedIntervalMinutes = savedIntervalMinutes,
                                            onAlertHoursChange = { alertHoursInput = it },
                                            onAlertMinutesChange = { alertMinutesInput = it },
                                            onAlertDone = {
                                                val interval = applyAndNormalizeInterval()
                                                if (isTracking) startTrackingService(interval)
                                            },
                                            onSelectAlertPreset = ::selectAlertPreset,
                                            isTargetEnabled = isTargetEnabled,
                                            onToggleTarget = ::updateTargetEnabled,
                                            targetHoursInput = targetHoursInput,
                                            targetMinutesInput = targetMinutesInput,
                                            savedTargetMinutes = savedTargetMinutes,
                                            onTargetHoursChange = { targetHoursInput = it },
                                            onTargetMinutesChange = { targetMinutesInput = it },
                                            onTargetDone = { applyAndNormalizeTarget() },
                                            onSelectTargetPreset = ::selectTargetPreset,
                                            selectedFaceIndex = selectedFaceIndex,
                                            onSelectFace = { index ->
                                                selectedFaceIndex = index
                                                prefs.edit().putInt("watch_face_index", index).apply()
                                            },
                                            selectedPresetIndex = selectedAccentIndex,
                                            onSelectTheme = { index ->
                                                selectedAccentIndex = index
                                                prefs.edit().putInt(NotiTimePrefs.KEY_ACCENT_INDEX, index).apply()
                                            },
                                            savedPastDates = savedPastDates,
                                            onSelectPastDate = ::openPastDate,
                                            colors = colors,
                                            isUsageAllowed = isUsageAllowed,
                                            isNotifAllowed = isNotifAllowed,
                                            isBatteryUnrestricted = isBatteryUnrestricted,
                                            onRequestUsageAccess = ::openUsageAccessSettings,
                                            onRequestNotifPermission = {
                                                askNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            },
                                            onRequestBatteryUnrestricted = ::openBatterySettings
                                        )
                                    }
                                }
                            }
                        }

                        if (!isKeyboardOpen) {
                            FloatingBottomTabBar(
                                selectedTab = selectedTab,
                                onSelectTab = { tab ->
                                    if (tab != AppTab.SETTINGS) {
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                    }
                                    if (tab != AppTab.SETTINGS && tab != AppTab.INSIGHTS) {
                                        clearPastDayView()
                                    }
                                    selectedTab = tab
                                },
                                accentColor = colors.accent,
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }

                        val activePastDate = viewingPastDate
                        if (activePastDate != null) {
                            PastDayHistoryDialog(
                                date = activePastDate,
                                record = pastDayRecord,
                                isLoading = isLoadingPastDay,
                                hasUsageAccess = isUsageAllowed,
                                colors = colors,
                                onDismiss = ::clearPastDayView
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_ONBOARDING_ACTIVE, !isOnboardingDone)
        super.onSaveInstanceState(outState)
    }

    private fun completeOnboarding(enableReminders: Boolean, enableTarget: Boolean) {
        val interval = applyAndNormalizeInterval()
        val target = applyAndNormalizeTarget()

        prefs.edit()
            .putBoolean(NotiTimePrefs.KEY_ONBOARDING_DONE, true)
            .putBoolean(KEY_ONBOARDING_SEEN, true)
            .putBoolean(NotiTimePrefs.KEY_IS_TRACKING, enableReminders)
            .putBoolean(NotiTimePrefs.KEY_IS_TARGET_ENABLED, enableTarget)
            .putLong(NotiTimePrefs.KEY_INTERVAL_MINUTES, interval)
            .putLong(NotiTimePrefs.KEY_DAILY_TARGET_MINUTES, target)
            .commit()

        isTracking = enableReminders
        isTargetEnabled = enableTarget
        isOnboardingDone = true

        if (enableTarget) {
            persistTodayTarget(target)
        }
        if (enableReminders && isUsageAllowed && isNotifAllowed) {
            startTrackingService(interval)
        }
    }

    private fun setTrackingEnabled(enable: Boolean) {
        if (enable) {
            val interval = applyAndNormalizeInterval()
            prefs.edit()
                .putLong(NotiTimePrefs.KEY_INTERVAL_MINUTES, interval)
                .putBoolean(NotiTimePrefs.KEY_IS_TRACKING, true)
                .apply()
            isTracking = true
            startTrackingService(interval)
        } else {
            prefs.edit()
                .putBoolean(NotiTimePrefs.KEY_IS_TRACKING, false)
                .apply()
            isTracking = false
            stopService(Intent(this@MainActivity, ScreenTimeService::class.java))
        }
    }

    private fun updateTargetEnabled(enable: Boolean) {
        isTargetEnabled = enable
        prefs.edit().putBoolean(NotiTimePrefs.KEY_IS_TARGET_ENABLED, enable).apply()
        if (enable) {
            val target = applyAndNormalizeTarget()
            persistTodayTarget(target)
        }
    }

    private fun selectAlertPreset(minutes: Long) {
        val clamped = NotiTimePrefs.clampInterval(minutes)
        savedIntervalMinutes = clamped
        alertHoursInput = (clamped / 60L).toString()
        alertMinutesInput = (clamped % 60L).toString()
        prefs.edit().putLong(NotiTimePrefs.KEY_INTERVAL_MINUTES, clamped).apply()
        if (isTracking && isOnboardingDone) startTrackingService(clamped)
    }

    private fun selectTargetPreset(minutes: Long) {
        val clamped = NotiTimePrefs.clampTarget(minutes)
        savedTargetMinutes = clamped
        targetHoursInput = (clamped / 60L).toString()
        targetMinutesInput = (clamped % 60L).toString()
        prefs.edit().putLong(NotiTimePrefs.KEY_DAILY_TARGET_MINUTES, clamped).apply()
        if (isTargetEnabled && isOnboardingDone) persistTodayTarget(clamped)
    }

    private fun openPastDate(date: LocalDate) {
        viewingPastDate = date
        pastDayRecord = null
        isLoadingPastDay = true
        val appCtx = applicationContext
        try {
            bgExecutor.execute {
                val loaded = loadDayHistory(appCtx, date)
                val todayDate = LocalDate.now()
                val allPast = DailyHistoryStore.loadAllRecords(appCtx)
                    .filter { it.date.isBefore(todayDate) }
                val pastDates = allPast.map { it.date }
                val pastMap = allPast.associateBy { it.date }
                refreshHandler.post {
                    if (!isFinishing && !isDestroyed) {
                        savedPastDates = pastDates
                        pastRecordsByDate = pastMap
                        if (viewingPastDate == date) {
                            pastDayRecord = loaded
                            isLoadingPastDay = false
                        }
                    }
                }
            }
        } catch (_: RejectedExecutionException) {
            isLoadingPastDay = false
        }
    }

    private fun clearPastDayView() {
        viewingPastDate = null
        pastDayRecord = null
        isLoadingPastDay = false
    }

    private fun applyAndNormalizeInterval(): Long {
        val hours = alertHoursInput.toLongOrNull() ?: 0L
        val mins = alertMinutesInput.toLongOrNull() ?: 0L
        val interval = NotiTimePrefs.clampInterval(hours * 60L + mins)
        savedIntervalMinutes = interval
        alertHoursInput = (interval / 60L).toString()
        alertMinutesInput = (interval % 60L).toString()
        prefs.edit().putLong(NotiTimePrefs.KEY_INTERVAL_MINUTES, interval).apply()
        return interval
    }

    private fun applyAndNormalizeTarget(): Long {
        val hours = targetHoursInput.toLongOrNull() ?: 0L
        val mins = targetMinutesInput.toLongOrNull() ?: 0L
        val target = NotiTimePrefs.clampTarget(hours * 60L + mins)
        savedTargetMinutes = target
        targetHoursInput = (target / 60L).toString()
        targetMinutesInput = (target % 60L).toString()
        prefs.edit().putLong(NotiTimePrefs.KEY_DAILY_TARGET_MINUTES, target).apply()
        if (isTargetEnabled && isOnboardingDone) persistTodayTarget(target)
        return target
    }

    private fun persistTodayTarget(targetMinutes: Long) {
        if (!isUsageAllowed || bgExecutor.isShutdown) return
        val appCtx = applicationContext
        val todayDate = LocalDate.now()
        val snapTotal = usageData.totalMinutes
        val snapReminders = reminderCount
        val snapIntervals = usageData.intervals
        try {
            bgExecutor.execute {
                if (snapTotal > 0L || snapIntervals.isNotEmpty() || snapReminders > 0) {
                    DailyHistoryStore.saveDay(
                        appCtx,
                        DailyRecord(
                            date = todayDate,
                            totalMinutes = snapTotal,
                            reminderCount = snapReminders,
                            intervals = snapIntervals,
                            targetMinutes = targetMinutes
                        )
                    )
                }
            }
        } catch (_: RejectedExecutionException) {
            // Shutting down
        }
    }

    override fun onResume() {
        super.onResume()
        lastPastRecordsDate = null
        refreshDashboardData()

        if (isOnboardingDone && isTracking && isUsageAllowed && isNotifAllowed) {
            if (!ScreenTimeService.isRunning) {
                val interval = NotiTimePrefs.clampInterval(
                    prefs.getLong(NotiTimePrefs.KEY_INTERVAL_MINUTES, NotiTimePrefs.DEFAULT_INTERVAL_MINUTES)
                )
                startTrackingService(interval)
            } else {
                try {
                    ContextCompat.startForegroundService(
                        this,
                        Intent(this, ScreenTimeService::class.java).apply {
                            action = ScreenTimeService.ACTION_REPOST_LIVE
                        }
                    )
                } catch (_: Exception) {
                    // Retry on next resume
                }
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
        val initialMinutes = if (usageData.totalMinutes > 0L || usageData.intervals.isNotEmpty()) {
            usageData.totalMinutes
        } else {
            -1L
        }
        val intent = Intent(this, ScreenTimeService::class.java)
            .putExtra(NotiTimePrefs.KEY_INTERVAL_MINUTES, intervalMinutes)
            .putExtra("initial_minutes", initialMinutes)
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

        val todayDate = LocalDate.now()
        val today = todayDate.toString()
        lastCheckedDate = today
        val savedDate = prefs.getString(NotiTimePrefs.KEY_REMINDER_DATE, null)
        val todayReminders = if (savedDate == today) prefs.getInt(NotiTimePrefs.KEY_REMINDER_COUNT, 0) else 0
        reminderCount = todayReminders

        val usageAllowed = hasUsageAccess(this)
        isUsageAllowed = usageAllowed
        if (!usageAllowed) {
            usageData = TodayUsageData(0L, emptyList(), false)
            todayReminderTimes = emptyList()
            if (lastPastRecordsDate != todayDate && !bgExecutor.isShutdown) {
                val appCtx = applicationContext
                try {
                    bgExecutor.execute {
                        val allPast = DailyHistoryStore.loadAllRecords(appCtx)
                            .filter { it.date.isBefore(todayDate) }
                        lastPastRecordsDate = todayDate
                        refreshHandler.post {
                            if (!isFinishing && !isDestroyed) {
                                savedPastDates = allPast.map { it.date }
                                pastRecordsByDate = allPast.associateBy { it.date }
                            }
                        }
                    }
                } catch (_: RejectedExecutionException) {
                    // Shutting down
                }
            }
        } else if (!isRefreshingUsage && !bgExecutor.isShutdown) {
            isRefreshingUsage = true
            val appCtx = applicationContext
            val targetForToday = if (isTargetEnabled) savedTargetMinutes else 0L
            val shouldReloadPast = lastPastRecordsDate != todayDate
            try {
                bgExecutor.execute {
                    val result = try {
                        if (lastBackfilledDate != todayDate) {
                            lastBackfilledDate = todayDate
                            loadDayHistory(appCtx, todayDate.minusDays(1))
                        }
                        val fresh = getTodayUsageData(appCtx)
                        if (fresh.totalMinutes > 0L || fresh.intervals.isNotEmpty() || todayReminders > 0) {
                            DailyHistoryStore.saveDay(
                                appCtx,
                                DailyRecord(
                                    date = todayDate,
                                    totalMinutes = fresh.totalMinutes,
                                    reminderCount = todayReminders,
                                    intervals = fresh.intervals,
                                    targetMinutes = targetForToday
                                )
                            )
                        }
                        MilestoneChecker.maybeCheckMorningMilestones(appCtx, todayDate)
                        val savedTimes = DailyHistoryStore.loadDay(appCtx, todayDate)?.reminderTimes.orEmpty()
                        val reloadedPast = if (shouldReloadPast) {
                            lastPastRecordsDate = todayDate
                            DailyHistoryStore.loadAllRecords(appCtx)
                                .filter { it.date.isBefore(todayDate) }
                        } else {
                            null
                        }
                        Triple(fresh, savedTimes, reloadedPast)
                    } finally {
                        isRefreshingUsage = false
                    }
                    refreshHandler.post {
                        if (!isFinishing && !isDestroyed) {
                            result.third?.let { allPast ->
                                savedPastDates = allPast.map { it.date }
                                pastRecordsByDate = allPast.associateBy { it.date }
                            }
                            if (isUsageAllowed) {
                                usageData = result.first
                                todayReminderTimes = result.second
                            }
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

    companion object {
        private const val KEY_ONBOARDING_SEEN = "onboarding_seen"
        private const val STATE_ONBOARDING_ACTIVE = "state_onboarding_active"
    }
}