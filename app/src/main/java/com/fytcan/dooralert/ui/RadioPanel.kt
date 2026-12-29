package com.fytcan.dooralert.ui

import android.media.session.PlaybackState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import com.fytcan.core.assistant.Radio
import com.fytcan.dooralert.launcher.RadioPlayer

// Cùng bảng màu với màn chính (LauncherScreen).
private val RPanel = Color(0xFF151B23)
private val REdge = Color(0xFF243040)
private val RTile = Color(0xFF1C2530)
private val RHi = Color(0xFFE8EEF5)
private val RLo = Color(0xFF8B98A8)
private val RCyan = Color(0xFF22D3EE)
private val ROk = Color(0xFF34D399)
private val RWarn = Color(0xFFFACC15)

/**
 * Khung Radio ở giữa màn chính (một màn trong vòng "Chuyển vòng"): kênh đang nghe + trạng thái,
 * nút Phát/Dừng, lưới các kênh để chọn kênh khác. [onClose] != null (bản thường) thì có nút trở về khung Đang phát.
 */
@Composable
fun RadioPanel(onClose: (() -> Unit)?, modifier: Modifier) {
    val ctx = LocalContext.current
    val st by RadioPlayer.status.collectAsState()
    val station = st.station
    val playing = st.state == PlaybackState.STATE_PLAYING
    val buffering = st.state == PlaybackState.STATE_BUFFERING
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(RPanel).border(1.dp, REdge, RoundedCornerShape(20.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("RADIO TRỰC TUYẾN", color = RLo, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(station?.name ?: "Chưa chọn kênh", color = RHi, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when {
                        station == null -> "Chọn một kênh bên dưới"
                        playing -> "● Đang phát · ${station.city}"
                        buffering -> "Đang kết nối…"
                        else -> "Đã dừng · chạm ▶ để nghe lại"
                    },
                    color = when { playing -> ROk; buffering -> RWarn; else -> RLo },
                    fontSize = 15.sp, fontWeight = FontWeight.Bold,
                )
            }
            // Nút Phát / Dừng kênh đang chọn.
            Box(
                Modifier.size(64.dp).clip(CircleShape).background(if (station == null) RTile else RCyan)
                    .clickable(enabled = station != null) {
                        if (playing || buffering) RadioPlayer.stop(ctx) else station?.let { RadioPlayer.play(ctx, it) }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(if (playing || buffering) "■" else "▶", color = if (station == null) RLo else Color(0xFF0B1118),
                    fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
            }
            // Radio FM/AM của xe (bộ thu của màn FYT), như nút radio trên launcher gốc.
            Box(
                Modifier.padding(start = 10.dp).height(44.dp).clip(RoundedCornerShape(12.dp)).background(RTile)
                    .clickable { RadioPlayer.stop(ctx); com.fytcan.dooralert.bridge.FytRadioControl.on(ctx) }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Text("FM xe", color = RHi, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            if (onClose != null) {
                Box(
                    Modifier.padding(start = 10.dp).size(44.dp).clip(CircleShape).background(RTile).clickable { onClose() },
                    contentAlignment = Alignment.Center,
                ) { Text("✕", color = RLo, fontSize = 18.sp) }
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(Radio.STATIONS, key = { it.id }) { s ->
                val active = s.id == station?.id && (playing || buffering)
                Column(
                    Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (active) RCyan.copy(alpha = 0.18f) else RTile)
                        .border(1.dp, if (active) RCyan else REdge, RoundedCornerShape(14.dp))
                        .clickable { RadioPlayer.play(ctx, s) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(s.name, color = if (active) RCyan else RHi, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(s.city, color = RLo, fontSize = 12.sp, maxLines = 1)
                }
            }
        }
    }
}
