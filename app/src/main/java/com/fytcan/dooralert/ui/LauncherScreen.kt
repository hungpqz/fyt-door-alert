package com.fytcan.dooralert.ui

import android.app.Activity
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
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
import com.fytcan.core.CellKind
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
import com.fytcan.dooralert.launcher.GpsSpeed
import com.fytcan.dooralert.launcher.LIcons
import com.fytcan.dooralert.launcher.LauncherBus
import com.fytcan.dooralert.launcher.LauncherPrefs
import com.fytcan.dooralert.launcher.Nav
import com.fytcan.dooralert.launcher.OsmMap
import com.fytcan.dooralert.launcher.Widgets
import com.fytcan.dooralert.debug.LiveBoard
import com.fytcan.dooralert.obd.ObdManager
import com.fytcan.dooralert.update.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Bảng màu theo bản nháp đã duyệt (nền tối, nhấn xanh ngọc).
private val LBg = Color(0xFF0B0F14)
private val LPanel = Color(0xFF151B23)
private val LEdge = Color(0xFF243040)
private val LTile = Color(0xFF1C2530)
private val LHi = Color(0xFFE8EEF5)
private val LLo = Color(0xFF8B98A8)
private val LCyan = Color(0xFF22D3EE)
private val LSky = Color(0xFF7DD3FC)
private val LOk = Color(0xFF34D399)
private val LOrange = Color(0xFFFB923C)
private val LBad = Color(0xFFF43F5E)
private val LStale = Color(0xFFFACC15)

private fun bandColor(b: FuelBand) = when (b) {
    FuelBand.GREEN -> Color(0xFF34D399)
    FuelBand.YELLOW -> Color(0xFFFACC15)
    FuelBand.ORANGE -> Color(0xFFFB923C)
    FuelBand.RED -> LBad
}

/**
 * Màn HOME (launcher): thanh trạng thái icon, khối xe (tốc độ + cửa), lưới widget, dock
 * 4 app + Xiaozhi + 4 app. Có màn tối, cảnh báo xăng, chế độ sửa và ngăn tất cả app.
 * Dữ liệu xe chỉ đọc (OBD + hộp Raise), như dashboard cũ.
 */
@Composable
fun LauncherScreen(go: (Screen) -> Unit) {
    // Bố cục vẽ theo khung 1280 × 720 của bản nháp. Máy đặt DPI khác (ví dụ 240) thì co giãn
    // mật độ cho đúng tỉ lệ thiết kế, không để chữ và ô tràn màn.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val base = LocalDensity.current
        val widthPx = with(base) { maxWidth.toPx() }
        val heightPx = with(base) { maxHeight.toPx() }
        val scale = minOf(widthPx / 1280f, heightPx / 720f).coerceAtLeast(0.5f)
        CompositionLocalProvider(LocalDensity provides Density(scale, 1f)) {
            LauncherContent(go)
        }
    }
}

