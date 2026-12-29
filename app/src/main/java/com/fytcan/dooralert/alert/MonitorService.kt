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
import com.fytcan.core.Defaults
import com.fytcan.core.KeyMapper
import com.fytcan.dooralert.keys.KeyActionRunner
import com.fytcan.dooralert.launcher.FuelMonitor
import com.fytcan.dooralert.launcher.LauncherPrefs
import com.fytcan.dooralert.msg.MsgPrefs
import com.fytcan.dooralert.msg.MsgReader
import com.fytcan.dooralert.msg.PhoneLink
import com.fytcan.dooralert.obd.ObdManager
import com.fytcan.dooralert.obd.ObdWidget
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.debug.LiveBoard
import com.fytcan.dooralert.debug.LogSession
import com.fytcan.dooralert.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Service nền phụ: bảng tín hiệu nổi, phiên ghi log theo checklist và phím xe đã gán.
 * Tách khỏi DoorAlertService để tắt cảnh báo cửa không làm mất các phần này.
 * Cũng giữ đường nhận và đọc tin nhắn từ điện thoại (msg/).
 * Tự dừng khi bảng tắt, không ghi log và không có phím nào được gán.
 */
class MonitorService : Service() {
    private var safeStop = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var panel: SignalPanel
    private var listening: Set<CanKey> = emptySet()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        // Chế độ an toàn (app lỗi lặp lại): không chạy dịch vụ nền.
        if (com.fytcan.dooralert.CrashGuard.safeMode(this)) { safeStop = true; stopSelf(); return }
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
        val keyRepo = Graph.keys(this)
        val mapper = KeyMapper(keyRepo.map.value)
        scope.launch { keyRepo.map.collect { mapper.bindings = it } }
        scope.launch {
            // Phím xe: khung 0x20 trong 7:1019. Luồng Main nhẹ: chỉ tách vài byte.
            // Có cuộc gọi Zalo: phím vô lăng 82 = nghe, 83 = gác / từ chối (core CallKeys), không chạy chức năng đã gán.
            val callKeys = com.fytcan.core.CallKeys()
            source.events.collect { ev ->
                if (ev.key != Defaults.RAISE_RAW) return@collect
                val call = com.fytcan.dooralert.msg.PhoneLink.call.value?.state
                val keys = com.fytcan.core.RaiseFrame.parse(ev.ints).filter { it.checksumOk }.mapNotNull { it.key() }
                val fire = keys.mapNotNull { k ->
                    if (!keyRepo.learning.value && callKeys.owns(k.code, call)) {
                        callKeys.onKey(k, call, ev.timeMs)?.let { act ->
                            android.util.Log.i("DoorAlert", "Phím ${k.code}: cuộc gọi Zalo $act")
                            com.fytcan.dooralert.msg.PhoneLink.sendAction(act)
                        }
                        null
                    } else mapper.onKey(k, ev.timeMs)
                }
                if (!keyRepo.learning.value) fire.forEach { KeyActionRunner.run(this@MonitorService, it) }
            }
        }
        voltOverlay = VoltageOverlay(this)
        fuelVoice = DoorVoice(this) { settings.beepStream }
        // OBD2: tự nối lại bộ ELM327 đã chọn (mỗi lần nổ máy bộ ELM bật lại, app tự thử tới khi được).
        scope.launch {
            settings.obdAddress.collect { addr ->
                ObdManager.stop()
                if (addr != null) ObdManager.start(this@MonitorService, addr, settings.obdBle)
            }
        }
        // Nguồn FYT / radio / nhạc Bluetooth (chỉ đọc) chạy nền để tự chuyển sang nhạc BT cả khi không ở màn chính.
        com.fytcan.dooralert.launcher.FytSources.start(this)
        // Đọc tin nhắn điện thoại: nối app "Zalo qua xe" trên điện thoại, nhận tin thì đọc.
        val msgPrefs = MsgPrefs.get(this)
        scope.launch {
            combine(msgPrefs.enabled, msgPrefs.link) { on, link -> link.takeIf { on } }.collect { link ->
                PhoneLink.stop()
                if (link == null) { msgReader?.release(); msgReader = null; return@collect }
                if (msgReader == null) msgReader = MsgReader(this@MonitorService, scope)
                PhoneLink.start(this@MonitorService, link) { n -> scope.launch { msgReader?.onNote(n) } }
            }
        }
        // Cuộc gọi Zalo (app "Zalo qua xe" báo): thẻ nổi Nghe / Từ chối / Gác máy.
        val callCard = com.fytcan.dooralert.msg.CallCard(this)
        scope.launch { PhoneLink.call.collect { c -> callCard.update(c) } }
        // Widget màn hình chính: cập nhật 1 giây/lần khi có widget.
        // Cùng nhịp: làm mượt mức xăng, đọc cảnh báo dưới 10 % / 5 % (launcher hiện băng đỏ).
        scope.launch {
            while (isActive) {
                ObdWidget.updateAll(this@MonitorService)
                com.fytcan.dooralert.launcher.TripMonitor.tick(this@MonitorService, System.currentTimeMillis(), board.voltage()?.second)
                FuelMonitor.tick(System.currentTimeMillis())?.let { say ->
                    Log.i("DoorAlert", "Cảnh báo xăng: $say")
                    if (LauncherPrefs.get(this@MonitorService).fuelVoice.value) fuelVoice.speak(say)
                }
                delay(1_000)
            }
        }
        scope.launch {
            while (isActive) {
                val session = LogSession.state.value
                val showPanel = settings.panelEnabled.value || session.active
                if (!showPanel && keyRepo.map.value.isEmpty() && !settings.wantsMonitor && !msgPrefs.enabled.value && !ObdWidget.hasWidgets(this@MonitorService)) {
                    panel.hide(); voltOverlay.hide(); stopSelf(); break
                }
                if (showPanel) panel.update(board.lines(), session) else panel.hide()
                // Phím có chức năng giữ lâu mà hộp không gửi khung nhả: chạy chức năng bấm.
                if (!keyRepo.learning.value) mapper.flush(System.currentTimeMillis()).forEach { KeyActionRunner.run(this@MonitorService, it) }
                updateVoltage(board.voltage())
                delay(250)
            }
        }
    }

    private lateinit var voltOverlay: VoltageOverlay
    private lateinit var fuelVoice: DoorVoice
    private var msgReader: MsgReader? = null
    private var shownVolt: String? = null

    /** Điện áp lên thanh trạng thái: biểu tượng thông báo (đổi khi lệch ≥ 0,1 V) và/hoặc chữ đè. */
    private fun updateVoltage(v: Pair<Double, Boolean>?) {
        val settings = Graph.settings(this)
        if (settings.voltOverlay.value && v != null) {
            voltOverlay.show(v.first, v.second, settings.voltOverlayPos)
        } else {
            voltOverlay.hide()
        }
        val key = if (settings.voltStatus.value && v != null) VoltageIndicator.text(v.first) + v.second else null
        if (key != shownVolt) {
            shownVolt = key
            getSystemService(NotificationManager::class.java)
                .notify(NOTIF_ID, notification(if (settings.voltStatus.value) v else null))
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (safeStop) return START_NOT_STICKY
        return START_STICKY
    }

    /** Người dùng gỡ app khỏi danh sách gần đây / "Xóa hết": hẹn tự bật lại. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        Autostart.onTaskRemoved(this)
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        if (safeStop) { super.onDestroy(); return }
        PhoneLink.stop()
        msgReader?.release()
        scope.cancel()
        ObdManager.stop()
        Graph.source(this).stopListening(listening)
        panel.hide()
        if (::voltOverlay.isInitialized) voltOverlay.hide()
        if (::fuelVoice.isInitialized) fuelVoice.release()
        super.onDestroy()
    }

    private fun notification(volt: Pair<Double, Boolean>?): Notification {
        val pi = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = Notification.Builder(this, CHANNEL)
            .setContentIntent(pi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (volt != null) {
            b.setSmallIcon(VoltageIndicator.icon(this, volt.first))
                .setContentTitle("Ắc quy ${VoltageIndicator.text(volt.first)} V")
                .setContentText(if (volt.second) "Máy đang nổ (sạc)" else "Máy tắt")
        } else {
            b.setSmallIcon(android.R.drawable.ic_menu_info_details)
                .setContentTitle("DoorAlert: dịch vụ nền")
                .setContentText("Bảng tín hiệu / ghi log / phím xe / điện áp")
        }
        return b.build()
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Dịch vụ nền (bảng tín hiệu, phím, điện áp)", NotificationManager.IMPORTANCE_LOW))
        val n = notification(null)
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
