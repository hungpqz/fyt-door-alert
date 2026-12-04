package com.fytcan.dooralert.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.bridge.SyuBridge
import com.fytcan.dooralert.debug.CanLogger
import com.fytcan.dooralert.debug.DebugRow
import com.fytcan.dooralert.debug.DebugTable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * GĐ1: xem mọi thứ com.syu.ms gửi ra, để dò mã cửa.
 * Quét module 0–17 × mã 0–2047 chỉ khi màn này mở. Không có nút gửi lệnh nào.
 * TODO(GĐ1): lọc theo module, "chỉ mã đổi trong 10 s", đặt tên (labels.json), nút Xuất.
 */
@Composable
fun DebugScreen() {
    val ctx = LocalContext.current
    val source = remember { Graph.source(ctx) }
    val conn by source.connection.collectAsState()
    val table = remember { DebugTable() }
    val logger = remember { CanLogger(ctx) }
    var rows by remember { mutableStateOf(emptyList<DebugRow>()) }
    var paused by remember { mutableStateOf(false) }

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
        withContext(Dispatchers.Default) {
            source.events.collect { ev -> table.onEvent(ev); logger.log(ev) }
        }
    }
    LaunchedEffect(paused) {
        while (!paused) { rows = table.snapshot(); delay(300) }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Debug CAN · $conn · ${rows.size} mã", style = MaterialTheme.typography.titleMedium)
        Row {
            Button(onClick = { paused = !paused }) { Text(if (paused) "Tiếp tục" else "Tạm dừng") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { logger.mark("mốc ${System.currentTimeMillis()}") }) { Text("Đánh dấu mốc") }
        }
        Text("Log: ${logger.dir.path}", style = MaterialTheme.typography.bodySmall)
        LazyColumn(Modifier.fillMaxSize()) {
            items(rows, key = { it.key.toString() }) { r ->
                val recent = System.currentTimeMillis() - r.current.timeMs < 2_000
                Column(Modifier.padding(vertical = 4.dp)) {
                    Text(
                        "${r.key}  ×${r.changeCount}",
                        color = if (recent) Color(0xFFD32F2F) else Color.Unspecified,
                    )
                    Text(
                        "ints: " + r.current.ints.joinToString(" | ") { DebugTable.formatInt(it) } +
                            (if (r.current.flts.isNotEmpty()) "\nflts: " + r.current.flts.joinToString() else "") +
                            (if (r.current.strs.isNotEmpty()) "\nstrs: " + r.current.strs.joinToString() else "") +
                            (r.previous?.let { "\ntrước: " + it.ints.joinToString() } ?: ""),
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                HorizontalDivider()
            }
        }
    }
}
