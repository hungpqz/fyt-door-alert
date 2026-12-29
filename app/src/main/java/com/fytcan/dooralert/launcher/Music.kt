package com.fytcan.dooralert.launcher

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.view.KeyEvent
import com.fytcan.core.Dock
import com.fytcan.core.QuickPreset

/** Phát nhạc: dùng chung cho nút Phát nhanh, phím xe và trợ lý Xiaozhi. */
object Music {
    private val main = Handler(Looper.getMainLooper())

    private fun start(ctx: Context, i: Intent): Boolean {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (i.resolveActivity(ctx.packageManager) == null) return false
        return runCatching { ctx.startActivity(i) }.isSuccess
    }

    /** Phát theo từ khóa trong YouTube Music (cách trợ lý giọng nói chuẩn của Android), không được thì mở trang tìm. */
    fun playQuery(ctx: Context, q: String): String? {
        MusicSource.youtube()
        val play = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).setPackage(Dock.YT_MUSIC)
            .putExtra(SearchManager.QUERY, q).putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
        if (start(ctx, play)) return "Đã mở YouTube Music và phát \"$q\"."
        val search = Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/search?q=" + Uri.encode(q))).setPackage(Dock.YT_MUSIC)
        if (start(ctx, search)) return "Đã tìm \"$q\" trên YouTube Music."
        return null
    }

    /** Mở playlist/album bằng link trong YouTube Music rồi gửi lệnh "phát" (app có thể chỉ mở trang playlist). */
    fun playUrl(ctx: Context, url: String): Boolean {
        MusicSource.youtube()
        if (!start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(Dock.YT_MUSIC))) return false
        main.postDelayed({ if (NowPlaying.track.value?.playing != true) control(ctx, "play") }, 3_000)
        return true
    }

    fun play(ctx: Context, p: QuickPreset): String? {
        val url = p.url()
        return if (url != null) { if (playUrl(ctx, url)) "Đang mở \"${p.label}\" trên YouTube Music." else null }
        else playQuery(ctx, p.target)
    }

    /** Điều khiển trình phát: qua phiên phát nhạc nếu có quyền, không thì phím media chung. */
    fun control(ctx: Context, action: String) {
        if (NowPlaying.control(action)) return
        val code = when (action) {
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        val am = ctx.getSystemService(AudioManager::class.java)
        val t = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0))
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0))
    }
}
