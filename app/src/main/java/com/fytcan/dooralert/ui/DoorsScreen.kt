package com.fytcan.dooralert.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fytcan.core.Door
import com.fytcan.core.DoorSignal
import com.fytcan.core.QuickLearn
import com.fytcan.core.ValueSignal
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.bridge.ScanSets
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Xem trạng thái từng cửa theo mã đang cấu hình, sửa mã, Học nhanh, khai báo tốc độ/điện áp/số lùi.
 * Cách hiệu chỉnh trên xe: mở từng cửa, xem dòng đó có chuyển MỞ không; nếu không, bấm Học.
 */
@Composable
fun DoorsScreen() {
    val ctx = LocalContext.current
    val repo = Graph.profiles(ctx)
    val profile by repo.profile.collectAsState()
    val source = Graph.source(ctx)
    val live = Graph.live(ctx)

    // Màn này tự nghe các mã trong hồ sơ (kể cả khi service đang tắt).
    DisposableEffect(profile) {
        val keys = profile.keys
        source.start(); source.listen(keys)
        onDispose { source.stopListening(keys) }
    }
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) { delay(300); tick++ } }

    var editDoor by remember { mutableStateOf<Door?>(null) }
    var learnDoor by remember { mutableStateOf<Door?>(null) }
    var editValue by remember { mutableStateOf<String?>(null) } // "speed" | "voltage"
    var editReverse by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(profile.car)
        if (profile.isGuess) InfoCard("Đang dùng mã mặc định (chưa kiểm)",
            "Mở rồi đóng từng cửa: dòng tương ứng phải chuyển MỞ rồi ĐÓNG. Sai thì bấm Học và mở đúng cửa đó.")

        SectionTitle("Cửa")
        tick.let { } // đọc tick để vẽ lại định kỳ
        for (door in Door.entries) {
            val sig = profile.doors[door]
            val state = sig?.let { s -> live[s.key]?.let(s::isOpen) }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(door.labelVi, Modifier.weight(1f))
                        when {
                            sig == null -> Pill("không theo dõi", Grey)
                            state == null -> Pill("chưa có dữ liệu", Grey)
                            state -> Pill("MỞ", Red)
                            else -> Pill("ĐÓNG", Green)
                        }
                    }
                    Text("Mã: " + (sig?.toString() ?: "—") +
                        (sig?.let { s -> live[s.key]?.let { "   giá trị: " + it.ints.joinToString() } } ?: ""))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { learnDoor = door }) { Text("Học") }
                        OutlinedButton(onClick = { editDoor = door }) { Text("Sửa") }
                        OutlinedButton(onClick = {
                            repo.update { it.withDoor(door, if (sig == null) DoorSignal(7, door.defaultCode()) else null) }
                        }) { Text(if (sig == null) "Theo dõi" else "Bỏ theo dõi") }
                    }
                }
            }
        }

        SectionTitle("Tín hiệu khác")
        val sp = profile.speed
        Text("Tốc độ (bíp dồn khi > 5 km/h): " + (sp?.let { "${it.key}[${it.index}] ×${it.scale}" } ?: "chưa khai báo") +
            (sp?.let { s -> live[s.key]?.let(s::read)?.let { "  →  %.1f km/h".format(it) } } ?: ""))
        OutlinedButton(onClick = { editValue = "speed" }) { Text("Sửa mã tốc độ") }
        val vt = profile.voltage
        Text("Điện áp: " + (vt?.let { "${it.key}[${it.index}] (raw + ${it.offset}) × ${it.scale}" } ?: "chưa khai báo") +
            (vt?.let { s -> live[s.key]?.let(s::read)?.let { "  →  %.1f V".format(it) } } ?: ""))
        OutlinedButton(onClick = { editValue = "voltage" }) { Text("Sửa mã điện áp") }
        val rv = profile.reverse
        Text("Số lùi: " + (rv?.toString() ?: "chưa khai báo") +
            (rv?.let { s -> live[s.key]?.let(s::isOpen)?.let { if (it) "  →  đang lùi" else "  →  không lùi" } } ?: ""))
        OutlinedButton(onClick = { editReverse = true }) { Text("Sửa mã số lùi") }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        if (profile.isGuess) {
            Button(onClick = { repo.update { it.copy(isGuess = false, car = "Ford Fiesta 2014 / Raise (đã kiểm trên xe)") } },
                Modifier.fillMaxWidth()) { Text("Đã kiểm xong trên xe: đánh dấu đúng") }
        }
        OutlinedButton(onClick = { repo.resetToDefaults() }, Modifier.fillMaxWidth()) {
            Text("Khôi phục mặc định Fiesta/Raise")
        }
        Text("Hồ sơ lưu ở ${repo.file.path}")
    }

    editDoor?.let { d ->
        DoorSignalDialog(d.labelVi, profile.doors[d] ?: DoorSignal(7, d.defaultCode()),
            onDismiss = { editDoor = null },
            onSave = { s -> repo.update { it.withDoor(d, s) }; editDoor = null })
    }
    if (editReverse) {
        DoorSignalDialog("Số lùi", profile.reverse ?: DoorSignal(0, 12),
            onDismiss = { editReverse = false },
            onSave = { s -> repo.update { it.copy(reverse = s) }; editReverse = false },
            onClear = { repo.update { it.copy(reverse = null) }; editReverse = false })
    }
    editValue?.let { which ->
        val cur = if (which == "speed") profile.speed else profile.voltage
        ValueSignalDialog(if (which == "speed") "Tốc độ (km/h)" else "Điện áp (V)",
            cur ?: if (which == "speed") ValueSignal(7, 113) else ValueSignal(0, 114, scale = 0.1),
            onDismiss = { editValue = null },
            onSave = { v -> repo.update { if (which == "speed") it.copy(speed = v) else it.copy(voltage = v) }; editValue = null },
            onClear = { repo.update { if (which == "speed") it.copy(speed = null) else it.copy(voltage = null) }; editValue = null })
    }
    learnDoor?.let { d ->
        QuickLearnDialog(d, onDismiss = { learnDoor = null }, onSave = { s ->
            repo.update { it.withDoor(d, s) }; learnDoor = null
        })
    }
}

