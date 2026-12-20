package com.fytcan.dooralert

import android.app.Application
import android.content.Context
import android.os.Process
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Application: chỉ cài [CrashGuard] trước mọi thứ khác. */
class DoorAlertApp : Application() {
    // Sớm nhất có thể (trước cả ContentProvider khởi tạo thư viện) để bắt mọi lỗi lúc khởi động.
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        CrashGuard.install(this)
    }
}

/**
 * Ghi lỗi làm app dừng vào crash.txt (bộ nhớ trong, luôn ghi được) để xem lại không cần adb.
 * App lỗi ≥ 2 lần trong 10 phút → CHẾ ĐỘ AN TOÀN: không chạy dịch vụ nền, màn đầu hiện nội dung lỗi
 * (chụp ảnh gửi đi), bấm "Thử lại" để thoát chế độ này.
 */
object CrashGuard {
    private const val WINDOW_MS = 10 * 60_000L

    fun file(c: Context) = File(c.filesDir, "crash.txt")
    private fun sp(c: Context) = c.getSharedPreferences("crash", Context.MODE_PRIVATE)

    fun install(app: Context) {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val now = System.currentTimeMillis()
                val p = sp(app)
                val count = if (now - p.getLong("last", 0) < WINDOW_MS) p.getInt("count", 0) + 1 else 1
                p.edit().putLong("last", now).putInt("count", count).commit()
                val ver = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull()
                file(app).writeText(
                    "Lúc: ${SimpleDateFormat("dd/MM HH:mm:ss", Locale.US).format(Date(now))} · lần $count\n" +
                        "Gói: ${app.packageName} $ver · uid ${Process.myUid()} · luồng ${t.name}\n\n" +
                        e.stackTraceToString().lines().take(60).joinToString("\n"),
                )
            }
            prev?.uncaughtException(t, e)
        }
    }

    /** Đang ở chế độ an toàn (lỗi lặp lại gần đây). */
    fun safeMode(c: Context): Boolean {
        val p = sp(c)
        return p.getInt("count", 0) >= 2 && System.currentTimeMillis() - p.getLong("last", 0) < WINDOW_MS
    }

    /** Nội dung lỗi gần đây (≤ 10 phút) để hiện, null nếu không có. */
    fun recent(c: Context): String? {
        val f = file(c)
        if (!f.exists() || System.currentTimeMillis() - f.lastModified() > WINDOW_MS) return null
        return runCatching { f.readText() }.getOrNull()
    }

    fun clear(c: Context) {
        sp(c).edit().clear().commit()
        file(c).delete()
    }
}
