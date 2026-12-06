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

/** Bài thử đang chờ người dùng trả lời "có hoạt động không". */
private data class Pending(val test: AirTest, val before: ClimateState?, val after: ClimateState?)

/**
 * Thử từng lệnh điều hòa (sau công tắc mặc định tắt). Mỗi bài: gửi 1 phím, chờ 1,5 s, hiện trạng thái
 * trước/sau rồi hỏi "Có hoạt động không?". Trả lời xong thì gửi phím ngược để trả lại như cũ
 * (chỉ khi trạng thái đã đổi). Bài nào được xác nhận thì lưu lại để Xiaozhi dùng sau này.
 */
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

    DisposableEffect(Unit) {
        val keys = listOf(Defaults.RAISE_RAW)
        source.start()
        source.listen(keys)
        onDispose { source.stopListening(keys) }
    }

    fun state(): ClimateState? = board.frame(RaiseFrame.CMD_AIR)?.let { Climate.decode(it.first.data) }
    fun bridge() = source as? SyuBridge

    fun run(t: AirTest) {
        busy = true
        msg = "Đang gửi: ${t.title}…"
        scope.launch {
            val before = state()
            when (val r = AirControl.press(bridge(), enabled, t.key)) {
                is AirControl.Result.Refused -> msg = "Không gửi: ${r.why}"
                AirControl.Result.Sent -> {
                    delay(1_500)
                    pending = Pending(t, before, state())
                    msg = null
                }
            }
            busy = false
        }
    }

    fun answer(ok: Boolean) {
        val p = pending ?: return
        settings.setAirConfirmed(p.test.id, ok)
        pending = null
        val undo = AirTests.undoKey(p.test, p.before, p.after)
        if (undo == null) {
            msg = (if (ok) "Đã lưu: hoạt động." else "Đã lưu: không hoạt động.") + " Không có gì cần trả lại."
            return
        }
        busy = true
        msg = "Đang trả lại trạng thái cũ…"
        scope.launch {
            val r = AirControl.press(bridge(), enabled, undo)
            delay(1_500)
            val now = state()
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
        val p = pending
        if (p != null) {
            InfoCard(
                "${p.test.title}: có hoạt động không?",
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
            Text("Đã xác nhận: " + AirTests.ALL.filter { it.id in confirmed }.joinToString(", ") { it.title })
        }
    }
}
