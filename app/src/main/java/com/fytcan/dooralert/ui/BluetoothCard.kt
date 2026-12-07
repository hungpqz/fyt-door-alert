package com.fytcan.dooralert.ui

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

/**
 * Mở cài đặt Bluetooth GỐC của Android (không phải app Bluetooth của FYT).
 * Màn FYT thường ẩn/thay trang này nên thử lần lượt nhiều đường, báo đường nào mở được.
 * Chỉ mở màn hình cài đặt, không đổi gì trong hệ thống.
 */
object StockBluetooth {
    /** Các đường thử theo thứ tự: tên hiển thị + intent. */
    private fun candidates(): List<Pair<String, Intent>> = listOf(
        "Bluetooth (Android)" to Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
        "com.android.settings · BluetoothSettingsActivity" to Intent().setComponent(
            ComponentName("com.android.settings", "com.android.settings.Settings\$BluetoothSettingsActivity")
        ),
        "com.android.settings · ConnectedDeviceDashboard" to Intent().setComponent(
            ComponentName("com.android.settings", "com.android.settings.Settings\$ConnectedDeviceDashboardActivity")
        ),
        "Cài đặt Android chung" to Intent(Settings.ACTION_SETTINGS),
    )

    /** Trả về tên đường đã mở được, hoặc null nếu không đường nào chạy. */
    fun open(ctx: Context): String? {
        for ((name, intent) in candidates()) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                ctx.startActivity(intent)
                return name
            } catch (e: ActivityNotFoundException) {
            } catch (e: SecurityException) {
            }
        }
        return null
    }

    /** App Bluetooth/điện thoại của FYT (để so sánh). Thử vài tên gói hay gặp. */
    fun openFytBt(ctx: Context): Boolean {
        for (pkg in listOf("com.syu.bt", "com.syu.bt2", "com.fyt.bt")) {
            val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: continue
            try {
                ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true
            } catch (e: Exception) {
            }
        }
        return false
    }
}

@Composable
fun BluetoothCard() {
    val ctx = LocalContext.current
    var result by remember { mutableStateOf<String?>(null) }
    SectionTitle("Bluetooth gốc Android")
    InfoCard(
        "Thử ghép điện thoại qua Bluetooth gốc",
        "Màn FYT thường có module Bluetooth riêng do app Bluetooth của FYT điều khiển (cuộc gọi rảnh tay đi qua đó). " +
            "Bluetooth gốc của Android là chip khác (app này dùng nó cho OBD2) và thường KHÔNG làm được loa gọi rảnh tay, " +
            "nên ghép điện thoại ở đây có thể không có tiếng gọi Zalo. Cứ thử; nếu không được thì xóa ghép đôi ở đây " +
            "để điện thoại không bị giành kết nối với Bluetooth của FYT."
    )
    Button(onClick = {
        val way = StockBluetooth.open(ctx)
        result = if (way != null) "Đã mở: $way" else "Máy này không cho mở cài đặt Bluetooth gốc."
    }, Modifier.fillMaxWidth()) { Text("Mở cài đặt Bluetooth gốc của Android") }
    OutlinedButton(onClick = {
        result = if (StockBluetooth.openFytBt(ctx)) "Đã mở app Bluetooth của FYT" else "Không tìm thấy app Bluetooth của FYT"
    }, Modifier.fillMaxWidth()) { Text("Mở app Bluetooth của FYT (để so sánh)") }
    result?.let { Text(it) }
}
