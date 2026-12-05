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
        log(c, reason)
        val s = Graph.settings(c)
        if (s.alertEnabled.value && !DoorAlertService.running.value) DoorAlertService.start(c)
        if (s.wantsMonitor || Graph.keys(c).map.value.isNotEmpty() || com.fytcan.dooralert.obd.ObdWidget.hasWidgets(c)) {
            MonitorService.start(c)
        }
        // Nút micro nổi của trợ lý Xiaozhi.
        if (com.fytcan.dooralert.assistant.AssistantPrefs.get(c).floatingButton.value) {
            com.fytcan.dooralert.assistant.AssistantService.ensure(c)
        }
        scheduleWatchdog(c)
    }

    private fun scheduleWatchdog(c: Context) {
        val js = c.getSystemService(JobScheduler::class.java) ?: return
        if (js.getPendingJob(JOB_ID) != null) return
        val job = JobInfo.Builder(JOB_ID, ComponentName(c, WatchdogJob::class.java))
            .setPeriodic(15 * 60 * 1000L)
            .setPersisted(true)
            .build()
        runCatching { js.schedule(job) }.onFailure { Log.e(TAG, "Không đặt được job canh chừng", it) }
    }

    fun logFile(c: Context) = File(c.getExternalFilesDir(null), "start_log.txt")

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
