package com.fytcan.dooralert.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import com.fytcan.core.DoorSpeech
import com.fytcan.dooralert.alert.DoorVoice
import com.fytcan.dooralert.update.Updater
import androidx.compose.ui.graphics.Color
import com.fytcan.dooralert.alert.Autostart
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.fytcan.dooralert.alert.BeepStream
import com.fytcan.dooralert.alert.Beeper
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fytcan.core.ConnectionState
import com.fytcan.core.Door
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.alert.DoorAlertService
import com.fytcan.dooralert.alert.MonitorService
import com.fytcan.dooralert.bridge.SyuBridge
import kotlinx.coroutines.delay

@Composable
fun SettingsScreen(go: (Screen) -> Unit) {
    val ctx = LocalContext.current
    val settings = Graph.settings(ctx)
    val source = Graph.source(ctx)
    val conn by source.connection.collectAsState()
    val running by DoorAlertService.running.collectAsState()
    val open by DoorAlertService.openDoors.collectAsState()
    val speed by DoorAlertService.speed.collectAsState()
    val profile by Graph.profiles(ctx).profile.collectAsState()
    val alertEnabled by settings.alertEnabled.collectAsState()

    // Trạng thái quyền: đọc lại định kỳ vì người dùng cấp quyền ở màn hình khác.
    var canOverlay by remember { mutableStateOf(Settings.canDrawOverlays(ctx)) }
    var ignoringBattery by remember { mutableStateOf(true) }
    var registered by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            canOverlay = Settings.canDrawOverlays(ctx)
            ignoringBattery = ctx.getSystemService(PowerManager::class.java)
                .isIgnoringBatteryOptimizations(ctx.packageName)
            registered = (source as? SyuBridge)?.registeredCount ?: 0
            delay(1_000)
        }
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val needNotif = Build.VERSION.SDK_INT >= 33 &&
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("FYT UIS7862 · hộp CAN Raise · Ford Fiesta 2014")

        SectionTitle("Trạng thái")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("com.syu.ms: ")
            Pill(conn.vi(), when (conn) {
                ConnectionState.Connected -> Green
                ConnectionState.Connecting -> Amber
                else -> Red
            })
        }
        if (source is SyuBridge) Text("Đang nghe $registered mã")
        Text("Dịch vụ cảnh báo: " + if (running) "đang chạy" else "đã dừng")
        Text("Cửa đang mở: " + if (open.isEmpty()) "không" else Door.entries.filter { it in open }.joinToString { it.labelVi })
        speed?.let { Text("Tốc độ: %.0f km/h".format(it)) }

        if (!canOverlay) {
            InfoCard("Chưa có quyền hiện cửa sổ nổi", "Bấm nút dưới, hoặc chạy: adb shell appops set ${ctx.packageName} SYSTEM_ALERT_WINDOW allow")
            Button(onClick = {
                ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
            }) { Text("Cấp quyền hiện overlay") }
        }
        if (needNotif) {
            Button(onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Cho phép thông báo") }
        }
        if (!ignoringBattery) {
            OutlinedButton(onClick = {
                runCatching {
                    ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
                }.onFailure { Toast.makeText(ctx, "Dùng: adb shell dumpsys deviceidle whitelist +${ctx.packageName}", Toast.LENGTH_LONG).show() }
            }) { Text("Không tối ưu pin cho app (để không bị tắt)") }
        }
        if (!canOverlay && settings.panelEnabled.value) {
            Text("Bảng tín hiệu nổi cần quyền hiện overlay (nút trên).")
        }
        if (profile.isGuess) {
            InfoCard("Mã cửa đang dùng giá trị mặc định",
                "Lấy từ app gốc FYT cho Raise Fiesta, chưa kiểm trên xe bạn. Vào \"Cửa & hiệu chỉnh\", mở từng cửa xem có đổi sang MỞ không.")
        }

        UpdateCard()
        AutostartCard()

        SectionTitle("Cảnh báo")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = alertEnabled, onCheckedChange = {
                settings.setAlertEnabled(it)
                if (it) DoorAlertService.start(ctx) else DoorAlertService.stop(ctx)
            })
            Spacer(Modifier.width(8.dp))
            Text(if (alertEnabled) "Bật cảnh báo cửa" else "Cảnh báo đang tắt")
        }
        var vol by remember { mutableFloatStateOf(settings.beepVolume.toFloat()) }
        Text("Âm lượng bíp: ${vol.toInt()}")
        Slider(value = vol, onValueChange = { vol = it }, valueRange = 0f..100f,
            onValueChangeFinished = { settings.beepVolume = vol.toInt() })
        BeepSettings()
        VoiceSettings()
        Button(onClick = { DoorAlertService.test(ctx) }, Modifier.fillMaxWidth()) { Text("Thử cảnh báo (6 giây)") }

        SectionTitle("Hiển thị")
        val panelOn by settings.panelEnabled.collectAsState()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = panelOn, onCheckedChange = {
                settings.setPanelEnabled(it)
                if (it) MonitorService.start(ctx)
            })
            Spacer(Modifier.width(8.dp))
            Text("Bảng tín hiệu nổi: điện áp, số lùi, đèn, tốc độ, vòng tua, cửa, phím vô lăng")
        }
        VoltageSettings()

        SectionTitle("Kết nối & phím")
        Button(onClick = { go(Screen.Obd) }, Modifier.fillMaxWidth()) { Text("OBD2: thông số động cơ + widget màn hình chính") }
        Button(onClick = { go(Screen.Assistant) }, Modifier.fillMaxWidth()) { Text("🎤 Trợ lý giọng nói Xiaozhi") }
        Button(onClick = { go(Screen.KeyMap) }, Modifier.fillMaxWidth()) { Text("Gán phím xe (bàn phím số, nút táp lô…)") }
        BluetoothCard()

        SectionTitle("Ghi log, debug & hiệu chỉnh")
        Button(onClick = { go(Screen.Log) }, Modifier.fillMaxWidth()) { Text("Ghi log theo checklist hành động") }
        Button(onClick = { go(Screen.AirProbe) }, Modifier.fillMaxWidth()) { Text("❄ Dò mã điều hòa (nhiệt độ, quạt, bật/tắt AC)") }
        Button(onClick = { go(Screen.SteerProbe) }, Modifier.fillMaxWidth()) { Text("🛞 Dò góc lái (hộp Raise + OBD2) cho vạch lùi") }
        AirControlCard()
        OutlinedButton(onClick = { go(Screen.Debug) }, Modifier.fillMaxWidth()) { Text("Debug CAN: xem mọi mã") }
        OutlinedButton(onClick = { go(Screen.Doors) }, Modifier.fillMaxWidth()) { Text("Cửa & hiệu chỉnh mã") }
        OutlinedButton(onClick = { go(Screen.Wizard) }, Modifier.fillMaxWidth()) { Text("Wizard dò cửa 3/3 (khi mặc định sai)") }
        OutlinedButton(onClick = { go(Screen.Diagnostics) }, Modifier.fillMaxWidth()) { Text("Chẩn đoán phần cứng") }

        SectionTitle("Nâng cao")
        var fake by remember { mutableStateOf(settings.useFake) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = fake, onCheckedChange = {
                fake = it
                DoorAlertService.stop(ctx)
                Graph.switchSource(ctx, it)
                if (alertEnabled) DoorAlertService.start(ctx)
            })
            Spacer(Modifier.width(8.dp))
            Text("Phát lại log thay cho com.syu.ms (file replay.csv)")
        }
        if (fake) Text("Chép một log CSV từ Debug thành ${Graph.replayFile(ctx).path}")
    }
}

