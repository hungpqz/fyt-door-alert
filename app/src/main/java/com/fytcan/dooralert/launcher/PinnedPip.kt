package com.fytcan.dooralert.launcher

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Process
import android.util.Log
import com.fytcan.dooralert.BuildConfig

/** Bản đang chạy có danh tính hệ thống không (bản sys cài được trên firmware khóa AOSP công khai). */
object SystemMode {
    val isSysBuild: Boolean get() = BuildConfig.FLAVOR == "sys"
    val isSystem: Boolean get() = Process.myUid() == Process.SYSTEM_UID
}

/**
 * Ngăn "PiP ghim" của firmware FYT: launcher gốc dùng nó để đặt YouTube Music / Maps vào một ô.
 * Giao tiếp với firmware (theo tài liệu FYT-Launcher-Mod, chỉ dùng làm nguồn thông tin, mã tự viết):
 * - thuộc tính hệ thống sys.lsec.pip_rect = "trái trên phải dưới" (px màn hình),
 *   persist.launcher.packagename = gói app, persist.syu.launcher.haspip = true, sys.lsec.force_pip = true;
 * - mở app với extra force_pip = true: firmware đưa vào ngăn ghim, đúng khung pip_rect;
 * - IActivityManager.setPinnedStackVisible(false) (hàm FYT thêm vào): ẩn ngăn ghim.
 * Chỉ chạy được với danh tính hệ thống ([SystemMode.isSystem]); bản thường gọi vào đây không làm gì.
 */
object PinnedPip {
    private const val TAG = "DoorAlert"
    const val YT_MUSIC = "com.google.android.apps.youtube.music"
    const val MAPS = "com.google.android.apps.maps"

    val available: Boolean get() = SystemMode.isSystem

    @Volatile var shownPackage: String? = null; private set
    @Volatile var lastShowUptime = 0L; private set

    /** Lỗi gần nhất (hiện trong Cài đặt launcher để chẩn đoán). */
    @Volatile var lastError: String? = null; private set

    fun show(ctx: Context, pkg: String, rect: Rect) {
        if (!available) return
        runCatching {
            val rectStr = "${rect.left} ${rect.top} ${rect.right} ${rect.bottom}"
            // So với thuộc tính hiện tại của firmware (sau khởi động / sau launcher gốc thì khác).
            val rectChanged = getProp("sys.lsec.pip_rect") != rectStr || getProp("persist.launcher.packagename") != pkg
            setProp("sys.lsec.pip_rect", rectStr)
            setProp("persist.syu.launcher.haspip", "true")
            setProp("persist.launcher.packagename", pkg)
            // Đổi khung hoặc đổi app: firmware chỉ đặt khung khi app khởi động, nên dừng app trước
            // (trừ Maps: dừng là mất lộ trình đang dẫn).
            if (rectChanged && pkg != MAPS) forceStop(ctx, pkg)
            setProp("sys.lsec.force_pip", "true")
            val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: error("Chưa cài $pkg")
            i.putExtra("force_pip", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            lastShowUptime = android.os.SystemClock.uptimeMillis()
            ctx.startActivity(i)
            shownPackage = pkg
            lastError = null
            Log.i(TAG, "PiP ghim: mở $pkg tại $rect (đổi khung: $rectChanged)")
        }.onFailure { fail("mở $pkg", it) }
    }

    /** Ẩn ngăn ghim (cũng dọn cửa sổ YouTube Music do launcher gốc để lại). */
    fun hide() {
        if (!available) return
        runCatching {
            val am = ActivityManager::class.java.getMethod("getService").invoke(null)!!
            am.javaClass.getMethod("setPinnedStackVisible", Boolean::class.javaPrimitiveType).invoke(am, false)
            if (shownPackage != null) Log.i(TAG, "PiP ghim: ẩn")
            shownPackage = null
        }.onFailure { fail("ẩn", it) }
    }

    /** Không dùng khung app: để firmware thôi tự mở app vào ngăn ghim khi khởi động. */
    fun forgetBootApp() {
        if (!available) return
        runCatching {
            if (getProp("persist.launcher.packagename").isNotEmpty()) setProp("persist.launcher.packagename", "")
            setProp("persist.syu.launcher.haspip", "false")
        }.onFailure { fail("bỏ app khởi động", it) }
    }

    private fun forceStop(ctx: Context, pkg: String) = runCatching {
        val am = ctx.getSystemService(ActivityManager::class.java)
        am.javaClass.getMethod("forceStopPackage", String::class.java).invoke(am, pkg)
    }.onFailure { Log.w(TAG, "PiP ghim: không dừng được $pkg", it) }

    private fun fail(what: String, t: Throwable) {
        val e = (t.cause ?: t).let { "${it.javaClass.simpleName}: ${it.message}" }
        lastError = "$what: $e"
        Log.w(TAG, "PiP ghim lỗi khi $what", t)
    }

    private val sp by lazy { Class.forName("android.os.SystemProperties") }
    private fun setProp(k: String, v: String) { sp.getMethod("set", String::class.java, String::class.java).invoke(null, k, v) }
    private fun getProp(k: String): String = sp.getMethod("get", String::class.java, String::class.java).invoke(null, k, "") as String
}