/** Mã mặc định (module 7) của từng cửa theo app gốc FYT cho Raise Ford. */
fun Door.defaultCode() = when (this) {
    Door.HOOD -> 0; Door.FRONT_LEFT -> 1; Door.FRONT_RIGHT -> 2
    Door.REAR_LEFT -> 3; Door.REAR_RIGHT -> 4; Door.TRUNK -> 5
}

@Composable
fun DoorSignalDialog(
    title: String,
    initial: DoorSignal,
    onDismiss: () -> Unit,
    onSave: (DoorSignal) -> Unit,
    onClear: (() -> Unit)? = null,
) {
    var module by remember { mutableStateOf(initial.module.toString()) }
    var code by remember { mutableStateOf(initial.code.toString()) }
    var index by remember { mutableStateOf(initial.index.toString()) }
    var bit by remember { mutableStateOf(initial.bit?.toString() ?: "") }
    var openValue by remember { mutableStateOf(initial.openValue?.toString() ?: "") }
    val parsed = run {
        val m = module.toIntOrNull(); val c = code.toIntOrNull(); val i = index.toIntOrNull()
        if (m == null || c == null || i == null) null
        else DoorSignal(m, c, i, bit.toIntOrNull(), openValue.toIntOrNull())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row {
                    IntField("module", module, { module = it }, Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    IntField("code", code, { code = it }, Modifier.weight(1f))
                }
                Row {
                    IntField("ints[index]", index, { index = it }, Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    IntField("bit (trống = cả số)", bit, { bit = it }, Modifier.weight(1f))
                }
                IntField("giá trị = MỞ (trống = khác 0)", openValue, { openValue = it })
            }
        },
        confirmButton = { TextButton(enabled = parsed != null, onClick = { parsed?.let(onSave) }) { Text("Lưu") } },
        dismissButton = {
            Row {
                if (onClear != null) TextButton(onClick = onClear) { Text("Xóa") }
                TextButton(onClick = onDismiss) { Text("Hủy") }
            }
        },
    )
}

