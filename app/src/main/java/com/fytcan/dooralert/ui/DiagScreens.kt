package com.fytcan.dooralert.ui

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fytcan.core.CanKey
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.diag.DiagResult
import com.fytcan.dooralert.diag.DiagStatus
import kotlinx.coroutines.delay

private const val COLS = 8
private const val ROWS = 5

/** Lưới 8×5: vuốt phủ hết các ô, và đặt thử 2 ngón trở lên. */
@Composable
fun TouchTestScreen(onDone: () -> Unit) {
    val hit = remember { mutableStateListOf<Int>() }
    var maxPointers by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent()
                    val pressed = e.changes.filter { it.pressed }
                    if (pressed.size > maxPointers) maxPointers = pressed.size
                    for (c in pressed) {
                        val col = (c.position.x / size.width * COLS).toInt().coerceIn(0, COLS - 1)
                        val row = (c.position.y / size.height * ROWS).toInt().coerceIn(0, ROWS - 1)
                        val idx = row * COLS + col
                        if (idx !in hit) hit.add(idx)
                    }
                }
            }
        }) {
            val cw = size.width / COLS; val ch = size.height / ROWS
            for (r in 0 until ROWS) for (c in 0 until COLS) {
                val i = r * COLS + c
                drawRect(if (i in hit) Color(0xFF2E7D32) else Color(0xFF424242),
                    topLeft = Offset(c * cw + 2, r * ch + 2), size = Size(cw - 4, ch - 4))
            }
        }
        Column(Modifier.align(Alignment.Center).background(Color(0xCC000000)).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Đã chạm ${hit.size}/${COLS * ROWS} ô · tối đa $maxPointers ngón cùng lúc", color = Color.White)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val ok = hit.size == COLS * ROWS && maxPointers >= 2
                    DiagStore.results["touch"] = DiagResult(if (ok) DiagStatus.PASS else DiagStatus.FAIL,
                        "Chạm ${hit.size}/${COLS * ROWS} ô, đa chạm tối đa $maxPointers ngón")
                    onDone()
                }) { Text("Xong") }
                OutlinedButton(onClick = { hit.clear(); maxPointers = 0 }) { Text("Làm lại") }
            }
        }
    }
}

private val COLORS = listOf(Color.Red, Color.Green, Color.Blue, Color.White, Color.Black)
private val COLOR_NAMES = listOf("đỏ", "xanh lá", "xanh lam", "trắng", "đen")

/** Nền màu toàn màn, chạm để đổi màu. Cuối cùng hỏi có điểm chết / sọc không. */
@Composable
fun DisplayTestScreen(onDone: () -> Unit) {
    var i by remember { mutableIntStateOf(0) }
    if (i < COLORS.size) {
        Box(Modifier.fillMaxSize().background(COLORS[i]).clickable { i++ }) {
            Text("Nền ${COLOR_NAMES[i]}: tìm điểm chết, sọc. Chạm để tiếp.",
                color = if (COLORS[i] == Color.White) Color.Black else Color.White,
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp))
        }
    } else {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Bạn có thấy điểm chết, sọc hay vùng loang màu không?")
            Button(onClick = {
                DiagStore.results["display"] = DiagResult(DiagStatus.PASS, "Không thấy lỗi trên 5 màu nền")
                onDone()
            }) { Text("Không, màn hình tốt") }
            OutlinedButton(onClick = {
                DiagStore.results["display"] = DiagResult(DiagStatus.FAIL, "Bạn báo có điểm chết / sọc")
                onDone()
            }) { Text("Có lỗi") }
            OutlinedButton(onClick = { i = 0 }) { Text("Xem lại") }
        }
    }
}

/**
 * Bấm lần lượt từng phím (vô lăng, phím cứng). App ghi keycode Android nhận được và
 * mã CAN nào đổi ở module 0 và 10 (phím vô lăng FYT thường đi qua MCU, không thành keycode).
 */
@Composable
fun KeysTestScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val source = Graph.source(ctx)
    val live = Graph.live(ctx)
    val log = remember { mutableStateListOf<String>() }
    val focus = remember { FocusRequester() }
    val keys = remember { (0..255).map { CanKey(0, it) } + (0..255).map { CanKey(10, it) } }

    DisposableEffect(Unit) {
        source.start(); source.listen(keys)
        onDispose { source.stopListening(keys) }
    }
    LaunchedEffect(Unit) {
        focus.requestFocus()
        delay(2_500) // chờ đăng ký mã
        var last = live.snapshot().filter { it.key.module == 0 || it.key.module == 10 }
            .associate { it.key to it.changeCount }
        while (true) {
            delay(300)
            val now = live.snapshot().filter { it.key.module == 0 || it.key.module == 10 }
            for (r in now) {
                val before = last[r.key]
                if (before != null && r.changeCount > before) {
                    log.add(0, "CAN ${r.key} = ${r.current.ints.joinToString()}")
                }
            }
            last = now.associate { it.key to it.changeCount }
        }
    }
    Column(
        Modifier.fillMaxSize().padding(16.dp).focusRequester(focus).focusable()
            .onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown) {
                    val code = e.nativeKeyEvent.keyCode
                    log.add(0, "Phím Android: ${AndroidKeyEvent.keyCodeToString(code)} ($code)")
                }
                false
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Bấm lần lượt từng phím vô lăng và phím cứng. Mỗi phím nên sinh một dòng bên dưới. " +
            "Phím âm lượng có thể bị hệ thống giữ lại.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                DiagStore.results["keys"] = DiagResult(DiagStatus.CONFIRM,
                    "${log.size} sự kiện. " + log.take(8).joinToString("; "))
                onDone()
            }) { Text("Xong") }
            OutlinedButton(onClick = { log.clear() }) { Text("Xóa") }
        }
        Column(Modifier.verticalScroll(rememberScrollState())) { log.forEach { Text(it) } }
    }
}
