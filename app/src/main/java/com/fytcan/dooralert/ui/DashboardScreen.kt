package com.fytcan.dooralert.ui

import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fytcan.core.ConnectionState
import com.fytcan.core.AirFrame
import com.fytcan.core.DashData
import com.fytcan.core.DashValue
import com.fytcan.core.RaiseFrame
import com.fytcan.core.Dashboard
import com.fytcan.core.Door
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.alert.DoorAlertService
import com.fytcan.dooralert.debug.LiveBoard
import com.fytcan.dooralert.obd.ObdManager
import com.fytcan.dooralert.update.Updater
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// Bảng màu dashboard (nền tối, chữ sáng, nhấn xanh ngọc).
private val Bg = Color(0xFF0B0F14)
private val Panel = Color(0xFF151B23)
private val PanelEdge = Color(0xFF243040)
private val TextHi = Color(0xFFE8EEF5)
private val TextLo = Color(0xFF7D8A99)
private val Accent = Color(0xFF22D3EE)
private val Accent2 = Color(0xFF3B82F6)
private val Ok = Color(0xFF34D399)
private val Warn = Color(0xFFFBBF24)
private val Bad = Color(0xFFF43F5E)
/** Màu số cũ: giữ giá trị cuối nhưng đã lâu không cập nhật / mất kết nối. */
private val Stale = Color(0xFFFACC15)

/** Chiều cao dải trống dưới cùng, chừa cho nút nổi trợ lý Xiaozhi. */
private val AssistantBar = 84.dp

/**
 * Màn chính: dashboard số liệu xe từ OBD2 (ELM327) và CAN (hộp Raise), chỉ đọc.
 * Vòng tua chỉ có qua OBD (Raise không gửi). Điều hòa giải mã từ khung Raise 0x21 (chỉ hiển thị).
 */
@Composable
fun DashboardScreen(go: (Screen) -> Unit) {
    val ctx = LocalContext.current
    val source = Graph.source(ctx)
    val board = Graph.board(ctx)
    val profile by Graph.profiles(ctx).profile.collectAsState()
    val conn by source.connection.collectAsState()
    val obdConn by ObdManager.conn.collectAsState()
    val update by Updater.state.collectAsState()

    // Nghe các mã của hồ sơ trong lúc mở màn (SyuBridge đếm tham chiếu nên không ảnh hưởng service).
    DisposableEffect(profile) {
        val keys = LiveBoard.keys(profile)
        source.start()
        source.listen(keys)
        onDispose { source.stopListening(keys) }
    }
    LaunchedEffect(Unit) { if (update is Updater.State.Idle) Updater.check(ctx) }

    var data by remember { mutableStateOf<DashData?>(null) }
    var now by remember { mutableStateOf(Date()) }
    var canOverlay by remember { mutableStateOf(true) }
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
            )
            if (n++ % 10 == 0) {
                now = Date(t)
                canOverlay = Settings.canDrawOverlays(ctx)
            }
            delay(200)
        }
    }
    val d = data ?: Dashboard.build(emptyMap(), false, false, null, null, null, emptySet(), 0)

    Column(Modifier.fillMaxSize().background(Bg).padding(horizontal = 16.dp).padding(top = 10.dp)) {
        TopStrip(
            now = now, d = d, conn = conn, obdConn = obdConn,
            notice = when {
                !canOverlay -> "Cần cấp quyền overlay"
                update is Updater.State.Available -> "Có bản mới"
                else -> null
            },
            onSettings = { go(Screen.Settings) },
        )
        Spacer(Modifier.height(10.dp))
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            if (maxWidth > maxHeight) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Gauges(d, Modifier.weight(1.55f).fillMaxHeight())
                    SidePanel(d, go, Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Gauges(d, Modifier.weight(1f).fillMaxWidth())
                    SidePanel(d, go, Modifier.weight(1.2f).fillMaxWidth())
                }
            }
        }
        // Dải trống cho nút trợ lý nổi; bên trái ghi nguồn số liệu.
        Box(Modifier.fillMaxWidth().height(AssistantBar), contentAlignment = Alignment.CenterStart) {
            Text(
                sourceNote(d, obdConn),
                color = TextLo, fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth(0.35f),
            )
        }
    }
}

