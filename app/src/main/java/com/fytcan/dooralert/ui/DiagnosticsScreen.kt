package com.fytcan.dooralert.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fytcan.dooralert.diag.DiagRegistry
import com.fytcan.dooralert.diag.DiagResult
import kotlinx.coroutines.launch

/**
 * GĐ3: chẩn đoán phần cứng.
 * TODO(GĐ3): làm các bài còn SKIP, hỏi xác nhận cho CONFIRM, xuất báo cáo JSON.
 */
@Composable
fun DiagnosticsScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val results = remember { mutableStateMapOf<String, DiagResult>() }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Chẩn đoán phần cứng", style = MaterialTheme.typography.headlineSmall)
        Button(onClick = {
            scope.launch { DiagRegistry.all.forEach { t -> results[t.id] = t.run(ctx) } }
        }) { Text("Chạy tất cả") }
        LazyColumn {
            items(DiagRegistry.all, key = { it.id }) { t ->
                val r = results[t.id]
                Text("${t.title}: ${r?.status ?: "—"} ${r?.detail ?: ""}", Modifier.padding(vertical = 6.dp))
            }
        }
    }
}
