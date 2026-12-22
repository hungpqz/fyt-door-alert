package com.fytcan.dooralert.alert

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.fytcan.core.AlertStateMachine
import com.fytcan.core.CanKey
import com.fytcan.core.Door
import com.fytcan.core.DoorSpeech
import com.fytcan.core.DoorStateTracker
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service: giữ kết nối com.syu.ms, chạy máy trạng thái cảnh báo, vẽ overlay, bíp.
 * Chỉ nghe các mã trong hồ sơ xe (không quét toàn bộ). Đổi hồ sơ ở màn Cửa có hiệu lực ngay.
 */
class DoorAlertService : Service() {
    private var safeStop = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var overlay: OverlayController
    private lateinit var beeper: Beeper
    private lateinit var voice: DoorVoice
    private val speech = DoorSpeech()
    private val sm = AlertStateMachine()
    private var listening: Set<CanKey> = emptySet()
    private var collectJob: Job? = null
    private var testUntil = 0L
    private var lastBeep = 0L

    private val wakeReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            // FYT ngủ sâu khi tắt khóa: lúc màn hình sáng lại thì đảm bảo kết nối còn sống.
            Log.i(TAG, "wake: ${i.action}")
            Graph.source(c).start()
            Autostart.ensure(c, i.action ?: "thức dậy")
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground("Đang theo dõi cửa")
        // Chế độ an toàn (app lỗi lặp lại): không chạy dịch vụ nền.
        if (com.fytcan.dooralert.CrashGuard.safeMode(this)) { safeStop = true; stopSelf(); return }
        overlay = OverlayController(this) { render(sm.mute(System.currentTimeMillis())) }
        val settings = Graph.settings(this)
        beeper = Beeper(this, { settings.beepVolume }, { settings.beepStream }, { settings.duckMusic })
        voice = DoorVoice(this) { settings.beepStream }
        registerReceiver(wakeReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        })

        val source = Graph.source(this)
        source.start()
        _running.value = true

        scope.launch {
            Graph.profiles(this@DoorAlertService).profile.collect { profile ->
                val keys = profile.keys
                source.listen(keys - listening)
                source.stopListening(listening - keys)
                listening = keys
                val tracker = DoorStateTracker(profile)
                collectJob?.cancel()
                collectJob = launch {
                    source.events.collect { ev ->
                        profile.speed?.read(ev)?.let { sm.setSpeed(it); _speed.value = it }
                        if (tracker.onEvent(ev)) {
                            _openDoors.value = tracker.openDoors
                            render(sm.update(tracker.openDoors, System.currentTimeMillis()))
                        }
                    }
                }
            }
        }
        scope.launch {
            while (isActive) {
                render(sm.tick(System.currentTimeMillis()))
                delay(250)
            }
        }
        scope.launch {
            source.connection.collect { c -> updateNotification("com.syu.ms: ${describe(c)}") }
        }
    }

    private fun render(out: AlertStateMachine.Output) {
        val now = System.currentTimeMillis()
        val test = now < testUntil
        val enabled = Graph.settings(this).alertEnabled.value
        val show = test || (enabled && out.showOverlay)
        if (show) {
            val doors = if (test) setOf(Door.FRONT_LEFT, Door.TRUNK) else out.openDoors
            overlay.show(doors, muted = !test && !out.beep, moving = out.moving, test = test)
            val beepOn = test || out.beep
            beeper.setAlerting(beepOn)
            _alerting.value = beepOn
            // Giọng nói tiếng Việt: nói khi có cửa mới mở, nhắc lại 20 s/lần; không bíp đè lúc đang nói.
            if (Graph.settings(this).voiceAlert) {
                speech.next(doors, beepOn, out.moving, now)?.let { voice.speak(it) }
            }
            if (beepOn && !voice.isSpeaking && now - lastBeep >= out.beepIntervalMs) {
                beeper.beep()?.let { Log.w(TAG, "Không bíp được: $it") }
                lastBeep = now
            }
        } else {
            speech.next(emptySet(), false, false, now)
            beeper.setAlerting(false)
            _alerting.value = false
            overlay.hide()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (safeStop) return START_NOT_STICKY
        if (intent?.action == ACTION_TEST) testUntil = System.currentTimeMillis() + 6_000
        if (intent?.action == ACTION_MUTE) render(sm.mute(System.currentTimeMillis()))
        return START_STICKY
    }

    /** Người dùng gỡ app khỏi danh sách gần đây / "Xóa hết": hẹn tự bật lại. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        Autostart.onTaskRemoved(this)
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        if (safeStop) { super.onDestroy(); return }
        _running.value = false
        _alerting.value = false
        scope.cancel()
        runCatching { unregisterReceiver(wakeReceiver) }
        Graph.source(this).stopListening(listening)
        overlay.hide()
        beeper.release()
        voice.release()
        super.onDestroy()
    }

    private fun notification(text: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Cảnh báo cửa", NotificationManager.IMPORTANCE_LOW),
        )
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(this, CHANNEL)
            .setContentTitle("DoorAlert đang chạy")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
    }

    private fun startAsForeground(text: String) {
        val n = notification(text)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification(text))
    }

    companion object {
        private const val TAG = "DoorAlert"
        private const val CHANNEL = "door_alert"
        private const val NOTIF_ID = 1
        const val ACTION_TEST = "com.fytcan.dooralert.TEST_ALERT"
        const val ACTION_MUTE = "com.fytcan.dooralert.MUTE_ALERT"

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running
        private val _alerting = MutableStateFlow(false)
        /** Đang báo cửa có tiếng: phần đọc tin nhắn phải nhường. */
        val alerting: StateFlow<Boolean> = _alerting
        private val _openDoors = MutableStateFlow<Set<Door>>(emptySet())
        /** Trạng thái cửa theo hồ sơ hiện tại (chưa qua chống nhấp nháy). */
        val openDoors: StateFlow<Set<Door>> = _openDoors
        private val _speed = MutableStateFlow<Double?>(null)
        val speed: StateFlow<Double?> = _speed

        fun start(ctx: Context) {
            runCatching { ctx.startForegroundService(Intent(ctx, DoorAlertService::class.java)) }
                .onFailure { Log.e(TAG, "Không khởi động được service", it) }
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, DoorAlertService::class.java))
        }

        /** Tắt tiếng cảnh báo 60 giây (từ phím xe đã gán). Chỉ gửi khi service đang chạy. */
        fun mute(ctx: Context) {
            if (_running.value) ctx.startService(Intent(ctx, DoorAlertService::class.java).setAction(ACTION_MUTE))
        }

        fun test(ctx: Context) {
            ctx.startForegroundService(Intent(ctx, DoorAlertService::class.java).setAction(ACTION_TEST))
        }

        fun describe(c: com.fytcan.core.ConnectionState): String = when (c) {
            com.fytcan.core.ConnectionState.Connected -> "đã kết nối"
            com.fytcan.core.ConnectionState.Connecting -> "đang kết nối…"
            com.fytcan.core.ConnectionState.Disconnected -> "mất kết nối, đang thử lại"
            is com.fytcan.core.ConnectionState.Unavailable -> c.reason
        }
    }
}