@Composable
private fun LauncherContent(go: (Screen) -> Unit) {
    val ctx = LocalContext.current
    val prefs = LauncherPrefs.get(ctx)
    val source = Graph.source(ctx)
    val board = Graph.board(ctx)
    val profile by Graph.profiles(ctx).profile.collectAsState()
    val update by Updater.state.collectAsState()
    val night by LauncherBus.night.collectAsState()
    val editReq by LauncherBus.edit.collectAsState()
    val fuel by FuelMonitor.state.collectAsState()
    val nightAuto by prefs.nightAuto.collectAsState()

    DisposableEffect(profile) {
        val keys = LiveBoard.keys(profile)
        source.start()
        source.listen(keys)
        onDispose { source.stopListening(keys) }
    }
    LaunchedEffect(Unit) { if (update is Updater.State.Idle) Updater.check(ctx) }
    // Tốc độ GPS khi chưa có OBD: xin quyền vị trí một lần, nghe GPS khi màn chính đang mở.
    var gpsOk by remember { mutableStateOf(GpsSpeed.granted(ctx)) }
    val askGps = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { gpsOk = it }
    LaunchedEffect(Unit) { if (!gpsOk) runCatching { askGps.launch(android.Manifest.permission.ACCESS_FINE_LOCATION) } }
    DisposableEffect(gpsOk) {
        if (gpsOk) GpsSpeed.start(ctx)
        onDispose { if (gpsOk) GpsSpeed.stop(ctx) }
    }

    var data by remember { mutableStateOf<DashData?>(null) }
    var now by remember { mutableStateOf(Date()) }
    var lastTouch by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var edit by remember { mutableStateOf(false) }
    var drawer by remember { mutableStateOf(false) }
    LaunchedEffect(editReq) { if (editReq) { edit = true; LauncherBus.edit.value = false } }
    // Yêu cầu từ phím xe / trợ lý: mở ngăn app, hộp tìm bài, hỏi địa chỉ.
    var askPlace by remember { mutableStateOf<SavedPlace?>(null) }
    var musicSearch by remember { mutableStateOf(false) }
    val drawerReq by LauncherBus.drawer.collectAsState()
    val musicReq by LauncherBus.musicSearch.collectAsState()
    val placeReq by LauncherBus.askPlace.collectAsState()
    LaunchedEffect(drawerReq) { if (drawerReq) { drawer = true; LauncherBus.drawer.value = false } }
    LaunchedEffect(musicReq) { if (musicReq) { musicSearch = true; LauncherBus.musicSearch.value = false } }
    LaunchedEffect(placeReq) {
        placeReq?.let { id -> askPlace = SavedPlace.entries.firstOrNull { it.id == id }; LauncherBus.askPlace.value = null }
    }

    LaunchedEffect(Unit) {
        var n = 0
        while (true) {
            val t = System.currentTimeMillis()
            val obd = ObdManager.values.value.mapValues { it.value.value to it.value.timeMs }
            val air = board.frame(RaiseFrame.CMD_AIR)?.let { (f, at) -> AirFrame(f.data, t - at) }
            data = Dashboard.build(
                obd = obd,
                obdConnected = ObdManager.conn.value is ObdManager.Conn.Connected,
                canConnected = source.connection.value == ConnectionState.Connected,
                air = air,
                canSpeed = board.speed() ?: DoorAlertService.speed.value,
                canVoltage = board.voltage()?.first,
                reverse = board.reverse(),
                openDoors = DoorAlertService.openDoors.value,
                nowMs = t,
                gpsSpeed = GpsSpeed.speed.value,
            )
            if (n++ % 5 == 0) {
                now = Date(t)
                if (!LauncherBus.night.value && !edit && !drawer &&
                    NightAuto.shouldEnter(prefs.nightAuto.value, lastTouch, t)) LauncherBus.night.value = true
            }
            delay(200)
        }
    }
    // Màn tối: giảm độ sáng cửa sổ (không cần quyền hệ thống), trả lại khi thoát.
    val activity = ctx as? Activity
    LaunchedEffect(night) {
        activity?.window?.let { w ->
            val a = w.attributes
            a.screenBrightness = if (night) prefs.nightBrightness / 100f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            w.attributes = a
        }
    }
    BackHandler(enabled = edit || drawer || night) {
        when {
            night -> LauncherBus.night.value = false
            drawer -> drawer = false
            else -> edit = false
        }
    }

    val d = data ?: Dashboard.build(emptyMap(), false, false, null, null, null, emptySet(), 0)
    val fuelPct = fuel.pct ?: d.fuel?.value
    val gearAlert = !Settings.canDrawOverlays(ctx) || update is Updater.State.Available

    Box(
        Modifier.fillMaxSize().background(LBg).pointerInput(Unit) {
            // Ghi lại lần chạm cuối (không ăn sự kiện) cho màn tối tự bật.
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial)
                    lastTouch = System.currentTimeMillis()
                }
            }
        },
    ) {
        Column(Modifier.fillMaxSize()) {
            StatusBar(d, fuelPct, now, gearAlert,
                onNight = { LauncherBus.night.value = true },
                onSettings = { go(Screen.LauncherSettings) },
                onLongClock = { edit = true })
            Row(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CarCard(d, Modifier.width(260.dp).fillMaxHeight())
                ZoneArea(edit, onAskPlace = { askPlace = it }, onSearch = { musicSearch = true },
                    Modifier.weight(1f).fillMaxHeight())
            }
            DockBar(edit, onAllApps = { drawer = true })
        }
        if (fuelPct != null && fuel.warning && !fuel.dismissed && !night) {
            FuelBanner(fuelPct, Modifier.align(Alignment.TopEnd).padding(top = 92.dp, end = 24.dp).width(820.dp))
        }
        if (edit) EditBar(onDone = { edit = false }, Modifier.align(Alignment.TopStart).padding(start = 24.dp, top = 12.dp))
        if (drawer) AllAppsDrawer(onClose = { drawer = false })
        askPlace?.let { p -> PlaceDialog(p, onClose = { askPlace = null }) }
        if (musicSearch) MusicSearchDialog(onClose = { musicSearch = false })
        if (night) NightScreen(d, fuelPct, now, fuel.warning, onWake = {
            lastTouch = System.currentTimeMillis()
            LauncherBus.night.value = false
        })
    }
}

