package com.fytcan.dooralert.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.fytcan.dooralert.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Dịch vụ trợ lý Xiaozhi: giữ phiên hội thoại (mic + WebSocket) và nút micro nổi.
 * Chạy khi đang nói chuyện hoặc khi bật nút nổi; tự tắt sau 1 phút rảnh nếu không có nút nổi.
 */
class AssistantService : Service() {
    private var safeStop = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var overlay: AssistantOverlay
    private var idleStop: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        // Chế độ an toàn (app lỗi lặp lại): không chạy dịch vụ nền.
        if (com.fytcan.dooralert.CrashGuard.safeMode(this)) { safeStop = true; stopSelf(); return }
        val s = Assistant.session(this)
        val prefs = AssistantPrefs.get(this)
        overlay = AssistantOverlay(this, onMic = { s.toggle() }, onClose = { s.stop() })
        scope.launch {
            combine(s.state, s.lines, prefs.floatingButton) { st, lines, fl -> Triple(st, lines, fl) }.collect { (st, lines, fl) ->
                overlay.render(st, lines, fl)
                idleStop?.cancel()
                if (st == AsstState.Idle && !fl) idleStop = scope.launch { delay(60_000); stopSelf() }
            }
        }
        scope.launch { s.level.collect { overlay.level(it) } }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (safeStop) return START_NOT_STICKY
        when (intent?.action) {
            ACTION_TALK -> Assistant.session(this).toggle()
            ACTION_STOP -> Assistant.session(this).stop()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        if (safeStop) { super.onDestroy(); return }
        scope.cancel()
        overlay.hide()
        Assistant.session(this).stop()
        super.onDestroy()
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Trợ lý giọng nói", NotificationManager.IMPORTANCE_LOW))
        val pi = PendingIntent.getActivity(this, 3, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val talk = PendingIntent.getService(this, 4, Intent(this, AssistantService::class.java).setAction(ACTION_TALK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n: Notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Trợ lý Xiaozhi")
            .setContentText("Bấm để nói")
            .setContentIntent(talk)
            .addAction(Notification.Action.Builder(null, "Mở cài đặt", pi).build())
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 30) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    companion object {
        const val ACTION_TALK = "com.fytcan.dooralert.assistant.TALK"
        const val ACTION_STOP = "com.fytcan.dooralert.assistant.STOP"
        private const val CHANNEL = "assistant"
        private const val NOTIF_ID = 3

        fun talk(ctx: Context) = send(ctx, ACTION_TALK)
        fun stop(ctx: Context) = send(ctx, ACTION_STOP)
        /** Chạy dịch vụ (để hiện nút nổi) mà không bắt đầu nói. */
        fun ensure(ctx: Context) = send(ctx, null)

        private fun send(ctx: Context, action: String?) {
            runCatching { ctx.startForegroundService(Intent(ctx, AssistantService::class.java).setAction(action)) }
                .onFailure { Log.e("Assistant", "Không khởi động được AssistantService", it) }
        }
    }
}

/** Một phiên trợ lý dùng chung cho dịch vụ và màn hình. */
object Assistant {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    @Volatile private var inst: XiaozhiSession? = null

    fun session(ctx: Context): XiaozhiSession = inst ?: synchronized(this) {
        inst ?: XiaozhiSession(ctx.applicationContext, scope).also { inst = it }
    }
}
