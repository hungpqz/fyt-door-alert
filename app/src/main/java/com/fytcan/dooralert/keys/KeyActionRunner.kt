package com.fytcan.dooralert.keys

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.widget.Toast
import com.fytcan.core.KeyAction
import com.fytcan.core.KeyBinding
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.alert.DoorAlertService
import com.fytcan.dooralert.alert.MonitorService

/**
 * Chạy chức năng đã gán cho phím xe, hoàn toàn phía Android (không gửi lệnh xuống CAN).
 * Mở app/màn chính từ nền được phép vì app có quyền hiện overlay (SYSTEM_ALERT_WINDOW).
 */
object KeyActionRunner {
    fun run(ctx: Context, b: KeyBinding) {
        Log.i("DoorAlert", "phím ${b.code} → ${b.action}")
        val am = ctx.getSystemService(AudioManager::class.java)
        runCatching {
            when (b.action) {
                KeyAction.MEDIA_PLAY_PAUSE -> mediaKey(am, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                KeyAction.MEDIA_NEXT -> mediaKey(am, KeyEvent.KEYCODE_MEDIA_NEXT)
                KeyAction.MEDIA_PREV -> mediaKey(am, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                KeyAction.VOLUME_UP -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                KeyAction.VOLUME_DOWN -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                KeyAction.VOLUME_MUTE -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI)
                KeyAction.HOME -> ctx.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                KeyAction.OPEN_APP -> {
                    val i = b.arg?.let { ctx.packageManager.getLaunchIntentForPackage(it) }
                    if (i == null) toast(ctx, "Không tìm thấy app ${b.argLabel ?: b.arg}")
                    else ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                KeyAction.VOICE_ASSIST -> ctx.startActivity(Intent(Intent.ACTION_VOICE_COMMAND).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                KeyAction.MUTE_DOOR_ALERT -> DoorAlertService.mute(ctx)
                KeyAction.XIAOZHI -> com.fytcan.dooralert.assistant.AssistantService.talk(ctx)
                KeyAction.NIGHT_MODE -> {
                    val bus = com.fytcan.dooralert.launcher.LauncherBus.night
                    bus.value = !bus.value
                    // Bật màn tối thì đưa màn HOME (DoorAlert) lên trước.
                    if (bus.value) ctx.startActivity(Intent(ctx, com.fytcan.dooralert.ui.MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
                }
                KeyAction.TOGGLE_PANEL -> {
                    val s = Graph.settings(ctx)
                    s.setPanelEnabled(!s.panelEnabled.value)
                    if (s.panelEnabled.value) MonitorService.start(ctx)
                }
            }
        }.onFailure {
            Log.e("DoorAlert", "Không chạy được ${b.action}", it)
            toast(ctx, "Phím ${b.code}: không chạy được ${b.action.labelVi}")
        }
    }

    private fun mediaKey(am: AudioManager, code: Int) {
        val t = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0))
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0))
    }

    private fun toast(ctx: Context, s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()
}
