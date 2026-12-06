package com.fytcan.dooralert.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.sp
import com.fytcan.core.AirProbe
import com.fytcan.dooralert.alert.MonitorService
import com.fytcan.dooralert.debug.Exporter
import com.fytcan.dooralert.debug.LogSession
import kotlinx.coroutines.delay

/**
 * Bài dò mã điều hòa: hướng dẫn từng thao tác AC, app nghe mọi mã (chỉ đọc) và tự tìm kênh
 * nhiệt độ / quạt / bật-tắt. Kết quả lưu air_probe_*.txt cạnh log CSV trong canlog.
 */
@Composable
fun AirProbeScreen() {
    val ctx = LocalContext.current
    val st by LogSession.state.collectAsState()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when {
            st.active && st.airProbe -> Running(st)
            st.active -> InfoCard("Đang có một phiên ghi log checklist khác",
                "Dừng phiên đó ở màn \"Ghi log theo checklist\" (hoặc nút Dừng trên bảng nổi) rồi quay lại đây.")
            st.airReport != null -> {
                SectionTitle("Kết quả")
                Text(st.airReport.orEmpty(), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                Text("Đã lưu air_probe_*.txt và log CSV trong thư mục canlog. Bấm Xuất rồi gửi file zip để giải mã chính xác.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val msg = runCatching { Exporter.export(ctx) }.getOrElse { "Lỗi: ${it.message}" }
                        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                    }) { Text("Xuất log (zip → Download)") }
                    OutlinedButton(onClick = { LogSession.reset() }) { Text("Làm lại") }
                }
            }
            else -> {
                Text(
                    "Bài này tìm chính xác mã điều hòa mà hộp Raise gửi lên màn: nhiệt độ, quạt, bật/tắt AC, lấy gió, " +
                        "chế độ thổi. App chỉ ĐỌC, không gửi gì xuống xe.",
                )
                InfoCard("Chuẩn bị",
                    "Nổ máy, bật AC. Ngồi ghế lái, với tới bảng điều hòa. Làm từng bước theo hướng dẫn, xong bước thì bấm Tiếp. " +
                        "Có thể bật bảng nổi để bấm Tiếp khi đang xem màn AC của máy. Mất khoảng 2 phút.")
                Text("Các bước:", fontWeight = FontWeight.Bold)
                AirProbe.STEPS.forEachIndexed { i, s -> Text("${i + 1}. ${s.title}") }
                Button(onClick = {
                    LogSession.reset()
                    LogSession.startAirProbe(ctx)
                    MonitorService.start(ctx)
                }, Modifier.fillMaxWidth()) { Text("▶ Bắt đầu dò mã điều hòa", fontSize = 18.sp) }
            }
        }
    }
}

@Composable
private fun Running(st: LogSession.State) {
    val step = st.step ?: return
    var changed by remember { mutableIntStateOf(0) }
    LaunchedEffect(st.index) { while (true) { changed = LogSession.airChanged(); delay(500) } }
    val probeStep = AirProbe.STEPS.getOrNull(st.index)
    Column(
        Modifier.fillMaxWidth().background(Color(0xFF263238), RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Bước ${st.index + 1}/${st.steps.size}", color = Color(0xFF80DEEA))
        Text(step.title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(step.detail, color = Color.White, fontSize = 18.sp)
        Text("App đã thấy $changed kênh đổi trong bước này", color = Color(0xFFB0BEC5))
        if (probeStep?.group == "temp" && probeStep.kind == AirProbe.Kind.UP) {
            var deg by remember { mutableStateOf("") }
            OutlinedTextField(
                value = deg,
                onValueChange = { deg = it; LogSession.noteAir(st.index, it) },
                label = { Text("Số độ đang hiện trước khi bấm (vd 22)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { LogSession.next() }, Modifier.weight(2f)) { Text("Tiếp ▶", fontSize = 20.sp) }
            OutlinedButton(onClick = { LogSession.skip() }, Modifier.weight(1f)) { Text("Bỏ qua", color = Color.White) }
            OutlinedButton(onClick = { LogSession.stop() }, Modifier.weight(1f)) { Text("■ Dừng", color = Color(0xFFFF8A80)) }
        }
    }
}
