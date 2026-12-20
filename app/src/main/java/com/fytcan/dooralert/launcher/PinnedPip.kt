package com.fytcan.dooralert.launcher

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Process
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.fytcan.core.PinnedStack
import com.fytcan.dooralert.BuildConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    var lastError: String? by androidx.compose.runtime.mutableStateOf(null); private set

    /** Trạng thái lần mở gần nhất (kiểm lại 2,5 s sau khi mở), hiện trong khung và Cài đặt launcher. */
    var lastStatus: String? by androidx.compose.runtime.mutableStateOf(null); private set

    /**
     * Mở [pkg] vào ngăn ghim, đúng khung [rect]. Theo cách launcher gốc / FYT-Launcher-Mod làm:
     * đặt thuộc tính → dừng app nếu cần (đổi khung, đổi app, hoặc app đang có cửa sổ ngoài ngăn ghim:
     * firmware sẽ đưa app ra toàn màn hình thay vì vào ngăn) → chờ 1 s → bật sys.lsec.force_pip
     * → chờ 100 ms → mở app với extra force_pip.
     */
    suspend fun show(ctx: Context, pkg: String, rect: Rect, retry: Boolean = true) {
        if (!available) return
        try {
            val rectStr = "${rect.left} ${rect.top} ${rect.right} ${rect.bottom}"
            val changed = getProp("sys.lsec.pip_rect") != rectStr
            setProp("sys.lsec.pip_rect", rectStr)
            setProp("persist.syu.launcher.haspip", "true")
            setProp("persist.launcher.packagename", pkg)
            val tasks = tasksOf(ctx, pkg)
            val outside = tasks.any { PinnedStack.outsidePinned(it.first, it.second) }
            val running = tasks.isNotEmpty() || isRunning(ctx, pkg)
            if (PinnedStack.needsRestart(changed, outside, running)) {
                Log.i(TAG, "PiP ghim: dừng $pkg trước (đổi khung: $changed, cửa sổ ngoài ngăn: $outside, $tasks)")
                forceStop(ctx, pkg)
                delay(1_000)
            }
            setProp("sys.lsec.force_pip", "true")
            delay(100)
            val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: error("Chưa cài $pkg")
            i.putExtra("force_pip", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            lastShowUptime = android.os.SystemClock.uptimeMillis()
            ctx.startActivity(i)
            shownPackage = pkg
            lastError = null
            Log.i(TAG, "PiP ghim: mở $pkg tại $rect")
            delay(2_500)
            val after = tasksOf(ctx, pkg)
            lastStatus = when {
                after.any { PinnedStack.inPinned(it.first, it.second) } -> "Đã vào ngăn ghim."
                after.isEmpty() -> "Không thấy cửa sổ của app sau khi mở."
                else -> "App mở NGOÀI ngăn ghim (chế độ cửa sổ, màn: ${after.joinToString { "${it.first}/${it.second}" }})."
            }
            Log.i(TAG, "PiP ghim: $lastStatus")
            // Firmware lỡ mở app ra toàn màn hình (thường sau khi ngăn bị ẩn): dừng app, mở lại vào ngăn
            // một lần, rồi đưa màn chính lên trên.
            if (retry && after.isNotEmpty() && after.none { PinnedStack.inPinned(it.first, it.second) } &&
                after.any { PinnedStack.outsidePinned(it.first, it.second) }
            ) {
                Log.i(TAG, "PiP ghim: $pkg ra ngoài ngăn, mở lại")
                forceStop(ctx, pkg)
                Nav.showHome(ctx)
                delay(1_000)
                show(ctx, pkg, rect, retry = false)
                if (after.isNotEmpty()) Nav.showHome(ctx)
            }
        } catch (c: kotlinx.coroutines.CancellationException) {
            throw c
        } catch (t: Throwable) {
            fail("mở $pkg", t)
        }
    }

    /** (chế độ cửa sổ, màn hình) của từng task của [pkg]; -1 = không đọc được. */
    @Suppress("DEPRECATION")
    private fun tasksOf(ctx: Context, pkg: String): List<Pair<Int, Int>> = runCatching {
        val am = ctx.getSystemService(ActivityManager::class.java)
        am.getRunningTasks(100).filter {
            it.baseActivity?.packageName == pkg || it.topActivity?.packageName == pkg
        }.map { windowingMode(it) to displayId(it) }
    }.getOrDefault(emptyList())

    private fun windowingMode(t: ActivityManager.RunningTaskInfo): Int = runCatching {
        val cfg = android.app.TaskInfo::class.java.getField("configuration").get(t)!!
        val wc = cfg.javaClass.getField("windowConfiguration").get(cfg)!!
        wc.javaClass.getMethod("getWindowingMode").invoke(wc) as Int
    }.getOrDefault(-1)

    private fun displayId(t: ActivityManager.RunningTaskInfo): Int =
        runCatching { android.app.TaskInfo::class.java.getField("displayId").getInt(t) }.getOrDefault(-1)

    private fun isRunning(ctx: Context, pkg: String): Boolean = runCatching {
        ctx.getSystemService(ActivityManager::class.java).runningAppProcesses
            ?.any { p -> p.processName == pkg || p.pkgList?.contains(pkg) == true } == true
    }.getOrDefault(true)

    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)
    private var job: kotlinx.coroutines.Job? = null

    /**
     * Yêu cầu mở [pkg] vào ngăn ghim. Chạy trong phạm vi riêng (không gắn với màn Compose), để việc
     * màn chính tạm bị che lúc app khởi động không hủy giữa chừng bước kiểm tra / mở lại.
     */
    fun request(ctx: Context, pkg: String, rect: Rect) {
        if (!available) return
        job?.cancel()
        job = scope.launch { show(ctx.applicationContext, pkg, rect) }
    }

    /** Ẩn ngăn ghim (cũng dọn cửa sổ YouTube Music do launcher gốc để lại). */
    fun hide() {
        if (!available) return
        job?.cancel()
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
