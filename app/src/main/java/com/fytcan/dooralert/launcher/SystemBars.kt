package com.fytcan.dooralert.launcher

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Giữ thanh trạng thái / thanh hệ thống của FYT luôn hiện khi màn chính DoorAlert đang hiện (chỉ bản hệ thống).
 *
 * Lý do: app trong ngăn ghim (vd. YouTube Music xem video toàn màn hình) xin ẩn thanh hệ thống, Android 10 ẩn
 * cho cả màn. Launcher gốc (launcher17) không có mã nào chặn việc này. Android 10 có IWindowManager.setForceShowSystemBars
 * (thêm cho ô tô, cần quyền STATUS_BAR; uid system có sẵn): khi bật, app không ẩn được thanh hệ thống.
 * Người dùng duyệt 2026-12-29. Bật khi màn chính hiện, tắt khi rời màn chính để app mở toàn màn hình thật vẫn ẩn được.
 * Một số bản Android 10 chỉ cho máy khai báo Automotive: lời gọi là oneway nên lỗi phía hệ thống không báo về.
 */
object SystemBars {
    private const val TAG = "DoorAlert"

    /** Lỗi gần nhất phía app (không tìm thấy hàm...), hiện trong Cài đặt launcher. */
    var lastError: String? by mutableStateOf<String?>(null); private set
    var forced: Boolean by mutableStateOf(false); private set

    fun force(show: Boolean) {
        if (!PinnedPip.available || forced == show) return
        runCatching {
            val wm = Class.forName("android.view.WindowManagerGlobal").getMethod("getWindowManagerService").invoke(null)!!
            wm.javaClass.getMethod("setForceShowSystemBars", Boolean::class.javaPrimitiveType).invoke(wm, show)
            forced = show
            lastError = null
            Log.i(TAG, "Thanh hệ thống: luôn hiện = $show")
        }.onFailure {
            val e = (it as? java.lang.reflect.InvocationTargetException)?.targetException ?: it
            lastError = "${e.javaClass.simpleName}: ${e.message}"
            Log.w(TAG, "setForceShowSystemBars($show) lỗi", e)
        }
    }
}
