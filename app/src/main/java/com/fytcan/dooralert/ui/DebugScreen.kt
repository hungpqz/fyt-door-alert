package com.fytcan.dooralert.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fytcan.core.Door
import com.fytcan.core.DoorSignal
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.bridge.SyuBridge
import com.fytcan.dooralert.debug.CanLogger
import com.fytcan.dooralert.debug.DebugFormat
import com.fytcan.dooralert.debug.DebugRow
import com.fytcan.dooralert.debug.Exporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Xem mọi thứ com.syu.ms gửi ra. Quét module 0–17 × mã 0–2047 chỉ khi màn này mở.
 * Bấm vào một dòng để đặt tên (labels.json) hoặc gán mã đó cho một cửa.
 * Không có nút gửi lệnh nào.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebugScreen() {
    val ctx = LocalContext.current
    val source = remember { Graph.source(ctx) }
    val live = remember { Graph.live(ctx) }
    val labels = remember { Graph.labels(ctx) }
    val repo = Graph.profiles(ctx)
    val conn by source.connection.collectAsState()
    val logger = remember { CanLogger(ctx) { ev -> Graph.board(ctx).noteFor(ev) } }
    var rows by remember { mutableStateOf(emptyList<DebugRow>()) }
    var paused by remember { mutableStateOf(false) }
    var recentOnly by remember { mutableStateOf(false) }
    var moduleFilter by remember { mutableIntStateOf(-1) }
    var selected by remember { mutableStateOf<DebugRow?>(null) }
    var markText by remember { mutableStateOf("") }
    var registered by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        val keys = SyuBridge.allScanKeys()
        source.start()
        source.listen(keys)
        onDispose {
            source.stopListening(keys)
            logger.close()
        }
    }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { source.events.collect { ev -> logger.log(ev) } }
    }
    LaunchedEffect(paused) {
        while (!paused) {
            rows = live.snapshot()
            registered = (source as? SyuBridge)?.registeredCount ?: 0
            delay(300)
        }
    }

    val now = System.currentTimeMillis()
    val modules = rows.map { it.key.module }.distinct().sorted()
    val shown = rows.filter {
        (moduleFilter < 0 || it.key.module == moduleFilter) &&
            (!recentOnly || now - it.current.timeMs < 10_000)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Text("${conn.vi()} · đã đăng ký $registered mã · có dữ liệu ${rows.size} mã",
            style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = { paused = !paused }) { Text(if (paused) "Tiếp tục" else "Tạm dừng") }
            OutlinedButton(onClick = { recentOnly = !recentOnly }) { Text(if (recentOnly) "Hiện tất cả" else "Chỉ mã đổi 10 s") }
            OutlinedButton(onClick = {
                val msg = runCatching { Exporter.export(ctx) }.getOrElse { "Lỗi: ${it.message}" }
                Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            }) { Text("Xuất") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(markText, { markText = it }, label = { Text("Ghi chú mốc (vd: vừa bật đèn pha)") },
                singleLine = true, modifier = Modifier.weight(1f))
            Button(onClick = { logger.mark(markText.ifBlank { "mốc" }); markText = "" },
                Modifier.padding(top = 8.dp)) { Text("Đánh dấu") }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item { FilterChip(selected = moduleFilter < 0, onClick = { moduleFilter = -1 }, label = { Text("Tất cả") }) }
            items(modules) { m ->
                FilterChip(selected = moduleFilter == m, onClick = { moduleFilter = m }, label = { Text("M$m") })
            }
        }
        Text("Log: ${logger.dir.path}", style = MaterialTheme.typography.bodySmall)
        LazyColumn(Modifier.fillMaxSize()) {
            items(shown, key = { it.key.toString() }) { r ->
                val recent = now - r.current.timeMs < 2_000
                Column(Modifier.fillMaxWidth().clickable { selected = r }.padding(vertical = 4.dp)) {
                    Text(
                        "${r.key}  ×${r.changeCount}" + (labels[r.key]?.let { "  · $it" } ?: ""),
                        fontWeight = FontWeight.Bold,
                        color = if (recent) Color(0xFFD32F2F) else Color.Unspecified,
                    )
                    Text(
                        DebugFormat.values(r.current) + (r.previous?.let { "\ntrước: " + it.ints.joinToString() } ?: ""),
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                HorizontalDivider()
            }
        }
    }

    selected?.let { r ->
        var name by remember(r.key) { mutableStateOf(labels[r.key] ?: "") }
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text("Mã ${r.key}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(DebugFormat.values(r.current), fontFamily = FontFamily.Monospace)
                    OutlinedTextField(name, { name = it }, label = { Text("Tên (lưu vào labels.json)") }, singleLine = true)
                    Text("Gán mã này cho (mở = ints[0] ≠ 0; chỉnh chi tiết ở màn Cửa):")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(Door.entries) { d ->
                            OutlinedButton(onClick = {
                                repo.update { it.withDoor(d, DoorSignal(r.key.module, r.key.code)) }
                                if (name.isBlank()) labels.set(r.key, d.labelVi)
                                Toast.makeText(ctx, "Đã gán ${r.key} cho ${d.labelVi}", Toast.LENGTH_SHORT).show()
                                selected = null
                            }) { Text(d.labelVi) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { labels.set(r.key, name); selected = null }) { Text("Lưu tên") } },
            dismissButton = { TextButton(onClick = { selected = null }) { Text("Đóng") } },
        )
    }
}
