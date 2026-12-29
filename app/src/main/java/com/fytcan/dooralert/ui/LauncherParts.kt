package com.fytcan.dooralert.ui

import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import com.fytcan.core.SwitchTarget
import com.fytcan.dooralert.launcher.Switcher
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fytcan.core.AirFrame
import com.fytcan.core.Climate
import com.fytcan.core.ConnectionState
import com.fytcan.core.DashData
import com.fytcan.core.DashValue
import com.fytcan.core.Dashboard
import com.fytcan.core.Dock
import com.fytcan.core.DockSlot
import com.fytcan.core.Door
import com.fytcan.core.Fuel
import com.fytcan.core.FuelBand
import com.fytcan.core.NightAuto
import com.fytcan.core.RaiseFrame
import com.fytcan.core.assistant.SavedPlace
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.alert.DoorAlertService
import com.fytcan.dooralert.assistant.AssistantPrefs
import com.fytcan.dooralert.assistant.AssistantService
import com.fytcan.dooralert.launcher.AppEntry
import com.fytcan.dooralert.launcher.Apps
import com.fytcan.dooralert.launcher.FiestaTop
import com.fytcan.dooralert.launcher.FuelMonitor
import com.fytcan.dooralert.launcher.FuelLearn
import com.fytcan.dooralert.launcher.GpsSpeed
import com.fytcan.dooralert.launcher.LIcons
import com.fytcan.dooralert.launcher.LauncherBus
import com.fytcan.dooralert.launcher.LauncherPrefs
import com.fytcan.dooralert.launcher.Nav
import com.fytcan.dooralert.launcher.Music
import com.fytcan.dooralert.launcher.NowPlaying
import com.fytcan.dooralert.launcher.TripMonitor
import androidx.compose.foundation.layout.heightIn
import android.content.Context
import com.fytcan.dooralert.launcher.NetControl
import com.fytcan.dooralert.launcher.PinnedPip
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.fytcan.core.TripMeter
import com.fytcan.core.FuelSource
import com.fytcan.core.TripRecorder
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.fytcan.dooralert.debug.LiveBoard
import com.fytcan.dooralert.obd.ObdManager
import com.fytcan.dooralert.update.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Phần màn chính tách từ LauncherScreen.kt (Trợ giúp, cột phải bố cục Gọn, dock, ngăn app, màn tối).

// ───────────────────────── Trợ giúp ─────────────────────────

/** Một tính năng trong bảng Trợ giúp: giới thiệu ngắn + lối tắt. */
internal data class HelpItem(val icon: ImageVector, val tint: Color, val title: String, val text: String, val action: String, val run: () -> Unit)

/**
 * Bảng Trợ giúp: tab "Trợ lý A.I" (cách dùng + bảng lệnh mẫu) và tab "Tính năng launcher"
 * (mỗi tính năng một dòng giới thiệu và nút lối tắt mở thẳng chỗ đó). Chạm ra ngoài hoặc Back để đóng.
 */
