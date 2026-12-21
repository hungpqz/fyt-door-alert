package com.fytcan.dooralert.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.fytcan.core.AppStore
import com.fytcan.dooralert.update.AppStoreManager

/** Kho ứng dụng (Cài đặt → Kho ứng dụng): cài / cập nhật / mở / gỡ các app trong danh sách. */
@Composable
fun AppStoreSection() {
    val ctx = LocalContext.current
    val st by AppStoreManager.state.collectAsState()
    LaunchedEffect(Unit) { AppStoreManager.refresh(ctx) }
    // Quay lại từ màn cài / gỡ của Android: đọc lại bản đang cài.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) AppStoreManager.recheckInstalled(ctx) }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    Text(
        if (AppStoreManager.silent(ctx)) "Tải và cài app cho màn này qua mạng, không cần USB. Bản hệ thống cài thẳng, không hỏi xác nhận."
        else "Tải và cài app cho màn này qua mạng, không cần USB. Android sẽ hỏi xác nhận một lần cho mỗi lần cài.",
        color = Color(0xFF475467), fontSize = 14.sp,
    )
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        OutlinedButton(onClick = { AppStoreManager.refresh(ctx) }, enabled = !st.loading) { Text("Làm mới danh sách") }
        if (st.loading) {
            Spacer(Modifier.width(12.dp))
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        }
    }
    st.note?.let { Text(it, color = Color(0xFFB54708), fontSize = 13.sp) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
        st.rows.forEach { AppRow(it) }
    }
}

@Composable
private fun AppRow(r: AppStoreManager.Row) {
    val ctx = LocalContext.current
    val e = r.entry
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFF9FAFB))
            .border(1.dp, Color(0xFFE4E7EC), RoundedCornerShape(14.dp)).padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(Color(AppStore.argb(e.color))),
                contentAlignment = Alignment.Center,
            ) { Text(e.icon, fontSize = 28.sp) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(e.name, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                if (e.summary.isNotBlank()) Text(e.summary, color = Color(0xFF475467), fontSize = 13.sp, maxLines = 2)
                Text(
                    listOfNotNull(
                        r.installedName?.let { "Đang cài $it" } ?: "Chưa cài",
                        r.latest?.versionName?.takeIf { it.isNotBlank() }?.let { "mới nhất $it" },
                    ).joinToString(" · "),
                    color = Color(0xFF667085), fontSize = 12.sp,
                )
            }
            Spacer(Modifier.width(10.dp))
            Actions(r)
        }
        when (val p = r.phase) {
            is AppStoreManager.Phase.Downloading -> {
                Text("Đang tải ${p.percent}%…", fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                LinearProgressIndicator(progress = { p.percent / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
            AppStoreManager.Phase.WaitingUser ->
                Text(if (AppStoreManager.silent(ctx)) "Đang cài…" else "Bấm \"Cài đặt\" trên bảng của Android để hoàn tất.",
                    fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            is AppStoreManager.Phase.Error -> Text(p.message, color = Color(0xFFB42318), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            AppStoreManager.Phase.Idle -> {}
        }
        if (r.status == AppStore.Status.UPDATE && !r.latest?.notes.isNullOrBlank()) {
            Text("Có gì mới: ${r.latest?.notes}", color = Color(0xFF667085), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
        if (r.installedCode != null) {
            TextButton(onClick = { AppStoreManager.uninstall(ctx, e.pkg) }) { Text("Gỡ app", color = Color(0xFFB42318)) }
        }
    }
}

@Composable
private fun Actions(r: AppStoreManager.Row) {
    val ctx = LocalContext.current
    val busy = r.phase is AppStoreManager.Phase.Downloading || r.phase is AppStoreManager.Phase.WaitingUser
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when (r.status) {
            AppStore.Status.NOT_INSTALLED -> Button(onClick = { AppStoreManager.install(ctx, r.entry.pkg) }, enabled = !busy) { Text("Cài đặt") }
            AppStore.Status.UPDATE -> {
                OutlinedButton(onClick = { AppStoreManager.open(ctx, r.entry.pkg) }) { Text("Mở") }
                Button(onClick = { AppStoreManager.install(ctx, r.entry.pkg) }, enabled = !busy) { Text("Cập nhật") }
            }
            AppStore.Status.LATEST -> Button(onClick = { AppStoreManager.open(ctx, r.entry.pkg) }) { Text("Mở") }
            AppStore.Status.UNKNOWN ->
                if (r.installedCode != null) Button(onClick = { AppStoreManager.open(ctx, r.entry.pkg) }) { Text("Mở") }
                else OutlinedButton(onClick = { AppStoreManager.refresh(ctx) }) { Text("Thử lại") }
        }
    }
}