private fun sourceNote(d: DashData, obd: ObdManager.Conn): String {
    val o = when (obd) {
        is ObdManager.Conn.Connected -> "OBD2 đã nối"
        is ObdManager.Conn.Connecting -> "OBD2: ${obd.step}"
        is ObdManager.Conn.Error -> "OBD2: ${obd.message}"
        ObdManager.Conn.Off -> "Chưa chọn bộ OBD2 (Cài đặt → OBD2) nên chưa có vòng tua"
    }
    return o + (d.speedSource?.let { " · tốc độ theo $it" } ?: "")
}

@Composable
private fun TopStrip(
    now: Date, d: DashData, conn: ConnectionState, obdConn: ObdManager.Conn,
    notice: String?, onSettings: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column {
            Text(SimpleDateFormat("HH:mm", Locale.US).format(now), color = TextHi, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text(SimpleDateFormat("EEEE, dd/MM", Locale("vi", "VN")).format(now), color = TextLo, fontSize = 13.sp)
        }
        Spacer(Modifier.width(20.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Chip("CAN", if (conn == ConnectionState.Connected) Ok else if (conn == ConnectionState.Connecting) Warn else Bad)
            Chip("OBD2", when (obdConn) {
                is ObdManager.Conn.Connected -> Ok
                is ObdManager.Conn.Connecting -> Warn
                is ObdManager.Conn.Error -> Bad
                ObdManager.Conn.Off -> TextLo
            })
            when (d.engineOn) {
                true -> Chip("Máy nổ", Ok)
                false -> Chip("Máy tắt", TextLo)
                null -> {}
            }
            if (d.reverse) Chip("R · Số lùi", Warn, filled = true)
            if (notice != null) Chip(notice, Warn)
        }
        Box(
            Modifier.clip(RoundedCornerShape(14.dp)).background(Panel)
                .border(1.dp, PanelEdge, RoundedCornerShape(14.dp))
                .clickable(onClick = onSettings).padding(horizontal = 18.dp, vertical = 10.dp),
        ) { Text("⚙  Cài đặt", color = TextHi, fontSize = 16.sp) }
    }
}

@Composable
private fun Chip(text: String, color: Color, filled: Boolean = false) {
    Row(
        Modifier.clip(RoundedCornerShape(20.dp))
            .background(if (filled) color else color.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!filled) Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        if (!filled) Spacer(Modifier.width(6.dp))
        Text(text, color = if (filled) Bg else TextHi, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

/** Hai đồng hồ: vòng tua (trái, nhỏ hơn) và tốc độ (giữa, lớn). */
@Composable
private fun Gauges(d: DashData, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Gauge(
            value = d.rpm?.value?.div(1000), max = Dashboard.RPM_MAX / 1000, red = Dashboard.RPM_RED / 1000,
            majorStep = 1.0, label = "VÒNG TUA", unit = "×1000 v/ph",
            text = d.rpm?.let { "%.0f".format(it.value) } ?: "—", stale = d.rpm?.stale == true,
            modifier = Modifier.weight(0.85f).aspectRatio(1f, matchHeightConstraintsFirst = true),
        )
        Gauge(
            value = d.speed?.value, max = Dashboard.SPEED_MAX, red = null,
            majorStep = 20.0, label = "TỐC ĐỘ", unit = "km/h",
            text = d.speed?.let { "%.0f".format(it.value) } ?: "—", stale = d.speed?.stale == true,
            modifier = Modifier.weight(1f).aspectRatio(1f, matchHeightConstraintsFirst = true),
        )
    }
}

/**
 * Đồng hồ tròn 270°: vạch chia, số, vùng đỏ, cung giá trị chuyển màu và kim.
 * Vẽ bằng Canvas nên nét ở mọi độ phân giải màn hình.
 */
@Composable
private fun Gauge(
    value: Double?, max: Double, red: Double?, majorStep: Double,
    label: String, unit: String, text: String, modifier: Modifier, stale: Boolean = false,
) {
    // Số cũ: giữ giá trị cuối, đổi kim và chữ sang vàng.
    val needle = if (stale) Stale else Accent
    val frac by animateFloatAsState(Dashboard.fraction(value, max), tween(300), label = "kim")
    val tm = rememberTextMeasurer()
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val side = if (maxWidth < maxHeight) maxWidth else maxHeight
        Canvas(Modifier.fillMaxSize()) {
            val r = min(size.width, size.height) / 2f
            val c = center
            val stroke = r * 0.07f
            val arcR = r - stroke
            val tl = Offset(c.x - arcR, c.y - arcR)
            val arcSize = Size(arcR * 2, arcR * 2)
            val start = 135f
            val sweep = 270f
            // Nền mặt đồng hồ.
            drawCircle(Brush.radialGradient(listOf(Color(0xFF18212C), Bg), c, r), r, c)
            drawArc(PanelEdge, start, sweep, false, tl, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            if (red != null) {
                val rs = (red / max).toFloat()
                drawArc(Bad.copy(alpha = 0.55f), start + sweep * rs, sweep * (1 - rs), false, tl, arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Butt))
            }
            if (frac > 0.002f) {
                val hot = red != null && frac >= (red / max)
                drawArc(
                    if (stale) Brush.sweepGradient(listOf(Stale.copy(alpha = 0.5f), Stale), c)
                    else Brush.sweepGradient(listOf(Accent2, Accent, if (hot) Bad else Accent), c),
                    start, sweep * frac, false, tl, arcSize, style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
            // Vạch chia và số.
            val majors = (max / majorStep).toInt()
            for (i in 0..majors * 2) {
                val f = i / (majors * 2f)
                val a = Math.toRadians((start + sweep * f).toDouble())
                val major = i % 2 == 0
                val r1 = arcR - stroke * 1.1f
                val r2 = r1 - if (major) stroke * 1.1f else stroke * 0.55f
                drawLine(
                    if (major) TextHi else TextLo,
                    Offset(c.x + r1 * cos(a).toFloat(), c.y + r1 * sin(a).toFloat()),
                    Offset(c.x + r2 * cos(a).toFloat(), c.y + r2 * sin(a).toFloat()),
                    strokeWidth = if (major) r * 0.012f else r * 0.006f,
                )
                if (major) {
                    val n = "%.0f".format(i / 2 * majorStep)
                    val layout = tm.measure(n, TextStyle(color = TextLo, fontSize = (r * 0.075f).toSp()))
                    val rt = r2 - r * 0.1f
                    drawText(layout, topLeft = Offset(
                        c.x + rt * cos(a).toFloat() - layout.size.width / 2f,
                        c.y + rt * sin(a).toFloat() - layout.size.height / 2f,
                    ))
                }
            }
            // Kim.
            if (value != null) {
                rotate(start + sweep * frac, c) {
                    drawLine(needle, c, Offset(c.x + arcR * 0.78f, c.y), strokeWidth = r * 0.022f, cap = StrokeCap.Round)
                }
            }
            drawCircle(PanelEdge, r * 0.06f, c)
            drawCircle(Accent, r * 0.03f, c)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = side * 0.42f)) {
            Text(text, color = if (stale) Stale else TextHi, fontSize = (side.value * 0.13f).sp, fontWeight = FontWeight.Bold)
            Text(if (stale) "$unit · số cũ" else unit, color = if (stale) Stale else TextLo, fontSize = 13.sp)
        }
        Text(label, color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp))
    }
}

@Composable
private fun SidePanel(d: DashData, go: (Screen) -> Unit, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel)
                .border(1.dp, PanelEdge, RoundedCornerShape(18.dp)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CarTop(d.openDoors, Modifier.fillMaxHeight().aspectRatio(0.55f))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("CỬA", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                if (d.openDoors.isEmpty()) {
                    Text("Đã đóng hết", color = Ok, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                } else {
                    Text("Đang mở", color = Bad, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Door.entries.filter { it in d.openDoors }.forEach { Text("• ${it.labelVi}", color = TextHi, fontSize = 15.sp) }
                }
            }
        }
        val volt = d.voltage
        val cool = d.coolant
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile("Ắc quy", volt, "%.1f", "V", volt?.let { levelColor(Dashboard.voltLevel(it.value)) }, Modifier.weight(1f))
            Tile("Nước làm mát", cool, "%.0f", "°C",
                cool?.let { levelColor(Dashboard.coolantLevel(it.value), lowIsCold = true) }, Modifier.weight(1f), hint = "cần OBD2")
            Tile("Nhiên liệu", d.fuel, "%.0f", "%", null, Modifier.weight(1f), hint = "cần OBD2")
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile("Ngoài trời", d.outside, "%.0f", "°C", null, Modifier.weight(1f), hint = "cần OBD2")
            AirCard(d.air, d.voltage?.stale == true, { go(Screen.AirProbe) }, Modifier.weight(2f))
        }
    }
}

/**
 * Ô điều hòa (chỉ hiển thị, không điều khiển): giải mã khung Raise 0x21 thành nhiệt độ, quạt,
 * AC, gió trong/ngoài, hướng thổi. Số tô vàng khi mất kết nối CAN. Chạm để mở bài Dò mã điều hòa.
 */
@Composable
private fun AirCard(air: AirFrame?, stale: Boolean, openLog: () -> Unit, modifier: Modifier) {
    val st = air?.let { com.fytcan.core.Climate.decode(it.data) }
    Column(
        modifier.fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(Panel)
            .border(1.dp, PanelEdge, RoundedCornerShape(18.dp)).clickable(onClick = openLog)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("ĐIỀU HÒA", color = TextLo, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        if (st == null) {
            Text("Chưa nhận dữ liệu điều hòa từ hộp Raise", color = TextHi, fontSize = 15.sp, maxLines = 2)
            Text("Bật máy và điều hòa để hiện nhiệt độ, quạt", color = TextLo, fontSize = 11.sp, maxLines = 2)
        } else {
            val c = if (stale) Stale else TextHi
            Row(verticalAlignment = Alignment.Bottom) {
                Text(if (st.power) com.fytcan.core.Climate.tempText(st.tempLeft) else "TẮT", color = c,
                    fontSize = 30.sp, fontWeight = FontWeight.Bold)
                if (st.power) {
                    Text(" °C", color = TextLo, fontSize = 14.sp)
                    Spacer(Modifier.width(12.dp))
                    Text("Quạt ${st.fan}", color = c, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
            Text(st.summary(), color = TextLo, fontSize = 12.sp, maxLines = 2)
        }
    }
}

private fun levelColor(level: Int, lowIsCold: Boolean = false): Color = when (level) {
    0 -> if (lowIsCold) Accent2 else Bad
    2 -> Bad
    else -> Ok
}

@Composable
private fun Tile(
    label: String, v: DashValue?, fmt: String, unit: String, color: Color?, modifier: Modifier, hint: String? = null,
) {
    Column(
        modifier.fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(Panel)
            .border(1.dp, PanelEdge, RoundedCornerShape(18.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label.uppercase(), color = TextLo, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, maxLines = 1)
        val c = when {
            v == null -> TextLo
            v.stale -> Stale
            else -> color ?: TextHi
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(v?.let { fmt.format(it.value) } ?: "—", color = c, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(4.dp))
            Text(unit, color = TextLo, fontSize = 13.sp, modifier = Modifier.padding(bottom = 5.dp))
        }
        Text(
            when { v == null -> hint ?: "chưa có dữ liệu"; v.stale -> "số cũ (chưa cập nhật)"; else -> " " },
            color = if (v?.stale == true) Stale else TextLo, fontSize = 11.sp, maxLines = 1,
        )
    }
}

/** Hình xe nhìn từ trên (vẽ vector): cửa đang mở tô đỏ và mở chéo ra ngoài. */
@Composable
internal fun CarTop(open: Set<Door>, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val bw = w * 0.62f
        val left = (w - bw) / 2f
        val top = h * 0.06f
        val bh = h * 0.88f
        val body = Color(0xFF2A3644)
        val glass = Color(0xFF0F1720)
        val cr = CornerRadius(bw * 0.32f, bw * 0.32f)
        drawRoundRect(body, Offset(left, top), Size(bw, bh), cr)
        // Kính chắn gió, nóc, kính sau.
        drawRoundRect(glass, Offset(left + bw * 0.12f, top + bh * 0.24f), Size(bw * 0.76f, bh * 0.12f), CornerRadius(12f, 12f))
        drawRoundRect(Color(0xFF223040), Offset(left + bw * 0.14f, top + bh * 0.37f), Size(bw * 0.72f, bh * 0.36f), CornerRadius(10f, 10f))
        drawRoundRect(glass, Offset(left + bw * 0.14f, top + bh * 0.74f), Size(bw * 0.72f, bh * 0.08f), CornerRadius(10f, 10f))

        fun state(d: Door) = if (d in open) Bad else Ok.copy(alpha = 0.8f)
        val doorW = bw * 0.07f
        val stroke = doorW
        // Cửa hai bên: đoạn thẳng dọc thân; mở thì xoay ra ngoài quanh bản lề trước.
        fun side(d: Door, y0: Float, y1: Float, leftSide: Boolean) {
            val x = if (leftSide) left + doorW / 2 else left + bw - doorW / 2
            val c = state(d)
            if (d in open) {
                val dx = (y1 - y0) * 0.55f * (if (leftSide) -1 else 1)
                drawLine(c, Offset(x, y0), Offset(x + dx, y1 - (y1 - y0) * 0.15f), stroke, StrokeCap.Round)
            } else {
                drawLine(c, Offset(x, y0), Offset(x, y1), stroke, StrokeCap.Round)
            }
        }
        side(Door.FRONT_LEFT, top + bh * 0.33f, top + bh * 0.52f, true)
        side(Door.FRONT_RIGHT, top + bh * 0.33f, top + bh * 0.52f, false)
        side(Door.REAR_LEFT, top + bh * 0.54f, top + bh * 0.71f, true)
        side(Door.REAR_RIGHT, top + bh * 0.54f, top + bh * 0.71f, false)
        // Capo (trên) và cốp (dưới).
        val hoodY = top + bh * 0.05f
        val trunkY = top + bh * 0.95f
        if (Door.HOOD in open) {
            drawLine(Bad, Offset(left + bw * 0.2f, top + bh * 0.2f), Offset(left + bw * 0.8f, top - bh * 0.02f), stroke, StrokeCap.Round)
        } else {
            drawLine(state(Door.HOOD), Offset(left + bw * 0.25f, hoodY), Offset(left + bw * 0.75f, hoodY), stroke, StrokeCap.Round)
        }
        if (Door.TRUNK in open) {
            drawLine(Bad, Offset(left + bw * 0.2f, top + bh * 0.84f), Offset(left + bw * 0.8f, top + bh * 1.04f), stroke, StrokeCap.Round)
        } else {
            drawLine(state(Door.TRUNK), Offset(left + bw * 0.25f, trunkY), Offset(left + bw * 0.75f, trunkY), stroke, StrokeCap.Round)
        }
    }
}
