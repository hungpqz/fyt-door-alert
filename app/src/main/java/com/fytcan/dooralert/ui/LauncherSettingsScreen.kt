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
import com.fytcan.core.WidgetFit
import androidx.compose.ui.graphics.Color
import com.fytcan.dooralert.launcher.Widgets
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
            Button(onClick = { LauncherBus.edit.value = true; go(Screen.Home) }) { Text("Sửa màn chính (widget, dock)") }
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

        SectionTitle("Cỡ màn và widget")
        ScreenInfo()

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

/** DPI thật của máy, cỡ hai vùng widget đo trên màn chính, và widget YT Music / Maps có vừa không. */
@Composable
private fun ScreenInfo() {
    val ctx = LocalContext.current
    val dm = ctx.resources.displayMetrics
    val zones by LauncherBus.zoneSize.collectAsState()
    val scale = minOf(dm.widthPixels / 1280f, dm.heightPixels / 720f)
    Text("Màn ${dm.widthPixels}×${dm.heightPixels} px · DPI ${dm.densityDpi} (×${"%.2f".format(dm.density)}) · " +
        "khung thiết kế 1280×720 co ×${"%.2f".format(scale)}")
    if (zones.isEmpty()) {
        Text("Mở màn chính một lần để đo cỡ vùng widget.")
        return
    }
    val mgr = Widgets.manager(ctx)
    val pm = ctx.packageManager
    for ((zone, pkg, name) in listOf(
        Triple(LauncherPrefs.ZONE_MAP, Dock.MAPS, "Bản đồ"),
        Triple(LauncherPrefs.ZONE_MUSIC, Dock.YT_MUSIC, "Nhạc"),
    )) {
        val (zw, zh) = zones[zone] ?: continue
        Text("Vùng $name: $zw × $zh dp", modifier = Modifier.padding(top = 6.dp))
        val list = runCatching { mgr.installedProviders.filter { it.provider.packageName == pkg } }.getOrDefault(emptyList())
        if (list.isEmpty()) Text("  (chưa cài app hoặc app không có widget)")
        for (info in list) {
            val w = (info.minWidth / dm.density).toInt()
            val h = (info.minHeight / dm.density).toInt()
            val r = WidgetFit.check(w, h, zw, zh)
            val label = runCatching { info.loadLabel(pm) }.getOrDefault(info.provider.shortClassName)
            Text("  • $label: tối thiểu $w × $h dp → ${r.labelVi}",
                color = if (r == WidgetFit.Result.FITS) Color(0xFF2E7D32) else Color(0xFFC62828))
        }
    }
    Text("Widget \"quá to\" vẫn đặt được nhưng có thể bị cắt. Gửi ảnh mục này nếu cần chỉnh bố cục.",
        modifier = Modifier.padding(top = 4.dp))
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
