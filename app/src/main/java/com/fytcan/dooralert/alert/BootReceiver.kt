package com.fytcan.dooralert.alert

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Khởi động service khi bật máy.
 * FYT ngủ sâu khi tắt khóa và không phát lại BOOT_COMPLETED khi thức dậy (giả định, phải thử).
 * TODO(GĐ2): thêm cơ chế khi thức dậy (SCREEN_ON/USER_PRESENT đăng ký động trong service,
 * mã ACC từ com.syu.ms, hoặc app FET). Xem SPEC.md, "Khởi động và sống sót".
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Log.i("DoorAlert", "boot: ${intent.action}")
        DoorAlertService.start(context)
    }
}