@Composable
internal fun HelpModal(onClose: () -> Unit, go: (Screen) -> Unit, openDrawer: () -> Unit, askHome: () -> Unit) {
    val ctx = LocalContext.current
    var tab by remember { mutableStateOf(0) }
    BackHandler(onBack = onClose)
    fun settings(cat: String) { onClose(); LauncherBus.settingsCat.value = cat; go(Screen.LauncherSettings) }
    val items = listOf(
        HelpItem(LIcons.Right, LCyan, "Chuyển nhanh khung giữa",
            "Một phím xe xoay vòng YouTube Music → Maps → Radio → Đồng hồ ngay trong khung giữa. Trợ lý cũng chuyển được.",
            "Thử chuyển") { onClose(); Switcher.next(ctx) },
        HelpItem(LIcons.Music, Color(0xFFA78BFA), "Radio trực tuyến",
            "VOV, VOH, đài tỉnh; chọn kênh ngay trong khung giữa. Nói \"mở VOV giao thông\" cũng được.",
            "Mở Radio") { onClose(); Switcher.go(ctx, SwitchTarget.RADIO) },
        HelpItem(LIcons.Speed, Color(0xFFFBBF24), "Bảng đồng hồ",
            "Đồng hồ tốc độ và vòng tua lớn (OBD), thay cho khung nhạc.",
            "Mở đồng hồ") { onClose(); Switcher.go(ctx, SwitchTarget.GAUGES) },
        HelpItem(LIcons.Home, LOk, "Dẫn đường nhanh",
            "Về nhà, Công ty, Cây xăng gần nhất: một chạm mở Google Maps. Giữ ô để đổi địa chỉ.",
            "Đặt địa chỉ nhà") { onClose(); askHome() },
        HelpItem(LIcons.Grid, Color(0xFFC084FC), "Ứng dụng & 4 app nhanh",
            "Nút Ứng dụng mở tất cả app. 4 ô app nhanh: chạm để mở, giữ để đổi app.",
            "Mở Ứng dụng") { onClose(); openDrawer() },
        HelpItem(LIcons.Fuel, Color(0xFFF59E0B), "Chuyến đi & xăng",
            "Nổ máy bắt đầu chuyến, tắt máy hiện tổng kết. \"Còn đi được\" theo mức tiêu hao tự học từ OBD.",
            "Cài đặt xăng") { settings("MUSIC") },
        HelpItem(LIcons.Moon, Color(0xFF93C5FD), "Màn tối",
            "Màn đen chỉ còn đồng hồ, tự bật khi lâu không chạm (tùy chọn). Chạm để thoát.",
            "Bật màn tối") { onClose(); LauncherBus.night.value = true },
        HelpItem(LIcons.Warn, LBad, "Cảnh báo cửa",
            "Cửa, cốp, capo mở thì hiện cảnh báo và bíp tới khi đóng; chạy nhanh thì bíp dồn.",
            "Cài đặt cảnh báo") { settings("ALERT") },
        HelpItem(LIcons.Right, Color(0xFF60A5FA), "Gán phím vô lăng",
            "Gán phím xe cho trợ lý, chuyển nhanh, Radio, Wi-Fi, màn tối…",
            "Gán phím") { onClose(); go(Screen.KeyMap) },
        HelpItem(LIcons.Grid, Color(0xFF22D3EE), "Kho ứng dụng",
            "Cài và cập nhật app cho màn (vd. Radio Việt) qua mạng, không cần USB.",
            "Mở kho") { settings("STORE") },
        HelpItem(LIcons.Gear, LLo, "Cập nhật & hệ thống",
            "DoorAlert tự kiểm bản mới và hỏi cài khi xe đứng yên.",
            "Mở cài đặt") { settings("SYSTEM") },
    )
    Box(
        Modifier.fillMaxSize().background(Color(0xCC000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.width(1060.dp).heightIn(max = 620.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF10161D))
                .border(1.dp, LEdge, RoundedCornerShape(24.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(22.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(LIcons.Help, null, tint = LCyan, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Text("Trợ giúp", color = LHi, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(20.dp))
                listOf("Trợ lý A.I", "Tính năng launcher").forEachIndexed { i, t ->
                    Box(
                        Modifier.padding(end = 8.dp).clip(RoundedCornerShape(50)).background(if (tab == i) LCyan else LTile)
                            .clickable { tab = i }.padding(horizontal = 18.dp, vertical = 9.dp),
                    ) { Text(t, color = if (tab == i) LBg else LHi, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                }
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(44.dp).clip(CircleShape).background(LTile).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                    Icon(LIcons.Plus, "Đóng", tint = LLo, modifier = Modifier.size(22.dp).rotate(45f))
                }
            }
            Spacer(Modifier.height(14.dp))
            if (tab == 0) {
                Text(
                    "Chạm nút micro (hoặc phím vô lăng đã gán) rồi nói khi nghe tiếng \"ting\". Nhạc tự tạm dừng và phát lại khi trợ lý nói xong. " +
                        "Nói tự nhiên, không cần đúng từng chữ. Vài câu mẫu:",
                    color = LLo, fontSize = 15.sp,
                )
                Spacer(Modifier.height(10.dp))
                XiaozhiGuideList(light = true, modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.clip(RoundedCornerShape(50)).background(LCyan)
                        .clickable { onClose(); AssistantService.talk(ctx) }.padding(horizontal = 18.dp, vertical = 10.dp)) {
                        Text("Nói thử ngay", color = LBg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(Modifier.clip(RoundedCornerShape(50)).background(LTile)
                        .clickable { settings("XIAOZHI") }.padding(horizontal = 18.dp, vertical = 10.dp)) {
                        Text("Cài đặt trợ lý (micro, lệnh riêng)", color = LHi, fontSize = 15.sp)
                    }
                }
            } else {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { HelpCard(it, Modifier.weight(1f)) }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun HelpCard(it: HelpItem, modifier: Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(16.dp)).background(LPanel).border(1.dp, LEdge, RoundedCornerShape(16.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(it.tint.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(it.icon, null, tint = it.tint, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(it.title, color = LHi, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(it.text, color = LLo, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.clip(RoundedCornerShape(50)).background(LTile).border(1.dp, LEdge, RoundedCornerShape(50))
            .clickable(onClick = it.run).padding(horizontal = 14.dp, vertical = 8.dp)) {
            Text(it.action, color = LCyan, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

// ───────────────────────── Bố cục Gọn: cột phải (không có hàng dock) ─────────────────────────

/**
 * Cột phải của bố cục Gọn: trợ lý Xiaozhi (to, dễ bấm) + Wi-Fi / phát Wi-Fi, dẫn đường nhanh,
 * 4 app nhanh (ô dock 1–4, sửa như dock) và thẻ chuyến đi. Hàng dock dưới cùng bỏ đi để khung giữa cao hơn.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CompactSide(fuelPct: Double?, edit: Boolean, onAskPlace: (SavedPlace) -> Unit, onAllApps: () -> Unit, modifier: Modifier) {
    val ctx = LocalContext.current
    val prefs = LauncherPrefs.get(ctx)
    val places by AssistantPrefs.get(ctx).places.collectAsState()
    val slots by prefs.dock.collectAsState()
    val trip by TripMonitor.state.collectAsState()
    var picking by remember { mutableStateOf<Int?>(null) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Trợ lý: chạm để nói, giữ để xem bảng lệnh.
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(LPanel).border(1.dp, LEdge, RoundedCornerShape(20.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(LCyan.copy(alpha = 0.12f))
                    .combinedClickable(onClick = { AssistantService.talk(ctx) }, onLongClick = { LauncherBus.help.value = true })
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(64.dp).clip(CircleShape).background(LCyan), contentAlignment = Alignment.Center) {
                    Icon(LIcons.Mic, "Xiaozhi", tint = LBg, modifier = Modifier.size(32.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Trợ lý A.I", color = LHi, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text("Chạm để nói · giữ để xem trợ giúp", color = LLo, fontSize = 12.sp, maxLines = 1)
                }

            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NetPill(LIcons.Wifi, "Dùng Wi-Fi", NetControl::wifiOn, Modifier.weight(1f)) { NetControl.setWifi(ctx, !NetControl.wifiOn(ctx)) }
                NetPill(LIcons.Hotspot, "Phát Wi-Fi", NetControl::hotspotOn, Modifier.weight(1f)) { NetControl.setHotspot(ctx, !NetControl.hotspotOn(ctx)) }
            }
        }
        // Đi đâu: 4 địa điểm (chạm dẫn đường, giữ sửa địa chỉ).
        val home = places[SavedPlace.HOME].orEmpty().trim()
        val work = places[SavedPlace.WORK].orEmpty().trim()
        val school = places[SavedPlace.SCHOOL].orEmpty().trim()
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SmallTile(LIcons.Home, LOk, "Về nhà", Modifier.weight(1f), onLong = { onAskPlace(SavedPlace.HOME) }) {
                if (home.isEmpty()) onAskPlace(SavedPlace.HOME) else Nav.to(ctx, home)
            }
            SmallTile(LIcons.Nav, Color(0xFF60A5FA), "Công ty", Modifier.weight(1f), onLong = { onAskPlace(SavedPlace.WORK) }) {
                if (work.isEmpty()) onAskPlace(SavedPlace.WORK) else Nav.to(ctx, work)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SmallTile(LIcons.School, Color(0xFFF472B6), "Trường", Modifier.weight(1f), onLong = { onAskPlace(SavedPlace.SCHOOL) }) {
                if (school.isEmpty()) onAskPlace(SavedPlace.SCHOOL) else Nav.to(ctx, school)
            }
            SmallTile(LIcons.Fuel, Color(0xFFFBBF24), "Cây xăng", Modifier.weight(1f)) { Nav.findGas(ctx) }
        }
        // 4 app nhanh (ô dock 1–4, chạm mở, giữ để đổi) + nút Tất cả.
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(LPanel).border(1.dp, LEdge, RoundedCornerShape(20.dp))
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            for (i in 0 until 4) DockItem(slots[i], edit, onAllApps, onEdit = { picking = i }, width = 60.dp)
            DockItem(DockSlot.AllApps, false, onAllApps, onEdit = onAllApps, width = 60.dp)
        }
        // Chuyến đi: "Còn đi được" chữ lớn, ba số phụ bên dưới.
        Column(
            Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(20.dp)).background(LPanel)
                .border(1.dp, LEdge, RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            val learn by FuelLearn.state.collectAsState()
            val l100 = remember(learn) { FuelLearn.effective(ctx) }
            val range = fuelPct?.let { TripMeter.rangeKm(it, prefs.tankLiters.toDouble(), l100) }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(range?.let { "~%.0f".format(it) } ?: "—", color = LHi, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 36.sp)
                Text(" km", color = LLo, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 4.dp))
                Spacer(Modifier.weight(1f))
                Text("CHUYẾN ĐI", color = LSky, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(bottom = 6.dp))
            }
            Text(if (learn.learned != null) "Còn đi được · %.1f L/100 km".format(l100) else "Còn đi được", color = LLo, fontSize = 12.sp)
            Row {
                val m = trip.drivingMs / 60_000
                TripStat("%.1f".format(trip.km), "km", "Đã đi", Modifier.weight(1f))
                TripStat("%d:%02d".format(m / 60, m % 60), "", "Thời gian", Modifier.weight(1f))
                TripStat(trip.avgKmh?.let { "%.0f".format(it) } ?: "—", "km/h", "Trung bình", Modifier.weight(1.1f))
            }
        }
    }
    picking?.let { idx ->
        AppPicker(
            title = "Chọn app cho ô ${idx + 1}",
            onPick = { prefs.setDockSlot(idx, it); picking = null },
            onClose = { picking = null },
        )
    }
}

/** Ô dẫn đường nhỏ: biểu tượng + tên trên một hàng (bố cục Gọn). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SmallTile(icon: ImageVector, tint: Color, title: String, modifier: Modifier, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    Row(
        modifier.height(60.dp).clip(RoundedCornerShape(16.dp)).background(LTile).border(1.dp, Color(0xFF2E3B4B), RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLong).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(title, color = LHi, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Nút bật/tắt mạng dạng viên (bố cục Gọn): sáng khi bật, đọc lại trạng thái mỗi 2 s. */
@Composable
internal fun NetPill(icon: ImageVector, label: String, isOn: (Context) -> Boolean, modifier: Modifier, toggle: () -> String) {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(isOn(ctx)) }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(tick) { while (true) { on = isOn(ctx); delay(2_000) } }
    Row(
        modifier.height(48.dp).clip(RoundedCornerShape(50)).background(if (on) LCyan.copy(alpha = 0.22f) else LTile)
            .border(1.5.dp, if (on) LCyan else LEdge, RoundedCornerShape(50))
            .clickable {
                val msg = toggle()
                android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show()
                tick++
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, label, tint = if (on) LCyan else LLo, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        // Đang bật thì sáng màu (không thêm chữ, để "Dùng Wi-Fi" và "Phát Wi-Fi" cân nhau).
        Text(label, color = if (on) LCyan else LLo, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Nút tròn nhỏ bật/tắt mạng cạnh micro: sáng khi đang bật, đọc lại trạng thái mỗi 2 s. */
@Composable
internal fun NetButton(icon: ImageVector, label: String, isOn: (Context) -> Boolean, toggle: () -> String) {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(isOn(ctx)) }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(tick) { while (true) { on = isOn(ctx); delay(2_000) } }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(56.dp).clip(CircleShape).background(if (on) LCyan.copy(alpha = 0.22f) else LTile)
                .border(1.5.dp, if (on) LCyan else LEdge, CircleShape)
                .clickable {
                    val msg = toggle()
                    android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show()
                    tick++
                },
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, tint = if (on) LCyan else LLo, modifier = Modifier.size(26.dp)) }
        Text(label + if (on) " · bật" else "", color = if (on) LCyan else LLo, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DockItem(slot: DockSlot, edit: Boolean, onAllApps: () -> Unit, onEdit: () -> Unit, width: Dp = 84.dp) {
    val ctx = LocalContext.current
    val pkg = remember(slot) { Dock.resolve(slot) { Apps.installed(ctx, it) } }
    val label = when {
        slot is DockSlot.AllApps -> if (width < 84.dp) "Tất cả" else "Tất cả app"
        pkg != null -> remember(pkg) { Apps.label(ctx, pkg) }
        else -> "Trống"
    }
    Column(
        Modifier.width(width).combinedClickable(
            onClick = {
                when {
                    edit -> onEdit()
                    slot is DockSlot.AllApps -> onAllApps()
                    // Bluetooth / Radio / nhạc USB của FYT: chọn nguồn cho ô giữa thay vì mở app toàn màn.
                    pkg != null && com.fytcan.core.MusicSlot.forPackage(pkg) != null ->
                        com.fytcan.dooralert.launcher.MusicSource.select(ctx, com.fytcan.core.MusicSlot.forPackage(pkg)!!)
                    pkg != null -> Apps.launch(ctx, pkg)
                    else -> onEdit()
                }
            },
            onLongClick = onEdit,
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(LTile)
                .border(if (edit) 2.dp else 1.dp, if (edit) LCyan else Color(0xFF2E3B4B), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            when {
                slot is DockSlot.AllApps -> Icon(LIcons.Grid, null, tint = LHi, modifier = Modifier.size(28.dp))
                pkg != null -> AppIcon(pkg, 40.dp)
                else -> Icon(LIcons.Plus, null, tint = LLo, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = Color(0xFFC9D3DE), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun AppIcon(pkg: String, size: Dp) {
    val ctx = LocalContext.current
    val bmp = remember(pkg) { Apps.icon(ctx, pkg) }
    if (bmp != null) Image(bmp, null, Modifier.size(size))
    else Icon(LIcons.Grid, null, tint = LLo, modifier = Modifier.size(size * 0.6f))
}

@Composable
internal fun AppPicker(title: String, onPick: (DockSlot) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.IO) { Apps.list(ctx) } }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.width(620.dp).height(600.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF10161D))
                .border(1.dp, LEdge, RoundedCornerShape(20.dp)).padding(20.dp),
        ) {
            Text(title, color = LHi, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PickChip("Tất cả app") { onPick(DockSlot.AllApps) }
                PickChip("Để trống") { onPick(DockSlot.Empty) }
            }
            Spacer(Modifier.height(12.dp))
            LazyVerticalGrid(GridCells.Fixed(5), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(apps, key = { it.component.flattenToString() }) { a ->
                    AppCell(a) { onPick(DockSlot.App(listOf(a.pkg))) }
                }
            }
        }
    }
}

@Composable
internal fun PickChip(text: String, onClick: () -> Unit) {
    Box(
        Modifier.height(40.dp).clip(RoundedCornerShape(10.dp)).background(LTile).clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = LHi, fontSize = 15.sp) }
}

@Composable
internal fun AppCell(a: AppEntry, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIcon(a.pkg, 52.dp)
        Spacer(Modifier.height(6.dp))
        Text(a.label, color = Color(0xFFC9D3DE), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ───────────────────────── Ngăn tất cả app ─────────────────────────

@Composable
internal fun AllAppsDrawer(onClose: () -> Unit) {
    val ctx = LocalContext.current
    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var q by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.IO) { Apps.list(ctx) } }
    val shown = remember(apps, q) {
        val k = com.fytcan.core.assistant.Vn.fold(q.trim())
        if (k.isEmpty()) apps else apps.filter { com.fytcan.core.assistant.Vn.fold(it.label).contains(k) }
    }
    Column(
        Modifier.fillMaxSize().background(Color(0xF20B0F14))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .padding(horizontal = 32.dp, vertical = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Tất cả app", color = LHi, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(24.dp))
            OutlinedTextField(
                value = q, onValueChange = { q = it }, singleLine = true,
                placeholder = { Text("Tìm app", color = LLo) },
                leadingIcon = { Icon(LIcons.Search, null, tint = LLo) },
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = LHi, unfocusedTextColor = LHi,
                    focusedBorderColor = LCyan, unfocusedBorderColor = LEdge),
                modifier = Modifier.width(420.dp),
            )
            Spacer(Modifier.weight(1f))
            SquareButton(LIcons.Close, LHi, onClose)
        }
        Spacer(Modifier.height(16.dp))
        LazyVerticalGrid(GridCells.Adaptive(110.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items(shown, key = { it.component.flattenToString() }) { a ->
                AppCell(a) { onClose(); Apps.launch(ctx, a.component) }
            }
        }
    }
}

// ───────────────────────── Cảnh báo xăng ─────────────────────────

@Composable
internal fun FuelBanner(pct: Double, modifier: Modifier) {
    val ctx = LocalContext.current
    Row(
        modifier.height(64.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF3B0A14))
            .border(2.dp, LBad, RoundedCornerShape(16.dp)).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(LIcons.Warn, null, tint = LBad, modifier = Modifier.size(30.dp))
        Column(Modifier.weight(1f)) {
            Text("Sắp hết xăng: còn %.0f%%".format(pct), color = Color(0xFFFFE4E6), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("Nhắc lại bằng giọng nói khi xuống 5%.", color = Color(0xFFFDA4AF), fontSize = 14.sp)
        }
        Row(
            Modifier.height(44.dp).clip(RoundedCornerShape(12.dp)).background(LBad)
                .clickable {
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode("cây xăng")))
                            .setPackage(Dock.MAPS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }.padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(LIcons.Nav, null, tint = Color.White, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Tìm cây xăng", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Box(
            Modifier.height(44.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, Color(0xFFFDA4AF), RoundedCornerShape(12.dp))
                .clickable { FuelMonitor.dismiss() }.padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Đã biết", color = Color(0xFFFFE4E6), fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
    }
}

// ───────────────────────── Màn tối ─────────────────────────

@Composable
internal fun NightScreen(d: DashData, fuelPct: Double?, now: Date, fuelWarn: Boolean, onWake: () -> Unit) {
    val st = d.air?.let { Climate.decode(it.data) }
    Column(
        Modifier.fillMaxSize().background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onWake),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(SimpleDateFormat("HH:mm", Locale.US).format(now), color = Color(0xFFD6DEE7), fontSize = 220.sp,
            fontWeight = FontWeight.Light, lineHeight = 220.sp)
        Text(SimpleDateFormat("EEEE, dd 'tháng' MM", Locale("vi", "VN")).format(now).replaceFirstChar { it.uppercase() },
            color = Color(0xFF6B7785), fontSize = 24.sp)
        Spacer(Modifier.height(40.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
            NightStat(LIcons.Speed, d.speed?.let { "%.0f km/h".format(it.value) } ?: "—")
            NightStat(LIcons.Snow, if (st != null && st.power) Climate.tempText(st.tempLeft) + "°" else "—",
                if (st != null && st.power && !st.ac) LOrange else Color(0xFF9AA6B2))
            NightStat(LIcons.Outside, d.outside?.let { "%.0f°".format(it.value) } ?: "—")
            NightStat(LIcons.Fuel, fuelPct?.let { "%.0f%%".format(it) } ?: "—",
                fuelPct?.let { bandColor(Fuel.band(it)) } ?: Color(0xFF9AA6B2))
        }
        val warns = buildList {
            if (d.openDoors.isNotEmpty()) add(Door.entries.filter { it in d.openDoors }.joinToString(", ") { it.labelVi } + " đang mở")
            if (fuelWarn && fuelPct != null) add("Sắp hết xăng: còn %.0f%%".format(fuelPct))
        }
        for (w in warns) {
            Spacer(Modifier.height(20.dp))
            Row(
                Modifier.clip(RoundedCornerShape(12.dp)).border(1.dp, LBad, RoundedCornerShape(12.dp))
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(LIcons.Warn, null, tint = LBad, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(w, color = Color(0xFFFDA4AF), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(36.dp))
        Text("Chạm bất kỳ đâu để mở lại", color = Color(0xFF3E4955), fontSize = 14.sp)
    }
}

@Composable
internal fun NightStat(icon: ImageVector, text: String, color: Color = Color(0xFF9AA6B2)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = color, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, color = color, fontSize = 26.sp, fontWeight = FontWeight.Bold)
    }
}
