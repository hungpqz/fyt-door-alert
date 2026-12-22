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
    // Kiểm bản mới khi mở màn chính và mỗi giờ sau đó (có bản mới thì bung bảng hỏi, xem UpdatePrompt).
    LaunchedEffect(Unit) {
        while (true) {
            val st = Updater.state.value
            if (st !is Updater.State.Downloading && st !is Updater.State.WaitingUser) Updater.check(ctx)
            delay(60 * 60_000L)
        }
    }
    var dismissedUpdate by remember { mutableLongStateOf(Updater.dismissed(ctx)) }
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

    // Khung giữa: app chạy thật trong ngăn PiP ghim (bản hệ thống) hoặc khung Đang phát.
    val panelApp by prefs.panelApp.collectAsState()
    val compact = prefs.layout.collectAsState().value == LauncherPrefs.LAYOUT_COMPACT
    val gaugesPanel = PinnedPip.available && panelApp == LauncherPrefs.PANEL_GAUGES
    val radioPanel = panelApp == LauncherPrefs.PANEL_RADIO
    val hostApp = PinnedPip.available && panelApp != LauncherPrefs.PANEL_NOW_PLAYING && !gaugesPanel && !radioPanel
    // Bản hệ thống không dùng khung app: dọn ngăn ghim launcher gốc để lại (YouTube Music nổi đè).
    LaunchedEffect(hostApp) {
        if (PinnedPip.available && !hostApp) { PinnedPip.hide(); PinnedPip.forgetBootApp() }
    }

    val parked = (DoorAlertService.speed.collectAsState().value ?: 0.0) < 5.0
    val updatePromptOpen = !night && parked && when (val u = update) {
        is Updater.State.Available -> u.info.versionCode != dismissedUpdate
        is Updater.State.Downloading, is Updater.State.WaitingUser -> dismissedUpdate != -1L
        else -> false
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
            StatusBar(d, fuelPct, now, gearAlert, tabs = compact,
                onNight = { LauncherBus.night.value = true },
                onSettings = { go(Screen.LauncherSettings) },
                onLongClock = { edit = true })
            Row(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CarCard(d, Modifier.width(270.dp).fillMaxHeight())
                if (radioPanel) {
                    RadioPanel(
                        onClose = if (PinnedPip.available) null
                        else ({ prefs.setPanelApp(LauncherPrefs.PANEL_NOW_PLAYING) }),
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                } else if (gaugesPanel) {
                    GaugesPanel(d, fuelPct, Modifier.weight(1f).fillMaxHeight())
                } else if (hostApp) {
                    AppPanel(panelApp, show = !night && !drawer && !edit && askPlace == null && !musicSearch &&
                        !LauncherBus.guide.collectAsState().value && !LauncherBus.help.collectAsState().value && !updatePromptOpen &&
                        TripMonitor.summary.collectAsState().value == null &&
                        !(fuelPct != null && fuel.warning && !fuel.dismissed),
                        modifier = Modifier.weight(1f).fillMaxHeight())
                } else {
                    MediaPanel(Modifier.weight(1f).fillMaxHeight())
                }
                if (compact) CompactSide(fuelPct, edit, onAskPlace = { askPlace = it }, onAllApps = { drawer = true },
                    Modifier.width(340.dp).fillMaxHeight())
                else SidePanel(fuelPct, onAskPlace = { askPlace = it }, Modifier.width(330.dp).fillMaxHeight())
            }
            if (!compact) DockBar(edit, onAllApps = { drawer = true })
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
        // Có bản mới: bảng hỏi cập nhật (chỉ khi xe đứng yên, không ở màn tối).
        if (updatePromptOpen) UpdatePrompt(
            onLater = { code -> Updater.dismiss(ctx, code); dismissedUpdate = code },
        )
        // Giữ nút micro: bảng lệnh Xiaozhi (lớp phủ trong cửa sổ launcher).
        val guideOpen by LauncherBus.guide.collectAsState()
        if (guideOpen) XiaozhiGuideOverlay(onClose = { LauncherBus.guide.value = false })
        // Bảng Trợ giúp (nút ? cạnh trợ lý A.I).
        val helpOpen by LauncherBus.help.collectAsState()
        if (helpOpen) HelpModal(
            onClose = { LauncherBus.help.value = false },
            go = go,
            openDrawer = { drawer = true },
            askHome = { askPlace = SavedPlace.HOME },
        )
        // Tắt máy: bảng tổng kết chuyến đi, tự đóng sau 10 s, chạm để đóng sớm.
        val tripShown by TripMonitor.summary.collectAsState()
        tripShown?.let { TripSummaryModal(it, onClose = { TripMonitor.summary.value = null }) }
    }
}