/** Chọn luồng âm, xem âm lượng luồng, thử bíp ngay (không cần mở cửa). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BeepSettings() {
    val ctx = LocalContext.current
    val settings = Graph.settings(ctx)
    var stream by remember { mutableStateOf(settings.beepStream) }
    var duck by remember { mutableStateOf(settings.duckMusic) }
    var vol by remember { mutableStateOf(Beeper.streamVolume(ctx, stream)) }
    var result by remember { mutableStateOf("") }
    val beeper = remember { Beeper(ctx, { settings.beepVolume }, { settings.beepStream }) }
    DisposableEffect(Unit) { onDispose { beeper.release() } }
    LaunchedEffect(stream) {
        while (true) { vol = Beeper.streamVolume(ctx, stream); delay(1_000) }
    }

    Text("Luồng âm thanh của tiếng bíp (không nghe thấy thì đổi luồng rồi bấm Thử):")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        BeepStream.entries.forEach { s ->
            FilterChip(selected = s == stream, onClick = {
                stream = s; settings.beepStream = s; beeper.release()
            }, label = { Text(s.labelVi) })
        }
    }
    Text("Âm lượng luồng ${stream.labelVi} của máy: ${vol.first}/${vol.second}" +
        if (vol.first == 0) "  ← đang TẮT, sẽ không kêu" else "")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { result = beeper.beep() ?: "Đã phát trên luồng ${stream.labelVi}. Có nghe thấy không?" }) {
            Text("🔊 Thử âm báo")
        }
        OutlinedButton(onClick = {
            Beeper.raiseStreamVolume(ctx, stream); vol = Beeper.streamVolume(ctx, stream)
        }) { Text("Tăng âm lượng luồng này") }
    }
    if (result.isNotEmpty()) Text(result)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Switch(checked = duck, onCheckedChange = { duck = it; settings.duckMusic = it })
        Spacer(Modifier.width(8.dp))
        Text("Nhỏ nhạc Android khi đang bíp")
    }
}

/** Điện áp ắc quy trên thanh trạng thái: biểu tượng thông báo và/hoặc chữ đè. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VoltageSettings() {
    val ctx = LocalContext.current
    val settings = Graph.settings(ctx)
    val status by settings.voltStatus.collectAsState()
    val overlay by settings.voltOverlay.collectAsState()
    var pos by remember { mutableIntStateOf(settings.voltOverlayPos) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Switch(checked = status, onCheckedChange = {
            settings.setVoltStatus(it); if (it) MonitorService.start(ctx)
        })
        Spacer(Modifier.width(8.dp))
        Text("Điện áp ắc quy thành biểu tượng trên thanh trạng thái")
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Switch(checked = overlay, onCheckedChange = {
            settings.setVoltOverlay(it); if (it) MonitorService.start(ctx)
        })
        Spacer(Modifier.width(8.dp))
        Text("Chữ điện áp đè lên thanh trạng thái (khi máy ẩn biểu tượng)")
    }
    if (overlay) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("Trái", "Giữa", "Phải").forEachIndexed { i, l ->
            FilterChip(selected = pos == i, onClick = { pos = i; settings.voltOverlayPos = i }, label = { Text(l) })
        }
    }
}

/** Chạy cùng màn: nhật ký khởi động + hướng dẫn cài đặt trên máy FYT. */
@Composable
private fun AutostartCard() {
    val ctx = LocalContext.current
    var lines by remember { mutableStateOf(Autostart.recent(ctx)) }
    LaunchedEffect(Unit) { while (true) { lines = Autostart.recent(ctx); delay(3_000) } }
    SectionTitle("Chạy cùng màn")
    Text(
        "App tự bật lại khi máy khởi động, khi màn sáng lại và 15 phút kiểm 1 lần. " +
            "Nếu tắt xe mở lại mà app vẫn tắt: máy FYT đã buộc dừng app khi ngủ. Khi đó vào " +
            "Cài đặt máy → Ứng dụng → DoorAlert: bật Tự khởi động / Chạy nền (nếu có), và " +
            "thêm app vào danh sách khởi động cùng máy hoặc danh sách không bị dọn khi ngủ (tên mục tùy bản firmware).",
    )
    var hideRecents by remember { mutableStateOf(Graph.settings(ctx).hideFromRecents) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Switch(checked = hideRecents, onCheckedChange = { hideRecents = it; Graph.settings(ctx).hideFromRecents = it })
        Spacer(Modifier.width(8.dp))
        Text("Ẩn DoorAlert khỏi danh sách app gần đây khi thoát app (để \"Xóa hết\" không tắt app)")
    }
    OutlinedButton(onClick = {
        runCatching {
            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }, Modifier.fillMaxWidth()) { Text("Mở cài đặt của app") }
    Text("Nhật ký khởi động (mới nhất trước):", fontWeight = FontWeight.Bold)
    Text(if (lines.isEmpty()) "(chưa có)" else lines.joinToString("\n"), fontFamily = FontFamily.Monospace,
        style = MaterialTheme.typography.bodySmall)
}

/** Tự cập nhật: kiểm khi mở app, tải và mở trình cài (bấm "Cập nhật" một lần). */
@Composable
private fun UpdateCard() {
    val ctx = LocalContext.current
    val st by Updater.state.collectAsState()
    LaunchedEffect(Unit) { if (st is Updater.State.Idle) Updater.check(ctx) }
    SectionTitle("Cập nhật")
    Text("Đang dùng bản ${Updater.currentName(ctx)}")
    when (val s = st) {
        is Updater.State.Available -> {
            InfoCard("Có bản mới ${s.info.versionName}", s.info.notes.ifBlank { "Bấm Cập nhật để tải và cài." }, Color(0xFFE8F5E9))
            Button(onClick = { Updater.install(ctx, s.info) }, Modifier.fillMaxWidth()) { Text("⬇ Cập nhật ngay") }
        }
        is Updater.State.Downloading -> Text("Đang tải ${s.percent}%…")
        Updater.State.WaitingUser -> Text("Bấm \"Cập nhật\" / \"Cài đặt\" trên màn hình của Android để hoàn tất.")
        Updater.State.Checking -> Text("Đang kiểm bản mới…")
        is Updater.State.UpToDate -> Text("Đang là bản mới nhất.")
        is Updater.State.Error -> Text(s.message, color = Color(0xFFC62828))
        Updater.State.Idle -> {}
    }
    if (st !is Updater.State.Downloading && st !is Updater.State.Checking) {
        OutlinedButton(onClick = { Updater.check(ctx) }, Modifier.fillMaxWidth()) { Text("Kiểm bản mới") }
    }
}

/** Đọc cảnh báo cửa bằng giọng tiếng Việt: bật/tắt, trạng thái giọng, thử, cài giọng. */
@Composable
private fun VoiceSettings() {
    val ctx = LocalContext.current
    val settings = Graph.settings(ctx)
    var on by remember { mutableStateOf(settings.voiceAlert) }
    val voice = remember { DoorVoice(ctx) { settings.beepStream } }
    DisposableEffect(Unit) { onDispose { voice.release() } }
    val status by DoorVoice.status.collectAsState()
    val hasVi by DoorVoice.hasVietnamese.collectAsState()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Switch(checked = on, onCheckedChange = { on = it; settings.voiceAlert = it })
        Spacer(Modifier.width(8.dp))
        Text("Đọc cảnh báo bằng giọng tiếng Việt (vd \"Cửa tài đang mở\")")
    }
    Text("Giọng nói: $status", color = if (hasVi) Color(0xFF2E7D32) else Color(0xFFC62828))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { voice.speak(DoorSpeech.phrase(setOf(Door.FRONT_LEFT, Door.TRUNK))) }) { Text("🗣 Thử giọng") }
        if (!hasVi) OutlinedButton(onClick = {
            runCatching { ctx.startActivity(DoorVoice.installVoiceIntent()) }
                .onFailure { runCatching { ctx.startActivity(DoorVoice.ttsSettingsIntent()) } }
        }) { Text("Cài giọng tiếng Việt") }
    }
}
