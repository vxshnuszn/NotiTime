package com.example.notitime
import androidx.compose.material3.OutlinedTextField
import android.app.AppOpsManager
import android.content.Context
import android.os.Build
import android.os.Process
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.example.notitime.ui.theme.NotiTimeTheme
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import java.time.LocalDate
import java.time.ZoneId
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private var isUsageAllowed by mutableStateOf(false)
    private var screenTimeMinutes by mutableStateOf(0L)

    private var isNotifAllowed by mutableStateOf(false)

    private val askNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        isNotifAllowed = granted
    }

    private var alertMinutesInput by mutableStateOf("60")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NotiTimeTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->

                    Column(modifier = Modifier.padding(innerPadding)) {
                        Text(text = if (isUsageAllowed) "Usage Access: ON" else "Usage Access: OFF")

                        Text(text = if (isNotifAllowed) "Notifications: ON" else "Notifications: OFF")

                        if (!isNotifAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Button(onClick = {
                                askNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }) {
                                Text("Allow Notifications")
                            }
                        }

                        if (isUsageAllowed && isNotifAllowed) {
                            OutlinedTextField(
                                value = alertMinutesInput,
                                onValueChange = { alertMinutesInput = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Alert every (minutes)") },
                                singleLine = true
                            )

                            Button(onClick = {
                                val interval = alertMinutesInput.toLongOrNull() ?: 60L
                                val serviceIntent = Intent(this@MainActivity, ScreenTimeService::class.java)
                                    .putExtra("interval_minutes", interval)
                                ContextCompat.startForegroundService(this@MainActivity, serviceIntent)
                            }) {
                                Text("Start Live Tracking")
                            }
                        }

                        if (isUsageAllowed) {
                            Text(text = "Today: $screenTimeMinutes min")
                        }

                        if (!isUsageAllowed) {
                            Button(onClick = {
                                val openSettingsIntent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                                startActivity(openSettingsIntent)
                            }) {
                                Text("Grant Usage Access")
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        isUsageAllowed = hasUsageAccess(this)
        if (isUsageAllowed) {
            screenTimeMinutes = getTodayScreenTimeMinutes(this)
        }

        isNotifAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
    }
}

fun hasUsageAccess(appContext: Context): Boolean {
    val permissionChecker = appContext.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val permissionStatus = permissionChecker.checkOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS,
        Process.myUid(),
        appContext.packageName
    )
    return permissionStatus == AppOpsManager.MODE_ALLOWED
}

fun getTodayScreenTimeMinutes(appContext: Context): Long {
    val usageReader = appContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    val midnightTime = LocalDate.now()
        .atStartOfDay(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()
    val rightNow = System.currentTimeMillis()

    val eventLog = usageReader.queryEvents(midnightTime, rightNow)
    val currentEvent = UsageEvents.Event()

    var totalMillis = 0L
    var sessionStart: Long? = null

    while (eventLog.hasNextEvent()) {
        eventLog.getNextEvent(currentEvent)

        when (currentEvent.eventType) {
            UsageEvents.Event.ACTIVITY_RESUMED -> {
                sessionStart = currentEvent.timeStamp
            }
            UsageEvents.Event.ACTIVITY_PAUSED -> {
                if (sessionStart != null) {
                    totalMillis += currentEvent.timeStamp - sessionStart
                    sessionStart = null
                }
            }
        }
    }

    if (sessionStart != null) {
        totalMillis += rightNow - sessionStart
    }

    return totalMillis / 60_000L
}

