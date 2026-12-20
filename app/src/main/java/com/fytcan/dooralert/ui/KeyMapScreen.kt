package com.fytcan.dooralert.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fytcan.core.Defaults
import com.fytcan.core.KeyAction
import com.fytcan.core.KeyBinding
import com.fytcan.core.KeyGroup
import com.fytcan.core.RaiseFrame
import com.fytcan.core.SignalBoard
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.alert.MonitorService
import com.fytcan.dooralert.keys.KeyActionRunner
import com.fytcan.dooralert.launcher.AppEntry
import com.fytcan.dooralert.launcher.Apps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Đang chọn chức năng cho phím nào, bấm hay giữ lâu. */
private data class Target(val code: Int, val hold: Boolean)

/**
 * Gán phím xe: bấm một phím (vô lăng…) → app bắt mã từ khung 0x20 của hộp Raise → chọn chức năng
 * cho BẤM và (tùy chọn) GIỮ LÂU. Trong lúc màn này mở, phím chỉ được học, không chạy chức năng.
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
    var target by remember { mutableStateOf<Target?>(null) }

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

    Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val k = lastKey
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF263238)).padding(12.dp)) {
                if (k == null) {
                    Text("Học phím: bấm một phím trên vô lăng…", color = Color.White, fontSize = 20.sp)
                    Text("Phím nào hộp CAN gửi lên sẽ hiện ở đây. Phím trên mặt màn do FYT tự xử lý, app không bắt được.",
                        color = Color(0xFFB0BEC5))
                } else {
                    val name = RaiseFrame.KEY_NAMES[k.code]?.let { " ($it)" } ?: ""
                    Text("Phím mã ${k.code}$name", color = Color(0xFFFFE082), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text("${SignalBoard.stateVi(k.state)} · ${SignalBoard.ago(now - lastAt)}", color = Color.White)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        Button(onClick = { target = Target(k.code, false) }) { Text("Gán khi BẤM") }
                        Button(onClick = { target = Target(k.code, true) }) { Text("Gán khi GIỮ LÂU") }
                    }
                }
            }
            InfoCard("Lưu ý",
                "Phím 1, 2, 5 (tăng/giảm âm, giọng nói) FYT đã tự xử lý: gán thêm có thể chạy 2 lần. " +
                    "Phím có chức năng giữ lâu sẽ chạy chức năng bấm khi nhả tay (trễ một chút). " +
                    "Phím đã gán chạy cả khi app đóng (dịch vụ nền). App chỉ đọc mã phím, không gửi gì xuống xe.")
            Text("Phím đã gán (${map.size})", fontWeight = FontWeight.Bold)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(map.values.sortedBy { it.code }) { b ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFFF5F5F5)).padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Phím ${b.code}", Modifier.width(90.dp), fontWeight = FontWeight.Bold)
                        Column(Modifier.weight(1f).clickable { target = Target(b.code, false) }) {
                            Text("BẤM", fontSize = 11.sp, color = Color.Gray)
                            Text(describe(b.action, b.argLabel ?: b.arg))
                        }
                        Column(Modifier.weight(1f).clickable { target = Target(b.code, true) }) {
                            Text("GIỮ LÂU", fontSize = 11.sp, color = Color.Gray)
                            Text(b.holdAction?.let { describe(it, b.holdArgLabel ?: b.holdArg) } ?: "—")
                        }
                        TextButton(onClick = { KeyActionRunner.run(ctx, b) }) { Text("Thử") }
                        TextButton(onClick = { repo.remove(b.code) }) { Text("Xóa", color = Color(0xFFC62828)) }
                    }
                }
            }
        }
    }

    var showGuide by remember { mutableStateOf(false) }
    target?.let { t ->
        val cur = map[t.code]
        ActionPicker(
            title = "Phím ${t.code} · ${if (t.hold) "giữ lâu" else "bấm"} → chọn chức năng",
            allowClear = t.hold && cur?.holdAction != null,
            onDismiss = { target = null },
            onPick = { action, arg, label ->
                val base = cur ?: KeyBinding(t.code, action ?: KeyAction.HOME, arg, label)
                val b = when {
                    t.hold -> base.copy(holdAction = action, holdArg = arg, holdArgLabel = label)
                    action != null -> base.copy(action = action, arg = arg, argLabel = label)
                    else -> base
                }
                // Mới gán GIỮ LÂU mà chưa có chức năng BẤM: để bấm là "Về màn chính".
                repo.set(b)
                target = null
                if (action == KeyAction.XIAOZHI) showGuide = true
            },
        )
    }
    if (showGuide) XiaozhiGuideDialog(onClose = { showGuide = false })
}

private fun describe(a: KeyAction, arg: String?) =
    if (a == KeyAction.OPEN_APP) "Mở app: ${arg ?: "?"}" else a.labelVi

/** Bảng chọn chức năng chia nhóm như bản nháp. action = null nghĩa là bỏ chức năng giữ lâu. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionPicker(
    title: String, allowClear: Boolean, onDismiss: () -> Unit,
    onPick: (action: KeyAction?, arg: String?, label: String?) -> Unit,
) {
    val ctx = LocalContext.current
    var choosingApp by remember { mutableStateOf(false) }
    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    LaunchedEffect(choosingApp) { if (choosingApp && apps.isEmpty()) apps = withContext(Dispatchers.IO) { Apps.list(ctx) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (choosingApp) "Chọn app" else title) },
        text = {
            if (choosingApp) {
                LazyColumn(Modifier.heightIn(max = 440.dp)) {
                    items(apps) { a ->
                        Text(a.label, Modifier.fillMaxWidth().clickable { onPick(KeyAction.OPEN_APP, a.pkg, a.label) }
                            .padding(vertical = 10.dp), fontSize = 18.sp)
                        HorizontalDivider()
                    }
                }
            } else {
                Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (g in KeyGroup.entries) {
                        Text(g.labelVi.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0E7490))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            KeyAction.entries.filter { it.group == g }.forEach { a ->
                                Chip(a.labelVi) { if (a.needsArg) choosingApp = true else onPick(a, null, null) }
                            }
                            if (g == KeyGroup.APP) {
                                for ((pkg, label) in QUICK_APPS) {
                                    if (Apps.installed(ctx, pkg)) Chip(label) { onPick(KeyAction.OPEN_APP, pkg, label) }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (allowClear && !choosingApp) TextButton(onClick = { onPick(null, null, null) }) { Text("Bỏ chức năng giữ lâu") }
        },
        dismissButton = {
            OutlinedButton(onClick = { if (choosingApp) choosingApp = false else onDismiss() }) {
                Text(if (choosingApp) "‹ Chức năng khác" else "Hủy")
            }
        },
    )
}

/** Lối tắt app hay dùng (chỉ hiện nếu đã cài). */
private val QUICK_APPS = listOf(
    "com.google.android.apps.youtube.music" to "YouTube Music",
    "com.google.android.apps.maps" to "Google Maps",
    "com.google.android.youtube" to "YouTube",
    "com.syu.settings" to "Cài đặt màn FYT",
    "com.android.settings" to "Cài đặt Android",
    "com.syu.radio" to "Radio",
)

@Composable
private fun Chip(text: String, onClick: () -> Unit) {
    Text(
        text,
        Modifier.clip(RoundedCornerShape(10.dp)).border(1.dp, Color(0xFFB0BEC5), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        fontSize = 15.sp,
    )
}
