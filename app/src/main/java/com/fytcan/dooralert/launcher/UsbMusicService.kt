package com.fytcan.dooralert.launcher

import android.app.Service
import android.content.Intent
import android.os.IBinder

/**
 * Nhận bài đang phát từ trình nhạc USB của FYT (com.syu.music), như launcher gốc (com.fyt.car.MusicService):
 * action "com.fyt.launcher.music", extras title / play_artist / play_state. Chỉ cập nhật chữ hiện trên khung nhạc.
 */
class UsbMusicService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val b = intent?.takeIf { it.action == ACTION }?.extras
        if (b != null) runCatching {
            FytSources.setUsb(b.getString("title"), b.getString("play_artist"), b.getBoolean("play_state"))
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }

    companion object { const val ACTION = "com.fyt.launcher.music" }
}
