package com.fytcan.dooralert.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import com.fytcan.core.AirSend
import com.fytcan.core.AirTest
import com.fytcan.core.AirTests
import com.fytcan.core.Climate
import com.fytcan.core.ClimateState
import com.fytcan.core.Defaults
import com.fytcan.core.RaiseFrame
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.bridge.AirControl
import com.fytcan.dooralert.bridge.SyuBridge
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Bài thử đang chờ người dùng trả lời "có hoạt động không". */
private data class Pending(val test: AirTest, val how: AirSend, val before: ClimateState?, val after: ClimateState?)

/** Nhật ký bài thử ghi lệnh điều hòa: canlog/air_test_YYYYMMDD.txt (xuất kèm log CSV). */
private class AirTestLog(dir: File) {
    private val file = File(dir, "air_test_" + SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) + ".txt")
    private val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    fun line(s: String) {
        runCatching { dir().mkdirs(); file.appendText(fmt.format(Date()) + "  " + s + "\n") }
    }
    private fun dir() = file.parentFile!!
}

/**
 * Thử từng lệnh điều hòa (sau công tắc mặc định tắt). Mỗi bài: gửi 1 phím, chờ 1,5 s, hiện trạng thái
 * trước/sau rồi hỏi "Có hoạt động không?". Trả lời xong thì gửi phím ngược để trả lại như cũ
 * (chỉ khi trạng thái đã đổi). Bài nào được xác nhận thì lưu lại để Xiaozhi dùng sau này.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AirControlCard() {
    val ctx = LocalContext.current
    val settings = Graph.settings(ctx)
    val source = Graph.source(ctx)
    val board = Graph.board(ctx)
    val enabled by settings.airControl.collectAsState()
    val confirmed by settings.airConfirmed.collectAsState()
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Pending?>(null) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var how by remember { mutableStateOf(AirSend.parse(settings.airSend)) }
    val log = remember { AirTestLog(File(com.fytcan.dooralert.AppDirs.data(ctx), "canlog")) }

    DisposableEffect(Unit) {
        val keys = listOf(Defaults.RAISE_RAW)
        source.start()
        source.listen(keys)
        onDispose { source.stopListening(keys) }
    }

    fun state(): ClimateState? = board.frame(RaiseFrame.CMD_AIR)?.let { Climate.decode(it.first.data) }
    fun raw(): String = board.frame(RaiseFrame.CMD_AIR)?.first?.data?.joinToString(" ") { "%02X".format(it) } ?: "(không có khung 0x21)"
    fun bridge() = source as? SyuBridge

    fun run(t: AirTest) {
        busy = true
        msg = "Đang gửi: ${t.title}…"
        val h = how
        scope.launch {
            val before = state()
            log.line("THỬ ${t.id} (${t.title}) cách ${h.name}, trước: ${raw()} = ${AirTests.describe(before)}")
            when (val r = AirControl.press(bridge(), enabled, t.key, h) { log.line("  $it") }) {
                is AirControl.Result.Refused -> msg = "Không gửi: ${r.why}"
                AirControl.Result.Sent -> {
                    delay(1_500)
                    val after = state()
                    log.line("  sau 1,5 s: ${raw()} = ${AirTests.describe(after)}; app thấy đổi: ${AirTests.detected(t, before, after)}")
                    pending = Pending(t, h, before, after)
                    msg = null
                }
            }
            busy = false
        }
    }

    fun answer(ok: Boolean) {
        val p = pending ?: return
        settings.setAirConfirmed(p.test.id, ok)
        if (ok) settings.airSend = p.how.name
        log.line("  người dùng trả lời: ${if (ok) "CÓ hoạt động" else "KHÔNG"}")
        pending = null
        val undo = AirTests.undoKey(p.test, p.before, p.after)
        if (undo == null) {
            msg = (if (ok) "Đã lưu: hoạt động." else "Đã lưu: không hoạt động.") + " Không có gì cần trả lại."
            return
        }
        busy = true
        msg = "Đang trả lại trạng thái cũ…"
        scope.launch {
            log.line("  trả lại: phím $undo")
            val r = AirControl.press(bridge(), enabled, undo, p.how) { log.line("    $it") }
            delay(1_500)
            val now = state()
            log.line("  sau trả lại: ${raw()} = ${AirTests.describe(now)}")
            msg = (if (ok) "Đã lưu: hoạt động. " else "Đã lưu: không hoạt động. ") + when {
                r is AirControl.Result.Refused -> "Không trả lại được (${r.why}), anh chỉnh tay giúp."
                now == p.before -> "Đã trả lại như cũ."
                else -> "Trạng thái chưa về như cũ (${AirTests.describe(now)}), anh chỉnh tay giúp."
            }
            busy = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = enabled, onCheckedChange = { settings.setAirControl(it); pending = null; msg = null })
            Spacer(Modifier.width(8.dp))
            Text("Cho phép gửi lệnh điều hòa xuống hộp CAN (thử nghiệm)")
        }
        if (!enabled) return@Column
        Text("Bật máy và điều hòa, rồi thử từng lệnh. Sau mỗi lệnh app hỏi có hoạt động không, " +
            "rồi tự trả lại trạng thái cũ. Hiện tại: ${AirTests.describe(state())}")
        Text("Cách gửi (lần trước không chạy thì thử cách khác):")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (v in AirSend.entries) {
                FilterChip(selected = how == v, onClick = { how = v }, enabled = !busy && pending == null,
                    label = { Text(v.label) })
            }
        }
        val p = pending
        if (p != null) {
            InfoCard(
                "${p.test.title} (cách ${p.how.label}): có hoạt động không?",
                "Trước: ${AirTests.describe(p.before)}\nSau: ${AirTests.describe(p.after)}\n" +
                    when (AirTests.detected(p.test, p.before, p.after)) {
                        true -> "App thấy trạng thái đã đổi đúng."
                        false -> "App KHÔNG thấy trạng thái đổi như mong đợi."
                        null -> "App không đọc được khung điều hòa, anh nhìn bảng điều hòa giúp."
                    },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { answer(true) }, enabled = !busy) { Text("Có, hoạt động") }
                OutlinedButton(onClick = { answer(false) }, enabled = !busy) { Text("Không") }
            }
        } else {
            for (t in AirTests.ALL) {
                val mark = when {
                    t.id in confirmed -> "✓ "
                    else -> ""
                }
                OutlinedButton(onClick = { run(t) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text("${mark}Thử: ${t.title}")
                }
            }
        }
        msg?.let { Text(it) }
        if (confirmed.isNotEmpty()) {
            Text("Đã xác nhận (cách ${AirSend.parse(settings.airSend).label}): " +
                AirTests.ALL.filter { it.id in confirmed }.joinToString(", ") { it.title })
        }
        Text("Mỗi lần thử được ghi vào canlog/air_test_*.txt (nút Xuất log sẽ gom kèm).")
    }
}