// ───────────────────────── Thanh trạng thái ─────────────────────────

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StatusBar(
    d: DashData, fuelPct: Double?, now: Date, gearAlert: Boolean,
    onNight: () -> Unit, onSettings: () -> Unit, onLongClock: () -> Unit,
) {
    val st = d.air?.let { Climate.decode(it.data) }
    val airStale = d.voltage?.stale == true
    Row(
        Modifier.fillMaxWidth().height(76.dp).padding(start = 24.dp, end = 24.dp, top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Điều hòa: bông tuyết xanh khi máy nén AC chạy, cam khi AC tắt (chỉ quạt) hoặc tắt hẳn.
        val acOn = st != null && st.power && st.ac
        StatChip(
            LIcons.Snow, if (st == null) LLo else if (acOn) LCyan else LOrange,
            when { st == null -> "—"; !st.power -> "Tắt"; else -> Climate.tempText(st.tempLeft) },
            if (st != null && st.power) "°" else "",
            if (st == null || !st.power) LLo else if (airStale) LStale else LHi,
            border = if (st != null && !acOn) Color(0xFF7C2D12) else LEdge,
        )
        FanChip(if (st != null && st.power) st.fan else 0)
        ValueChip(LIcons.Outside, Color(0xFFFCD34D), d.outside, "%.0f", "°")
        ValueChip(LIcons.Coolant, LOk, d.coolant, "%.0f", "°",
            color = d.coolant?.let { if (Dashboard.coolantLevel(it.value) == 2) LBad else if (Dashboard.coolantLevel(it.value) == 0) LSky else LOk })
        FuelChip(fuelPct, d.fuel?.stale == true)
        ValueChip(LIcons.Battery, LSky, d.voltage, "%.1f", "V",
            color = d.voltage?.let { if (Dashboard.voltLevel(it.value) == 1) LHi else LBad })
        Spacer(Modifier.weight(1f))
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier.combinedClickable(onClick = {}, onLongClick = onLongClock),
        ) {
            Text(SimpleDateFormat("HH:mm", Locale.US).format(now), color = LHi, fontSize = 40.sp,
                fontWeight = FontWeight.ExtraBold, lineHeight = 42.sp)
            Text(SimpleDateFormat("EEEE, dd/MM", Locale("vi", "VN")).format(now)
                .replaceFirstChar { it.uppercase() }, color = LLo, fontSize = 13.sp)
        }
        SquareButton(LIcons.Moon, Color(0xFFC4B5FD), onNight)
        Box {
            SquareButton(LIcons.Gear, LHi, onSettings)
            if (gearAlert) Box(Modifier.align(Alignment.TopEnd).offset(x = (-6).dp, y = 6.dp).size(10.dp).clip(CircleShape).background(LStale))
        }
    }
}

