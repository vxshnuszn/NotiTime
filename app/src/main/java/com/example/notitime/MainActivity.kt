package com.example.notitime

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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NotiTimeTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    val isAllowed = hasUsageAccess(this)

                    Column(modifier = Modifier.padding(innerPadding)) {
                        Text(text = if (isAllowed) "Usage Access: ON" else "Usage Access: OFF")

                        if (!isAllowed) {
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

