package com.fytcan.dooralert.ui

import com.fytcan.dooralert.CrashGuard
import android.content.Intent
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.alert.DoorAlertService
import com.fytcan.dooralert.alert.Autostart
import com.fytcan.dooralert.launcher.LauncherBus
import com.fytcan.dooralert.launcher.Widgets
import androidx.compose.runtime.LaunchedEffect

enum class Screen(val title: String) {
    Home("DoorAlert"),
    LauncherSettings("Cài đặt launcher"),
    Dashboard("Bảng đồng hồ"),
    Settings("Cài đặt DoorAlert"),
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
    /** Màn đang mở. Ở lớp activity để nút Home (intent HOME mới) đưa về màn chính. */
    private var screen by mutableStateOf(Screen.Home)

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // App vừa bị lỗi: hiện nội dung lỗi trước (giao diện Android thuần, không Compose) để chụp gửi đi.
        CrashGuard.recent(this)?.let { showCrash(it); return }
        // Mở app cũng là một cơ hội để (khởi động lại) service.
        Autostart.ensure(this, "mở app")
        Autostart.applyRecents(this, false)
        keepStableFrame()
        setContent {
            MaterialTheme {
                val back: () -> Unit = {
                    screen = when (screen) {
                        Screen.Touch, Screen.Display, Screen.Keys -> Screen.Diagnostics
                        Screen.LauncherSettings, Screen.Home -> Screen.Home
                        Screen.Settings, Screen.Dashboard -> Screen.LauncherSettings
                        else -> Screen.Settings
                    }
                }
                // Là màn HOME: nút Back ở màn chính không thoát app (màn chính tự xử lý màn tối/sửa/ngăn app).
                BackHandler(enabled = true) { back() }
                // Phím xe có thể yêu cầu mở một màn (Cài đặt launcher, Cài đặt DoorAlert, màn chính).
                LaunchedEffect(Unit) {
                    LauncherBus.goto.collect { n ->
                        if (n != null) {
                            Screen.entries.firstOrNull { it.name == n }?.let { screen = it }
                            LauncherBus.goto.value = null
                        }
                    }
                }
                // Vòng chuyển nhanh: báo màn đang hiện (màn chính / bảng đồng hồ).
                LaunchedEffect(screen) {
                    com.fytcan.dooralert.launcher.Switcher.onAppScreen(
                        when (screen) {
                            Screen.Home -> com.fytcan.dooralert.launcher.Switcher.homeTarget(this@MainActivity)
                            Screen.Dashboard -> com.fytcan.core.SwitchTarget.GAUGES
                            else -> null
                        },
                    )
                }
                val fullScreen = screen == Screen.Touch || screen == Screen.Display || screen == Screen.Home ||
                    screen == Screen.Dashboard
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
                            Screen.Home -> LauncherScreen { screen = it }
                            Screen.LauncherSettings -> LauncherSettingsScreen { screen = it }
                            Screen.Dashboard -> DashboardScreen { screen = it }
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

    private fun showCrash(text: String) {
        val pad = (16 * resources.displayMetrics.density).toInt()
        val col = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(0xFFFFFFFF.toInt())
        }
        col.addView(android.widget.TextView(this).apply {
            textSize = 20f; setTextColor(0xFFB00020.toInt())
            this.text = "DoorAlert vừa bị lỗi" + if (CrashGuard.safeMode(this@MainActivity)) " (chế độ an toàn: dịch vụ nền đang tắt)" else ""
        })
        col.addView(android.widget.TextView(this).apply {
            textSize = 13f; setTextColor(0xFF000000.toInt()); setTextIsSelectable(true)
            typeface = android.graphics.Typeface.MONOSPACE
            this.text = "Chụp màn này gửi cho người viết app.\n\n$text"
        })
        col.addView(android.widget.Button(this).apply {
            this.text = "Xóa lỗi và mở lại app"
            setOnClickListener { CrashGuard.clear(this@MainActivity); recreate() }
        })
        setContentView(android.widget.ScrollView(this).apply { addView(col) })
    }

    /** Bấm Home khi đang ở DoorAlert: về màn chính, thoát ngăn app / chế độ sửa. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) screen = Screen.Home
    }

    override fun onStart() {
        super.onStart()
        runCatching { Widgets.host(this).startListening() }
        // Chỉ khi màn chính đang hiện (giống launcher gốc): app trong ngăn ghim chết thì mở lại.
        if (com.fytcan.dooralert.launcher.PinnedPip.available) runCatching {
            registerReceiver(pipDied, android.content.IntentFilter("com.lsec.pipdie"))
        }
    }

    /**
     * Học theo launcher gốc (launcher17 đặt LAYOUT_FULLSCREEN | LAYOUT_HIDE_NAVIGATION cho cả giao diện):
     * vẽ trải kín màn và tự chừa đúng phần thanh hệ thống theo "stable insets". App trong ngăn ghim
     * (vd. YouTube Music xem video toàn màn hình) có ẩn thanh trạng thái thì khung DoorAlert vẫn giữ
     * nguyên cỡ: tỉ lệ, ô giữa và pip_rect không đổi, app không bị mở lại vào khung to hơn.
     */
    @Suppress("DEPRECATION")
    private fun keepStableFrame() {
        val decor = window.decorView
        decor.systemUiVisibility = decor.systemUiVisibility or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        findViewById<android.view.View>(android.R.id.content).setOnApplyWindowInsetsListener { v, ins ->
            v.setPadding(ins.stableInsetLeft, ins.stableInsetTop, ins.stableInsetRight, ins.stableInsetBottom)
            ins
        }
    }

    private val pipDied = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: android.content.Context, i: Intent) {
            com.fytcan.dooralert.launcher.PinnedPip.onPipDied(applicationContext)
        }
    }

    override fun onResume() {
        super.onResume()
        com.fytcan.dooralert.launcher.SystemBars.force(
            com.fytcan.dooralert.launcher.LauncherPrefs.get(this).keepBars.value)
        Autostart.applyRecents(this, false)
        com.fytcan.dooralert.launcher.Switcher.onAppScreen(
            when (screen) {
                Screen.Home -> com.fytcan.dooralert.launcher.Switcher.homeTarget(this@MainActivity)
                Screen.Dashboard -> com.fytcan.core.SwitchTarget.GAUGES
                else -> null
            },
        )
    }

    /** Rời app: ẩn khỏi danh sách gần đây để nút "Xóa hết" không đụng tới DoorAlert. */
    override fun onStop() {
        super.onStop()
        runCatching { unregisterReceiver(pipDied) }
        com.fytcan.dooralert.launcher.SystemBars.force(false)
        com.fytcan.dooralert.launcher.Switcher.onAppHidden()
        runCatching { Widgets.host(this).stopListening() }
        if (Graph.settings(this).hideFromRecents) Autostart.applyRecents(this, true)
    }
}
