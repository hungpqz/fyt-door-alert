package com.fytcan.dooralert.launcher

import android.content.Context
import android.util.Log
import com.fytcan.core.Dock
import com.fytcan.core.FytMedia
import com.fytcan.core.MusicKind
import com.fytcan.core.MusicSlot
import com.fytcan.dooralert.bridge.FytRadioControl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Nguồn nhạc của ô giữa màn chính (core MusicKind). Chọn nhạc Bluetooth / USB / FM thì tạm dừng YouTube Music
 * và ngăn ghim không mở lại nó (YouTube Music mở lại sẽ tự phát và giành loa). Nhạc USB chạy TRONG ô giữa
 * (ngăn ghim, bản hệ thống) như YouTube Music; nhạc Bluetooth và FM dùng khung riêng của DoorAlert.
 */
object MusicSource {
    private const val TAG = "DoorAlert"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _kind = MutableStateFlow(MusicKind.YT)
    val kind: StateFlow<MusicKind> = _kind

    /** Màn FYT đổi nguồn (mở app BT / radio / nhạc USB, tự chuyển nhạc BT, hết cuộc gọi trả nguồn): theo luôn. */
    fun follow(ctx: Context, src: Int?) {
        val k = MusicSlot.fromFyt(src) ?: return
        if (k != _kind.value) { Log.i(TAG, "Ô giữa: nguồn FYT $src -> $k"); set(ctx, k) }
    }

    @Volatile private var watching = false

    /**
     * Nhạc Bluetooth dừng / điện thoại ngắt quá [MusicSlot.BT_IDLE_RETURN_MS]: ô giữa về YouTube Music (chỉ hiện, không tự phát).
     * Gọi từ FytSources.start (chạy nền cùng MonitorService).
     */
    fun watch() {
        if (watching) return
        watching = true
        scope.launch {
            kotlinx.coroutines.flow.combine(_kind, FytSources.btPlaying) { k, p -> k == MusicKind.BT && !p }
                .collectLatest { idle ->
                    if (!idle) return@collectLatest
                    delay(MusicSlot.BT_IDLE_RETURN_MS)
                    if (_kind.value == MusicKind.BT && !FytSources.btPlaying.value) {
                        Log.i(TAG, "Ô giữa: nhạc Bluetooth dừng lâu, về YouTube Music")
                        youtube()
                    }
                }
        }
    }

    /** YouTube Music bắt đầu phát (người dùng mở nó, trợ lý phát bài...): ô giữa về YouTube Music. */
    fun youtube() { _kind.value = MusicKind.YT }

    /** Nút "YouTube Music" trên khung Bluetooth / USB / FM: ô giữa về YT Music và phát tiếp. */
    fun backToYoutube(ctx: Context) {
        val app = ctx.applicationContext
        youtube()
        scope.launch {
            delay(1_500)
            val c = NowPlaying.controllerOf(app, Dock.YT_MUSIC)
            if (c != null) runCatching { c.transportControls.play() } else if (!PinnedPip.available) Apps.launch(app, Dock.YT_MUSIC)
        }
    }

    private fun set(ctx: Context, k: MusicKind) {
        _kind.value = k
        if (k != MusicKind.YT) pauseYoutube(ctx)
    }

    private fun pauseYoutube(ctx: Context) = runCatching {
        NowPlaying.controllerOf(ctx, Dock.YT_MUSIC)?.transportControls?.pause()
    }

    /** Người dùng / trợ lý chọn nguồn: chuyển nguồn FYT, bấm phát nếu đang dừng, về màn chính. */
    fun select(ctx: Context, k: MusicKind) {
        val app = ctx.applicationContext
        set(app, k)
        FytSources.start(app)
        RadioPlayer.stop(app)
        when (k) {
            MusicKind.YT -> Unit
            MusicKind.FM -> FytRadioControl.on(app)
            MusicKind.BT -> {
                FytRadioControl.btMusic(app)
                scope.launch { delay(1_800); if (!FytSources.btPlaying.value) FytSources.btKey(app, "toggle") }
            }
            MusicKind.USB -> {
                // Bản hệ thống: ô giữa mở trình nhạc USB trong ngăn ghim (tự chuyển nguồn). Bản thường: mở app.
                if (!PinnedPip.available) FytSources.openUsb(app)
                scope.launch {
                    delay(3_000)
                    if (FytSources.usbPlaying.value == false || FytSources.source.value != FytMedia.SRC_PLAYER) FytSources.usbKey(app, "toggle")
                }
            }
        }
        if (k != MusicKind.USB || PinnedPip.available) Nav.showHome(app)
    }
}
