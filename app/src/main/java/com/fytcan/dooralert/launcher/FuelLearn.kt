package com.fytcan.dooralert.launcher

import android.content.Context
import com.fytcan.core.FuelEconomy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Học mức tiêu hao thật từ OBD (core FuelEconomy) để tính "Còn đi được".
 * TripMonitor gọi [tick] mỗi giây; lưu lại mỗi 30 s nên tắt máy không mất.
 */
object FuelLearn {
    data class State(val km: Double, val learned: Double?, val source: String?, val calibration: Double)

    private const val PREFS = "fuel_learn"
    private const val K_DATA = "data"
    private const val K_CAL = "cal"

    private var eco: FuelEconomy? = null
    private var lastSave = 0L
    private val _state = MutableStateFlow(State(0.0, null, null, 1.0))
    val state: StateFlow<State> = _state

    private fun sp(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun get(c: Context): FuelEconomy = eco ?: FuelEconomy().also {
        it.restore(sp(c).getString(K_DATA, null))
        eco = it
        publish(c)
    }

    private fun publish(c: Context) {
        val e = eco ?: return
        _state.value = State(e.km, e.litersPer100(), e.source, sp(c).getFloat(K_CAL, 1f).toDouble())
    }

    fun tick(c: Context, now: Long, speedKmh: Double?, fuelRateLph: Double?, mafGs: Double?) {
        val e = get(c)
        if (!e.tick(now, speedKmh, fuelRateLph, mafGs)) return
        if (now - lastSave > 30_000) {
            lastSave = now
            sp(c).edit().putString(K_DATA, e.encode()).apply()
            publish(c)
        }
    }

    /** Mức tiêu hao dùng cho "Còn đi được": đã học × hiệu chỉnh, chưa đủ thì số người dùng đặt. */
    fun effective(c: Context): Double {
        get(c)
        val s = _state.value
        return FuelEconomy.effective(s.learned, s.calibration, LauncherPrefs.get(c).litersPer100.toDouble())
    }

    /** Khớp với số trên đồng hồ xe: trả false nếu chưa học đủ hoặc số không hợp lý. */
    fun calibrate(c: Context, dashboard: Double): Boolean {
        get(c)
        val cal = FuelEconomy.calibrationFor(dashboard, _state.value.learned) ?: return false
        sp(c).edit().putFloat(K_CAL, cal.toFloat()).apply()
        publish(c)
        return true
    }

    fun resetCalibration(c: Context) { sp(c).edit().remove(K_CAL).apply(); publish(c) }

    /** Học lại từ đầu (vd. đổi xe, đổi thói quen lái). */
    fun reset(c: Context) {
        get(c).reset()
        sp(c).edit().remove(K_DATA).apply()
        publish(c)
    }
}
