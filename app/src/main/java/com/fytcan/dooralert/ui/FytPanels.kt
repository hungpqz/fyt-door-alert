package com.fytcan.dooralert.ui

import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import com.fytcan.core.SwitchTarget
import com.fytcan.dooralert.launcher.Switcher
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fytcan.core.AirFrame
import com.fytcan.core.Climate
import com.fytcan.core.ConnectionState
import com.fytcan.core.DashData
import com.fytcan.core.DashValue
import com.fytcan.core.Dashboard
import com.fytcan.core.Dock
import com.fytcan.core.DockSlot
import com.fytcan.core.Door
import com.fytcan.core.FytMedia
import com.fytcan.dooralert.launcher.FytSources
import com.fytcan.dooralert.launcher.LIcons

// Học theo launcher gốc: khi màn FYT đang ở nguồn Bluetooth / Radio FM, khung nhạc (chỗ YouTube Music)
// hiện nhạc điện thoại / tần số đang nghe. Chỉ đọc; nút nhạc BT gửi vào app BT của FYT như widget gốc.

@Composable
internal fun BtMusicPanel(modifier: Modifier) {
    val ctx = LocalContext.current
    val title by FytSources.btTitle.collectAsState()
    val artist by FytSources.btArtist.collectAsState()
    val playing by FytSources.btPlaying.collectAsState()
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(LPanel).border(1.dp, LEdge, RoundedCornerShape(20.dp)).padding(22.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(170.dp).clip(RoundedCornerShape(18.dp))
                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF1E3A8A), Color(0xFF0E7490))))
                .clickable { FytSources.openBt(ctx) },
            contentAlignment = Alignment.Center,
        ) { Icon(LIcons.Music, null, tint = Color(0x99FFFFFF), modifier = Modifier.size(72.dp)) }
        Spacer(Modifier.height(18.dp))
        Text(if (playing) "ĐANG PHÁT · BLUETOOTH ĐIỆN THOẠI" else "BLUETOOTH ĐIỆN THOẠI", color = LSky, fontSize = 12.sp,
            fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
        Spacer(Modifier.height(6.dp))
        Text(title.ifBlank { "Nhạc Bluetooth" }, color = LHi, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold,
            maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (artist.isNotBlank()) Text(artist, color = Color(0xFF9AA6B2), fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            RoundCtrl(LIcons.Prev, false) { FytSources.btKey(ctx, "prev") }
            RoundCtrl(if (playing) LIcons.Pause else LIcons.Play, true) { FytSources.btKey(ctx, "toggle") }
            RoundCtrl(LIcons.Next, false) { FytSources.btKey(ctx, "next") }
        }
        BackToYoutube()
    }
}

/** Về YouTube Music trong ô giữa (khi đang nghe nhạc Bluetooth / USB / FM). */
@Composable
internal fun BackToYoutube() {
    val ctx = LocalContext.current
    Spacer(Modifier.height(18.dp))
    Row(
        Modifier.clip(RoundedCornerShape(14.dp)).border(1.dp, LEdge, RoundedCornerShape(14.dp))
            .clickable { com.fytcan.dooralert.launcher.MusicSource.backToYoutube(ctx) }.padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(LIcons.Music, null, tint = LLo, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Về YouTube Music", color = LHi, fontSize = 14.sp)
    }
}

/** Nhạc USB của FYT (nguồn SRC_PLAYER): bài đang phát (nếu app nhạc báo) + ⏮ ⏯ ⏭, chạm ảnh để mở trình nhạc. */
@Composable
internal fun UsbMusicPanel(modifier: Modifier) {
    val ctx = LocalContext.current
    val title by FytSources.usbTitle.collectAsState()
    val artist by FytSources.usbArtist.collectAsState()
    val playing by FytSources.usbPlaying.collectAsState()
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(LPanel).border(1.dp, LEdge, RoundedCornerShape(20.dp)).padding(22.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(170.dp).clip(RoundedCornerShape(18.dp))
                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF7C2D12), Color(0xFFB45309))))
                .clickable { FytSources.openUsb(ctx) },
            contentAlignment = Alignment.Center,
        ) { Icon(LIcons.Music, null, tint = Color(0x99FFFFFF), modifier = Modifier.size(72.dp)) }
        Spacer(Modifier.height(18.dp))
        Text(if (playing == true) "ĐANG PHÁT · NHẠC USB" else "NHẠC USB", color = LSky, fontSize = 12.sp,
            fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
        Spacer(Modifier.height(6.dp))
        Text(title.ifBlank { "Nhạc USB" }, color = LHi, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold,
            maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (artist.isNotBlank()) Text(artist, color = Color(0xFF9AA6B2), fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            RoundCtrl(LIcons.Prev, false) { FytSources.usbKey(ctx, "prev") }
            RoundCtrl(if (playing == false) LIcons.Play else LIcons.Pause, true) { FytSources.usbKey(ctx, "toggle") }
            RoundCtrl(LIcons.Next, false) { FytSources.usbKey(ctx, "next") }
        }
        BackToYoutube()
    }
}

@Composable
internal fun FmRadioPanel(modifier: Modifier) {
    val ctx = LocalContext.current
    val raw by FytSources.freq.collectAsState()
    val (band, text) = raw?.let { FytMedia.freqText(it) } ?: ("FM" to "—")
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(LPanel).border(1.dp, LEdge, RoundedCornerShape(20.dp))
            .padding(22.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("RADIO $band CỦA XE", color = LOrange, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
        Spacer(Modifier.height(10.dp))
        Column(Modifier.clickable { FytSources.openRadio(ctx) }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text.substringBefore(' '), color = LHi, fontSize = 88.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 90.sp)
            Text(text.substringAfter(' ', ""), color = LLo, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(22.dp))
        // Như launcher gốc: kênh trước / tắt radio / kênh kế (kênh đã lưu trong radio FYT).
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            RoundCtrl(LIcons.Prev, false) { com.fytcan.dooralert.bridge.FytRadioControl.prev(ctx) }
            RoundCtrl(LIcons.Pause, true) { com.fytcan.dooralert.bridge.FytRadioControl.off(ctx) }
            RoundCtrl(LIcons.Next, false) { com.fytcan.dooralert.bridge.FytRadioControl.next(ctx) }
        }
        Spacer(Modifier.height(14.dp))
        Text("◀ ▶ kênh đã lưu · ⏸ tắt radio · chạm tần số để mở app radio", color = LLo, fontSize = 13.sp)
        if (com.fytcan.dooralert.launcher.MusicSource.kind.collectAsState().value == com.fytcan.core.MusicKind.FM) BackToYoutube()
    }
}

/** Dung lượng di động đã dùng: tháng này (bản hệ thống) hoặc từ lúc mở máy. Ẩn khi chưa dùng 4G. */
@Composable
internal fun MobileDataChip() {
    val b by FytSources.mobileBytes.collectAsState()
    val v = b ?: return
    if (v <= 0L) return
    val (num, unit) = FytMedia.bytesText(v).split(' ').let { it[0] to it.getOrElse(1) { "" } }
    StatChip(LIcons.Wifi, Color(0xFF86EFAC), num, " $unit" + if (FytSources.mobileMonthly) "" else "*", LHi)
}
