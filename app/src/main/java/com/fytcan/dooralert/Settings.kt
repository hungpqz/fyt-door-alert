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

    /** Đọc cảnh báo cửa bằng giọng tiếng Việt (vẫn bíp kèm). */
    var voiceAlert: Boolean
        get() = sp.getBoolean(K_VOICE, true)
        set(v) { sp.edit().putBoolean(K_VOICE, v).apply() }

    /** Ẩn DoorAlert khỏi danh sách app gần đây khi rời app, để "Xóa hết" không tắt app. */
    var hideFromRecents: Boolean
        get() = sp.getBoolean(K_HIDE_RECENTS, true)
        set(v) { sp.edit().putBoolean(K_HIDE_RECENTS, v).apply() }

    /** Nhỏ nhạc/radio Android khi đang bíp (audio focus tạm thời). */
    var duckMusic: Boolean
        get() = sp.getBoolean(K_DUCK, true)
        set(v) { sp.edit().putBoolean(K_DUCK, v).apply() }

    private val _voltStatus = MutableStateFlow(sp.getBoolean(K_VOLT_STATUS, false))
    /** Điện áp ắc quy làm biểu tượng thông báo trên thanh trạng thái. */
    val voltStatus: StateFlow<Boolean> = _voltStatus
    fun setVoltStatus(v: Boolean) { sp.edit().putBoolean(K_VOLT_STATUS, v).apply(); _voltStatus.value = v }

    private val _voltOverlay = MutableStateFlow(sp.getBoolean(K_VOLT_OVERLAY, false))
    /** Chữ điện áp nhỏ đè lên thanh trạng thái (khi biểu tượng thông báo bị FYT ẩn). */
    val voltOverlay: StateFlow<Boolean> = _voltOverlay
    fun setVoltOverlay(v: Boolean) { sp.edit().putBoolean(K_VOLT_OVERLAY, v).apply(); _voltOverlay.value = v }

    /** Vị trí chữ điện áp: 0 trái, 1 giữa, 2 phải. */
    var voltOverlayPos: Int
        get() = sp.getInt(K_VOLT_POS, 1)
        set(v) { sp.edit().putInt(K_VOLT_POS, v.coerceIn(0, 2)).apply() }

    /** Cần dịch vụ nền phụ cho phần điện áp không. */
    val wantsVoltage: Boolean get() = _voltStatus.value || _voltOverlay.value

    /** Có phần nào cần dịch vụ nền phụ (MonitorService) không (trừ phím gán, xem Autostart). */
    val wantsMonitor: Boolean get() = _panelEnabled.value || wantsVoltage || _obdAddress.value != null

    /** Bộ OBD2 (ELM327) đã chọn: địa chỉ Bluetooth, tên, bản BLE hay không. null = chưa chọn. */
    private val _obdAddress = MutableStateFlow(sp.getString(K_OBD_ADDR, null))
    val obdAddress: StateFlow<String?> = _obdAddress
    val obdName: String get() = sp.getString(K_OBD_NAME, null) ?: "ELM327"
    val obdBle: Boolean get() = sp.getBoolean(K_OBD_BLE, false)

    fun setObd(address: String?, name: String?, ble: Boolean) {
        sp.edit().putString(K_OBD_ADDR, address).putString(K_OBD_NAME, name).putBoolean(K_OBD_BLE, ble).apply()
        _obdAddress.value = address
    }

    private val _panelEnabled = MutableStateFlow(sp.getBoolean(K_PANEL, false))
    /** Bảng tín hiệu nổi (điện áp, số lùi, đèn, tốc độ, phím…) đè lên mọi app. */
    val panelEnabled: StateFlow<Boolean> = _panelEnabled

    fun setPanelEnabled(v: Boolean) {
        sp.edit().putBoolean(K_PANEL, v).apply()
        _panelEnabled.value = v
    }

    private val _airControl = MutableStateFlow(sp.getBoolean(K_AIR_CONTROL, false))
    /** Cho phép gửi lệnh điều hòa xuống hộp CAN (ngoại lệ duy nhất của luật chỉ đọc). Mặc định TẮT. */
    val airControl: StateFlow<Boolean> = _airControl
    fun setAirControl(v: Boolean) { sp.edit().putBoolean(K_AIR_CONTROL, v).apply(); _airControl.value = v }

    private val _airConfirmed = MutableStateFlow(sp.getStringSet(K_AIR_OK, emptySet())!!.toSet())
    /** Các bài thử điều hòa (AirTests id) người dùng đã xác nhận "hoạt động". Xiaozhi chỉ dùng các lệnh này. */
    val airConfirmed: StateFlow<Set<String>> = _airConfirmed
    /** Cách gửi phím điều hòa (AirSend.name) đã chạy được; Xiaozhi dùng cách này. */
    var airSend: String?
        get() = sp.getString(K_AIR_SEND, null)
        set(v) { sp.edit().putString(K_AIR_SEND, v).apply() }

    fun setAirConfirmed(id: String, ok: Boolean) {
        val n = if (ok) _airConfirmed.value + id else _airConfirmed.value - id
        sp.edit().putStringSet(K_AIR_OK, n).apply()
        _airConfirmed.value = n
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
        const val K_HIDE_RECENTS = "hide_recents"
        const val K_VOICE = "voice_alert"
        const val K_OBD_ADDR = "obd_address"
        const val K_OBD_NAME = "obd_name"
        const val K_OBD_BLE = "obd_ble"
        const val K_VOLT_STATUS = "volt_status"
        const val K_VOLT_OVERLAY = "volt_overlay"
        const val K_VOLT_POS = "volt_pos"
        const val K_DUCK = "duck_music"
        const val K_AIR_CONTROL = "air_control"
        const val K_AIR_OK = "air_confirmed"
        const val K_AIR_SEND = "air_send"
    }
}
