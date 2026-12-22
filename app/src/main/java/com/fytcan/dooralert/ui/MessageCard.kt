package com.fytcan.dooralert.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fytcan.core.ReadMode
import com.fytcan.core.link.LinkSpec
import com.fytcan.dooralert.alert.DoorVoice
import com.fytcan.dooralert.alert.MonitorService
import com.fytcan.dooralert.launcher.NowPlaying
import com.fytcan.dooralert.msg.MsgPrefs
import com.fytcan.dooralert.msg.MsgReader
import com.fytcan.dooralert.msg.PhoneLink
import com.fytcan.dooralert.obd.ObdDevice
import com.fytcan.dooralert.obd.ObdScanner
import kotlinx.coroutines.launch

/** Bật/tắt, trạng thái, cách đọc, đọc thử. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MessageReadSection() {
    val ctx = LocalContext.current
    val prefs = MsgPrefs.get(ctx)
    val on by prefs.enabled.collectAsState()
    val status by PhoneLink.status.collectAsState()
    val last by MsgReader.last.collectAsState()
    val hasVi by DoorVoice.hasVietnamese.collectAsState()
    var mode by remember { mutableStateOf(prefs.mode) }
    var card by remember { mutableStateOf(prefs.card) }
    var msg by remember { mutableStateOf("") }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Switch(checked = on, onCheckedChange = { prefs.setEnabled(it); if (it) MonitorService.start(ctx) })
        Spacer(Modifier.width(8.dp))
        Text("Đọc tin nhắn từ điện thoại (Zalo, Messenger, SMS…)")
    }
    if (on) {
        val (text, color) = when (val s = status) {
            PhoneLink.Status.Off -> "Đang khởi động" to Amber
            PhoneLink.Status.NeedCode -> "Chưa nhập mã ghép nối" to Red
            PhoneLink.Status.WrongCode -> "Sai mã ghép nối" to Red
            is PhoneLink.Status.Connected -> "Đã nối điện thoại qua ${s.via}" to Green
            is PhoneLink.Status.Waiting -> "Đang chờ điện thoại" to Amber
        }
        Pill(text, color)
        (status as? PhoneLink.Status.Waiting)?.let { Text(it.detail, color = Grey) }
    }
    last?.let { Text("Tin gần nhất: $it") }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ReadMode.entries.forEach { m ->
            FilterChip(selected = m == mode, onClick = { mode = m; prefs.mode = m }, label = { Text(m.labelVi) })
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Switch(checked = card, onCheckedChange = { card = it; prefs.card = it })
        Spacer(Modifier.width(8.dp))
        Text("Hiện thẻ tin nhắn trong lúc đọc (chạm vào thẻ để dừng)")
    }
    Button(onClick = { msg = if (!on) "Bật công tắc ở trên trước." else if (MsgReader.test()) "" else "Dịch vụ nền chưa chạy, thử lại sau vài giây." }) {
        Text("🔊 Đọc thử")
    }
    if (msg.isNotEmpty()) Text(msg, color = Red)
    if (!hasVi) Text("Chưa thấy giọng tiếng Việt: vào Cảnh báo cửa → Cài giọng tiếng Việt.", color = Red)
    if (!NowPlaying.granted(ctx)) {
        Text("App nhạc nào không tự im khi có tin thì DoorAlert cần quyền đọc thông báo để bấm tạm dừng hộ.")
        OutlinedButton(onClick = { NowPlaying.openPermission(ctx) }) { Text("Cấp quyền") }
    }
    Text("Có thể gán một phím vô lăng cho \"Đọc tin nhắn: bật / tắt\": đang đọc thì bấm để dừng.", color = Grey)
}

/** Ghép nối: nhập mã, chọn điện thoại qua Bluetooth, dự phòng Wi-Fi. */
@Composable
internal fun MessageLinkSection() {
    val ctx = LocalContext.current
    val prefs = MsgPrefs.get(ctx)
    val link by prefs.link.collectAsState()
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf(link.code.orEmpty()) }
    var scanning by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf(emptyList<ObdDevice>()) }
    var msg by remember { mutableStateOf("") }

    val perms = if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    fun hasPerms() = perms.all { ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    fun scan() {
        scanning = true; found = emptyList(); msg = "Đang tìm (12 giây)…"
        scope.launch {
            // Chỉ lấy Bluetooth thường: app điện thoại không dùng BLE.
            runCatching { ObdScanner.scan(ctx) { l -> found = l.filter { !it.ble } } }
                .onSuccess { msg = if (found.isEmpty()) "Không thấy máy nào. Trên điện thoại bấm \"Cho xe tìm thấy điện thoại\" rồi tìm lại." else "Chọn điện thoại của bạn:" }
                .onFailure { msg = "Lỗi tìm: ${it.message}" }
            scanning = false
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasPerms()) scan() else msg = "Cần cho phép để tìm điện thoại."
    }

    Text("1. Trên điện thoại: mở app \"Zalo qua xe\", bật \"Gửi tin nhắn sang màn xe\", xem mã ghép nối 12 số.")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(code, { s -> code = s.filter { it.isDigit() }.take(LinkSpec.CODE_DIGITS) }, singleLine = true,
            label = { Text("2. Mã ghép nối") }, modifier = Modifier.width(280.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        val ok = LinkSpec.normalizeCode(code)
        Button(enabled = ok != null && ok != link.code, onClick = { prefs.setLink(link.copy(code = ok)) }) {
            Text(if (ok != null && ok == link.code) "Đã lưu" else "Lưu mã")
        }
    }
    Text("3. Bluetooth: " + (link.btName ?: "chưa chọn điện thoại"), fontWeight = FontWeight.Bold)
    Text("Đây là Bluetooth của Android (chung với bộ OBD), không ảnh hưởng Bluetooth gọi điện của FYT.", color = Grey)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(enabled = !scanning, onClick = { if (hasPerms()) scan() else launcher.launch(perms) }) {
            Text(if (scanning) "Đang tìm…" else "🔍 Tìm điện thoại")
        }
        if (link.btAddress != null) OutlinedButton(onClick = { prefs.setLink(link.copy(btAddress = null, btName = null)) }) { Text("Quên máy này") }
    }
    if (msg.isNotEmpty()) Text(msg)
    for (d in found) Column(
        Modifier.fillMaxWidth().background(Color(0xFFF2F4F7), RoundedCornerShape(10.dp)).clickable {
            prefs.setLink(link.copy(btAddress = d.address, btName = d.name)); found = emptyList(); msg = "Đã chọn ${d.name}."
        }.padding(10.dp),
    ) { Text(d.name, fontWeight = FontWeight.Bold); Text(d.address, color = Grey) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Switch(checked = link.wifi, onCheckedChange = { prefs.setLink(link.copy(wifi = it)) })
        Spacer(Modifier.width(8.dp))
        Text("Dự phòng Wi-Fi: khi xe và điện thoại cùng mạng, hoặc một bên phát Wi-Fi cho bên kia (tự tìm)")
    }
}
