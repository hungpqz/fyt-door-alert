package com.fytcan.dooralert.launcher

import android.content.Context
import com.fytcan.core.Dock
import com.fytcan.core.DockSlot
import com.fytcan.core.QuickPlay
import com.fytcan.core.QuickPreset
import com.fytcan.core.SwitchCycle
import com.fytcan.core.SwitchTarget
import com.fytcan.core.WidgetGrid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Cài đặt màn HOME: ô dock, lưới widget, màn tối, cảnh báo xăng (SharedPreferences "launcher"). */
class LauncherPrefs private constructor(ctx: Context) {
    private val sp = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    private val _dock = MutableStateFlow(Dock.decode(sp.getString(K_DOCK, null)))
    val dock: StateFlow<List<DockSlot>> = _dock
    fun setDockSlot(i: Int, slot: DockSlot) {
        val n = _dock.value.toMutableList().also { it[i] = slot }
        sp.edit().putString(K_DOCK, Dock.encode(n)).apply()
        _dock.value = n
    }
    fun resetDock() { sp.edit().remove(K_DOCK).apply(); _dock.value = Dock.DEFAULT }

    /** Chuỗi lưới widget (WidgetGrid.encode). */
    private val _grid = MutableStateFlow(migrateGrid(sp.getString(K_GRID, null)))

    /** Người đã có lưới từ bản trước: thêm một lần ô Google Maps vào chỗ trống bên phải (nếu còn trống). */
    private fun migrateGrid(saved: String?): String? {
        if (sp.getBoolean(K_MAPS_V1, false)) return saved
        var out = saved
        if (saved != null) {
            val g = WidgetGrid.decode(saved)
            if (g.addIfFree(WidgetGrid.MAPS_HINT)) out = g.encode()
        }
        sp.edit().putString(K_GRID, out).putBoolean(K_MAPS_V1, true).apply()
        return out
    }
    val gridText: StateFlow<String?> = _grid
    fun grid(): WidgetGrid = WidgetGrid.decode(_grid.value)
    fun saveGrid(g: WidgetGrid) { val s = g.encode(); sp.edit().putString(K_GRID, s).apply(); _grid.value = s }

    /**
     * Bố cục 2 (bản nháp 2 đã duyệt): hai vùng cố định, mỗi vùng giữ một widget.
     * "map" = Google Maps (Giao thông lân cận), "music" = YouTube Music (Đã phát gần đây). -1 = chưa đặt.
     */
    private val _zones = MutableStateFlow(mapOf(ZONE_MAP to sp.getInt(K_ZONE + ZONE_MAP, -1), ZONE_MUSIC to sp.getInt(K_ZONE + ZONE_MUSIC, -1)))
    val zones: StateFlow<Map<String, Int>> = _zones
    fun setZone(zone: String, id: Int) { sp.edit().putInt(K_ZONE + zone, id).apply(); _zones.value = _zones.value + (zone to id) }
    /** Đã chuyển widget của lưới cũ sang vùng chưa (làm một lần). */
    var zonesMigrated: Boolean
        get() = sp.getBoolean(K_ZONES_V2, false)
        set(v) { sp.edit().putBoolean(K_ZONES_V2, v).apply() }

    /** 6 nút Phát nhanh (QuickPlay.encode). */
    private val _quick = MutableStateFlow(QuickPlay.decode(sp.getString(K_QUICK, null)))
    val quick: StateFlow<List<QuickPreset>> = _quick
    fun setQuick(i: Int, p: QuickPreset) {
        val n = _quick.value.toMutableList().also { it[i] = p }
        sp.edit().putString(K_QUICK, QuickPlay.encode(n)).apply(); _quick.value = n
    }
    fun resetQuick() { sp.edit().remove(K_QUICK).apply(); _quick.value = QuickPlay.DEFAULT }

    /** Ước lượng km còn đi được: dung tích bình (Fiesta 2014: 42 L) và mức tiêu hao L/100 km. */
    var tankLiters: Float
        get() = sp.getFloat(K_TANK, 42f)
        set(v) { sp.edit().putFloat(K_TANK, v.coerceIn(10f, 120f)).apply() }
    var litersPer100: Float
        get() = sp.getFloat(K_L100, 6.5f)
        set(v) { sp.edit().putFloat(K_L100, v.coerceIn(2f, 30f)).apply() }

    /** Số phút không chạm thì tự vào màn tối (0 = tắt). */
    private val _nightAuto = MutableStateFlow(sp.getInt(K_NIGHT_AUTO, 0))
    val nightAuto: StateFlow<Int> = _nightAuto
    fun setNightAuto(min: Int) { sp.edit().putInt(K_NIGHT_AUTO, min).apply(); _nightAuto.value = min }

    /** Độ sáng màn tối (phần trăm 1–50). */
    var nightBrightness: Int
        get() = sp.getInt(K_NIGHT_BRIGHT, 5)
        set(v) { sp.edit().putInt(K_NIGHT_BRIGHT, v.coerceIn(1, 50)).apply() }

    /** Đọc cảnh báo xăng dưới 10 % bằng giọng nói. */
    private val _fuelVoice = MutableStateFlow(sp.getBoolean(K_FUEL_VOICE, true))
    val fuelVoice: StateFlow<Boolean> = _fuelVoice
    fun setFuelVoice(v: Boolean) { sp.edit().putBoolean(K_FUEL_VOICE, v).apply(); _fuelVoice.value = v }

