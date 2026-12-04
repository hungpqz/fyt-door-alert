package com.fytcan.dooralert.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.alert.DoorAlertService
import com.fytcan.dooralert.profile.DoorProfileStore

enum class Screen { Home, Debug, Wizard, Diagnostics }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Mở app cũng là một cơ hội để (khởi động lại) service.
        DoorAlertService.start(this)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    var screen by remember { mutableStateOf(Screen.Home) }
                    BackHandler(enabled = screen != Screen.Home) { screen = Screen.Home }
                    when (screen) {
                        Screen.Home -> HomeScreen { screen = it }
                        Screen.Debug -> DebugScreen()
                        Screen.Wizard -> WizardScreen()
                        Screen.Diagnostics -> DiagnosticsScreen()
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(go: (Screen) -> Unit) {
    val ctx = LocalContext.current
    val conn by Graph.source(ctx).connection.collectAsState()
    val hasProfile = remember { DoorProfileStore(ctx).file.exists() }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("DoorAlert · FYT UIS7862 · Raise · Fiesta 2014", style = MaterialTheme.typography.headlineSmall)
        Text("com.syu.ms: $conn")
        Text("Hồ sơ cửa: " + if (hasProfile) "đã có" else "chưa có (chạy Wizard)")
        if (!Settings.canDrawOverlays(ctx)) {
            Button(onClick = {
                ctx.startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")),
                )
            }) { Text("Cấp quyền hiện overlay") }
        }
        Button(onClick = { go(Screen.Debug) }, Modifier.fillMaxWidth()) { Text("GĐ1 · Debug CAN") }
        Button(onClick = { go(Screen.Wizard) }, Modifier.fillMaxWidth()) { Text("GĐ2 · Wizard dò cửa / cảnh báo") }
        Button(onClick = { go(Screen.Diagnostics) }, Modifier.fillMaxWidth()) { Text("GĐ3 · Chẩn đoán phần cứng") }
    }
}