@Composable
private fun ChipBox(border: Color = LEdge, content: @Composable () -> Unit) {
    Row(
        Modifier.height(52.dp).clip(RoundedCornerShape(14.dp)).background(LPanel)
            .border(1.dp, border, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun StatChip(icon: ImageVector, iconColor: Color, value: String, unit: String, color: Color, border: Color = LEdge) {
    ChipBox(border) {
        Icon(icon, null, tint = iconColor, modifier = Modifier.size(24.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = color, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (unit.isNotEmpty()) Text(unit, color = LLo, fontSize = 13.sp, modifier = Modifier.padding(bottom = 3.dp))
        }
    }
}

@Composable
private fun ValueChip(icon: ImageVector, iconColor: Color, v: DashValue?, fmt: String, unit: String, color: Color? = null) {
    val c = when { v == null -> LLo; v.stale -> LStale; else -> color ?: LHi }
    StatChip(icon, iconColor, v?.let { fmt.format(it.value) } ?: "—", if (v != null) unit else "", c)
}

@Composable
private fun FanChip(level: Int) {
    ChipBox {
        Icon(LIcons.Fan, null, tint = LSky, modifier = Modifier.size(24.dp))
        Row(Modifier.height(24.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (i in 0 until 7) {
                Box(Modifier.width(5.dp).height((6 + i * 3).dp).clip(RoundedCornerShape(2.dp))
                    .background(if (i < level) LSky else Color(0xFF2E3B4B)))
            }
        }
    }
}

@Composable
private fun FuelChip(pct: Double?, stale: Boolean) {
    val c = when { pct == null -> LLo; stale -> LStale; else -> bandColor(Fuel.band(pct)) }
    ChipBox(border = if (pct != null && pct < Fuel.WARN_PCT) LBad else LEdge) {
        Icon(LIcons.Fuel, null, tint = c, modifier = Modifier.size(24.dp))
        BoxWithConstraints(Modifier.width(150.dp).height(18.dp), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF26303C)))
            if (pct != null) Box(Modifier.fillMaxWidth((pct / 100).toFloat().coerceIn(0.03f, 1f)).height(12.dp)
                .clip(RoundedCornerShape(6.dp)).background(c))
            // Vạch mốc 10 %.
            Box(Modifier.offset(x = maxWidth * 0.1f).width(2.dp).height(18.dp).background(LLo))
        }
        Text(pct?.let { "%.0f%%".format(it) } ?: "—", color = c, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SquareButton(icon: ImageVector, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(LPanel)
            .border(1.dp, LEdge, RoundedCornerShape(14.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp)) }
}

// ───────────────────────── Khối xe ─────────────────────────

@Composable
private fun CarCard(d: DashData, modifier: Modifier) {
    val open = d.openDoors
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(LPanel)
            .border(1.dp, if (open.isEmpty()) LEdge else LBad, RoundedCornerShape(20.dp))
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(d.speed?.let { "%.0f".format(it.value) } ?: "—",
                color = if (d.speed?.stale == true) LStale else LHi,
                fontSize = 84.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 84.sp)
            Spacer(Modifier.width(8.dp))
            Text("km/h", color = LLo, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 12.dp))
        }
        Text(if (d.reverse) "R · Số lùi" else d.speedSource?.let { "Tốc độ · $it" } ?: "Chưa có tốc độ (OBD / GPS)",
            color = if (d.reverse) LStale else LLo, fontSize = if (d.reverse) 14.sp else 12.sp, fontWeight = FontWeight.Bold)
        FiestaTop(open, Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp))
        val msg = when {
            open.isEmpty() -> "Tất cả cửa đã đóng"
            open.size == 1 -> "${open.first().labelVi} đang mở"
            else -> "${open.size} cửa đang mở"
        }
        Text(msg, color = if (open.isEmpty()) LOk else LBad, fontSize = 17.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ───────────────────────── Widget (bố cục 2: vùng bản đồ + vùng nhạc) ─────────────────────────

private class PendingWidget(val id: Int, val info: AppWidgetProviderInfo, val zone: String)

/**
 * Hai vùng cố định theo bản nháp 2: bản đồ (nút Về nhà / Công ty + widget Google Maps) và nhạc
 * (ô tìm bài + widget YouTube Music "Đã phát gần đây"). Mỗi vùng giữ một widget, đổi được khi sửa.
 */
@Composable
private fun ZoneArea(edit: Boolean, onAskPlace: (SavedPlace) -> Unit, onSearch: () -> Unit, modifier: Modifier) {
    val ctx = LocalContext.current
    val prefs = LauncherPrefs.get(ctx)
    val zones by prefs.zones.collectAsState()
    val host = Widgets.host(ctx)
    val mgr = Widgets.manager(ctx)
    var pending by remember { mutableStateOf<PendingWidget?>(null) }
    var pickerFor by remember { mutableStateOf<String?>(null) }

    // Lưới cũ (0.12): giữ widget Google Maps đã đặt, bỏ widget khác (YT Music một dòng không chọn được bài).
    LaunchedEffect(Unit) {
        if (prefs.zonesMigrated) return@LaunchedEffect
        for (c in prefs.grid().cells) {
            if (c.kind != CellKind.APP_WIDGET) continue
            val info = runCatching { mgr.getAppWidgetInfo(c.id) }.getOrNull()
            if (info?.provider?.packageName == Dock.MAPS && prefs.zones.value[LauncherPrefs.ZONE_MAP] == -1) {
                prefs.setZone(LauncherPrefs.ZONE_MAP, c.id)
            } else runCatching { host.deleteAppWidgetId(c.id) }
        }
        prefs.zonesMigrated = true
    }

    fun place(p: PendingWidget) {
        val old = prefs.zones.value[p.zone] ?: -1
        if (old >= 0 && old != p.id) runCatching { host.deleteAppWidgetId(old) }
        prefs.setZone(p.zone, p.id)
    }
    val configure = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val p = pending ?: return@rememberLauncherForActivityResult
        pending = null
        if (r.resultCode == Activity.RESULT_OK) place(p) else host.deleteAppWidgetId(p.id)
    }
    fun afterBind(p: PendingWidget) {
        val conf = p.info.configure
        if (conf == null) { pending = null; place(p); return }
        pending = p
        runCatching {
            configure.launch(Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).setComponent(conf)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, p.id))
        }.onFailure { pending = null; place(p) }
    }
    val bind = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val p = pending ?: return@rememberLauncherForActivityResult
        if (r.resultCode == Activity.RESULT_OK) afterBind(p) else { pending = null; host.deleteAppWidgetId(p.id) }
    }
    fun addProvider(info: AppWidgetProviderInfo, zone: String) {
        val id = host.allocateAppWidgetId()
        val p = PendingWidget(id, info, zone)
        if (mgr.bindAppWidgetIdIfAllowed(id, info.provider)) { afterBind(p); return }
        pending = p
        runCatching {
            bind.launch(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider))
        }.onFailure { pending = null; host.deleteAppWidgetId(id) }
    }
    // YouTube Music: widget cao nhất là "Đã phát gần đây" (5×2 tới 5×4, chạm bài để phát).
    fun addMusic() {
        val all = mgr.installedProviders.filter { it.provider.packageName == Dock.YT_MUSIC }
        val pm = ctx.packageManager
        fun recent(i: AppWidgetProviderInfo): Boolean {
            val t = (i.provider.className + " " + runCatching { i.loadLabel(pm) }.getOrDefault("")).lowercase()
            return "recent" in t || "gần đây" in t || "history" in t
        }
        val ytm = all.firstOrNull { recent(it) } ?: all.maxByOrNull { it.minHeight }
        if (ytm == null) pickerFor = LauncherPrefs.ZONE_MUSIC else addProvider(ytm, LauncherPrefs.ZONE_MUSIC)
    }
    // Google Maps: ưu tiên loại không cần cấu hình (Giao thông lân cận), rồi loại to nhất.
    fun addMaps() {
        val maps = mgr.installedProviders.filter { it.provider.packageName == Dock.MAPS }
            .sortedWith(compareBy<AppWidgetProviderInfo>({ it.configure != null }, { -(it.minWidth * it.minHeight) }))
            .firstOrNull()
        if (maps == null) pickerFor = LauncherPrefs.ZONE_MAP else addProvider(maps, LauncherPrefs.ZONE_MAP)
    }
    fun clear(zone: String) {
        val old = prefs.zones.value[zone] ?: -1
        if (old >= 0) runCatching { host.deleteAppWidgetId(old) }
        prefs.setZone(zone, -1)
    }

    Row(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        // Giữa: vùng YouTube Music lớn (người dùng muốn thử tìm bài, xem danh sách ngay trong widget)
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).background(LPanel)
                    .border(1.dp, LEdge, RoundedCornerShape(14.dp)).clickable(onClick = onSearch).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(LIcons.Search, null, tint = LLo, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text("Tìm bài, ca sĩ trên YouTube Music", color = LLo, fontSize = 16.sp, modifier = Modifier.weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(LIcons.Music, null, tint = Color(0xFFF9A8D4), modifier = Modifier.size(22.dp))
            }
            ZoneBox(LauncherPrefs.ZONE_MUSIC, zones[LauncherPrefs.ZONE_MUSIC] ?: -1, edit, Modifier.weight(1f).fillMaxWidth(),
                hint = { MusicHint(Modifier.fillMaxSize()) { addMusic() } },
                onChange = { pickerFor = LauncherPrefs.ZONE_MUSIC }, onDefault = { addMusic() },
                onClear = { clear(LauncherPrefs.ZONE_MUSIC) })
        }
        // Cột phải: dẫn đường + bản đồ nhỏ
        Column(Modifier.width(330.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth().height(52.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PlaceButton(SavedPlace.HOME, "Về nhà", LIcons.Home, LOk, Modifier.weight(1f), onAskPlace)
                PlaceButton(SavedPlace.WORK, "Công ty", LIcons.Nav, Color(0xFF60A5FA), Modifier.weight(1f), onAskPlace)
            }
            ZoneBox(LauncherPrefs.ZONE_MAP, zones[LauncherPrefs.ZONE_MAP] ?: -1, edit, Modifier.weight(1f).fillMaxWidth(),
                hint = { OsmMapView(Modifier.fillMaxSize()) },
                defaultLabel = "Bản đồ OSM (mặc định)",
                onChange = { pickerFor = LauncherPrefs.ZONE_MAP }, onDefault = { clear(LauncherPrefs.ZONE_MAP) },
                onClear = { clear(LauncherPrefs.ZONE_MAP) })
        }
    }
    pickerFor?.let { z -> WidgetPicker(onPick = { pickerFor = null; addProvider(it, z) }, onClose = { pickerFor = null }) }
}

