package com.fytcan.dooralert.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fytcan.dooralert.alert.DoorAlertService
import com.fytcan.dooralert.profile.DoorProfileStore

/**
 * GĐ2: Wizard dò cửa 3/3 rồi bật cảnh báo.
 * TODO(GĐ2): các bước Ghi mốc → Mở cửa X (5 s) → Đóng (5 s) ×3 cho từng cửa,
 * dùng com.fytcan.core.DoorDiscovery, hiện bảng kết quả, lưu bằng DoorProfileStore.
 */
@Composable
fun WizardScreen() {
    val ctx = LocalContext.current
    val store = DoorProfileStore(ctx)
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Wizard dò cửa", style = MaterialTheme.typography.headlineSmall)
        Text("Chưa làm. Trong lúc chờ, có thể viết tay ${store.file.path} theo mẫu trong SPEC.md bằng mã tìm được ở màn Debug.")
        Button(onClick = { DoorAlertService.start(ctx) }) { Text("Khởi động lại dịch vụ cảnh báo") }
    }
}