// ───────────────────────── Thanh trạng thái ─────────────────────────

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StatusBar(
    d: DashData, fuelPct: Double?, now: Date, gearAlert: Boolean, tabs: Boolean,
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
        if (tabs) { PanelTabs(); Spacer(Modifier.weight(1f)) }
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

/** 4 tab đổi nội dung khung giữa (bố cục Gọn): Nhạc, Bản đồ, Radio, Đồng hồ. */
@Composable
private fun PanelTabs() {
    val ctx = LocalContext.current
    val prefs = LauncherPrefs.get(ctx)
    val panel by prefs.panelApp.collectAsState()
    val sel = when (panel) {
        PinnedPip.YT_MUSIC, LauncherPrefs.PANEL_NOW_PLAYING -> SwitchTarget.MUSIC
        PinnedPip.MAPS -> SwitchTarget.MAPS
        LauncherPrefs.PANEL_RADIO -> SwitchTarget.RADIO
        LauncherPrefs.PANEL_GAUGES -> SwitchTarget.GAUGES
        else -> null
    }
    Row(
        Modifier.clip(RoundedCornerShape(14.dp)).background(LPanel).border(1.dp, LEdge, RoundedCornerShape(14.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for ((t, label) in listOf(
            SwitchTarget.MUSIC to "Nhạc", SwitchTarget.MAPS to "Bản đồ",
            SwitchTarget.RADIO to "Radio", SwitchTarget.GAUGES to "Đồng hồ",
        )) {
            val on = t == sel
            Box(
                Modifier.height(44.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (on) LCyan.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable {
                        // Bản thường không có khung app: "Nhạc" = khung Đang phát của DoorAlert.
                        if (t == SwitchTarget.MUSIC && !PinnedPip.available) prefs.setPanelApp(LauncherPrefs.PANEL_NOW_PLAYING)
                        else Switcher.go(ctx, t)
                    }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (on) LCyan else LHi, fontSize = 16.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun CarCard(d: DashData, modifier: Modifier) {
    val open = if (d.doorsKnown) d.openDoors else emptySet()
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
            !d.doorsKnown -> "Chưa có dữ liệu cửa"
            open.isEmpty() -> "Tất cả cửa đã đóng"
            open.size == 1 -> "${open.first().labelVi} đang mở"
            else -> "${open.size} cửa đang mở"
        }
        Text(msg, color = if (!d.doorsKnown) LLo else if (open.isEmpty()) LOk else LBad, fontSize = 17.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ───────────────────────── Khung nhạc + Phát nhanh (bản nháp 3b, không widget) ─────────────────────────

private val LRed = Color(0xFFF87171)
private val QuickColors = listOf(0xFF7C2D52, 0xFF5B3A8C, 0xFF7A4A1E, 0xFF1E5A7A, 0xFF2F6B4F, 0xFF3A4A8C).map { Color(it) }

/** Khung giữa dạng bảng đồng hồ: chỉ hai đồng hồ tốc độ và vòng tua (xăng, nước, ắc quy đã có trên thanh trạng thái). */
@Composable
private fun GaugesPanel(d: DashData, fuelPct: Double?, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(LPanel).border(1.dp, LEdge, RoundedCornerShape(20.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ArcGauge(d.speed, Dashboard.SPEED_MAX, null, "km/h", "Tốc độ", LCyan, Modifier.weight(1f).fillMaxHeight())
            ArcGauge(d.rpm, Dashboard.RPM_MAX, Dashboard.RPM_RED, "v/ph", "Vòng tua", LOk, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun ArcGauge(
    v: com.fytcan.core.DashValue?, max: Double, red: Double?, unit: String, label: String, tint: Color, modifier: Modifier,
) {
    val frac = ((v?.value ?: 0.0) / max).coerceIn(0.0, 1.0).toFloat()
    val color = when {
        v == null -> LLo
        v.stale -> Color(0xFFFBBF24)
        red != null && v.value >= red -> LBad
        else -> tint
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize().padding(8.dp)) {
            val side = minOf(size.width, size.height)
            val tl = androidx.compose.ui.geometry.Offset((size.width - side) / 2, (size.height - side) / 2)
            val sz = androidx.compose.ui.geometry.Size(side, side)
            val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = side * 0.07f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawArc(LTile, 135f, 270f, false, tl, sz, style = stroke)
            if (red != null) drawArc(LBad.copy(alpha = 0.35f), 135f + 270f * (red / max).toFloat(), 270f * (1 - (red / max).toFloat()), false, tl, sz, style = stroke)
            drawArc(color, 135f, 270f * frac, false, tl, sz, style = stroke)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(v?.value?.let { "%.0f".format(it) } ?: "--", color = color, fontSize = 52.sp, fontWeight = FontWeight.ExtraBold)
            Text(unit, color = LLo, fontSize = 15.sp)
            Text(label, color = LLo, fontSize = 13.sp)
        }
    }
}


/**
 * Khung giữa chứa app thật (YouTube Music / Maps) bằng ngăn PiP ghim của firmware FYT (bản hệ thống).
 * Khung Compose chỉ là chỗ giữ: đo vị trí trên màn rồi nhờ firmware đặt app đè đúng chỗ đó.
 * Ẩn ngăn ghim khi màn chính bị che (app khác, ngăn app, màn tối, hộp thoại, bảng tổng kết).
 */
@Composable
private fun AppPanel(pkg: String, show: Boolean, modifier: Modifier) {
    val ctx = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var resumed by remember { mutableStateOf(lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, _ ->
            resumed = lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    var rect by remember { mutableStateOf<android.graphics.Rect?>(null) }
    var tries by remember { mutableStateOf(0) }
    // App khác đang ở trên (màn chính bị che): KHÔNG đụng ngăn ghim, firmware tự chỉ hiện nó trên màn chính.
    // Ẩn ngăn khiến nút Back của app khác quay về app trong ngăn thay vì màn chính.
    // Chỉ ẩn khi chính DoorAlert che khung (màn tối, ngăn app, hộp thoại, bảng tổng kết, cảnh báo xăng).
    LaunchedEffect(show, resumed, rect, pkg, tries) {
        if (!resumed) return@LaunchedEffect
        val r = rect ?: return@LaunchedEffect
        delay(300)
        if (show) {
            if (PinnedPip.shownPackage != pkg || tries > 0) PinnedPip.request(ctx, pkg, r)
        } else {
            PinnedPip.hide()
        }
    }
    DisposableEffect(Unit) { onDispose { PinnedPip.hide() } }
    val label = remember(pkg) { Apps.label(ctx, pkg) }
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(LPanel).border(1.dp, LEdge, RoundedCornerShape(20.dp))
            .onGloballyPositioned { c ->
                val b = c.boundsInWindow()
                val onScreen = IntArray(2).also { view.getLocationOnScreen(it) }
                val inWindow = IntArray(2).also { view.getLocationInWindow(it) }
                val dx = onScreen[0] - inWindow[0]; val dy = onScreen[1] - inWindow[1]
                val r = android.graphics.Rect(b.left.toInt() + dx, b.top.toInt() + dy, b.right.toInt() + dx, b.bottom.toInt() + dy)
                if (r.width() > 0 && r.height() > 0 && r != rect) rect = r
            }
            .clickable { tries++ }
            .padding(22.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(if (pkg == PinnedPip.MAPS) LIcons.Nav else LIcons.Music, null, tint = LLo, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(12.dp))
        Text("Đang mở $label…", color = LHi, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text("Không thấy app hiện ở đây thì chạm để mở lại.", color = LLo, fontSize = 13.sp)
        PinnedPip.lastStatus?.let { Text(it, color = LLo, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        PinnedPip.lastError?.let { Text(it, color = LBad, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
private fun MediaPanel(modifier: Modifier) {
    val ctx = LocalContext.current
    val prefs = LauncherPrefs.get(ctx)
    val track by NowPlaying.track.collectAsState()
    val allowed by NowPlaying.allowed.collectAsState()
    val quick by prefs.quick.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            NowPlaying.start(ctx) // tự nối khi vừa được cấp quyền
            now = System.currentTimeMillis(); delay(1_000)
        }
    }
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(LPanel).border(1.dp, LEdge, RoundedCornerShape(20.dp))
            .padding(22.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val t = track
            Box(
                Modifier.size(170.dp).clip(RoundedCornerShape(18.dp))
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF7C2D52), Color(0xFF3A1E5A))))
                    .clickable { Apps.launch(ctx, t?.pkg ?: Dock.YT_MUSIC) },
                contentAlignment = Alignment.Center,
            ) {
                val art = t?.art
                if (art != null) Image(art.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Icon(LIcons.Music, null, tint = Color(0x66FFFFFF), modifier = Modifier.size(64.dp))
            }
            Spacer(Modifier.width(22.dp))
            Column(Modifier.weight(1f)) {
                val src = t?.let { Apps.label(ctx, it.pkg).uppercase() } ?: "NHẠC"
                Text(if (t?.playing == true) "ĐANG PHÁT · $src" else if (t != null) "TẠM DỪNG · $src" else "CHƯA PHÁT",
                    color = LRed, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, maxLines = 1)
                Spacer(Modifier.height(4.dp))
                Text(t?.title?.ifBlank { null } ?: if (allowed) "Chọn một nút Phát nhanh bên dưới" else "Chưa đọc được bài đang phát",
                    color = LHi, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(t?.artist ?: if (allowed) "hoặc bấm mic và nói \"mở bài …\"" else "Cần cấp quyền đọc thông báo một lần",
                    color = Color(0xFF9AA6B2), fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(12.dp))
                if (!allowed) {
                    Box(
                        Modifier.height(44.dp).clip(RoundedCornerShape(12.dp)).background(LCyan)
                            .clickable { NowPlaying.openPermission(ctx) }.padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("Cấp quyền đọc thông báo", color = LBg, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.height(10.dp))
                } else if (t != null && t.durationMs > 0) {
                    val pos = t.positionNow(now)
                    val frac = (pos.toFloat() / t.durationMs).coerceIn(0f, 1f)
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(LEdge)) {
                        Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(LRed))
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Text(mmss(pos), color = LLo, fontSize = 12.sp)
                        Spacer(Modifier.weight(1f))
                        Text(mmss(t.durationMs), color = LLo, fontSize = 12.sp)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    RoundCtrl(LIcons.Prev, false) { Music.control(ctx, "previous") }
                    RoundCtrl(if (t?.playing == true) LIcons.Pause else LIcons.Play, true) { Music.control(ctx, "toggle") }
                    RoundCtrl(LIcons.Next, false) { Music.control(ctx, "next") }
                }
            }
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 14.dp).height(1.dp).background(LEdge))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("PHÁT NHANH · MỘT CHẠM", color = LRed, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
            Spacer(Modifier.weight(1f))
            Text("Bài khác: bấm mic và nói \"mở bài …\"", color = LLo, fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (row in 0 until 2) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (col in 0 until 3) {
                        val i = row * 3 + col
                        val p = quick.getOrNull(i)
                        val c = QuickColors[i % QuickColors.size]
                        Row(
                            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp))
                                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(c, c.copy(alpha = 0.55f))))
                                .clickable(enabled = p != null) {
                                    p ?: return@clickable
                                    if (Music.play(ctx, p) == null) android.widget.Toast.makeText(ctx, "Máy chưa cài YouTube Music", android.widget.Toast.LENGTH_SHORT).show()
                                }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(if (p?.url() != null) LIcons.Music else LIcons.Play, null, tint = Color(0xCCFFFFFF), modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(p?.label ?: "", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

private fun mmss(ms: Long): String { val s = ms / 1000; return "%d:%02d".format(s / 60, s % 60) }

@Composable
private fun RoundCtrl(icon: ImageVector, big: Boolean, onClick: () -> Unit) {
    val sz = if (big) 76.dp else 60.dp
    Box(
        Modifier.size(sz).clip(CircleShape).background(if (big) LHi else LTile)
            .border(if (big) 0.dp else 1.dp, if (big) Color.Transparent else LEdge, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (big) LBg else LHi, modifier = Modifier.size(if (big) 32.dp else 26.dp)) }
}

// ───────────────────────── Cột phải: dẫn đường + chuyến đi ─────────────────────────

@Composable
private fun SidePanel(fuelPct: Double?, onAskPlace: (SavedPlace) -> Unit, modifier: Modifier) {
    val ctx = LocalContext.current
    val prefs = LauncherPrefs.get(ctx)
    val places by AssistantPrefs.get(ctx).places.collectAsState()
    val trip by TripMonitor.state.collectAsState()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(LPanel).border(1.dp, LEdge, RoundedCornerShape(20.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("DẪN ĐƯỜNG", color = LSky, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val home = places[SavedPlace.HOME].orEmpty().trim()
                val work = places[SavedPlace.WORK].orEmpty().trim()
                NavTile(LIcons.Home, LOk, "Về nhà", home.ifEmpty { "Chạm để nhập" }, Modifier.weight(1f),
                    onLong = { onAskPlace(SavedPlace.HOME) }) { if (home.isEmpty()) onAskPlace(SavedPlace.HOME) else Nav.to(ctx, home) }
                NavTile(LIcons.Nav, Color(0xFF60A5FA), "Công ty", work.ifEmpty { "Chạm để nhập" }, Modifier.weight(1f),
                    onLong = { onAskPlace(SavedPlace.WORK) }) { if (work.isEmpty()) onAskPlace(SavedPlace.WORK) else Nav.to(ctx, work) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NavTile(LIcons.Fuel, Color(0xFFFBBF24), "Cây xăng", "Gần nhất", Modifier.weight(1f)) { Nav.findGas(ctx) }
                NavTile(LIcons.Search, Color(0xFFC084FC), "Tìm đường", "Mở Google Maps", Modifier.weight(1f)) { Apps.launch(ctx, Dock.MAPS) }
            }
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(20.dp)).background(LPanel)
                .border(1.dp, LEdge, RoundedCornerShape(20.dp)).padding(14.dp),
        ) {
            Text("CHUYẾN ĐI", color = LSky, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
            Spacer(Modifier.height(10.dp))
            val learn by FuelLearn.state.collectAsState()
            val l100 = remember(learn) { FuelLearn.effective(ctx) }
            val range = fuelPct?.let { TripMeter.rangeKm(it, prefs.tankLiters.toDouble(), l100) }
            Row {
                TripStat("%.1f".format(trip.km), "km", "Quãng đường", Modifier.weight(1f))
                val m = trip.drivingMs / 60_000
                TripStat("%d:%02d".format(m / 60, m % 60), "", "Thời gian chạy", Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row {
                TripStat(trip.avgKmh?.let { "%.0f".format(it) } ?: "—", "km/h", "Trung bình", Modifier.weight(1f))
                TripStat(range?.let { "~%.0f".format(it) } ?: "—", "km",
                    if (learn.learned != null) "Còn đi được · %.1f L/100".format(l100) else "Còn đi được", Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NavTile(icon: ImageVector, tint: Color, title: String, sub: String, modifier: Modifier, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(LTile).border(1.dp, Color(0xFF2E3B4B), RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLong).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        }
        Text(title, color = LHi, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(sub, color = LLo, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TripStat(value: String, unit: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = LHi, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            if (unit.isNotEmpty()) Text(" $unit", color = LLo, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 3.dp))
        }
        Text(label, color = LLo, fontSize = 12.sp)
    }
}

/** Bảng hỏi cập nhật: "Cập nhật ngay" tải rồi mở trình cài của Android; "Để sau" không hỏi lại bản này. */
@Composable
private fun UpdatePrompt(onLater: (Long) -> Unit) {
    val ctx = LocalContext.current
    val st by Updater.state.collectAsState()
    var info by remember { mutableStateOf((st as? Updater.State.Available)?.info) }
    LaunchedEffect(st) { (st as? Updater.State.Available)?.let { info = it.info } }
    val i = info ?: return
    Box(
        Modifier.fillMaxSize().background(Color(0xCC000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.width(720.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF10161D))
                .border(1.dp, LEdge, RoundedCornerShape(24.dp)).padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("CÓ BẢN MỚI", color = LSky, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
            Text("${Updater.currentName(ctx)}  →  ${i.versionName}", color = LHi, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            if (i.notes.isNotBlank()) Text(i.notes, color = LLo, fontSize = 15.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
            when (val s = st) {
                is Updater.State.Downloading -> {
                    Text("Đang tải ${s.percent}%…", color = LHi, fontSize = 16.sp)
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(LTile)) {
                        Box(Modifier.fillMaxWidth((s.percent / 100f).coerceIn(0f, 1f)).height(8.dp).background(LCyan))
                    }
                }
                is Updater.State.WaitingUser -> Text("Bấm \"Cài đặt\" trong hộp thoại của Android để hoàn tất.", color = LHi, fontSize = 16.sp)
                is Updater.State.Error -> Text(s.message, color = LBad, fontSize = 14.sp)
                else -> {}
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 6.dp)) {
                val busy = st is Updater.State.Downloading || st is Updater.State.WaitingUser
                Box(
                    Modifier.weight(1f).height(60.dp).clip(RoundedCornerShape(16.dp)).background(if (busy) LTile else LCyan)
                        .clickable(enabled = !busy) { Updater.install(ctx, i) },
                    contentAlignment = Alignment.Center,
                ) { Text(if (busy) "Đang cập nhật…" else "Cập nhật ngay", color = if (busy) LLo else LBg, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                Box(
                    Modifier.weight(1f).height(60.dp).clip(RoundedCornerShape(16.dp)).background(LTile).border(1.dp, LEdge, RoundedCornerShape(16.dp))
                        .clickable { onLater(i.versionCode) },
                    contentAlignment = Alignment.Center,
                ) { Text("Để sau", color = LHi, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
private fun XiaozhiGuideOverlay(onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    Box(
        Modifier.fillMaxSize().background(Color(0xCC000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.width(1000.dp).heightIn(max = 600.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF10161D))
                .border(1.dp, LEdge, RoundedCornerShape(24.dp)).padding(24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Xiaozhi làm được gì", color = LHi, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("Chạm để đóng", color = LLo, fontSize = 14.sp)
            }
            Spacer(Modifier.height(12.dp))
            XiaozhiGuideList(light = true)
        }
    }
}

// ───────────────────────── Tổng kết chuyến đi (khi tắt máy) ─────────────────────────

private const val TRIP_MODAL_MS = 10_000L

@Composable
private fun TripSummaryModal(shown: TripMonitor.Shown, onClose: () -> Unit) {
    val t = shown.trip
    var left by remember(shown) { mutableLongStateOf(TRIP_MODAL_MS) }
    LaunchedEffect(shown) {
        val end = System.currentTimeMillis() + TRIP_MODAL_MS
        while (true) {
            left = (end - System.currentTimeMillis()).coerceAtLeast(0)
            if (left == 0L) break
            delay(100)
        }
        onClose()
    }
    BackHandler(onBack = onClose)
    val hm = SimpleDateFormat("HH:mm", Locale.getDefault())
    Box(
        Modifier.fillMaxSize().background(Color(0xCC000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.width(940.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF10161D))
                .border(1.dp, LEdge, RoundedCornerShape(24.dp)).padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (shown.previous) "CHUYẾN TRƯỚC" else "TỔNG KẾT CHUYẾN ĐI", color = LSky, fontSize = 14.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
                    Text("${hm.format(Date(t.startMs))} → ${hm.format(Date(t.endMs))}  ·  ${TripRecorder.duration(t.totalMs)}",
                        color = LHi, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                }
                Text("Chạm để đóng · ${(left + 999) / 1000}s", color = LLo, fontSize = 14.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TripBig("%.1f".format(t.km), "km", "Quãng đường", LCyan, Modifier.weight(1f))
                TripBig(t.fuelL?.let { "%.2f".format(it) } ?: "—", "lít", "Xăng tiêu thụ", Color(0xFFFBBF24), Modifier.weight(1f),
                    sub = when (t.fuelSource) {
                        FuelSource.MAF -> "đo theo lưu lượng khí (OBD)"
                        FuelSource.LEVEL -> "theo mức xăng trong bình"
                        FuelSource.ESTIMATE -> "ước tính theo L/100 km đã cài"
                        FuelSource.NONE -> "không có dữ liệu"
                    })
                TripBig(t.avgMovingKmh?.let { "%.0f".format(it) } ?: "—", "km/h", "Tốc độ trung bình", LOk, Modifier.weight(1f),
                    sub = t.avgTotalKmh?.let { "cả chuyến (tính lúc dừng): %.0f km/h".format(it) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TripBig(TripRecorder.duration(t.movingMs), "", "Thời gian lăn bánh", LHi, Modifier.weight(1f), small = true)
                TripBig(TripRecorder.duration(t.idleMs), "", "Nổ máy đứng yên", LHi, Modifier.weight(1f), small = true)
                TripBig("%.0f".format(t.maxKmh), "km/h", "Tốc độ cao nhất", LHi, Modifier.weight(1f), small = true)
                TripBig(t.litersPer100?.let { "%.1f".format(it) } ?: "—", "L/100km", "Mức tiêu hao", LHi, Modifier.weight(1f), small = true)
            }
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(LTile)) {
                Box(Modifier.fillMaxWidth(left.toFloat() / TRIP_MODAL_MS).height(6.dp).clip(RoundedCornerShape(3.dp)).background(LCyan))
            }
        }
    }
}

@Composable
private fun TripBig(
    value: String, unit: String, label: String, tint: Color, modifier: Modifier,
    sub: String? = null, small: Boolean = false,
) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(LTile).border(1.dp, Color(0xFF2E3B4B), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(label, color = LLo, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = tint, fontSize = if (small) 26.sp else 44.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            if (unit.isNotEmpty()) Text(" $unit", color = LLo, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = if (small) 3.dp else 7.dp))
        }
        if (sub != null) Text(sub, color = LLo, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
        Text("Chạm ô dock để chọn app khác · đổi nút Phát nhanh trong Cài đặt launcher (bánh răng)", color = Color(0xFF67E8F9), fontSize = 14.sp,
            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(
            Modifier.height(38.dp).clip(RoundedCornerShape(10.dp)).background(LCyan).clickable(onClick = onDone)
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Xong", color = LBg, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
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
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            NetButton(LIcons.Wifi, "Dùng Wi-Fi", NetControl::wifiOn) { NetControl.setWifi(ctx, !NetControl.wifiOn(ctx)) }
            Box(
                Modifier.size(88.dp).clip(CircleShape).background(LCyan)
                    .combinedClickable(onClick = { AssistantService.talk(ctx) }, onLongClick = { LauncherBus.help.value = true }),
                contentAlignment = Alignment.Center,
            ) { Icon(LIcons.Mic, "Trợ lý A.I (giữ để xem trợ giúp)", tint = LBg, modifier = Modifier.size(38.dp)) }
            NetButton(LIcons.Hotspot, "Phát Wi-Fi", NetControl::hotspotOn) { NetControl.setHotspot(ctx, !NetControl.hotspotOn(ctx)) }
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

// ───────────────────────── Trợ giúp ─────────────────────────

/** Một tính năng trong bảng Trợ giúp: giới thiệu ngắn + lối tắt. */
private data class HelpItem(val icon: ImageVector, val tint: Color, val title: String, val text: String, val action: String, val run: () -> Unit)

/**
 * Bảng Trợ giúp: tab "Trợ lý A.I" (cách dùng + bảng lệnh mẫu) và tab "Tính năng launcher"
 * (mỗi tính năng một dòng giới thiệu và nút lối tắt mở thẳng chỗ đó). Chạm ra ngoài hoặc Back để đóng.
 */
@Composable
private fun HelpModal(onClose: () -> Unit, go: (Screen) -> Unit, openDrawer: () -> Unit, askHome: () -> Unit) {
    val ctx = LocalContext.current
    var tab by remember { mutableStateOf(0) }
    BackHandler(onBack = onClose)
    fun settings(cat: String) { onClose(); LauncherBus.settingsCat.value = cat; go(Screen.LauncherSettings) }
    val items = listOf(
        HelpItem(LIcons.Right, LCyan, "Chuyển nhanh khung giữa",
            "Bấm tab Nhạc / Bản đồ / Radio / Đồng hồ trên thanh trên cùng, hoặc một phím xe xoay vòng ngay trong khung giữa. Trợ lý cũng chuyển được.",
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
private fun HelpCard(it: HelpItem, modifier: Modifier) {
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
private fun CompactSide(fuelPct: Double?, edit: Boolean, onAskPlace: (SavedPlace) -> Unit, onAllApps: () -> Unit, modifier: Modifier) {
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
private fun SmallTile(icon: ImageVector, tint: Color, title: String, modifier: Modifier, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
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
private fun NetPill(icon: ImageVector, label: String, isOn: (Context) -> Boolean, modifier: Modifier, toggle: () -> String) {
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
private fun NetButton(icon: ImageVector, label: String, isOn: (Context) -> Boolean, toggle: () -> String) {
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
private fun DockItem(slot: DockSlot, edit: Boolean, onAllApps: () -> Unit, onEdit: () -> Unit, width: Dp = 84.dp) {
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