@Composable
fun ValueSignalDialog(
    title: String,
    initial: ValueSignal,
    onDismiss: () -> Unit,
    onSave: (ValueSignal) -> Unit,
    onClear: () -> Unit,
) {
    var module by remember { mutableStateOf(initial.module.toString()) }
    var code by remember { mutableStateOf(initial.code.toString()) }
    var index by remember { mutableStateOf(initial.index.toString()) }
    var scale by remember { mutableStateOf(initial.scale.toString()) }
    var offset by remember { mutableStateOf(initial.offset.toString()) }
    val parsed = run {
        val m = module.toIntOrNull(); val c = code.toIntOrNull(); val i = index.toIntOrNull()
        val s = scale.toDoubleOrNull(); val o = offset.toDoubleOrNull()
        if (m == null || c == null || i == null || s == null || o == null) null else ValueSignal(m, c, i, s, o)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Giá trị = (ints[index] + offset) × scale")
                Row {
                    IntField("module", module, { module = it }, Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    IntField("code", code, { code = it }, Modifier.weight(1f))
                }
                IntField("ints[index]", index, { index = it })
                Row {
                    DecField("offset", offset, { offset = it }, Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    DecField("scale", scale, { scale = it }, Modifier.weight(1f))
                }
            }
        },
        confirmButton = { TextButton(enabled = parsed != null, onClick = { parsed?.let(onSave) }) { Text("Lưu") } },
        dismissButton = {
            Row {
                TextButton(onClick = onClear) { Text("Xóa") }
                TextButton(onClick = onDismiss) { Text("Hủy") }
            }
        },
    )
}

/** Học nhanh: quan sát 3 giây (cửa đóng) để loại mã nhảy, rồi bắt mã đầu tiên đổi khi bạn mở cửa. */
@Composable
fun QuickLearnDialog(door: Door, onDismiss: () -> Unit, onSave: (DoorSignal) -> Unit) {
    val ctx = LocalContext.current
    val source = Graph.source(ctx)
    var attempt by remember { mutableLongStateOf(0L) }
    var phase by remember { mutableStateOf("Đang chuẩn bị…") }
    var found by remember { mutableStateOf<DoorSignal?>(null) }

    DisposableEffect(Unit) {
        source.start(); source.listen(ScanSets.learn)
        onDispose { source.stopListening(ScanSets.learn) }
    }
    LaunchedEffect(attempt) {
        found = null
        phase = "Giữ ${door.labelVi.lowercase()} ĐÓNG… (đăng ký mã)"
        delay(2_500) // chờ đăng ký xong lượt đầu
        val q = QuickLearn(System.currentTimeMillis(), observeMs = 3_000)
        phase = "Giữ ${door.labelVi.lowercase()} ĐÓNG, đang quan sát 3 giây…"
        val collector = launch {
            source.events.collect { ev -> if (q.onEvent(ev)) found = q.result }
        }
        while (q.isObserving(System.currentTimeMillis())) delay(100)
        phase = "MỞ ${door.labelVi.uppercase()} ngay bây giờ (chờ tối đa 30 giây)"
        val deadline = System.currentTimeMillis() + 30_000
        while (found == null && System.currentTimeMillis() < deadline) delay(100)
        collector.cancel()
        phase = if (found != null) "Tìm thấy. Đóng cửa lại rồi kiểm ở màn Cửa." else "Không thấy mã nào đổi. Thử lại?"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Học: ${door.labelVi}") },
        text = {
            Column {
                Text(phase)
                found?.let { Text("Ứng viên: $it", Modifier.padding(top = 8.dp)) }
            }
        },
        confirmButton = {
            TextButton(enabled = found != null, onClick = { found?.let(onSave) }) { Text("Lưu mã này") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { attempt++ }) { Text("Thử lại") }
                TextButton(onClick = onDismiss) { Text("Đóng") }
            }
        },
    )
}