@Composable
private fun ZoneBox(
    zone: String, id: Int, edit: Boolean, modifier: Modifier, hint: @Composable () -> Unit,
    defaultLabel: String = "Widget mặc định",
    onChange: () -> Unit, onDefault: () -> Unit, onClear: () -> Unit,
) {
    val sys = LocalContext.current.resources.displayMetrics.density
    BoxWithConstraints(modifier) {
        // Cỡ thật của ô theo dp hệ thống (widget tự dàn theo DPI máy, không theo khung thiết kế 1280×720).
        val px = with(LocalDensity.current) { maxWidth.toPx() to maxHeight.toPx() }
        val wDp = (px.first / sys).toInt()
        val hDp = (px.second / sys).toInt()
        LaunchedEffect(zone, wDp, hDp) { LauncherBus.zoneSize.value = LauncherBus.zoneSize.value + (zone to (wDp to hDp)) }
        if (id >= 0) HostedWidget(id, wDp, hDp) else hint()
        if (edit) {
            Column(
                Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(Color(0xCC0B0F14))
                    .border(2.dp, LCyan, RoundedCornerShape(18.dp))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
            ) {
                Text("Ô này: $wDp × $hDp dp (theo DPI máy)", color = LLo, fontSize = 13.sp)
                if (id >= 0) {
                    val ctx = LocalContext.current
                    val info = remember(id) { runCatching { Widgets.manager(ctx).getAppWidgetInfo(id) }.getOrNull() }
                    if (info != null) {
                        val lbl = remember(id) { runCatching { info.loadLabel(ctx.packageManager) }.getOrDefault("") }
                        Text("Đang đặt: $lbl · tối thiểu ${(info.minWidth / sys).toInt()}×${(info.minHeight / sys).toInt()} dp" +
                            (if (info.resizeMode == 0) " · không co giãn" else ""), color = LLo, fontSize = 13.sp)
                    }
                }
                ZoneAction(defaultLabel, LCyan, onDefault)
                ZoneAction("Chọn widget khác", LHi, onChange)
                if (id >= 0) ZoneAction("Bỏ widget", LBad, onClear)
            }
        }
    }
}

