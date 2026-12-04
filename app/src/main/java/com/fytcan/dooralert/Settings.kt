package com.fytcan.dooralert

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Cài đặt nhỏ của app (SharedPreferences). */
class Settings(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _alertEnabled = MutableStateFlow(sp.getBoolean(K_ALERT, true))
    val alertEnabled: StateFlow<Boolean> = _alertEnabled

    /** true = phát lại log CSV thay vì kết nối com.syu.ms (emulator, sửa lỗi ở nhà). */
    var useFake: Boolean
        get() = sp.getBoolean(K_FAKE, false)
        set(v) { sp.edit().putBoolean(K_FAKE, v).apply() }

    /** Âm lượng bíp 0–100. */
    var beepVolume: Int
        get() = sp.getInt(K_VOL, 100)
        set(v) { sp.edit().putInt(K_VOL, v.coerceIn(0, 100)).apply() }

    /** Luồng âm thanh của tiếng bíp (mặc định Nhạc: núm âm lượng FYT điều khiển luồng này). */
    var beepStream: com.fytcan.dooralert.alert.BeepStream
        get() = com.fytcan.dooralert.alert.BeepStream.parse(sp.getString(K_STREAM, null))
        set(v) { sp.edit().putString(K_STREAM, v.name).apply() }

    /** Nhỏ nhạc/radio Android khi đang bíp (audio focus tạm thời). */
    var duckMusic: Boolean
        get() = sp.getBoolean(K_DUCK, true)
        set(v) { sp.edit().putBoolean(K_DUCK, v).apply() }

    private val _panelEnabled = MutableStateFlow(sp.getBoolean(K_PANEL, false))
    /** Bảng tín hiệu nổi (điện áp, số lùi, đèn, tốc độ, phím…) đè lên mọi app. */
    val panelEnabled: StateFlow<Boolean> = _panelEnabled

    fun setPanelEnabled(v: Boolean) {
        sp.edit().putBoolean(K_PANEL, v).apply()
        _panelEnabled.value = v
    }

    fun setAlertEnabled(v: Boolean) {
        sp.edit().putBoolean(K_ALERT, v).apply()
        _alertEnabled.value = v
    }

    private companion object {
        const val K_ALERT = "alert_enabled"
        const val K_FAKE = "use_fake"
        const val K_VOL = "beep_volume"
        const val K_PANEL = "signal_panel"
        const val K_STREAM = "beep_stream"
        const val K_DUCK = "duck_music"
    }
}
