package com.fytcan.core

/**
 * Gộp số liệu OBD2 (ELM327) và CAN (hộp Raise) thành một bảng cho màn dashboard.
 * OBD được ưu tiên vì chính xác hơn (tốc độ, vòng tua); CAN dùng khi OBD không có.
 * Số OBD cũ hơn [staleMs] coi như không có (mất kết nối, tắt máy).
 */
data class DashData(
    val speed: Double?,
    val speedSource: String?,
    val rpm: Double?,
    val coolant: Double?,
    val outside: Double?,
    val intake: Double?,
    val fuel: Double?,
    val load: Double?,
    val voltage: Double?,
    val engineOn: Boolean?,
    val reverse: Boolean,
    val openDoors: Set<Door>,
)

object Dashboard {
    const val STALE_MS = 5_000L
    const val SPEED_MAX = 220.0
    const val RPM_MAX = 7_000.0
    const val RPM_RED = 6_000.0

    /** [obd]: pid → (giá trị, thời điểm ms). */
    fun build(
        obd: Map<Int, Pair<Double, Long>>,
        canSpeed: Double?,
        canVoltage: Double?,
        reverse: Boolean?,
        openDoors: Set<Door>,
        nowMs: Long,
        staleMs: Long = STALE_MS,
    ): DashData {
        fun o(pid: Int) = obd[pid]?.takeIf { nowMs - it.second <= staleMs }?.first
        val obdSpeed = o(ObdPids.SPEED.pid)
        val rpm = o(ObdPids.RPM.pid)
        val volt = canVoltage ?: o(ObdPids.MODULE_VOLT.pid)
        val engineOn = when {
            rpm != null -> rpm > 300
            volt != null -> volt >= Defaults.ENGINE_ON_VOLTS
            else -> null
        }
        return DashData(
            speed = obdSpeed ?: canSpeed,
            speedSource = when { obdSpeed != null -> "OBD"; canSpeed != null -> "CAN"; else -> null },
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
