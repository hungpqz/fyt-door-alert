package com.fytcan.core

/** Một số trên dashboard. stale = số cũ (đã lâu không cập nhật hoặc mất kết nối): vẫn hiện, đổi màu vàng. */
data class DashValue(val value: Double, val stale: Boolean = false)

/** Khung điều hòa thô từ hộp Raise (0x21, đoán theo giao thức Raise), chưa giải mã. */
data class AirFrame(val data: IntArray, val ageMs: Long) {
    override fun equals(other: Any?) = other is AirFrame && ageMs == other.ageMs && data.contentEquals(other.data)
    override fun hashCode() = 31 * data.contentHashCode() + ageMs.hashCode()
}

/**
 * Gộp số liệu OBD2 (ELM327) và CAN (hộp Raise) thành một bảng cho màn dashboard.
 * - OBD mới được ưu tiên (chính xác hơn); CAN dùng khi OBD không có hoặc đã cũ.
 * - Số không cập nhật nữa vẫn giữ giá trị cuối và đánh dấu stale (UI tô vàng), để màn hình luôn có dữ liệu.
 * - Chỉ bỏ số OBD khi bộ OBD mất kết nối quá [holdMs] (tắt máy, rút ELM).
 */
data class DashData(
    val speed: DashValue?,
    val speedSource: String?,
    val rpm: DashValue?,
    val coolant: DashValue?,
    val outside: DashValue?,
    val intake: DashValue?,
    val fuel: DashValue?,
    val load: DashValue?,
    val voltage: DashValue?,
    val engineOn: Boolean?,
    val reverse: Boolean,
    val openDoors: Set<Door>,
    val air: AirFrame? = null,
    /** Có kết nối hộp CAN: không có thì trạng thái cửa là "chưa biết", không phải "đã đóng". */
    val doorsKnown: Boolean = true,
)

object Dashboard {
    /** PID đọc nhanh (mỗi vòng) coi là cũ sau 3 s; PID đọc chậm (lần lượt) sau 30 s. */
    const val FAST_FRESH_MS = 3_000L
    const val SLOW_FRESH_MS = 30_000L
    const val HOLD_MS = 60_000L
    const val SPEED_MAX = 220.0
    const val RPM_MAX = 7_000.0
    const val RPM_RED = 6_000.0

    fun freshMs(pid: Int) = if (pid in ObdPids.FAST) FAST_FRESH_MS else SLOW_FRESH_MS

    /** [obd]: pid → (giá trị, thời điểm ms). */
    fun build(
        obd: Map<Int, Pair<Double, Long>>,
        obdConnected: Boolean,
        canConnected: Boolean,
        canSpeed: Double?,
        canVoltage: Double?,
        reverse: Boolean?,
        openDoors: Set<Door>,
        nowMs: Long,
        air: AirFrame? = null,
        holdMs: Long = HOLD_MS,
        /** Tốc độ GPS (km/h, thời điểm ms): dùng khi không có OBD mới. */
        gpsSpeed: Pair<Double, Long>? = null,
    ): DashData {
        fun o(pid: Int): DashValue? {
            val (v, t) = obd[pid] ?: return null
            val age = nowMs - t
            if (!obdConnected && age > holdMs) return null
            return DashValue(v, stale = !obdConnected || age > freshMs(pid))
        }
        fun c(v: Double?) = v?.let { DashValue(it, stale = !canConnected) }
        val obdSpeed = o(ObdPids.SPEED.pid)
        val can = c(canSpeed)
        val gps = gpsSpeed?.let { (v, t) ->
            val age = nowMs - t
            if (age > holdMs) null else DashValue(v, stale = age > FAST_FRESH_MS)
        }
        // Thứ tự: OBD mới > GPS mới > CAN > OBD cũ > GPS cũ.
        val (speed, src) = when {
            obdSpeed != null && !obdSpeed.stale -> obdSpeed to "OBD"
            gps != null && !gps.stale -> gps to "GPS"
            can != null -> can to "CAN"
            obdSpeed != null -> obdSpeed to "OBD"
            gps != null -> gps to "GPS"
            else -> null to null
        }
        val rpm = o(ObdPids.RPM.pid)
        val volt = c(canVoltage) ?: o(ObdPids.MODULE_VOLT.pid)
        val engineOn = when {
            rpm != null && !rpm.stale -> rpm.value > 300
            volt != null -> volt.value >= Defaults.ENGINE_ON_VOLTS
            else -> null
        }
        return DashData(
            speed = speed,
            speedSource = src,
            rpm = rpm,
            coolant = o(ObdPids.COOLANT.pid),
            outside = o(ObdPids.AMBIENT.pid),
            intake = o(ObdPids.INTAKE_TEMP.pid),
            fuel = o(ObdPids.FUEL_LEVEL.pid),
            load = o(ObdPids.LOAD.pid),
            voltage = volt,
            engineOn = engineOn,
            reverse = reverse == true,
            openDoors = openDoors,
            air = air,
            doorsKnown = canConnected,
        )
    }

    /** Vị trí kim 0..1 trên mặt đồng hồ (kẹp trong khoảng). */
    fun fraction(v: Double?, max: Double): Float =
        if (v == null || max <= 0) 0f else (v / max).coerceIn(0.0, 1.0).toFloat()

    /** Màu mức điện áp: 0 thấp (< 12,0 V tắt máy), 1 bình thường, 2 cao (> 14,8 V). */
    fun voltLevel(v: Double): Int = when {
        v > 14.8 -> 2
        v < 12.0 -> 0
        else -> 1
    }

    /** Màu nước làm mát: 0 lạnh (< 60 °C), 1 bình thường, 2 nóng (≥ 105 °C). */
    fun coolantLevel(c: Double): Int = when {
        c >= 105 -> 2
        c < 60 -> 0
        else -> 1
    }
}
