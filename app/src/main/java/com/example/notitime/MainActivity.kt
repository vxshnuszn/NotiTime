package com.example.notitime

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.notitime.ui.theme.NotiTimeTheme

class MainActivity : ComponentActivity() {

    private var isUsageAllowed by mutableStateOf(false)
    private var isNotifAllowed by mutableStateOf(false)
    private var screenTimeMinutes by mutableStateOf(0L)
    private var alertHoursInput by mutableStateOf("1")
    private var alertMinutesInput by mutableStateOf("0")
    private var isTracking by mutableStateOf(false)

    private val askNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        isNotifAllowed = granted
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("notitime_prefs", Context.MODE_PRIVATE)
        val savedTotalMinutes = prefs.getLong("interval_minutes", 60L)
        alertHoursInput = (savedTotalMinutes / 60L).toString()
        alertMinutesInput = (savedTotalMinutes % 60L).toString()
        isTracking = prefs.getBoolean("is_tracking", false)

        enableEdgeToEdge()
        setContent {
            NotiTimeTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = "NotiTime",
                            style = MaterialTheme.typography.headlineMedium
                        )

                        if (isUsageAllowed) {
                            Text(
                                text = "Today: ${formatDuration(screenTimeMinutes)}",
                                style = MaterialTheme.typography.titleLarge
                            )
                        } else {
                            Text("Usage Access is required to read screen time.")
                            Button(onClick = {
                                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                            }) {
                                Text("Grant Usage Access")
                            }
                        }

                        if (!isNotifAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Text("Notifications are required for live tracking and alerts.")
                            Button(onClick = {
                                askNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }) {
                                Text("Allow Notifications")
                            }
                        }

                        if (isUsageAllowed && isNotifAllowed) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedTextField(
                                    value = alertHoursInput,
                                    onValueChange = { alertHoursInput = it.filter { ch -> ch.isDigit() } },
                                    label = { Text("Hours") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = alertMinutesInput,
                                    onValueChange = { alertMinutesInput = it.filter { ch -> ch.isDigit() } },
                                    label = { Text("Minutes") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(onClick = {
                                    val hours = alertHoursInput.toLongOrNull() ?: 0L
                                    val mins = alertMinutesInput.toLongOrNull() ?: 0L
                                    val interval = (hours * 60L + mins).coerceAtLeast(1L)

                                    alertHoursInput = (interval / 60L).toString()
                                    alertMinutesInput = (interval % 60L).toString()

                                    prefs.edit()
                                        .putLong("interval_minutes", interval)
                                        .putBoolean("is_tracking", true)
                                        .apply()
                                    isTracking = true

                                    val serviceIntent = Intent(this@MainActivity, ScreenTimeService::class.java)
                                        .putExtra("interval_minutes", interval)
                                    ContextCompat.startForegroundService(this@MainActivity, serviceIntent)
                                }) {
                                    Text(if (isTracking) "Update Interval" else "Start Tracking")
                                }

                                if (isTracking) {
                                    OutlinedButton(onClick = {
                                        stopService(Intent(this@MainActivity, ScreenTimeService::class.java))
                                        prefs.edit().putBoolean("is_tracking", false).apply()
                                        isTracking = false
                                    }) {
                                        Text("Stop")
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
        isUsageAllowed = hasUsageAccess(this)
        if (isUsageAllowed) {
            screenTimeMinutes = getTodayScreenTimeMinutes(this)
        }

        isNotifAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED

        if (isTracking && isUsageAllowed && isNotifAllowed && !ScreenTimeService.isRunning) {
            val interval = getSharedPreferences("notitime_prefs", Context.MODE_PRIVATE)
                .getLong("interval_minutes", 60L)
            val serviceIntent = Intent(this, ScreenTimeService::class.java)
                .putExtra("interval_minutes", interval)
            ContextCompat.startForegroundService(this, serviceIntent)
        }
    }
}

