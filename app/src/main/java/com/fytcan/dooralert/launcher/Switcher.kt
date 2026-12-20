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

    fun go(ctx: Context, t: SwitchTarget) {
        Log.i("DoorAlert", "Chuyển sang $t")
        current = t
        lastGoUptime = SystemClock.uptimeMillis()
        when (t) {
            SwitchTarget.HOME -> { LauncherBus.night.value = false; LauncherBus.goto.value = "Home"; Nav.showHome(ctx) }
            SwitchTarget.GAUGES -> { LauncherBus.night.value = false; LauncherBus.goto.value = "Dashboard"; Nav.showHome(ctx) }
            SwitchTarget.MAPS -> Apps.launch(ctx, Dock.MAPS)
            SwitchTarget.MUSIC -> Apps.launch(ctx, Dock.YT_MUSIC)
        }
    }

    /** Sang màn kế tiếp trong vòng đã chọn ở Cài đặt launcher. */
    fun next(ctx: Context): SwitchTarget {
        val t = SwitchCycle.next(LauncherPrefs.get(ctx).switchOrder.value, current)
        go(ctx, t)
        return t
    }

    /** MainActivity báo màn của DoorAlert đang hiện (Home / Dashboard), null = màn khác của app. */
    fun onAppScreen(t: SwitchTarget?) { current = t }

    /** DoorAlert bị che bởi app khác: không còn biết đang ở đâu (trừ khi vừa tự chuyển sang Maps / nhạc). */
    fun onAppHidden() {
        if (SystemClock.uptimeMillis() - lastGoUptime < 3_000) return
        if (current == SwitchTarget.HOME || current == SwitchTarget.GAUGES) current = null
    }
}
