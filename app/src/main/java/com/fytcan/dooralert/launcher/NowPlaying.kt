package com.fytcan.dooralert.launcher

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Bài đang phát của mọi app (YouTube Music, radio, Spotify…) qua MediaSession.
 * Android chỉ cho đọc phiên phát nhạc của app khác khi app có quyền "đọc thông báo"
 * ([MediaListener] được bật trong Cài đặt → Truy cập thông báo).
 */
object NowPlaying {
    data class Track(
        val pkg: String, val title: String, val artist: String, val art: Bitmap?,
        val durationMs: Long, val positionMs: Long, val positionAt: Long, val playing: Boolean, val speed: Float,
    ) {
        /** Vị trí hiện tại ước lượng (phiên phát chỉ báo khi đổi trạng thái). */
        fun positionNow(now: Long): Long =
            if (!playing) positionMs else (positionMs + ((now - positionAt) * speed).toLong()).coerceAtMost(durationMs.coerceAtLeast(positionMs))
    }

    private val _track = MutableStateFlow<Track?>(null)
    val track: StateFlow<Track?> = _track
    private val _allowed = MutableStateFlow(false)
    val allowed: StateFlow<Boolean> = _allowed

    private var mgr: MediaSessionManager? = null
    private var current: MediaController? = null
    private val main = Handler(Looper.getMainLooper())
    private var started = false

    private val cb = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onPlaybackStateChanged(state: PlaybackState?) { pick(); publish() }
        override fun onSessionDestroyed() { pick(); publish() }
    }
    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { pick(); publish() }

    fun granted(ctx: Context): Boolean {
        val s = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
        return s.contains(ctx.packageName + "/")
    }

    /** Mở trang cấp quyền đọc thông báo. */
    fun openPermission(ctx: Context) {
        val i = android.content.Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(i) }.onFailure {
            runCatching { ctx.startActivity(android.content.Intent(Settings.ACTION_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    @Synchronized
    fun start(ctx: Context) {
        val app = ctx.applicationContext
        appPkg = app.packageName
        _allowed.value = granted(app)
        if (started || !_allowed.value) return
        runCatching {
            val m = app.getSystemService(MediaSessionManager::class.java)
            val comp = ComponentName(app, MediaListener::class.java)
            m.addOnActiveSessionsChangedListener(sessionsListener, comp, main)
            mgr = m
            started = true
            pick(); publish()
        }.onFailure { Log.w("DoorAlert", "Không đọc được phiên phát nhạc", it) }
    }

    private fun sessions(): List<MediaController> = runCatching {
        val m = mgr ?: return emptyList()
        m.getActiveSessions(ComponentName(appPkg ?: return emptyList(), MediaListener::class.java.name))
    }.getOrDefault(emptyList())

    /**
     * Phiên phát nhạc đang chạy của [pkg] (cần quyền đọc thông báo; bản hệ thống luôn có).
     * Dùng để ra lệnh thẳng cho app (phát theo tìm kiếm…) mà không phải mở app lên.
     */
    fun controllerOf(ctx: Context, pkg: String): MediaController? = runCatching {
        val m = ctx.getSystemService(MediaSessionManager::class.java)
        m.getActiveSessions(ComponentName(ctx, MediaListener::class.java)).firstOrNull { it.packageName == pkg }
    }.getOrNull()

    /** Mọi phiên đang thật sự phát (MsgReader tạm dừng hộ app không chịu nhường âm thanh). */
    fun playing(ctx: Context): List<MediaController> = runCatching {
        ctx.getSystemService(MediaSessionManager::class.java).getActiveSessions(ComponentName(ctx, MediaListener::class.java))
            .filter { it.playbackState?.state == PlaybackState.STATE_PLAYING }
    }.getOrDefault(emptyList())

    private var appPkg: String? = null
    fun bind(ctx: Context) { appPkg = ctx.packageName }

    /** Chọn phiên đang phát; không có thì giữ phiên cũ hoặc phiên đầu danh sách. */
    private fun pick() {
        val list = sessions()
        val playing = list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
        val next = playing ?: current?.takeIf { c -> list.any { it.sessionToken == c.sessionToken } } ?: list.firstOrNull()
        if (next?.sessionToken != current?.sessionToken) {
            runCatching { current?.unregisterCallback(cb) }
            current = next
            runCatching { next?.registerCallback(cb, main) }
        }
    }

    private fun publish() {
        val c = current
        val md = c?.metadata
        if (c == null || md == null) { _track.value = null; return }
        val st = c.playbackState
        _track.value = Track(
            pkg = c.packageName,
            title = md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: "",
            artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: "",
            art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON),
            durationMs = md.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0),
            positionMs = st?.position?.coerceAtLeast(0) ?: 0,
            positionAt = st?.lastPositionUpdateTime?.let { android.os.SystemClock.elapsedRealtime() - it }?.let { System.currentTimeMillis() - it }
                ?: System.currentTimeMillis(),
            playing = st?.state == PlaybackState.STATE_PLAYING,
            speed = st?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
        )
    }

    /** Điều khiển: trả false nếu không có phiên (khi đó nơi gọi gửi phím media chung). */
    fun control(action: String): Boolean {
        val t = current?.transportControls ?: return false
        when (action) {
            "play" -> t.play()
            "pause" -> t.pause()
            "toggle" -> if (current?.playbackState?.state == PlaybackState.STATE_PLAYING) t.pause() else t.play()
            "next" -> t.skipToNext()
            "previous" -> t.skipToPrevious()
            else -> return false
        }
        return true
    }
}

/** Chỉ để Android cho phép đọc phiên phát nhạc; không đọc nội dung thông báo nào. */
class MediaListener : NotificationListenerService() {
    override fun onListenerConnected() {
        NowPlaying.bind(this)
        NowPlaying.start(this)
    }
}