@Composable
private fun ZoneAction(text: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.width(220.dp).height(44.dp).clip(RoundedCornerShape(12.dp)).background(LTile)
            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
}

/** Nút dẫn đường nhanh: chạm = chỉ đường (chưa có địa chỉ thì hỏi), giữ lâu = đổi địa chỉ. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaceButton(p: SavedPlace, label: String, icon: ImageVector, tint: Color, modifier: Modifier, onAsk: (SavedPlace) -> Unit) {
    val ctx = LocalContext.current
    val places by AssistantPrefs.get(ctx).places.collectAsState()
    val addr = places[p].orEmpty().trim()
    Row(
        modifier.fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(LPanel).border(1.dp, LEdge, RoundedCornerShape(14.dp))
            .combinedClickable(onClick = { if (addr.isEmpty()) onAsk(p) else Nav.to(ctx, addr) }, onLongClick = { onAsk(p) })
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(label, color = LHi, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(addr.ifEmpty { "Chạm để nhập địa chỉ" }, color = LLo, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun HostedWidget(id: Int, wDp: Int, hDp: Int) {
    val ctx = LocalContext.current
    val info = remember(id) { Widgets.manager(ctx).getAppWidgetInfo(id) }
    if (info == null) {
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(LPanel), contentAlignment = Alignment.Center) {
            Text("Widget không còn (app đã gỡ?)", color = LLo, fontSize = 14.sp)
        }
        return
    }
    AndroidView(
        factory = { c -> Widgets.host(ctx).createView(c, id, info).apply { setPadding(0, 0, 0, 0) } },
        update = { v: AppWidgetHostView ->
            @Suppress("DEPRECATION")
            v.updateAppWidgetSize(null, wDp, hDp, wDp, hDp)
        },
        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)),
    )
}

@Composable
private fun MusicHint(modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF2A1620))
            .border(1.dp, Color(0xFF4A2534), RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF5B2340)), contentAlignment = Alignment.Center) {
            Icon(LIcons.Music, null, tint = Color(0xFFF9A8D4), modifier = Modifier.size(36.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text("Chạm để đặt widget YouTube Music", color = Color(0xFFFDF2F8), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text("Loại \"Đã phát gần đây\": chạm bài để phát", color = Color(0xFFF9A8D4), fontSize = 13.sp)
        Text("Máy sẽ hỏi cho phép tạo widget một lần", color = Color(0xFFF9A8D4), fontSize = 13.sp)
    }
}

/** Bản đồ OpenStreetMap thay widget Google Maps (máy FYT không có widget Maps). */
@Composable
private fun OsmMapView(modifier: Modifier) {
    val ctx = LocalContext.current
    val holder = remember { OsmMap.create(ctx, dark = true) }
    val pos by GpsSpeed.pos.collectAsState()
    LaunchedEffect(pos) { OsmMap.update(holder, pos, System.currentTimeMillis()) }
    DisposableEffect(Unit) {
        holder.map.onResume()
        onDispose { holder.map.onPause(); holder.map.onDetach() }
    }
    Box(modifier.clip(RoundedCornerShape(20.dp)).border(1.dp, LEdge, RoundedCornerShape(20.dp))) {
        AndroidView(factory = { holder.map }, modifier = Modifier.fillMaxSize())
        if (pos == null) {
            Text("Đang chờ GPS…", color = LHi, fontSize = 13.sp,
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(8.dp))
                    .background(Color(0xCC0B0F14)).padding(horizontal = 10.dp, vertical = 6.dp))
        }
        Column(Modifier.align(Alignment.TopEnd).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MapButton("+") { OsmMap.zoom(holder, 1) }
            MapButton("−") { OsmMap.zoom(holder, -1) }
            MapButton("◎") { OsmMap.recenter(holder) }
        }
        Row(Modifier.align(Alignment.BottomStart).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MapPill("Google Maps") {
                Apps.launch(ctx, Dock.MAPS)
            }
            MapPill("Cây xăng") { Nav.findGas(ctx) }
        }
        Text("© OpenStreetMap", color = Color(0xAAFFFFFF), fontSize = 10.sp,
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp))
    }
}

