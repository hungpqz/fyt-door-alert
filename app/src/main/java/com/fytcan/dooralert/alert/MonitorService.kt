package com.fytcan.dooralert.alert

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
import com.fytcan.core.CanKey
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.debug.LiveBoard
import com.fytcan.dooralert.debug.LogSession
import com.fytcan.dooralert.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Service cho bảng tín hiệu nổi và phiên ghi log theo checklist. Tách khỏi DoorAlertService
 * để tắt cảnh báo cửa không làm mất bảng/phiên ghi. Tự dừng khi bảng tắt và không còn ghi log.
 */
class MonitorService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var panel: SignalPanel
    private var listening: Set<CanKey> = emptySet()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        val settings = Graph.settings(this)
        panel = SignalPanel(this) {
            settings.setPanelEnabled(false)
            LogSession.stop()
            panel.hide()
            stopSelf()
        }
        val source = Graph.source(this)
        val board = Graph.board(this)
        source.start()
        scope.launch {
            Graph.profiles(this@MonitorService).profile.collect { p ->
                val keys = LiveBoard.keys(p)
                source.listen(keys - listening)
                source.stopListening(listening - keys)
                listening = keys
            }
        }
        scope.launch {
            while (isActive) {
                val session = LogSession.state.value
                val wanted = settings.panelEnabled.value || session.active
                if (!wanted) {
                    panel.hide(); stopSelf(); break
                }
                panel.update(board.lines(), session)
                delay(250)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        scope.cancel()
        Graph.source(this).stopListening(listening)
        panel.hide()
        super.onDestroy()
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Bảng tín hiệu / ghi log", NotificationManager.IMPORTANCE_LOW))
        val pi = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n: Notification = Notification.Builder(this, CHANNEL)
            .setContentTitle("DoorAlert: bảng tín hiệu")
            .setContentText("Đang hiện bảng tín hiệu / ghi log")
            .setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    companion object {
        private const val CHANNEL = "monitor"
        private const val NOTIF_ID = 2

        fun start(ctx: Context) {
            runCatching { ctx.startForegroundService(Intent(ctx, MonitorService::class.java)) }
                .onFailure { Log.e("DoorAlert", "Không khởi động được MonitorService", it) }
        }
    }
}
