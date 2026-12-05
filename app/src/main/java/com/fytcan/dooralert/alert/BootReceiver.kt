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
        Autostart.ensure(context, intent.action ?: "?")
    }
}
