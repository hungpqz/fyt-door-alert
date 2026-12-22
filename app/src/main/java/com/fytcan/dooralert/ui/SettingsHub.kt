package com.fytcan.dooralert.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fytcan.dooralert.launcher.LIcons
import com.fytcan.dooralert.launcher.SystemMode

/** Các cụm cài đặt (cột trái của màn Cài đặt). */
enum class SettingsCat(val title: String, val sub: String, val icon: ImageVector) {
    MAIN("Màn chính", "HOME, dock, khung giữa", LIcons.Home),
    SWITCH("Chuyển nhanh & phím", "Vòng chuyển, gán phím xe", LIcons.Right),
    XIAOZHI("Xiaozhi", "Trợ lý giọng nói, lệnh mẫu", LIcons.Mic),
    ALERT("Cảnh báo cửa", "Bíp, giọng, bảng tín hiệu", LIcons.Warn),
    MESSAGE("Đọc tin nhắn", "Zalo, Messenger, SMS từ điện thoại", LIcons.Message),
    MUSIC("Nhạc & chuyến đi", "Phát nhanh, xăng, tổng kết", LIcons.Music),
    NIGHT("Màn tối", "Tự tắt, độ sáng", LIcons.Moon),
    CAR("Xe & kết nối", "OBD2, Bluetooth, điều hòa", LIcons.Speed),
    SYSTEM("Hệ thống & cập nhật", "Quyền, cập nhật, bản hệ thống", LIcons.Gear),
    STORE("Kho ứng dụng", "Cài app mới qua mạng, không cần USB", LIcons.Grid),
    TOOLS("Dò mã & chẩn đoán", "Log, debug CAN, chẩn đoán", LIcons.Search),
}

private val Rail = Color(0xFFF2F4F7)
private val Accent = Color(0xFF0E7490)

/** Màn Cài đặt chia cụm: cột trái chọn cụm, cột phải là các thẻ của cụm đó. */
@Composable
fun SettingsHub(go: (Screen) -> Unit, initial: SettingsCat) {
    var cat by rememberSaveable { mutableStateOf(initial) }
    Row(Modifier.fillMaxSize()) {
        Column(
            Modifier.width(290.dp).fillMaxHeight().background(Rail).verticalScroll(rememberScrollState()).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (c in SettingsCat.entries) {
                val on = c == cat
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(if (on) Color.White else Color.Transparent)
                        .then(if (on) Modifier.border(1.dp, Accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp)) else Modifier)
                        .clickable { cat = c }.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(c.icon, null, tint = if (on) Accent else Color(0xFF667085), modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(c.title, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, fontSize = 16.sp,
                            color = if (on) Accent else Color(0xFF1D2939))
                        Text(c.sub, fontSize = 12.sp, color = Color(0xFF667085))
                    }
                }
            }
        }
        Column(
            Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(cat.title, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            CatContent(cat, go)
            Spacer(Modifier.padding(16.dp))
        }
    }
}

/** Một thẻ nhóm cài đặt có tiêu đề. */
@Composable
fun SettingCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White)
            .border(1.dp, Color(0xFFE4E7EC), RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Accent)
        content()
    }
}

@Composable
private fun CatContent(cat: SettingsCat, go: (Screen) -> Unit) {
    when (cat) {
        SettingsCat.MAIN -> {
            SettingCard("Màn HOME mặc định") { HomeSection() }
            SettingCard("Khung giữa màn chính") { PanelSettings() }
            SettingCard("Dock") { DockSection(go) }
        }
        SettingsCat.SWITCH -> {
            SettingCard("Vòng chuyển nhanh") { SwitchSettings() }
            SettingCard("Phím xe") {
                Text("Gán phím vô lăng / táp lô cho mọi chức năng: chuyển màn, Xiaozhi, nhạc, Wi-Fi, màn tối…")
                Button(onClick = { go(Screen.KeyMap) }) { Text("Mở Gán phím xe") }
            }
        }
        SettingsCat.XIAOZHI -> {
            SettingCard("Trợ lý Xiaozhi") {
                Text("Kích hoạt, địa chỉ Nhà / Công ty, lệnh tùy chỉnh, độ nhạy micro.")
                Button(onClick = { go(Screen.Assistant) }) { Text("Mở cài đặt Xiaozhi") }
            }
            SettingCard("Xiaozhi làm được gì") { XiaozhiGuideList(light = false, scroll = false) }
        }
        SettingsCat.ALERT -> {
            SettingCard("Cảnh báo cửa") { AlertSection() }
            SettingCard("Bảng tín hiệu nổi và điện áp") { SignalPanelSection() }
        }
        SettingsCat.MESSAGE -> {
            SettingCard("Đọc tin nhắn") { MessageReadSection() }
            SettingCard("Kết nối điện thoại") { MessageLinkSection() }
        }
        SettingsCat.MUSIC -> {
            SettingCard("Nhạc và chuyến đi") { MusicAndTrip() }
            SettingCard("Cảnh báo xăng") { FuelVoiceSection() }
        }
        SettingsCat.NIGHT -> SettingCard("Màn tối") { NightSection(go) }
        SettingsCat.CAR -> {
            SettingCard("OBD2") {
                Text("Bộ ELM327: thông số động cơ, tốc độ, xăng, widget.")
                Button(onClick = { go(Screen.Obd) }) { Text("Mở OBD2") }
                OutlinedButton(onClick = { go(Screen.Dashboard) }) { Text("Bảng đồng hồ cũ") }
            }
            SettingCard("Bluetooth") { BluetoothCard() }
            SettingCard("Điều hòa") { AirControlCard() }
        }
        SettingsCat.SYSTEM -> {
            SettingCard("Trạng thái và quyền") { StatusSection() }
            SettingCard("Cập nhật") { UpdateCard() }
            SettingCard("Chạy cùng màn") { AutostartCard() }
            SettingCard(if (SystemMode.isSysBuild) "Bản hệ thống (đang dùng)" else "Bản hệ thống") { SystemEditionSettings() }
        }
        SettingsCat.STORE -> {
            SettingCard("Kho ứng dụng") { AppStoreSection() }
        }
        SettingsCat.TOOLS -> {
            SettingCard("Dò mã, debug, chẩn đoán") { ToolsSection(go) }
            SettingCard("Nâng cao") { AdvancedSection() }
        }
    }
}
