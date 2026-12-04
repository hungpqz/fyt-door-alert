package com.fytcan.dooralert.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fytcan.core.SignalBoard
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.alert.MonitorService
import com.fytcan.dooralert.bridge.SyuBridge
import com.fytcan.dooralert.debug.Exporter
import com.fytcan.dooralert.debug.LiveBoard
import com.fytcan.dooralert.debug.LogSession
import kotlinx.coroutines.delay

/**
 * Ghi log theo checklist: Bắt đầu → làm từng bước → Tiếp → … → Dừng.
 * Bảng tín hiệu sống ở dưới; có thể bật bảng nổi để làm từ màn hình khác (camera lùi…).
 */
@Composable
fun LogScreen() {
    val ctx = LocalContext.current
    val settings = Graph.settings(ctx)
    val board = remember { Graph.board(ctx) }
    val source = remember { Graph.source(ctx) }
    val st by LogSession.state.collectAsState()
    val panelOn by settings.panelEnabled.collectAsState()
    var lines by remember { mutableStateOf(emptyList<SignalBoard.Line>()) }
    var registered by remember { mutableIntStateOf(0) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Nghe mã của bảng tín hiệu khi màn này mở (đếm tham chiếu trong SyuBridge, chỉ đọc).
    DisposableEffect(Unit) {
        val keys = LiveBoard.keys(Graph.profiles(ctx).profile.value)
        source.start(); source.listen(keys)
        onDispose { source.stopListening(keys) }
    }
    LaunchedEffect(Unit) {
        while (true) {
            lines = board.lines()
            registered = (source as? SyuBridge)?.registeredCount ?: 0
            now = System.currentTimeMillis()
            delay(250)
        }
    }

    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = panelOn, onCheckedChange = {
                settings.setPanelEnabled(it)
                if (it) MonitorService.start(ctx)
            })
            Spacer(Modifier.width(8.dp))
            Text("Hiện bảng tín hiệu nổi trên mọi màn hình (có nút Tiếp/Dừng)")
        }

        when {
            st.active -> ActiveStep(st, now, registered)
            st.finished -> Summary(st, onExport = {
                val msg = runCatching { Exporter.export(ctx) }.getOrElse { "Lỗi: ${it.message}" }
                Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            }, onAgain = { LogSession.reset() })
            else -> Intro(st, onStart = {
                LogSession.start(ctx)
                MonitorService.start(ctx)
            })
        }

        if (!st.finished) {
            HorizontalDivider()
            Text("Tín hiệu sống (vàng ● = vừa đổi)", fontWeight = FontWeight.Bold)
            SignalLines(lines, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Intro(st: LogSession.State, onStart: () -> Unit) {
    InfoCard(
        "Cách ghi log hiệu quả",
        "Bấm Bắt đầu rồi làm đúng từng bước theo thứ tự. Xong một bước bấm Tiếp (trên app hoặc bảng nổi). " +
            "Bước không làm được thì Bỏ qua. Cuối cùng bấm Dừng: app lưu log CSV có mốc từng bước và " +
            "tóm tắt mã nào đổi trong bước nào. Bước 1 (ngồi yên) để app biết mã nào tự nhảy.",
    )
    Button(onClick = onStart, Modifier.fillMaxWidth()) { Text("▶ Bắt đầu ghi (${st.steps.size} bước)", fontSize = 20.sp) }
    Text(st.steps.mapIndexed { i, s -> "${i + 1}. ${s.title}" + if (s.caution) " ⚠" else "" }.joinToString("\n"),
        style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun ActiveStep(st: LogSession.State, now: Long, registered: Int) {
    val step = st.step ?: return
    val secs = (now - st.stepStartMs) / 1000
    Column(
        Modifier.fillMaxWidth().background(Color(0xFF263238)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Bước ${st.index + 1}/${st.steps.size} · ${secs}s · đang nghe $registered mã",
            color = Color(0xFFB0BEC5))
        Text(step.title, fontSize = 28.sp, fontWeight = FontWeight.Bold,
            color = if (step.caution) Color(0xFFFF8A80) else Color(0xFFFFE082))
        Text(step.detail, fontSize = 18.sp, color = Color.White)
        if (step.caution) Text("⚠ Chỉ làm khi an toàn. Không thao tác màn hình khi đang lái.", color = Color(0xFFFF8A80))
        st.steps.getOrNull(st.index + 1)?.let { Text("Tiếp theo: ${it.title}", color = Color(0xFFB0BEC5)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { LogSession.next() }, Modifier.weight(2f)) { Text("Tiếp ▶", fontSize = 20.sp) }
            OutlinedButton(onClick = { LogSession.skip() }, Modifier.weight(1f)) { Text("Bỏ qua", color = Color.White) }
            OutlinedButton(onClick = { LogSession.stop() }, Modifier.weight(1f)) { Text("■ Dừng", color = Color(0xFFFF8A80)) }
        }
    }
}

@Composable
private fun Summary(st: LogSession.State, onExport: () -> Unit, onAgain: () -> Unit) {
    val ctx = LocalContext.current
    val labels = remember { Graph.labels(ctx) }
    Text("Đã dừng. Log: ${st.csv ?: "?"} · tóm tắt: ${st.savedTo ?: "không lưu được"}")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onExport) { Text("Xuất zip ra Download") }
        OutlinedButton(onClick = onAgain) { Text("Ghi lượt mới") }
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(st.summary) { _, s ->
            Column(Modifier.fillMaxWidth().background(Color(0xFFF5F5F5)).padding(8.dp)) {
                val dur = s.endMs?.let { " · ${(it - s.startMs) / 1000}s" }.orEmpty()
                Text("${s.index + 1}. ${s.step.title}$dur" + if (s.skipped) " (bỏ qua)" else "", fontWeight = FontWeight.Bold)
                Text("Mã đổi: " + if (s.changed.isEmpty()) "không có" else
                    s.changed.joinToString(", ") { k -> labels[k]?.let { "$k ($it)" } ?: k.toString() })
                if (s.keyPresses.isNotEmpty()) Text("Phím: " + s.keyPresses.joinToString(", ") { it.code.toString() })
                if (s.noisy.isNotEmpty()) Text("Nhiễu (cũng đổi khi ngồi yên): ${s.noisy.size} mã", color = Color.Gray)
            }
        }
    }
}

@Composable
fun SignalLines(lines: List<SignalBoard.Line>, modifier: Modifier = Modifier) {
    LazyColumn(modifier) {
        itemsIndexed(lines) { _, l ->
            Text(
                (if (l.fresh) "● " else "  ") + l.label.padEnd(13) + l.value,
                fontFamily = FontFamily.Monospace,
                fontWeight = if (l.fresh) FontWeight.Bold else FontWeight.Normal,
                color = if (l.fresh) Color(0xFFE65100) else Color.Unspecified,
                modifier = Modifier.fillMaxWidth().background(if (l.fresh) Color(0xFFFFF59D) else Color.Transparent),
            )
        }
    }
}
