package com.fytcan.dooralert.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fytcan.core.Door
import com.fytcan.core.DoorDiscovery
import com.fytcan.core.DoorSignal
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.bridge.ScanSets
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Wizard dò cửa 3/3 (SPEC.md): ghi mốc khi đóng hết, rồi với từng cửa mở/đóng 3 lần.
 * Mã nào đổi khi mở và trở về khi đóng ở cả 3 lần là ứng viên. Bạn chọn, app lưu vào hồ sơ.
 */
@Composable
fun WizardScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val source = Graph.source(ctx)
    val live = Graph.live(ctx)
    val repo = Graph.profiles(ctx)
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) {
        source.start(); source.listen(ScanSets.learn)
        onDispose { source.stopListening(ScanSets.learn) }
    }

    val doors = Door.entries
    var doorIdx by remember { mutableIntStateOf(-1) }      // -1 = chưa ghi mốc
    var round by remember { mutableIntStateOf(1) }
    var waitingOpen by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var discovery by remember { mutableStateOf<DoorDiscovery?>(null) }
    var candidates by remember { mutableStateOf<List<DoorDiscovery.Candidate>?>(null) }
    var chosen by remember { mutableIntStateOf(0) }
    val results = remember { mutableMapOf<Door, DoorSignal?>() }

    fun settle(action: () -> Unit) {
        busy = true
        scope.launch { delay(2_000); action(); busy = false }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Xe đỗ, bật khóa điện (ACC/ON). Mỗi lần bấm, app chờ 2 giây cho tín hiệu ổn định rồi chụp lại mọi mã.")
        when {
            doorIdx == -1 -> {
                SectionTitle("Bước 1: ghi mốc")
                Text("Đóng hết cửa, cốp, capo. Đợi vài giây cho app đăng ký mã, rồi bấm.")
                Button(enabled = !busy, onClick = {
                    settle { discovery = DoorDiscovery(live.intsSnapshot()); doorIdx = 0 }
                }) { Text(if (busy) "Đang chụp…" else "Ghi mốc") }
            }
            doorIdx < doors.size -> {
                val door = doors[doorIdx]
                SectionTitle("${door.labelVi}: lần $round/3")
                val list = candidates
                if (list == null) {
                    if (waitingOpen) {
                        Text("MỞ ${door.labelVi.lowercase()}, rồi bấm.")
                        Button(enabled = !busy, onClick = {
                            settle { discovery?.recordOpen(live.intsSnapshot()); waitingOpen = false }
                        }) { Text(if (busy) "Đang chụp…" else "Đã mở") }
                    } else {
                        Text("ĐÓNG ${door.labelVi.lowercase()}, rồi bấm.")
                        Button(enabled = !busy, onClick = {
                            settle {
                                discovery?.recordClose(live.intsSnapshot())
                                waitingOpen = true
                                if (round == 3) { candidates = discovery?.candidates() ?: emptyList(); chosen = 0 }
                                else round++
                            }
                        }) { Text(if (busy) "Đang chụp…" else "Đã đóng") }
                    }
                    OutlinedButton(onClick = {
                        results[door] = null; candidates = null; round = 1; waitingOpen = true
                        discovery = DoorDiscovery(live.intsSnapshot()); doorIdx++
                    }) { Text("Bỏ qua cửa này (xe không báo)") }
                } else {
                    if (list.isEmpty()) Text("Không mã nào đạt 3/3. Có thể hộp CAN không báo cửa này.")
                    list.forEachIndexed { i, c ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = chosen == i, onClick = { chosen = i })
                            Text(c.toSignal().toString() + (Graph.labels(ctx)[c.key]?.let { "  ($it)" } ?: ""))
                        }
                    }
                    Button(onClick = {
                        results[door] = list.getOrNull(chosen)?.toSignal()
                        candidates = null; round = 1; waitingOpen = true
                        discovery = DoorDiscovery(live.intsSnapshot()); doorIdx++
                    }) { Text(if (list.isEmpty()) "Tiếp (không theo dõi cửa này)" else "Chọn và sang cửa tiếp") }
                }
            }
            else -> {
                SectionTitle("Xong")
                doors.forEach { d -> Text("${d.labelVi}: ${results[d]?.toString() ?: "không theo dõi"}") }
                Button(onClick = {
                    repo.update { p ->
                        p.copy(doors = doors.associateWith { results[it] }, isGuess = false,
                            car = "Ford Fiesta 2014 / Raise (dò bằng Wizard 3/3)")
                    }
                    onDone()
                }, Modifier.fillMaxWidth()) { Text("Lưu vào hồ sơ") }
                OutlinedButton(onClick = { doorIdx = -1; results.clear() }, Modifier.fillMaxWidth()) { Text("Làm lại") }
            }
        }
    }
}