@Composable
private fun MapButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xE6151B23))
            .border(1.dp, LEdge, RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = LHi, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun MapPill(text: String, onClick: () -> Unit) {
    Box(
        Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xE6151B23))
            .border(1.dp, LEdge, RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = LHi, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun MapsHint(modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF10251E))
            .border(1.dp, Color(0xFF1F4D3D), RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(LIcons.Nav, null, tint = LOk, modifier = Modifier.size(44.dp))
        Spacer(Modifier.height(12.dp))
        Text("Chạm để đặt widget Google Maps", color = Color(0xFFD1FAE5), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text("Loại \"Giao thông lân cận\" (cần cho Maps quyền vị trí luôn bật)", color = Color(0xFF6EE7B7), fontSize = 13.sp)
    }
}

/** Hỏi / sửa địa chỉ Nhà hoặc Công ty, lưu chung với trợ lý Xiaozhi rồi chỉ đường. */
@Composable
private fun PlaceDialog(p: SavedPlace, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val ap = AssistantPrefs.get(ctx)
    var text by remember { mutableStateOf(ap.places.value[p].orEmpty()) }
    TextDialog(
        title = "Địa chỉ ${p.labelVi}",
        hint = "Ví dụ: 12 Láng Hạ, Ba Đình, Hà Nội",
        note = "Lưu chung với trợ lý giọng nói. Giữ lâu nút trên màn chính để đổi.",
        value = text, onValue = { text = it }, ok = "Lưu và chỉ đường",
        onOk = {
            ap.setPlace(p, text.trim())
            onClose()
            if (text.isNotBlank()) Nav.to(ctx, text.trim())
        },
        onClose = onClose,
    )
}

@Composable
private fun MusicSearchDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf("") }
    TextDialog(
        title = "Tìm trên YouTube Music", hint = "Tên bài, ca sĩ, album",
        note = "Mở trang kết quả trong YouTube Music để chọn bài.",
        value = text, onValue = { text = it }, ok = "Tìm",
        onOk = { if (text.isNotBlank()) { onClose(); Nav.musicSearch(ctx, text) } },
        onClose = onClose,
    )
}

