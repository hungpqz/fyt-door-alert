package com.fytcan.dooralert.ui

import android.net.Uri
import android.os.Process
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fytcan.core.SwitchTarget
import com.fytcan.dooralert.launcher.LauncherPrefs
import com.fytcan.dooralert.launcher.PinnedPip
import com.fytcan.dooralert.launcher.Switcher
import com.fytcan.dooralert.launcher.SystemMode
import com.fytcan.dooralert.update.SettingsTransfer
import com.fytcan.dooralert.update.Updater
import kotlinx.coroutines.delay

/** Khung giữa màn chính: khung Đang phát hoặc app chạy thật (bản hệ thống). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PanelSettings() {
    val ctx = LocalContext.current
    val prefs = LauncherPrefs.get(ctx)
    val panel by prefs.panelApp.collectAsState()
    val sys = PinnedPip.available
    Text(
        if (sys) "Chọn thứ hiện ở khung giữa. YouTube Music / Google Maps chạy thật trong khung (như launcher gốc), " +
            "tự ẩn khi bạn mở app khác, ngăn app hay màn tối."
        else "YouTube Music / Google Maps chạy thật trong khung cần bản hệ thống (mục \"Bản hệ thống\" bên dưới).",
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
        FilterChip(selected = panel == LauncherPrefs.PANEL_NOW_PLAYING || (!sys && panel != LauncherPrefs.PANEL_RADIO),
            onClick = { prefs.setPanelApp(LauncherPrefs.PANEL_NOW_PLAYING) }, label = { Text("Khung Đang phát") })
        FilterChip(selected = sys && panel == PinnedPip.YT_MUSIC, enabled = sys,
            onClick = { prefs.setPanelApp(PinnedPip.YT_MUSIC) }, label = { Text("YouTube Music (app thật)") })
        FilterChip(selected = sys && panel == PinnedPip.MAPS, enabled = sys,
            onClick = { prefs.setPanelApp(PinnedPip.MAPS) }, label = { Text("Google Maps (app thật)") })
        FilterChip(selected = sys && panel == LauncherPrefs.PANEL_GAUGES, enabled = sys,
            onClick = { prefs.setPanelApp(LauncherPrefs.PANEL_GAUGES) }, label = { Text("Bảng đồng hồ") })
        FilterChip(selected = panel == LauncherPrefs.PANEL_RADIO,
            onClick = { prefs.setPanelApp(LauncherPrefs.PANEL_RADIO) }, label = { Text("Radio") })
    }
    if (sys) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            OutlinedButton(onClick = { PinnedPip.hide() }) { Text("Ẩn cửa sổ ghim ngay") }
        }
        val keepBars by prefs.keepBars.collectAsState()
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 6.dp)) {
            androidx.compose.material3.Switch(checked = keepBars, onCheckedChange = {
                prefs.setKeepBars(it); com.fytcan.dooralert.launcher.SystemBars.force(it)
            })
            Text("Luôn giữ thanh trạng thái khi app trong khung xem toàn màn hình")
        }
        com.fytcan.dooralert.launcher.SystemBars.lastError?.let {
            Text("Không giữ được thanh trạng thái: $it", color = Color(0xFFB00020), fontSize = 12.sp)
        }
        PinnedPip.lastStatus?.let { Text("Lần mở gần nhất: $it") }
        if (PinnedPip.history.isNotEmpty()) {
            Text("Nhật ký mở khung (mới nhất trên cùng):", modifier = Modifier.padding(top = 6.dp))
            PinnedPip.history.forEach { Text(it, fontSize = 12.sp) }
        }
        PinnedPip.lastError?.let { Text("Lỗi gần nhất: $it", color = Color(0xFFB00020)) }
    }
}

/** Vòng của phím / lệnh "Chuyển vòng" + gợi ý gán phím. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SwitchSettings() {
    val ctx = LocalContext.current
    val prefs = LauncherPrefs.get(ctx)
    val order by prefs.switchOrder.collectAsState()
    Text(
        if (PinnedPip.available) "Bản hệ thống: phím \"Chuyển vòng\" (và câu \"chuyển màn hình\" với Xiaozhi) đổi nội dung KHUNG GIỮA " +
            "lần lượt qua các màn đã chọn (bỏ Màn chính). Đang ở app khác thì lần bấm đầu về màn chính."
        else "Phím \"Chuyển vòng\" (và câu \"chuyển màn hình\" với Xiaozhi) đi lần lượt qua các màn đã chọn:",
    )
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 6.dp)) {
        for (t in SwitchTarget.entries) {
            FilterChip(selected = t in order, onClick = {
                val n = if (t in order) order - t else order + t
                if (n.size >= 2) prefs.setSwitchOrder(n)
                else Toast.makeText(ctx, "Vòng cần ít nhất 2 màn", Toast.LENGTH_SHORT).show()
            }, label = { Text(t.labelVi) })
        }
    }
    Text("Thứ tự: " + order.joinToString(" → ") { it.labelVi } + " → …", modifier = Modifier.padding(top = 4.dp))
    Text(
        "Gán phím ở Cài đặt → Gán phím xe: \"Chuyển vòng\", hoặc chuyển thẳng \"Google Maps\", \"YouTube Music\", " +
            "\"Radio\", \"Bảng đồng hồ\", \"Về màn chính\". Xiaozhi: \"chuyển sang bản đồ\", \"chuyển sang đồng hồ\", \"chuyển màn hình\".",
        modifier = Modifier.padding(top = 4.dp),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
        OutlinedButton(onClick = { Switcher.next(ctx) }) { Text("Thử Chuyển vòng") }
        OutlinedButton(onClick = { Switcher.go(ctx, SwitchTarget.GAUGES) }) { Text("Thử Bảng đồng hồ") }
        OutlinedButton(onClick = { Switcher.go(ctx, SwitchTarget.RADIO) }) { Text("Thử Radio") }
    }
}

/** Bản thường: cài bản hệ thống + xuất cài đặt. Bản hệ thống: nhập cài đặt, tắt/bật bản cũ. */
@Composable
fun SystemEditionSettings() {
    val ctx = LocalContext.current
    if (!SystemMode.isSysBuild) {
        var installed by remember { mutableStateOf(Updater.systemEditionInstalled(ctx)) }
        LaunchedEffect(Unit) { while (true) { installed = Updater.systemEditionInstalled(ctx); delay(3_000) } }
        val st by Updater.state.collectAsState()
        Text(
            "Bản hệ thống (gói com.fytcan.dooralert.sys) chạy với quyền hệ thống nhờ firmware ký bằng khóa AOSP công khai " +
                "(xem Chẩn đoán → Khóa ký firmware). Cài song song với bản này, không mất gì.",
        )
        Text(if (installed) "Trạng thái: ĐÃ CÀI bản hệ thống." else "Trạng thái: chưa cài bản hệ thống.",
            modifier = Modifier.padding(top = 4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            Button(onClick = { Updater.installSystemEdition(ctx) }) { Text(if (installed) "Cập nhật bản hệ thống" else "1. Cài bản hệ thống") }
            OutlinedButton(onClick = {
                val r = runCatching { SettingsTransfer.export(ctx) }
                Toast.makeText(ctx, r.fold({ "Đã xuất: $it" }, { "Lỗi: ${it.message}" }), Toast.LENGTH_LONG).show()
            }) { Text("2. Xuất cài đặt cho bản hệ thống") }
        }
        if (st is Updater.State.Error || st is Updater.State.Downloading) Text("$st", modifier = Modifier.padding(top = 4.dp))
        Text(
            "Sau đó mở \"DoorAlert (hệ thống)\" → Cài đặt launcher → Nhập cài đặt, chọn nó làm màn HOME (mã 8086), " +
                "rồi bấm \"Tắt bản cũ\" ở đó.",
            modifier = Modifier.padding(top = 4.dp),
        )
        return
    }
    val sysOk = SystemMode.isSystem
    Text(
        if (sysOk) "Đang chạy với danh tính hệ thống (uid ${Process.myUid()}): khung app thật dùng được."
        else "Bản hệ thống nhưng KHÔNG có danh tính hệ thống (uid ${Process.myUid()}): firmware không nhận khóa.",
        color = if (sysOk) Color(0xFF2E7D32) else Color(0xFFB00020),
    )
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val r = runCatching { SettingsTransfer.import(ctx, uri) }
            Toast.makeText(ctx, r.fold({ "Đã nhập $it file, app tự khởi động lại…" }, { "Lỗi: ${it.message}" }), Toast.LENGTH_LONG).show()
        }
    }
    var oldOn by remember { mutableStateOf(SettingsTransfer.oldEnabled(ctx)) }
    val oldInstalled = remember { SettingsTransfer.oldInstalled(ctx) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
        Button(onClick = { pick.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }) {
            Text("Nhập cài đặt từ bản cũ (file DoorAlert-caidat-….zip)")
        }
        if (oldInstalled) OutlinedButton(onClick = {
            runCatching { SettingsTransfer.setOldEnabled(ctx, !oldOn); oldOn = SettingsTransfer.oldEnabled(ctx) }
                .onFailure { Toast.makeText(ctx, "Không đổi được: ${it.message}", Toast.LENGTH_LONG).show() }
        }) { Text(if (oldOn) "Tắt bản cũ (bật lại được)" else "Bật lại bản cũ") }
    }
    if (oldInstalled && oldOn) Text(
        "Bản cũ còn bật: hai bản cùng chạy sẽ báo cửa hai lần và tranh bộ OBD. Chọn bản hệ thống làm màn HOME trước, rồi tắt bản cũ.",
        color = Color(0xFFB00020), modifier = Modifier.padding(top = 4.dp),
    )
}
