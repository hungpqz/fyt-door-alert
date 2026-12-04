package com.fytcan.dooralert.ui

import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fytcan.dooralert.debug.Exporter
import com.fytcan.dooralert.diag.DiagKind
import com.fytcan.dooralert.diag.DiagRegistry
import com.fytcan.dooralert.diag.DiagReport
import com.fytcan.dooralert.diag.DiagResult
import com.fytcan.dooralert.diag.DiagStatus
import com.fytcan.dooralert.diag.DiagTest
import kotlinx.coroutines.launch

/** Kết quả chẩn đoán dùng chung giữa danh sách và các màn kiểm riêng (cảm ứng, màn hình, phím). */
object DiagStore {
    val results = mutableStateMapOf<String, DiagResult>()
}

@Composable
fun DiagnosticsScreen(go: (Screen) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val running = remember { mutableStateMapOf<String, Boolean>() }
    var pending by remember { mutableStateOf<DiagTest?>(null) }

    fun launchTest(t: DiagTest) {
        running[t.id] = true
        scope.launch {
            DiagStore.results[t.id] = runCatching { t.run(ctx) }
                .getOrElse { DiagResult(DiagStatus.FAIL, "Lỗi: ${it.message}") }
            running[t.id] = false
        }
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        pending?.let(::launchTest); pending = null
    }
    fun start(t: DiagTest) {
        when (t.kind) {
            DiagKind.SCREEN -> go(when (t.id) { "touch" -> Screen.Touch; "display" -> Screen.Display; else -> Screen.Keys })
            else -> {
                val missing = t.permissions.filter { ctx.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
                if (missing.isEmpty()) launchTest(t) else { pending = t; permLauncher.launch(missing.toTypedArray()) }
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                DiagRegistry.all.filter { it.kind == DiagKind.AUTO && it.permissions.isEmpty() }.forEach(::launchTest)
            }) { Text("Chạy các bài tự động") }
            OutlinedButton(onClick = {
                DiagReport.save(ctx, DiagStore.results)
                val msg = runCatching { Exporter.export(ctx) }.getOrElse { "Lỗi: ${it.message}" }
                Toast.makeText(ctx, "Đã lưu báo cáo. $msg", Toast.LENGTH_LONG).show()
            }) { Text("Lưu & xuất báo cáo") }
        }
        val counts = DiagStatus.entries.associateWith { s -> DiagStore.results.values.count { it.status == s } }
        Text(counts.entries.joinToString(" · ") { "${it.key.vi}: ${it.value}" },
            Modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.bodySmall)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(DiagRegistry.all, key = { it.id }) { t ->
                val r = DiagStore.results[t.id]
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(t.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            r?.let { Pill(it.status.vi, statusColor(it.status)) }
                        }
                        if (t.hint.isNotEmpty()) Text(t.hint, style = MaterialTheme.typography.bodySmall)
                        r?.let { Text(it.detail) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Button(enabled = running[t.id] != true, onClick = { start(t) }) {
                                Text(if (running[t.id] == true) "Đang chạy…" else if (r == null) "Chạy" else "Chạy lại")
                            }
                            if (r?.status == DiagStatus.CONFIRM) {
                                TextButton(onClick = { DiagStore.results[t.id] = r.copy(status = DiagStatus.PASS) }) { Text("Đạt") }
                                TextButton(onClick = { DiagStore.results[t.id] = r.copy(status = DiagStatus.FAIL) }) { Text("Không đạt") }
                            }
                        }
                    }
                }
            }
        }
    }
}

fun statusColor(s: DiagStatus) = when (s) {
    DiagStatus.PASS -> Green
    DiagStatus.FAIL -> Red
    DiagStatus.CONFIRM -> Amber
    DiagStatus.SKIP -> Grey
}
