package com.fytcan.dooralert.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fytcan.core.Defaults
import com.fytcan.core.KeyAction
import com.fytcan.core.KeyBinding
import com.fytcan.core.RaiseFrame
import com.fytcan.core.SignalBoard
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.alert.MonitorService
import com.fytcan.dooralert.keys.KeyActionRunner
import kotlinx.coroutines.delay

private data class AppEntry(val pkg: String, val label: String)

/**
 * Gán phím xe: bấm một phím (vô lăng, bàn phím số, nút táp lô) → app bắt mã từ khung 0x20 của
 * hộp Raise → chọn chức năng. Trong lúc màn này mở, phím chỉ được học, không chạy chức năng.
 */
@Composable
fun KeyMapScreen() {
    val ctx = LocalContext.current
    val repo = remember { Graph.keys(ctx) }
    val source = remember { Graph.source(ctx) }
    val map by repo.map.collectAsState()
    var lastKey by remember { mutableStateOf<RaiseFrame.KeyPress?>(null) }
    var lastAt by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var editing by remember { mutableStateOf<Int?>(null) }

    DisposableEffect(Unit) {
        repo.learning.value = true
        source.start(); source.listen(listOf(Defaults.RAISE_RAW))
        onDispose {
            repo.learning.value = false
            source.stopListening(listOf(Defaults.RAISE_RAW))
            if (repo.map.value.isNotEmpty()) MonitorService.start(ctx)
        }
    }
    LaunchedEffect(Unit) {
        source.events.collect { ev ->
            if (ev.key != Defaults.RAISE_RAW) return@collect
            RaiseFrame.parse(ev.ints).filter { it.checksumOk }.mapNotNull { it.key() }
                .lastOrNull { it.state != 0 }?.let { lastKey = it; lastAt = System.currentTimeMillis() }
        }
    }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(500) } }

    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val k = lastKey
        Column(Modifier.fillMaxWidth().background(Color(0xFF263238)).padding(12.dp)) {
            if (k == null) {
                Text("Bấm một phím trên xe (vô lăng, bàn phím số, nút táp lô)…", color = Color.White, fontSize = 20.sp)
                Text("Phím nào hộp CAN gửi lên sẽ hiện ở đây.", color = Color(0xFFB0BEC5))
            } else {
                val name = RaiseFrame.KEY_NAMES[k.code]?.let { " ($it)" } ?: ""
                Text("Phím mã ${k.code}$name", color = Color(0xFFFFE082), fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text("${SignalBoard.stateVi(k.state)} · ${SignalBoard.ago(now - lastAt)} · đang gán: " +
                    (map[k.code]?.let(::describe) ?: "chưa gán"), color = Color.White)
                Button(onClick = { editing = k.code }, Modifier.padding(top = 6.dp)) { Text("Gán chức năng cho phím ${k.code}") }
            }
        }
        InfoCard("Lưu ý",
            "Phím 1, 2, 5 (tăng/giảm âm, trợ lý) máy đã tự xử lý: gán thêm có thể chạy 2 lần. " +
                "Phím đã gán chạy cả khi app đóng (dịch vụ nền). App chỉ đọc mã phím, không gửi gì xuống xe.")
        Text("Phím đã gán (${map.size})", fontWeight = FontWeight.Bold)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(map.values.sortedBy { it.code }) { b ->
                Row(Modifier.fillMaxWidth().background(Color(0xFFF5F5F5)).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Phím ${b.code} → ${describe(b)}", Modifier.weight(1f))
                    TextButton(onClick = { KeyActionRunner.run(ctx, b) }) { Text("Thử") }
                    TextButton(onClick = { editing = b.code }) { Text("Sửa") }
                    TextButton(onClick = { repo.remove(b.code) }) { Text("Xóa", color = Color(0xFFC62828)) }
                }
            }
        }
    }

    editing?.let { code ->
        ActionPicker(code, onDismiss = { editing = null }, onPick = { b -> repo.set(b); editing = null })
    }
}

private fun describe(b: KeyBinding) =
    if (b.action == KeyAction.OPEN_APP) "Mở ${b.argLabel ?: b.arg}" else b.action.labelVi

@Composable
private fun ActionPicker(code: Int, onDismiss: () -> Unit, onPick: (KeyBinding) -> Unit) {
    val ctx = LocalContext.current
    var choosingApp by remember { mutableStateOf(false) }
    val apps = remember(choosingApp) {
        if (!choosingApp) emptyList() else {
            val pm = ctx.packageManager
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .map { AppEntry(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
                .distinctBy { it.pkg }.sortedBy { it.label.lowercase() }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (choosingApp) "Chọn app cho phím $code" else "Phím $code làm gì?") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                if (choosingApp) {
                    items(apps) { a ->
                        Text(a.label, Modifier.fillMaxWidth().clickable {
                            onPick(KeyBinding(code, KeyAction.OPEN_APP, a.pkg, a.label))
                        }.padding(vertical = 10.dp), fontSize = 18.sp)
                        HorizontalDivider()
                    }
                } else {
                    items(KeyAction.entries) { a ->
                        Text(a.labelVi, Modifier.fillMaxWidth().clickable {
                            if (a.needsArg) choosingApp = true else onPick(KeyBinding(code, a))
                        }.padding(vertical = 10.dp), fontSize = 18.sp)
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            OutlinedButton(onClick = { if (choosingApp) choosingApp = false else onDismiss() }) {
                Text(if (choosingApp) "‹ Chức năng khác" else "Hủy")
            }
        },
    )
}
