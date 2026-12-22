package com.fytcan.dooralert.alert

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import com.fytcan.dooralert.Graph
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Giữ app chạy cùng màn (không cần root):
 *  - BootReceiver: khởi động lạnh, khởi động nhanh (QUICKBOOT), và các tín hiệu ACC/thức dậy
 *    có thể có của FYT (tên chưa xác minh trên máy này, nghe thêm cũng vô hại).
 *  - DoorAlertService nghe SCREEN_ON/USER_PRESENT khi đang sống.
 *  - Job canh chừng 15 phút/lần (giữ qua khởi động lại): nếu dịch vụ chết thì bật lại.
 * Mỗi lần khởi động ghi vào start_log.txt để biết tín hiệu nào thực sự đến trên máy FYT.
 * Nếu FYT "buộc dừng" app khi ngủ thì Android chặn mọi tín hiệu tới app cho tới khi mở app
 * bằng tay: khi đó cần thêm app vào danh sách tự chạy của máy (xem README).
 */
object Autostart {
    private const val TAG = "DoorAlert"
    private const val JOB_ID = 4201
    private const val MAX_LINES = 200

    fun ensure(ctx: Context, reason: String) {
        val c = ctx.applicationContext
        logLastExit(c)
        log(c, reason)
        if (com.fytcan.dooralert.CrashGuard.safeMode(c)) { log(c, "chế độ an toàn: không chạy dịch vụ"); return }
        val s = Graph.settings(c)
        if (s.alertEnabled.value && !DoorAlertService.running.value) DoorAlertService.start(c)
        if (s.wantsMonitor || com.fytcan.dooralert.msg.MsgPrefs.get(c).enabled.value || Graph.keys(c).map.value.isNotEmpty() || com.fytcan.dooralert.obd.ObdWidget.hasWidgets(c)) {
            MonitorService.start(c)
        }
        // Nút micro nổi của trợ lý Xiaozhi.
        if (com.fytcan.dooralert.assistant.AssistantPrefs.get(c).floatingButton.value) {
            com.fytcan.dooralert.assistant.AssistantService.ensure(c)
        }
        scheduleWatchdog(c)
        scheduleHeartbeat(c)
    }

    /**
     * Nhịp tim 5 phút/lần bằng AlarmManager (nhanh hơn job 15 phút). Bị "Xóa hết" kiểu giết tiến
     * trình thì alarm vẫn còn và bật lại app; bị buộc dừng (force-stop) thì Android xóa cả alarm.
     */
    fun scheduleHeartbeat(c: Context, delayMs: Long = 5 * 60 * 1000L) {
        val am = c.getSystemService(android.app.AlarmManager::class.java) ?: return
        val pi = android.app.PendingIntent.getBroadcast(
            c, 4202, android.content.Intent(c, BootReceiver::class.java).setAction(ACTION_HEARTBEAT),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        runCatching {
            am.setAndAllowWhileIdle(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP,
                android.os.SystemClock.elapsedRealtime() + delayMs, pi)
        }
    }

    const val ACTION_HEARTBEAT = "com.fytcan.dooralert.HEARTBEAT"

    /** Gọi từ onTaskRemoved của service: hẹn bật lại sau 1 giây phòng khi tiến trình bị giết theo. */
    fun onTaskRemoved(c: Context) {
        log(c, "bị gỡ khỏi danh sách app gần đây")
        scheduleHeartbeat(c, 1_000)
    }

    /** Ẩn/hiện app trong danh sách app gần đây ("Xóa hết" thường chỉ dọn app có trong danh sách đó). */
    fun applyRecents(activity: android.app.Activity, hide: Boolean) {
        runCatching {
            activity.getSystemService(android.app.ActivityManager::class.java).appTasks
                .forEach { it.setExcludeFromRecents(hide) }
        }
    }

    /** Lý do tiến trình trước bị tắt (Android 11+), ghi một lần mỗi lần tiến trình khởi động. */
    @Volatile private var exitLogged = false
    private fun logLastExit(c: Context) {
        if (exitLogged || android.os.Build.VERSION.SDK_INT < 30) return
        exitLogged = true
        runCatching {
            val am = c.getSystemService(android.app.ActivityManager::class.java)
            val e = am.getHistoricalProcessExitReasons(c.packageName, 0, 1).firstOrNull() ?: return
            val why = when (e.reason) {
                android.app.ApplicationExitInfo.REASON_USER_REQUESTED -> "bị BUỘC DỪNG (force stop)"
                android.app.ApplicationExitInfo.REASON_SIGNALED -> "bị giết tiến trình"
                android.app.ApplicationExitInfo.REASON_LOW_MEMORY -> "thiếu bộ nhớ"
                android.app.ApplicationExitInfo.REASON_OTHER -> "hệ thống tắt (khác)"
                android.app.ApplicationExitInfo.REASON_USER_STOPPED -> "người dùng dừng"
                android.app.ApplicationExitInfo.REASON_CRASH, android.app.ApplicationExitInfo.REASON_CRASH_NATIVE -> "app lỗi"
                else -> "mã ${e.reason}"
            }
            val t = SimpleDateFormat("dd/MM HH:mm:ss", Locale.US).format(Date(e.timestamp))
            log(c, "lần trước app tắt lúc $t: $why ${e.description ?: ""}".trim())
        }
    }

    private fun scheduleWatchdog(c: Context) {
        val js = c.getSystemService(JobScheduler::class.java) ?: return
        if (runCatching { js.getPendingJob(JOB_ID) }.getOrNull() != null) return
        val job = JobInfo.Builder(JOB_ID, ComponentName(c, WatchdogJob::class.java))
            .setPeriodic(15 * 60 * 1000L)
            .setPersisted(true)
            .build()
        runCatching { js.schedule(job) }.onFailure { Log.e(TAG, "Không đặt được job canh chừng", it) }
    }

    fun logFile(c: Context) = File(com.fytcan.dooralert.AppDirs.data(c), "start_log.txt")

    /** Các dòng gần nhất (mới nhất trước). */
    fun recent(c: Context, n: Int = 8): List<String> =
        runCatching { logFile(c).readLines().takeLast(n).reversed() }.getOrDefault(emptyList())

    @Synchronized
    private fun log(c: Context, reason: String) {
        Log.i(TAG, "autostart: $reason")
        runCatching {
            val f = logFile(c)
            val line = SimpleDateFormat("dd/MM HH:mm:ss", Locale.US).format(Date()) + "  " + reason +
                (if (DoorAlertService.running.value) "  (dịch vụ đang chạy)" else "  (dịch vụ đã tắt → bật lại)")
            val lines = (if (f.exists()) f.readLines() else emptyList()) + line
            f.writeText(lines.takeLast(MAX_LINES).joinToString("\n") + "\n")
        }
    }
}

/** Job canh chừng: chạy định kỳ, bật lại dịch vụ nếu đã bị tắt. */
class WatchdogJob : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        if (!DoorAlertService.running.value) Autostart.ensure(this, "canh chừng")
        com.fytcan.dooralert.update.Updater.checkInBackground(this)
        return false
    }

    override fun onStopJob(params: JobParameters?) = true
}
