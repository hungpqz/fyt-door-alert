package com.fytcan.dooralert.alert

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Bật dịch vụ khi máy khởi động lạnh, khởi động nhanh, cập nhật app, hoặc khi nhận tín hiệu
 * ACC/thức dậy (xem AndroidManifest). Mọi lần nhận đều ghi vào start_log.txt.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val a = intent.action ?: "?"
        // Nhịp tim chỉ ghi nhật ký khi dịch vụ đã chết (tránh đầy nhật ký).
        if (a == Autostart.ACTION_HEARTBEAT && DoorAlertService.running.value) {
            Autostart.scheduleHeartbeat(context)
            return
        }
        Autostart.ensure(context, if (a == Autostart.ACTION_HEARTBEAT) "nhịp tim" else a)
    }
}
