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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fytcan.core.SteerProbe
import com.fytcan.dooralert.debug.Exporter
import com.fytcan.dooralert.obd.SteerProbeRunner

/**
 * Dò góc lái: đo ở 4 vị trí vô lăng, app tìm kênh đổi theo vô lăng ở hộp Raise và qua OBD.
 * Chỉ đọc. Kết quả lưu canlog/steer_probe_*.txt.
 */
@Composable
fun SteerProbeScreen() {
    val ctx = LocalContext.current
    val st by SteerProbeRunner.state.collectAsState()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when {
            st.active -> {
                Text(st.obdNote, color = if (st.obdNote.startsWith("OBD đã")) Color(0xFF2E7D32) else Color(0xFFE65100))
                SteerProbe.Pos.entries.forEachIndexed { i, p ->
                    val done = p in st.done
                    Column(
                        Modifier.fillMaxWidth().background(Color(0xFF263238), RoundedCornerShape(12.dp)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("${i + 1}. ${p.vi}" + if (done) "  ✓" else "", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text(p.detail, color = Color(0xFFCFD8DC), fontSize = 16.sp)
                        if (st.busy == p) Text("⏳ ${st.progress.ifEmpty { "Đang đo…" }}  (giữ yên vô lăng)", color = Color(0xFFFFD740))
                        else Button(enabled = st.busy == null, onClick = { SteerProbeRunner.measure(p) }) {
                            Text(if (done) "Đo lại" else "Đo")
                        }
                    }
                }
                Button(enabled = st.busy == null && st.done.isNotEmpty(), onClick = { SteerProbeRunner.finish() },
                    modifier = Modifier.fillMaxWidth()) { Text("Xong, phân tích", fontSize = 18.sp) }
            }
            st.report != null -> {
                SectionTitle("Kết quả")
                Text(st.report.orEmpty(), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                Text("Đã lưu ${st.savedTo ?: "(không lưu được)"}. Bấm Xuất rồi gửi file zip để mình giải mã chính xác.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val msg = runCatching { Exporter.export(ctx) }.getOrElse { "Lỗi: ${it.message}" }
                        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                    }) { Text("Xuất log (zip → Download)") }
                    OutlinedButton(onClick = { SteerProbeRunner.reset() }) { Text("Làm lại") }
                }
            }
            else -> {
                Text("Bài này tìm góc vô lăng để sau này app tự vẽ vạch lùi cong. Đo cùng lúc 2 nguồn: " +
                    "hộp CAN Raise (xem hộp có gửi góc lái không) và bộ OBD2 ELM327 (nghe bus CAN của xe + đọc mã " +
                    "của mô-đun trợ lực lái, ABS, túi khí). App chỉ ĐỌC, không gửi lệnh điều khiển nào xuống xe.")
                InfoCard("Chuẩn bị",
                    "Xe đỗ yên, kéo phanh tay. Cắm bộ OBD, NỔ MÁY (trợ lực điện cần máy chạy để xoay nhẹ). " +
                        "Vào OBD2 xem đã \"Đã kết nối\". Lần đo đầu mất khoảng 1–3 phút vì app quét mã các mô-đun; " +
                        "trong lúc đo giữ yên vô lăng. Các lần sau chỉ vài giây.")
                Button(onClick = { SteerProbeRunner.start(ctx) }, Modifier.fillMaxWidth()) {
                    Text("▶ Bắt đầu dò góc lái", fontSize = 18.sp)
                }
            }
        }
    }
}