@Composable
private fun TextDialog(
    title: String, hint: String, note: String, value: String, onValue: (String) -> Unit,
    ok: String, onOk: () -> Unit, onClose: () -> Unit,
) {
    // Không dùng Dialog (cửa sổ riêng): trên màn FYT bàn phím không gõ vào được ô trong Dialog.
    // Vẽ lớp phủ ngay trong cửa sổ launcher, tự lấy tiêu điểm và mở bàn phím.
    val focus = remember { FocusRequester() }
    val kb = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { delay(150); runCatching { focus.requestFocus(); kb?.show() } }
    BackHandler(onBack = onClose)
    Box(
        Modifier.fillMaxSize().background(Color(0xB3000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.padding(top = 40.dp).width(620.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF10161D))
                .border(1.dp, LEdge, RoundedCornerShape(20.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, color = LHi, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = value, onValueChange = onValue, singleLine = true, modifier = Modifier.fillMaxWidth().focusRequester(focus),
                placeholder = { Text(hint, color = LLo) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onOk() }),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = LHi, unfocusedTextColor = LHi,
                    focusedBorderColor = LCyan, unfocusedBorderColor = LEdge, cursorColor = LCyan),
            )
            Text(note, color = LLo, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.align(Alignment.End)) {
                Box(Modifier.height(44.dp).clip(RoundedCornerShape(12.dp)).background(LTile).clickable(onClick = onClose)
                    .padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                    Text("Hủy", color = LHi, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(Modifier.height(44.dp).clip(RoundedCornerShape(12.dp)).background(LCyan).clickable(onClick = onOk)
                    .padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                    Text(ok, color = LBg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun EditBar(onDone: () -> Unit, modifier: Modifier) {
    Row(
        modifier.width(820.dp).height(52.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF0E3A44))
            .border(1.dp, LCyan, RoundedCornerShape(14.dp)).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Đang sửa màn chính", color = Color(0xFFCFFAFE), fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(12.dp))
        Text("Chạm ô dock để chọn app khác · nút trên mỗi vùng để đổi hoặc bỏ widget", color = Color(0xFF67E8F9), fontSize = 14.sp,
            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(
            Modifier.height(38.dp).clip(RoundedCornerShape(10.dp)).background(LCyan).clickable(onClick = onDone)
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Xong", color = LBg, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun WidgetPicker(onPick: (AppWidgetProviderInfo) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var list by remember { mutableStateOf<List<Pair<AppWidgetProviderInfo, String>>>(emptyList()) }
    LaunchedEffect(Unit) {
        list = withContext(Dispatchers.IO) {
            val pm = ctx.packageManager
            Widgets.manager(ctx).installedProviders
                .map { it to (Apps.label(ctx, it.provider.packageName) + " · " + it.loadLabel(pm)) }
                .sortedWith(compareBy<Pair<AppWidgetProviderInfo, String>>({ it.first.provider.packageName != Dock.YT_MUSIC }, { it.second.lowercase() }))
        }
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.width(560.dp).height(600.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF10161D))
                .border(1.dp, LEdge, RoundedCornerShape(20.dp)).padding(20.dp),
        ) {
            Text("Thêm widget", color = LHi, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Widget của mọi app đã cài. Sau khi thêm, dùng nút trên widget để dời và đổi cỡ.", color = LLo, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(list) { (info, label) ->
                    val sys = LocalContext.current.resources.displayMetrics.density
                    val size = "tối thiểu ${(info.minWidth / sys).toInt()}×${(info.minHeight / sys).toInt()} dp"
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(LTile).clickable { onPick(info) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(info.provider.packageName, 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(label, color = LHi, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(size, color = LLo, fontSize = 12.sp)
                        }
                        Icon(LIcons.Plus, null, tint = LCyan, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }
}

// ───────────────────────── Dock ─────────────────────────

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DockBar(edit: Boolean, onAllApps: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = LauncherPrefs.get(ctx)
    val slots by prefs.dock.collectAsState()
    var picking by remember { mutableStateOf<Int?>(null) }
    Row(
        Modifier.fillMaxWidth().height(124.dp).padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            for (i in 0 until 4) DockItem(slots[i], edit, onAllApps, onEdit = { picking = i })
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(88.dp).clip(CircleShape).background(LCyan)
                    .clickable { AssistantService.talk(ctx) },
                contentAlignment = Alignment.Center,
            ) { Icon(LIcons.Mic, "Xiaozhi", tint = LBg, modifier = Modifier.size(38.dp)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            for (i in 4 until Dock.SIZE) DockItem(slots[i], edit, onAllApps, onEdit = { picking = i })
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DockItem(slot: DockSlot, edit: Boolean, onAllApps: () -> Unit, onEdit: () -> Unit) {
    val ctx = LocalContext.current
    val pkg = remember(slot) { Dock.resolve(slot) { Apps.installed(ctx, it) } }
    val label = when {
        slot is DockSlot.AllApps -> "Tất cả app"
        pkg != null -> remember(pkg) { Apps.label(ctx, pkg) }
        else -> "Trống"
    }
    Column(
        Modifier.width(84.dp).combinedClickable(
            onClick = {
                when {
                    edit -> onEdit()
                    slot is DockSlot.AllApps -> onAllApps()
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
private fun AppIcon(pkg: String, size: Dp) {
    val ctx = LocalContext.current
    val bmp = remember(pkg) { Apps.icon(ctx, pkg) }
    if (bmp != null) Image(bmp, null, Modifier.size(size))
    else Icon(LIcons.Grid, null, tint = LLo, modifier = Modifier.size(size * 0.6f))
}

@Composable
private fun AppPicker(title: String, onPick: (DockSlot) -> Unit, onClose: () -> Unit) {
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
private fun PickChip(text: String, onClick: () -> Unit) {
    Box(
        Modifier.height(40.dp).clip(RoundedCornerShape(10.dp)).background(LTile).clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = LHi, fontSize = 15.sp) }
}

@Composable
private fun AppCell(a: AppEntry, onClick: () -> Unit) {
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
private fun AllAppsDrawer(onClose: () -> Unit) {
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
private fun FuelBanner(pct: Double, modifier: Modifier) {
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
private fun NightScreen(d: DashData, fuelPct: Double?, now: Date, fuelWarn: Boolean, onWake: () -> Unit) {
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
private fun NightStat(icon: ImageVector, text: String, color: Color = Color(0xFF9AA6B2)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = color, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, color = color, fontSize = 26.sp, fontWeight = FontWeight.Bold)
    }
}
