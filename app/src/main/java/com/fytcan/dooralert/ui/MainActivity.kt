package com.fytcan.dooralert.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.alert.DoorAlertService
import com.fytcan.dooralert.alert.Autostart

enum class Screen(val title: String) {
    Home("DoorAlert"),
    Settings("Cài đặt"),
    Doors("Cửa & hiệu chỉnh"),
    Wizard("Wizard dò cửa 3/3"),
    Debug("Debug CAN"),
    Log("Ghi log theo checklist"),
    AirProbe("Dò mã điều hòa"),
    SteerProbe("Dò góc lái (vạch lùi)"),
    KeyMap("Gán phím xe"),
    Obd("OBD2 (ELM327)"),
    Assistant("Trợ lý giọng nói Xiaozhi"),
    Diagnostics("Chẩn đoán phần cứng"),
    Touch("Kiểm cảm ứng"),
    Display("Kiểm màn hình"),
    Keys("Kiểm phím"),
}

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Mở app cũng là một cơ hội để (khởi động lại) service.
        Autostart.ensure(this, "mở app")
        Autostart.applyRecents(this, false)
        setContent {
            MaterialTheme {
                var screen by rememberSaveable { mutableStateOf(Screen.Home) }
                val back: () -> Unit = {
                    screen = when (screen) {
                        Screen.Touch, Screen.Display, Screen.Keys -> Screen.Diagnostics
                        Screen.Settings, Screen.Home -> Screen.Home
                        else -> Screen.Settings
                    }
                }
                BackHandler(enabled = screen != Screen.Home) { back() }
                val fullScreen = screen == Screen.Touch || screen == Screen.Display || screen == Screen.Home
                Scaffold(
                    topBar = {
                        if (!fullScreen) TopAppBar(
                            title = { Text(screen.title) },
                            navigationIcon = {
                                if (screen != Screen.Home) TextButton(onClick = back) { Text("‹ Quay lại") }
                            },
                        )
                    },
                ) { pad ->
                    Box(Modifier.fillMaxSize().padding(pad)) {
                        when (screen) {
                            Screen.Home -> DashboardScreen { screen = it }
                            Screen.Settings -> SettingsScreen { screen = it }
                            Screen.Doors -> DoorsScreen()
                            Screen.Wizard -> WizardScreen(onDone = { screen = Screen.Doors })
                            Screen.Debug -> DebugScreen()
                            Screen.Log -> LogScreen()
                            Screen.AirProbe -> AirProbeScreen()
                            Screen.SteerProbe -> SteerProbeScreen()
                            Screen.KeyMap -> KeyMapScreen()
                            Screen.Obd -> ObdScreen()
                            Screen.Assistant -> AssistantScreen { screen = it }
                            Screen.Diagnostics -> DiagnosticsScreen { screen = it }
                            Screen.Touch -> TouchTestScreen(onDone = back)
                            Screen.Display -> DisplayTestScreen(onDone = back)
                            Screen.Keys -> KeysTestScreen(onDone = back)
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Autostart.applyRecents(this, false)
    }

    /** Rời app: ẩn khỏi danh sách gần đây để nút "Xóa hết" không đụng tới DoorAlert. */
    override fun onStop() {
        super.onStop()
        if (Graph.settings(this).hideFromRecents) Autostart.applyRecents(this, true)
    }
}
