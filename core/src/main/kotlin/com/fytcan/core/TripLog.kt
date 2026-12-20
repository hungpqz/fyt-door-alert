package com.fytcan.core

import java.util.Locale

/**
 * Tổng kết một chuyến: từ lúc nổ máy tới lúc tắt máy.
 * [fuelL] = lít xăng đã tiêu thụ, nguồn ghi ở [fuelSource].
 */
data class TripSummary(
    val startMs: Long,
    val endMs: Long,
    val km: Double,
    /** Thời gian xe lăn bánh (≥ 1 km/h). */
    val movingMs: Long,
    /** Thời gian nổ máy đứng yên. */
    val idleMs: Long,
    val maxKmh: Double,
    val fuelL: Double?,
    val fuelSource: FuelSource,
) {
    /** Tổng thời gian từ nổ máy tới tắt máy. */
    val totalMs: Long get() = (endMs - startMs).coerceAtLeast(0)

    /** Tốc độ trung bình lúc lăn bánh (km/h), null nếu đi quá ít. */
    val avgMovingKmh: Double? get() = if (movingMs < 30_000) null else km / (movingMs / 3_600_000.0)

    /** Tốc độ trung bình cả chuyến, tính cả lúc dừng đèn đỏ / kẹt xe. */
    val avgTotalKmh: Double? get() = if (totalMs < 30_000) null else km / (totalMs / 3_600_000.0)

    /** Mức tiêu hao (L/100 km), null nếu đi dưới 1 km (số không đáng tin). */
    val litersPer100: Double? get() = if (fuelL == null || km < 1.0) null else fuelL / km * 100.0

    /** Chuyến quá ngắn (nổ máy thử, dời xe vài mét): không cần hiện bảng tổng kết. */
    val trivial: Boolean get() = km < 0.2 && totalMs < 120_000

    /** Một dòng CSV cho file lịch sử trips.csv. */
    fun csv(): String = listOf(
        startMs, endMs, String.format(Locale.ROOT, "%.3f", km), movingMs, idleMs, String.format(Locale.ROOT, "%.0f", maxKmh),
        fuelL?.let { String.format(Locale.ROOT, "%.3f", it) } ?: "", fuelSource.name,
    ).joinToString(",")

    companion object {
        const val CSV_HEADER = "start_ms,end_ms,km,moving_ms,idle_ms,max_kmh,fuel_l,fuel_source"
    }
}

/** Cách tính lượng xăng. */
enum class FuelSource {
    /** Từ lưu lượng khí nạp (OBD PID 0x10): chính xác nhất. */
    MAF,
    /** Từ mức xăng đầu/cuối chuyến × dung tích bình: thô, cần chuyến dài. */
    LEVEL,
    /** Ước từ quãng đường × mức tiêu hao đã cài: chỉ để tham khảo. */
    ESTIMATE,
    NONE,
}

/**
 * Ghi chuyến đi theo trạng thái máy: nổ máy (giữ ≥ [onDebounceMs]) là bắt đầu, tắt máy
 * (giữ ≥ [offDebounceMs]) là kết thúc và trả về [TripSummary]. Gọi [tick] mỗi giây.
 *
 * Xăng từ MAF: xăng (g/s) = MAF / 14,7 (tỉ lệ khí/xăng lý tưởng), 1 lít xăng ≈ 745 g.
 * Trạng thái lưu được ([snapshot]/[restore]) để đầu FYT ngủ sâu giữa chuyến không mất số.
 */
