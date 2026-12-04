package com.fytcan.dooralert.alert

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.fytcan.dooralert.Graph

/**
 * Khởi động service khi bật máy hoặc sau khi cập nhật app.
 * FYT ngủ sâu khi tắt khóa và có thể không phát lại BOOT_COMPLETED khi thức dậy: service
 * nghe thêm SCREEN_ON/USER_PRESENT; nếu app bị hãng kill khi ngủ, dùng FET (xem README).
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Log.i("DoorAlert", "boot: ${intent.action}")
        val s = Graph.settings(context)
        if (s.alertEnabled.value) DoorAlertService.start(context)
        if (s.panelEnabled.value || s.wantsVoltage || Graph.keys(context).map.value.isNotEmpty()) MonitorService.start(context)
    }
}
