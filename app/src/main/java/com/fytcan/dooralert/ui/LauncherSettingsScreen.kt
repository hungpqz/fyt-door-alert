package com.fytcan.dooralert.ui

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fytcan.core.Dock
import com.fytcan.core.DockSlot
import com.fytcan.core.QuickPreset
import com.fytcan.dooralert.launcher.Music
import com.fytcan.dooralert.launcher.NowPlaying
import com.fytcan.dooralert.launcher.TripMonitor
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.graphics.Color
import com.fytcan.dooralert.launcher.Apps
import com.fytcan.dooralert.launcher.LauncherBus
import com.fytcan.dooralert.launcher.LauncherPrefs
import kotlinx.coroutines.delay

/** Cài đặt riêng của màn HOME (mở bằng nút bánh răng trên thanh trạng thái). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LauncherSettingsScreen(go: (Screen) -> Unit) {
    val ctx = LocalContext.current
    val prefs = LauncherPrefs.get(ctx)
    val dock by prefs.dock.collectAsState()
    val nightAuto by prefs.nightAuto.collectAsState()
    val fuelVoice by prefs.fuelVoice.collectAsState()
    var bright by remember { mutableFloatStateOf(prefs.nightBrightness.toFloat()) }
    var isDefault by remember { mutableStateOf(Apps.isDefaultHome(ctx)) }
    LaunchedEffect(Unit) { while (true) { isDefault = Apps.isDefaultHome(ctx); delay(2_000) } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        SectionTitle("Màn HOME")
        if (isDefault) {
            InfoCard("DoorAlert đang là màn HOME mặc định", "Nút Home của màn và vô lăng sẽ về màn này.", androidx.compose.ui.graphics.Color(0xFFE8F5E9))
        } else {
            InfoCard(
                "DoorAlert chưa là màn HOME mặc định",
                "Bấm nút dưới để chọn. Nếu máy không mở được trang chọn: Cài đặt → Factory (mã 3368) → " +
                    "Home Launcher Selection (mã 8086) → chọn DoorAlert.",
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { openHomeChooser(ctx) }) { Text("Chọn màn HOME mặc định") }
            OutlinedButton(onClick = {
                val other = Apps.otherHomes(ctx).firstOrNull()
                if (other == null) Toast.makeText(ctx, "Không thấy launcher khác", Toast.LENGTH_SHORT).show()
                else Apps.launch(ctx, other.component)
            }) { Text("Mở launcher FYT gốc") }
        }

        SectionTitle("Màn chính")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { LauncherBus.edit.value = true; go(Screen.Home) }) { Text("Sửa dock màn chính") }
            OutlinedButton(onClick = { prefs.resetDock() }) { Text("Dock về mặc định") }
        }
        Text("Ô dock hiện tại:", modifier = Modifier.padding(top = 8.dp))
        dock.forEachIndexed { i, s ->
            val name = when (s) {
                DockSlot.AllApps -> "Tất cả app"
                DockSlot.Empty -> "Trống"
                is DockSlot.App -> Dock.resolve(s) { Apps.installed(ctx, it) }?.let { Apps.label(ctx, it) } ?: "Chưa cài (${s.packages.first()})"
            }
            Text("${if (i < 4) "Trái" else "Phải"} ${i % 4 + 1}: $name")
        }
        Text("Giữ lâu một ô dock trên màn chính để đổi app.", modifier = Modifier.padding(top = 4.dp))

        SectionTitle("Khung giữa màn chính")
        PanelSettings()

        SectionTitle("Chuyển nhanh bằng một phím")
        SwitchSettings()

        SectionTitle("Bản hệ thống")
        SystemEditionSettings()

        SectionTitle("Nhạc và chuyến đi")
        MusicAndTrip()

        SectionTitle("Màn tối")
        Text("Tự vào màn tối khi không chạm:")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (m in listOf(0, 2, 5, 10, 15, 30)) {
                FilterChip(selected = nightAuto == m, onClick = { prefs.setNightAuto(m) },
                    label = { Text(if (m == 0) "Tắt" else "$m phút") })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Độ sáng màn tối: ${bright.toInt()}%")
            Spacer(Modifier.width(12.dp))
            Slider(value = bright, onValueChange = { bright = it }, onValueChangeFinished = { prefs.nightBrightness = bright.toInt() },
                valueRange = 1f..30f, modifier = Modifier.width(320.dp))
        }
        Button(onClick = { LauncherBus.night.value = true; go(Screen.Home) }) { Text("Thử màn tối") }
        Text("Có thể gán phím vô lăng cho \"Bật/tắt màn tối\" ở Cài đặt → Gán phím xe.")

        SectionTitle("Cảnh báo xăng")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = fuelVoice, onCheckedChange = { prefs.setFuelVoice(it) })
            Spacer(Modifier.width(8.dp))
            Text("Đọc \"Sắp hết xăng\" khi dưới 10% và nhắc lại dưới 5% (cần bộ OBD2)")
        }

        SectionTitle("Khác")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { go(Screen.Settings) }) { Text("Cài đặt DoorAlert (cửa, OBD, Xiaozhi, log…)") }
            OutlinedButton(onClick = { go(Screen.Dashboard) }) { Text("Bảng đồng hồ cũ") }
        }
        Spacer(Modifier.fillMaxWidth().padding(24.dp))
    }
}

/** Quyền đọc bài đang phát, 6 nút Phát nhanh (sửa tại chỗ, không hộp thoại), thông số ước lượng km còn đi được. */
@Composable
private fun MusicAndTrip() {
    val ctx = LocalContext.current
    val prefs = LauncherPrefs.get(ctx)
    val quick by prefs.quick.collectAsState()
    val allowed = NowPlaying.granted(ctx)
    val dm = ctx.resources.displayMetrics
    Text("Màn ${dm.widthPixels}×${dm.heightPixels} px · DPI ${dm.densityDpi}")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (allowed) "Khung nhạc: đã có quyền đọc bài đang phát" else "Khung nhạc: CHƯA có quyền đọc thông báo (không hiện được tên bài)")
        Spacer(Modifier.width(8.dp))
        OutlinedButton(onClick = { NowPlaying.openPermission(ctx) }) { Text(if (allowed) "Mở trang quyền" else "Cấp quyền") }
    }
    Text("Nút Phát nhanh (đổi lúc xe đứng yên). Đích = link playlist YouTube Music, mã playlist (LM = Bài đã thích) hoặc từ khóa tìm:",
        modifier = Modifier.padding(top = 8.dp))
    quick.forEachIndexed { i, p ->
        var label by remember(p) { mutableStateOf(p.label) }
        var target by remember(p) { mutableStateOf(p.target) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 6.dp)) {
            Text("${i + 1}.")
            OutlinedTextField(label, { label = it }, singleLine = true, label = { Text("Tên nút") }, modifier = Modifier.width(220.dp))
            OutlinedTextField(target, { target = it }, singleLine = true, label = { Text("Đích") }, modifier = Modifier.width(460.dp))
            val changed = label != p.label || target != p.target
            Button(enabled = changed && label.isNotBlank() && target.isNotBlank(),
                onClick = { prefs.setQuick(i, QuickPreset(label.trim(), target.trim())) }) { Text("Lưu") }
            OutlinedButton(onClick = { Music.play(ctx, p) }) { Text("Thử") }
        }
    }
    OutlinedButton(onClick = { prefs.resetQuick() }, modifier = Modifier.padding(top = 6.dp)) { Text("Nút Phát nhanh về mặc định") }

    var tank by remember { mutableStateOf(prefs.tankLiters.toString()) }
    var l100 by remember { mutableStateOf(prefs.litersPer100.toString()) }
    Text("Chuyến đi: km còn đi được = % xăng × dung tích bình ÷ mức tiêu hao", modifier = Modifier.padding(top = 10.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(tank, { tank = it }, singleLine = true, label = { Text("Bình xăng (lít)") }, modifier = Modifier.width(180.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        OutlinedTextField(l100, { l100 = it }, singleLine = true, label = { Text("Lít / 100 km") }, modifier = Modifier.width(180.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        Button(onClick = {
            tank.replace(',', '.').toFloatOrNull()?.let { prefs.tankLiters = it }
            l100.replace(',', '.').toFloatOrNull()?.let { prefs.litersPer100 = it }
            tank = prefs.tankLiters.toString(); l100 = prefs.litersPer100.toString()
        }) { Text("Lưu") }
        OutlinedButton(onClick = { TripMonitor.reset() }) { Text("Tính lại chuyến đi") }
    }
    val tripSummary by prefs.tripSummary.collectAsState()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 6.dp)) {
        Switch(checked = tripSummary, onCheckedChange = { prefs.setTripSummary(it) })
        Text("Tắt máy: hiện bảng tổng kết chuyến đi 10 giây (lịch sử lưu ở trips.csv)")
        OutlinedButton(onClick = { TripMonitor.demo(); LauncherBus.goto.value = "Home" }) { Text("Xem thử") }
    }
}

private fun openHomeChooser(ctx: android.content.Context) {
    val tries = listOf(
        Intent(Settings.ACTION_HOME_SETTINGS),
        Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
    )
    for (i in tries) {
        if (runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }
    Toast.makeText(ctx, "Máy không có trang chọn. Dùng Factory → Home Launcher Selection (8086).", Toast.LENGTH_LONG).show()
}
