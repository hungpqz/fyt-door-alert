package com.fytcan.dooralert.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fytcan.core.assistant.XiaozhiGuide

/** Danh sách lệnh nói cho Xiaozhi, chia nhóm. [light] = chữ sáng cho nền tối (màn chính). */
@Composable
fun XiaozhiGuideList(light: Boolean, modifier: Modifier = Modifier, scroll: Boolean = true) {
    val head = if (light) Color(0xFF22D3EE) else Color(0xFF00838F)
    val body = if (light) Color(0xFFE6EDF3) else Color(0xFF202020)
    Column(if (scroll) modifier.verticalScroll(rememberScrollState()) else modifier) {
        Text(
            "Bấm nút micro (hoặc phím đã gán) rồi nói tự nhiên, không cần đúng từng chữ. Ví dụ:",
            color = body, fontSize = 15.sp, modifier = Modifier.padding(bottom = 8.dp),
        )
        for (g in XiaozhiGuide.GROUPS) {
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Text(g.title, color = head, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.width(170.dp))
                Text(g.examples.joinToString("  ·  ") { "“$it”" }, color = body, fontSize = 15.sp)
            }
        }
    }
}

/** Hộp hướng dẫn (dùng ở màn Gán phím, nền sáng). */
@Composable
fun XiaozhiGuideDialog(onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text("Đã hiểu") } },
        title = { Text("Xiaozhi làm được gì") },
        text = { XiaozhiGuideList(light = false, modifier = Modifier.heightIn(max = 420.dp)) },
    )
}