class TripRecorder(
    private val tankL: () -> Double = { 42.0 },
    private val litersPer100: () -> Double = { 7.0 },
    private val onDebounceMs: Long = 3_000,
    private val offDebounceMs: Long = 5_000,
) {
    /** Chuyến đang chạy (null = máy đang tắt). */
    data class Live(
        val startMs: Long,
        val lastMs: Long,
        val km: Double,
        val movingMs: Long,
        val idleMs: Long,
        val maxKmh: Double,
        /** Lít xăng cộng từ MAF và thời gian (ms) có số MAF, để bù chỗ thiếu mẫu. */
        val mafL: Double,
        val mafMs: Long,
        val startFuelPct: Double?,
        val lastFuelPct: Double?,
    )

    var live: Live? = null; private set
    private var onSince: Long? = null
    private var offSince: Long? = null

    /**
     * [engineOn]: true/false, null = chưa biết (không đổi trạng thái).
     * [speedKmh], [mafGs], [fuelPct]: số mới (null nếu không có / đã cũ).
     * Trả về tổng kết khi vừa tắt máy.
     */
    fun tick(engineOn: Boolean?, speedKmh: Double?, mafGs: Double?, fuelPct: Double?, nowMs: Long): TripSummary? {
        when (engineOn) {
            true -> { offSince = null; if (onSince == null) onSince = nowMs }
            false -> { onSince = null; if (offSince == null) offSince = nowMs }
            null -> {}
        }
        val cur = live
        if (cur == null) {
            val on = onSince
            if (engineOn == true && on != null && nowMs - on >= onDebounceMs) {
                live = Live(on, nowMs, 0.0, 0, 0, 0.0, 0.0, 0, fuelPct, fuelPct)
            }
            return null
        }
        val off = offSince
        if (engineOn == false && off != null && nowMs - off >= offDebounceMs) {
            // Kết thúc tại lúc máy bắt đầu tắt, không tính mấy giây chờ chống nháy.
            return finish(cur.copy(lastMs = maxOf(cur.lastMs, off).coerceAtMost(nowMs)))
        }
        if (engineOn == false) return null
        live = step(cur, speedKmh, mafGs, fuelPct, nowMs)
        return null
    }

    private fun step(c: Live, speedKmh: Double?, mafGs: Double?, fuelPct: Double?, nowMs: Long): Live {
        // Bỏ khoảng hở lớn (mất tín hiệu, ngủ): không cộng bừa.
        val dt = (nowMs - c.lastMs).coerceIn(0, 5_000)
        val moving = speedKmh != null && speedKmh >= 1.0
        val km = c.km + if (moving) speedKmh!! * dt / 3_600_000.0 else 0.0
        val mafL = c.mafL + if (mafGs != null && mafGs >= 0) mafGs * dt / 1000.0 / AFR / GRAMS_PER_L else 0.0
        return c.copy(
            lastMs = nowMs,
            km = km,
            movingMs = c.movingMs + if (moving) dt else 0,
            idleMs = c.idleMs + if (!moving) dt else 0,
            maxKmh = maxOf(c.maxKmh, speedKmh ?: 0.0),
            mafL = mafL,
            mafMs = c.mafMs + if (mafGs != null) dt else 0,
            startFuelPct = c.startFuelPct ?: fuelPct,
            lastFuelPct = fuelPct ?: c.lastFuelPct,
        )
    }

    private fun finish(c: Live): TripSummary {
        live = null
        onSince = null
        val engineMs = (c.movingMs + c.idleMs).coerceAtLeast(1)
        val (fuel, src) = when {
            // MAF có số ít nhất nửa thời gian nổ máy: bù phần thiếu theo tỉ lệ.
            c.mafMs * 2 >= engineMs && c.mafMs > 0 -> c.mafL * engineMs / c.mafMs to FuelSource.MAF
            c.startFuelPct != null && c.lastFuelPct != null && c.startFuelPct - c.lastFuelPct >= 2.0 ->
                (c.startFuelPct - c.lastFuelPct) / 100.0 * tankL() to FuelSource.LEVEL
            c.km > 0 && litersPer100() > 0 -> c.km * litersPer100() / 100.0 to FuelSource.ESTIMATE
            else -> null to FuelSource.NONE
        }
        return TripSummary(c.startMs, c.lastMs, c.km, c.movingMs, c.idleMs, c.maxKmh, fuel, src)
    }

    /**
     * Gọi khi app chạy lại (sau khi đầu FYT ngủ / app bị tắt) với chuyến đã lưu.
     * Nếu lần cập nhật cuối đã quá [staleMs] thì chuyến đó coi như đã kết thúc lúc ấy:
     * trả về tổng kết (để hiện "Chuyến trước"). Ngược lại chạy tiếp chuyến cũ.
     */
    fun restore(saved: Live?, nowMs: Long, staleMs: Long = 10 * 60_000L): TripSummary? {
        if (saved == null) return null
        if (nowMs - saved.lastMs > staleMs) return finish(saved)
        live = saved
        onSince = saved.startMs
        return null
    }

    companion object {
        const val AFR = 14.7
        const val GRAMS_PER_L = 745.0

        /** Lưu chuyến đang chạy: một dòng "k=v;k=v". */
        fun encode(l: Live?): String? = l?.run {
            "start=$startMs;last=$lastMs;km=$km;moving=$movingMs;idle=$idleMs;max=$maxKmh;" +
                "mafL=$mafL;mafMs=$mafMs;f0=${startFuelPct ?: ""};f1=${lastFuelPct ?: ""}"
        }

        fun decode(s: String?): Live? {
            if (s.isNullOrBlank()) return null
            val m = s.split(';').mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
            return runCatching {
                Live(
                    m.getValue("start").toLong(), m.getValue("last").toLong(), m.getValue("km").toDouble(),
                    m.getValue("moving").toLong(), m.getValue("idle").toLong(), m.getValue("max").toDouble(),
                    m.getValue("mafL").toDouble(), m.getValue("mafMs").toLong(),
                    m["f0"]?.toDoubleOrNull(), m["f1"]?.toDoubleOrNull(),
                )
            }.getOrNull()
        }

        /** "1 giờ 05 phút" / "12 phút" / "45 giây". */
        fun duration(ms: Long): String {
            val s = ms / 1000
            return when {
                s >= 3600 -> "%d giờ %02d phút".format(s / 3600, s % 3600 / 60)
                s >= 60 -> "${s / 60} phút"
                else -> "$s giây"
            }
        }
    }
}
