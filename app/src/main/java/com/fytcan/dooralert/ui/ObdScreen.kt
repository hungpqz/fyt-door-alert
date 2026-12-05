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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fytcan.core.ObdPids
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.alert.MonitorService
import com.fytcan.dooralert.obd.ObdDevice
import com.fytcan.dooralert.obd.ObdManager
import com.fytcan.dooralert.obd.ObdScanner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * OBD2 qua ELM327: tìm (đã ghép đôi + quét Bluetooth thường + BLE), tự ghép đôi PIN 1234,
 * nhớ thiết bị, tự nối lại mỗi lần nổ máy (dịch vụ nền). Hiện thông số sống.
 */
@Composable
fun ObdScreen() {
    val ctx = LocalContext.current
    val settings = Graph.settings(ctx)
    val scope = rememberCoroutineScope()
    val addr by settings.obdAddress.collectAsState()
    val conn by ObdManager.conn.collectAsState()
    val values by ObdManager.values.collectAsState()
    val supported by ObdManager.supported.collectAsState()
    val log by ObdManager.log.collectAsState()
    var scanning by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf(emptyList<ObdDevice>()) }
    var msg by remember { mutableStateOf("") }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showLog by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(500) } }

    val perms = if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    fun hasPerms() = perms.all { ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    fun startScan() {
        scanning = true; msg = "Đang tìm bộ OBD (12 giây)… Nhớ cắm bộ OBD và bật khóa ON."
        scope.launch {
            runCatching { ObdScanner.scan(ctx) { found = it } }
                .onSuccess { found = it; msg = if (it.any { d -> d.looksLikeObd }) "Chọn bộ OBD của bạn ở dưới." else "Không thấy bộ nào tên giống OBD. Chọn trong danh sách hoặc tìm lại." }
                .onFailure { msg = "Lỗi tìm: ${it.message}" }
            scanning = false
        }
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasPerms()) startScan() else msg = "Cần cho phép Bluetooth để tìm bộ OBD."
    }

    fun choose(d: ObdDevice) {
        scope.launch {
            if (!d.ble && !d.bonded) {
                msg = "Đang ghép đôi ${d.name} (PIN 1234; nếu máy hỏi thì nhập 1234 hoặc 0000)…"
                if (!ObdScanner.pair(ctx, d.address)) { msg = "Chưa ghép đôi được. Thử lại, PIN thường là 1234 hoặc 0000."; return@launch }
            }
            settings.setObd(d.address, d.name, d.ble)
            MonitorService.start(ctx)
            msg = "Đã lưu ${d.name}. App sẽ tự kết nối mỗi lần nổ máy."
            found = emptyList()
        }
    }

    LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column(Modifier.fillMaxWidth().background(Color(0xFF263238)).padding(12.dp)) {
                Text(if (addr == null) "Chưa chọn bộ OBD" else "Bộ OBD: ${settings.obdName}" + if (settings.obdBle) " (BLE)" else "",
                    color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(when (val c = conn) {
                    is ObdManager.Conn.Connected -> "Đã kết nối · ${c.elm} · ${c.protocol} · xe hỗ trợ ${supported.size} thông số"
                    is ObdManager.Conn.Connecting -> c.step
                    is ObdManager.Conn.Error -> "Chờ xe / bộ OBD: ${c.message} (tự thử lại)"
                    ObdManager.Conn.Off -> if (addr == null) "Bấm Tìm bộ OBD" else "Đang tắt"
                }, color = if (conn is ObdManager.Conn.Connected) Color(0xFF69F0AE) else Color(0xFFFFD740))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !scanning, onClick = { if (hasPerms()) startScan() else permLauncher.launch(perms) }) {
                    Text(if (scanning) "Đang tìm…" else "🔍 Tìm bộ OBD")
                }
                if (addr != null) OutlinedButton(onClick = { settings.setObd(null, null, false); msg = "Đã quên bộ OBD." }) { Text("Quên bộ này") }
                OutlinedButton(onClick = { showLog = !showLog }) { Text(if (showLog) "Ẩn nhật ký" else "Nhật ký ELM") }
            }
            if (msg.isNotEmpty()) Text(msg)
        }
        items(found) { d ->
            Row(Modifier.fillMaxWidth().background(if (d.looksLikeObd) Color(0xFFE8F5E9) else Color(0xFFF5F5F5))
                .clickable { choose(d) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(d.name, fontWeight = if (d.looksLikeObd) FontWeight.Bold else FontWeight.Normal, fontSize = 18.sp)
                    Text(d.address + (if (d.ble) " · BLE" else " · Bluetooth thường") + (if (d.bonded) " · đã ghép đôi" else ""),
                        color = Color.Gray)
                }
                Text("Chọn ›")
            }
        }
        if (showLog) item {
            Text(log.joinToString("\n"), fontFamily = FontFamily.Monospace, fontSize = 12.sp)
        }
        if (values.isNotEmpty()) item { SectionTitle("Thông số sống") }
        items(ObdPids.ALL.filter { it.pid in values }) { p ->
            val r = values[p.pid]!!
            val stale = now - r.timeMs > 5_000
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(p.nameVi, Modifier.weight(1f))
                Text("${p.format(r.value)} ${p.unit}", fontWeight = FontWeight.Bold, fontSize = 18.sp,
                    color = if (stale) Color.Gray else Color.Unspecified)
            }
        }
        item {
            InfoCard("Đưa thông số ra màn hình chính",
                "Về màn hình chính của máy → nhấn giữ vào chỗ trống hoặc ô đặt widget → Widget (Tiện ích) → " +
                    "tìm DoorAlert \"thông số xe\" → kéo vào chỗ muốn đặt. Widget hiện tốc độ, vòng tua, nước làm mát, " +
                    "ắc quy, tải máy, nhiên liệu và cửa đang mở; số đổi màu khi cần chú ý. Bấm vào widget để mở app.")
        }
    }
}
