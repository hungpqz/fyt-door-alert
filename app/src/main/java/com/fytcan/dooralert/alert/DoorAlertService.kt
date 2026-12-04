package com.fytcan.dooralert.alert

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.fytcan.core.AlertStateMachine
import com.fytcan.core.DoorStateTracker
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.profile.DoorProfileStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service: giữ kết nối com.syu.ms, chạy máy trạng thái cảnh báo, vẽ overlay, bíp.
 * Chỉ nghe các mã trong door_profile.json (không quét toàn bộ).
 */
class DoorAlertService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var overlay: OverlayController
    private val beeper = Beeper()
    private val sm = AlertStateMachine()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground("Đang theo dõi cửa")
        overlay = OverlayController(this) { render(sm.mute(System.currentTimeMillis())) }

        val profile = DoorProfileStore(this).load()
        if (profile == null) {
            Log.w(TAG, "Chưa có door_profile.json: chạy Wizard trước")
            startAsForeground("Chưa có hồ sơ cửa. Mở app, chạy Wizard dò cửa")
            return
        }
        val source = Graph.source(this)
        val tracker = DoorStateTracker(profile)
        source.listen(profile.keys)
        source.start()

        scope.launch {
            source.events.collect { ev ->
                if (tracker.onEvent(ev)) render(sm.update(tracker.openDoors, System.currentTimeMillis()))
            }
        }
        scope.launch {
            var lastBeep = 0L
            while (isActive) {
                val now = System.currentTimeMillis()
                val out = sm.tick(now)
                render(out)
                // TODO(GĐ2): bíp dồn (0,5 s) khi tìm được mã tốc độ và xe > 5 km/h
                if (out.beep && now - lastBeep >= 2_000) { beeper.beep(); lastBeep = now }
                delay(250)
            }
        }
    }

    private fun render(out: AlertStateMachine.Output) {
        if (out.showOverlay) overlay.show(out.openDoors, muted = !out.beep) else overlay.hide()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    override fun onDestroy() {
        scope.cancel()
        overlay.hide()
        beeper.release()
        super.onDestroy()
    }

    private fun startAsForeground(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Cảnh báo cửa", NotificationManager.IMPORTANCE_LOW),
        )
        val n = Notification.Builder(this, CHANNEL)
            .setContentTitle("DoorAlert")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    companion object {
        private const val TAG = "DoorAlert"
        private const val CHANNEL = "door_alert"
        private const val NOTIF_ID = 1

        fun start(ctx: Context) {
            ctx.startForegroundService(Intent(ctx, DoorAlertService::class.java))
        }
    }
}