    /** Vòng của phím / lệnh "Chuyển vòng". */
    private val _switchOrder = MutableStateFlow(
        SwitchCycle.upgrade(SwitchCycle.decode(sp.getString(K_SWITCH, null)), sp.getInt(K_SWITCH_V, 1)).also {
            // Vòng đã lưu từ bản cũ: tự thêm màn mới (Radio) một lần.
            if (sp.getInt(K_SWITCH_V, 1) < SwitchCycle.VERSION) {
                sp.edit().putString(K_SWITCH, SwitchCycle.encode(it)).putInt(K_SWITCH_V, SwitchCycle.VERSION).apply()
            }
        },
    )
    val switchOrder: StateFlow<List<SwitchTarget>> = _switchOrder
    fun setSwitchOrder(l: Collection<SwitchTarget>) {
        val v = SwitchCycle.decode(SwitchCycle.encode(l))
        sp.edit().putString(K_SWITCH, SwitchCycle.encode(v)).apply(); _switchOrder.value = v
    }

    /**
     * Khung giữa màn chính: [PANEL_NOW_PLAYING] = khung Đang phát của DoorAlert, hoặc tên gói app chạy thật
     * trong khung (ngăn PiP ghim, chỉ bản hệ thống). Mặc định: YouTube Music ở bản hệ thống.
     */
    private val _panelApp = MutableStateFlow(
        sp.getString(K_PANEL_APP, null) ?: if (SystemMode.isSystem) PinnedPip.YT_MUSIC else PANEL_NOW_PLAYING,
    )
    val panelApp: StateFlow<String> = _panelApp
    fun setPanelApp(v: String) { sp.edit().putString(K_PANEL_APP, v).apply(); _panelApp.value = v }

    /**
     * Bố cục màn chính (mặc định Gọn từ 0.22): [LAYOUT_CLASSIC] = có hàng dock dưới cùng (như cũ);
     * [LAYOUT_COMPACT] = bỏ hàng dock để khung giữa (YouTube Music) cao hơn, trợ lý và app nhanh ở cột phải.
     */
    private val _layout = MutableStateFlow(sp.getString(K_LAYOUT, null) ?: LAYOUT_COMPACT)
    val layout: StateFlow<String> = _layout
    fun setLayout(v: String) { sp.edit().putString(K_LAYOUT, v).apply(); _layout.value = v }

    /** Tắt máy thì hiện bảng tổng kết chuyến đi ~10 s trên màn chính. */
    private val _tripSummary = MutableStateFlow(sp.getBoolean(K_TRIP_SUMMARY, true))
    val tripSummary: StateFlow<Boolean> = _tripSummary
    fun setTripSummary(v: Boolean) { sp.edit().putBoolean(K_TRIP_SUMMARY, v).apply(); _tripSummary.value = v }

    /** Bản hệ thống: giữ thanh trạng thái FYT luôn hiện khi màn chính hiện (app trong khung xem toàn màn hình). */
    private val _keepBars = MutableStateFlow(sp.getBoolean(K_KEEP_BARS, true))
    val keepBars: StateFlow<Boolean> = _keepBars
    fun setKeepBars(v: Boolean) { sp.edit().putBoolean(K_KEEP_BARS, v).apply(); _keepBars.value = v }

    /** Điện thoại phát nhạc Bluetooth thì tự chuyển nguồn màn FYT sang nhạc BT (khỏi mở app Bluetooth). */
    private val _autoBtMusic = MutableStateFlow(sp.getBoolean("auto_bt_music", true))
    val autoBtMusic: StateFlow<Boolean> = _autoBtMusic
    fun setAutoBtMusic(v: Boolean) { sp.edit().putBoolean("auto_bt_music", v).apply(); _autoBtMusic.value = v }

    companion object {
        private const val K_KEEP_BARS = "keep_system_bars"
        private const val K_DOCK = "dock"
        private const val K_GRID = "grid"
        private const val K_MAPS_V1 = "grid_maps_v1"
        private const val K_QUICK = "quick_play"
        private const val K_TANK = "tank_l"
        private const val K_L100 = "l_per_100"
        private const val K_ZONE = "zone_"
        private const val K_ZONES_V2 = "zones_v2"
        const val ZONE_MAP = "map"
        const val ZONE_MUSIC = "music"
        private const val K_NIGHT_AUTO = "night_auto_min"
        private const val K_NIGHT_BRIGHT = "night_brightness"
        private const val K_FUEL_VOICE = "fuel_voice"
        private const val K_TRIP_SUMMARY = "trip_summary"
        private const val K_SWITCH = "switch_order"
        private const val K_SWITCH_V = "switch_order_v"
        private const val K_PANEL_APP = "panel_app"
        private const val K_LAYOUT = "layout"
        const val LAYOUT_CLASSIC = "classic"
        const val LAYOUT_COMPACT = "compact"
        const val PANEL_NOW_PLAYING = "now_playing"
        /** Khung giữa hiện bảng đồng hồ của DoorAlert (tốc độ, vòng tua, xăng…). */
        const val PANEL_GAUGES = "gauges"
        /** Khung Radio: kênh đang nghe + chọn kênh. Dùng được cả bản thường (không cần ngăn ghim). */
        const val PANEL_RADIO = "radio"

        @Volatile private var inst: LauncherPrefs? = null
        fun get(ctx: Context): LauncherPrefs = inst ?: synchronized(this) {
            inst ?: LauncherPrefs(ctx.applicationContext).also { inst = it }
        }
    }
}
