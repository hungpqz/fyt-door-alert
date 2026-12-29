package com.fytcan.dooralert.launcher

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.fytcan.core.Dock
import com.fytcan.core.SwitchCycle
import com.fytcan.core.SwitchTarget

/**
 * Chuyển nhanh giữa màn chính, Google Maps, YouTube Music và bảng đồng hồ bằng một phím xe
 * hoặc một câu lệnh Xiaozhi. [current] = màn đang ở, để phím "Chuyển vòng" biết màn kế tiếp.
 */
object Switcher {
    @Volatile var current: SwitchTarget? = SwitchTarget.HOME; private set
    private var lastGoUptime = 0L

    /** Bản hệ thống đang dùng khung giữa cho app / đồng hồ: chuyển đổi nội dung KHUNG thay vì mở toàn màn hình. */
    fun panelMode(ctx: Context): Boolean =
        PinnedPip.available && LauncherPrefs.get(ctx).panelApp.value != LauncherPrefs.PANEL_NOW_PLAYING

    private fun panelValue(t: SwitchTarget): String? = when (t) {
        SwitchTarget.MAPS -> PinnedPip.MAPS
        SwitchTarget.MUSIC -> PinnedPip.YT_MUSIC
        SwitchTarget.GAUGES -> LauncherPrefs.PANEL_GAUGES
        SwitchTarget.RADIO -> LauncherPrefs.PANEL_RADIO
        SwitchTarget.HOME -> null
    }

    private fun targetOf(v: String): SwitchTarget? = when (v) {
        PinnedPip.MAPS -> SwitchTarget.MAPS
        PinnedPip.YT_MUSIC -> SwitchTarget.MUSIC
        LauncherPrefs.PANEL_GAUGES -> SwitchTarget.GAUGES
        LauncherPrefs.PANEL_RADIO -> SwitchTarget.RADIO
        else -> null
    }

    /** Màn đang hiện trong khung giữa (null nếu khung đang là khung Đang phát). */
    fun panelTarget(ctx: Context): SwitchTarget? = targetOf(LauncherPrefs.get(ctx).panelApp.value)

    fun go(ctx: Context, t: SwitchTarget) {
        Log.i("DoorAlert", "Chuyển sang $t")
        if (panelMode(ctx) && t != SwitchTarget.HOME) {
            // Đổi nội dung khung giữa rồi về màn chính.
            panelValue(t)?.let { LauncherPrefs.get(ctx).setPanelApp(it) }
            if (t == SwitchTarget.MUSIC) MusicSource.youtube()
            go(ctx, SwitchTarget.HOME)
            return
        }
        current = t
        lastGoUptime = SystemClock.uptimeMillis()
        val prefs = LauncherPrefs.get(ctx)
        when (t) {
            SwitchTarget.HOME -> {
                // Bản thường: khung Radio chỉ là màn tạm trong vòng; về màn chính thì khung lại là Đang phát.
                if (!PinnedPip.available && prefs.panelApp.value == LauncherPrefs.PANEL_RADIO) {
                    prefs.setPanelApp(LauncherPrefs.PANEL_NOW_PLAYING)
                }
                LauncherBus.night.value = false; LauncherBus.goto.value = "Home"; Nav.showHome(ctx)
            }
            SwitchTarget.RADIO -> {
                prefs.setPanelApp(LauncherPrefs.PANEL_RADIO)
                LauncherBus.night.value = false; LauncherBus.goto.value = "Home"; Nav.showHome(ctx)
            }
            SwitchTarget.GAUGES -> { LauncherBus.night.value = false; LauncherBus.goto.value = "Dashboard"; Nav.showHome(ctx) }
            SwitchTarget.MAPS -> Apps.launch(ctx, Dock.MAPS)
            SwitchTarget.MUSIC -> { MusicSource.youtube(); Apps.launch(ctx, Dock.YT_MUSIC) }
        }
    }

    /** Sang màn kế tiếp trong vòng đã chọn ở Cài đặt launcher. */
    fun next(ctx: Context): SwitchTarget {
        if (panelMode(ctx)) {
            // Đang ở app khác: lần bấm đầu về màn chính (khung giữ nguyên). Đang ở màn chính: xoay khung.
            if (current != SwitchTarget.HOME) { go(ctx, SwitchTarget.HOME); return panelTarget(ctx) ?: SwitchTarget.HOME }
            val order = SwitchCycle.panelOrder(LauncherPrefs.get(ctx).switchOrder.value)
            val t = SwitchCycle.next(order, panelTarget(ctx))
            go(ctx, t)
            return t
        }
        val t = SwitchCycle.next(LauncherPrefs.get(ctx).switchOrder.value, current)
        go(ctx, t)
        return t
    }

    /** MainActivity báo màn của DoorAlert đang hiện (Home / Dashboard), null = màn khác của app. */
    fun onAppScreen(t: SwitchTarget?) { current = t }

    /** Màn chính đang là gì trong vòng (bản thường: khung Radio đang mở thì tính là Radio). */
    fun homeTarget(ctx: Context): SwitchTarget =
        if (!PinnedPip.available && LauncherPrefs.get(ctx).panelApp.value == LauncherPrefs.PANEL_RADIO) SwitchTarget.RADIO
        else SwitchTarget.HOME

    /** DoorAlert bị che bởi app khác: không còn biết đang ở đâu (trừ khi vừa tự chuyển sang Maps / nhạc). */
    fun onAppHidden() {
        if (SystemClock.uptimeMillis() - lastGoUptime < 3_000) return
        if (current == SwitchTarget.HOME || current == SwitchTarget.GAUGES) current = null
    }
}
