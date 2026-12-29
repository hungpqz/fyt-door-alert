package com.fytcan.dooralert.launcher

import android.app.usage.NetworkStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.TrafficStats
import android.util.Log
import com.fytcan.core.FytMedia
import com.fytcan.dooralert.Graph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Học theo launcher gốc: nguồn đang phát của màn FYT, radio FM/AM và nhạc Bluetooth (CHỈ ĐỌC qua com.syu.ms),
 * nút nhạc Bluetooth bằng service của app BT FYT (com.syu.bt.byav.widget*, như widget launcher gốc, không qua cmd),
 * và dung lượng 4G/SIM đã dùng trong tháng (bản hệ thống: NetworkStatsManager; bản thường: TrafficStats từ lúc mở máy).
 */
object FytSources {
    private const val TAG = "DoorAlert"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var started = false

    private val _source = MutableStateFlow<Int?>(null)
    /** Mã nguồn FYT: FytMedia.SRC_RADIO / SRC_BTAV / SRC_PLAYER / khác. */
    val source: StateFlow<Int?> = _source
    private val _freq = MutableStateFlow<Int?>(null)
    val freq: StateFlow<Int?> = _freq
    private val _btTitle = MutableStateFlow("")
    val btTitle: StateFlow<String> = _btTitle
    private val _btArtist = MutableStateFlow("")
    val btArtist: StateFlow<String> = _btArtist
    private val _btPlaying = MutableStateFlow(false)
    val btPlaying: StateFlow<Boolean> = _btPlaying
    /** Nhạc USB (com.syu.music): app gửi bài đang phát cho launcher qua startService "com.fyt.launcher.music" (UsbMusicService). */
    private val _usbTitle = MutableStateFlow("")
    val usbTitle: StateFlow<String> = _usbTitle
    private val _usbArtist = MutableStateFlow("")
    val usbArtist: StateFlow<String> = _usbArtist
    private val _usbPlaying = MutableStateFlow<Boolean?>(null)
    /** null = app nhạc chưa báo gì. */
    val usbPlaying: StateFlow<Boolean?> = _usbPlaying
    fun setUsb(title: String?, artist: String?, playing: Boolean) {
        title?.let { _usbTitle.value = it }; artist?.let { _usbArtist.value = it }; _usbPlaying.value = playing
    }

    private val _mobileBytes = MutableStateFlow<Long?>(null)
    /** Dữ liệu di động đã dùng: tháng này (bản hệ thống) hoặc từ lúc mở máy (bản thường). */
    val mobileBytes: StateFlow<Long?> = _mobileBytes
    var mobileMonthly = false; private set

    fun start(ctx: Context) {
        val app = ctx.applicationContext
        synchronized(this) { if (started) return; started = true }
        val src = Graph.source(app)
        src.listen(FytMedia.keys)
        MusicSource.watch()
        scope.launch {
            src.events.collect { e ->
                when (e.module) {
                    FytMedia.MODULE_MAIN -> if (e.code == FytMedia.U_APP_ID) e.ints.firstOrNull()?.let {
                        _source.value = it
                        scope.launch(Dispatchers.Main) { MusicSource.follow(app, it) }
                    }
                    FytMedia.MODULE_RADIO -> if (e.code == FytMedia.U_FREQ) e.ints.firstOrNull()?.let { _freq.value = it }
                    FytMedia.MODULE_BT -> when (e.code) {
                        FytMedia.U_BT_TITLE -> {
                            val t = e.strs.firstOrNull().orEmpty()
                            _btTitle.value = t
                            if (auto.onTitle(t, _source.value, autoOn(app), inCall(), now())) switchToBt(app, "đổi bài")
                        }
                        FytMedia.U_BT_ARTIST -> _btArtist.value = e.strs.firstOrNull().orEmpty()
                        FytMedia.U_BT_STATE -> e.ints.firstOrNull()?.let {
                            _btPlaying.value = it == 1
                            if (auto.onState(it == 1, _source.value, autoOn(app), inCall(), now())) switchToBt(app, "điện thoại phát nhạc")
                        }
                    }
                }
            }
        }
        scope.launch { while (true) { _mobileBytes.value = runCatching { mobile(app) }.getOrNull(); delay(60_000) } }
    }

    /** Tự chuyển nguồn sang nhạc Bluetooth khi điện thoại bắt đầu phát (core BtAutoSwitch, công tắc trong Cài đặt nhạc). */
    private val auto = com.fytcan.core.BtAutoSwitch()
    private fun now() = android.os.SystemClock.elapsedRealtime()
    private fun autoOn(ctx: Context) = LauncherPrefs.get(ctx).autoBtMusic.value
    private fun inCall() = com.fytcan.dooralert.msg.PhoneLink.call.value != null
    private fun switchToBt(ctx: Context, why: String) {
        Log.i(TAG, "Nhạc Bluetooth: chuyển nguồn FYT ${_source.value} -> nhạc BT ($why)")
        com.fytcan.dooralert.bridge.FytRadioControl.btMusic(ctx)
    }

    /** Nút nhạc Bluetooth: như widget launcher gốc (startService vào app BT của FYT). */
    fun btKey(ctx: Context, which: String) {
        val action = when (which) {
            "prev" -> "com.syu.bt.byav.widgetPrev"
            "next" -> "com.syu.bt.byav.widgetNext"
            else -> "com.syu.bt.byav.widgetPlayPause"
        }
        runCatching { ctx.startService(Intent(action).setPackage("com.syu.bt")) }
            .onFailure { Log.w(TAG, "BT $which lỗi", it) }
    }

    /** Nút nhạc USB: như widget launcher gốc (startService "com.syu.music.prev/playpause/next" vào com.syu.music). */
    fun usbKey(ctx: Context, which: String) {
        val action = when (which) { "prev" -> "com.syu.music.prev"; "next" -> "com.syu.music.next"; else -> "com.syu.music.playpause" }
        runCatching { ctx.startService(Intent(action).setPackage("com.syu.music")) }
            .onFailure { Log.w(TAG, "USB $which lỗi", it) }
    }

    fun openUsb(ctx: Context): Boolean = open(ctx, "com.syu.music", null)

    fun openBt(ctx: Context): Boolean = open(ctx, "com.syu.bt", "com.syu.bt.act.ActBtAvStart")
    fun openRadio(ctx: Context): Boolean = open(ctx, "com.syu.radio", null)

    /** Mở app FYT theo gói (và activity nếu có), không được thì launch intent của gói. */
    fun open(ctx: Context, pkg: String, activity: String?): Boolean {
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK
        if (activity != null && runCatching { ctx.startActivity(Intent().setComponent(ComponentName(pkg, activity)).addFlags(flags)) }.isSuccess) return true
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return runCatching { ctx.startActivity(i.addFlags(flags)) }.isSuccess
    }

    private fun mobile(ctx: Context): Long? {
        if (PinnedPip.available) runCatching {
            val nsm = ctx.getSystemService(NetworkStatsManager::class.java)
            val c = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0) }
            @Suppress("DEPRECATION")
            val b = nsm.querySummaryForDevice(ConnectivityManager.TYPE_MOBILE, null, c.timeInMillis, System.currentTimeMillis())
            mobileMonthly = true
            return b.rxBytes + b.txBytes
        }.onFailure { Log.w(TAG, "NetworkStats lỗi, dùng TrafficStats", it) }
        mobileMonthly = false
        val rx = TrafficStats.getMobileRxBytes(); val tx = TrafficStats.getMobileTxBytes()
        return if (rx < 0 || tx < 0) null else rx + tx
    }
}
