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
import com.fytcan.core.assistant.SavedPlace
import com.fytcan.dooralert.launcher.LauncherBus
import com.fytcan.dooralert.launcher.Nav
import com.fytcan.dooralert.launcher.LauncherPrefs
import com.fytcan.dooralert.launcher.Switcher
import com.fytcan.core.SwitchTarget
import kotlinx.coroutines.launch

/**
 * Chạy chức năng đã gán cho phím xe, hoàn toàn phía Android (không gửi lệnh xuống CAN).
 * Mở app/màn chính từ nền được phép vì app có quyền hiện overlay (SYSTEM_ALERT_WINDOW).
 */

object KeyActionRunner {
    private val volScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
    fun run(ctx: Context, b: KeyBinding) {
        Log.i("DoorAlert", "phím ${b.code} → ${b.action}")
        val am = ctx.getSystemService(AudioManager::class.java)
        runCatching {
            when (b.action) {
                KeyAction.MEDIA_PLAY_PAUSE -> mediaKey(am, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                KeyAction.MEDIA_NEXT -> mediaKey(am, KeyEvent.KEYCODE_MEDIA_NEXT)
                KeyAction.MEDIA_PREV -> mediaKey(am, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                // Âm lượng thật của màn FYT (MCU), không phải STREAM_MUSIC của Android.
                KeyAction.VOLUME_UP -> volScope.launch { com.fytcan.dooralert.bridge.VolumeControl.change(ctx, 1) }
                KeyAction.VOLUME_DOWN -> volScope.launch { com.fytcan.dooralert.bridge.VolumeControl.change(ctx, -1) }
                KeyAction.VOLUME_MUTE -> volScope.launch {
                    val m = com.fytcan.dooralert.bridge.VolumeControl.muted.value == true
                    com.fytcan.dooralert.bridge.VolumeControl.mute(ctx, !m)
                }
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
                KeyAction.READ_MESSAGES -> {
                    // Đang đọc: chỉ dừng câu này. Không đọc: bật/tắt cả tính năng.
                    val p = com.fytcan.dooralert.msg.MsgPrefs.get(ctx)
                    if (com.fytcan.dooralert.msg.MsgReader.isSpeaking) com.fytcan.dooralert.msg.MsgReader.skipCurrent()
                    else {
                        val on = !p.enabled.value
                        p.setEnabled(on)
                        if (on) MonitorService.start(ctx)
                        toast(ctx, if (on) "Đã bật đọc tin nhắn" else "Đã tắt đọc tin nhắn")
                    }
                }
                KeyAction.NIGHT_MODE -> {
                    val bus = LauncherBus.night
                    bus.value = !bus.value
                    // Bật màn tối thì đưa màn HOME (DoorAlert) lên trước.
                    if (bus.value) Nav.showHome(ctx)
                }
                KeyAction.ALL_APPS -> { LauncherBus.drawer.value = true; home(ctx) }
                KeyAction.EDIT_HOME -> { LauncherBus.edit.value = true; home(ctx) }
                KeyAction.LAUNCHER_SETTINGS -> { LauncherBus.goto.value = "LauncherSettings"; Nav.showHome(ctx) }
                KeyAction.APP_SETTINGS -> { LauncherBus.goto.value = "Settings"; Nav.showHome(ctx) }
                KeyAction.MUSIC_SEARCH -> { LauncherBus.musicSearch.value = true; home(ctx) }
                KeyAction.NAV_HOME -> Nav.toPlace(ctx, SavedPlace.HOME)
                KeyAction.NAV_WORK -> Nav.toPlace(ctx, SavedPlace.WORK)
                KeyAction.FIND_GAS -> Nav.findGas(ctx)
                KeyAction.QUICK_1, KeyAction.QUICK_2, KeyAction.QUICK_3,
                KeyAction.QUICK_4, KeyAction.QUICK_5, KeyAction.QUICK_6 -> {
                    val i = b.action.ordinal - KeyAction.QUICK_1.ordinal
                    LauncherPrefs.get(ctx).quick.value.getOrNull(i)?.let { com.fytcan.dooralert.launcher.Music.play(ctx, it) }
                }
                KeyAction.SWITCH_NEXT -> Switcher.next(ctx)
                KeyAction.GO_GAUGES -> Switcher.go(ctx, SwitchTarget.GAUGES)
                KeyAction.GO_MAPS -> Switcher.go(ctx, SwitchTarget.MAPS)
                KeyAction.GO_MUSIC -> Switcher.go(ctx, SwitchTarget.MUSIC)
                KeyAction.GO_RADIO -> Switcher.go(ctx, SwitchTarget.RADIO)
                KeyAction.TOGGLE_WIFI -> toast(ctx, com.fytcan.dooralert.launcher.NetControl.setWifi(ctx, !com.fytcan.dooralert.launcher.NetControl.wifiOn(ctx)))
                KeyAction.TOGGLE_HOTSPOT -> toast(ctx, com.fytcan.dooralert.launcher.NetControl.setHotspot(ctx, !com.fytcan.dooralert.launcher.NetControl.hotspotOn(ctx)))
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

    /** Về màn chính của launcher (thoát màn tối nếu đang bật). */
    private fun home(ctx: Context) {
        LauncherBus.night.value = false
        LauncherBus.goto.value = "Home"
        Nav.showHome(ctx)
    }

    private fun mediaKey(am: AudioManager, code: Int) {
        val t = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0))
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0))
    }

    private fun toast(ctx: Context, s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()
}
