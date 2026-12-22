package com.fytcan.core

import java.util.Locale

/**
 * Tự học mức tiêu hao xăng thật (L/100 km) từ OBD2, dùng để tính "Còn đi được" sát hơn con số cố định.
 * - Xăng đang đốt: lưu lượng xăng OBD 0x5E (L/h) nếu xe có, không thì từ lưu lượng khí MAF (0x10):
 *   g/s ÷ 14,7 (tỷ lệ khí/xăng) ÷ 745 g/L.
 * - Quãng đường: tích phân tốc độ. Nổ máy đứng yên vẫn tính xăng (đúng thực tế).
 * - Chỉ giữ khoảng [windowKm] km gần nhất (chia ô [bucketKm] km), đủ [minKm] km mới dùng.
 */
class FuelEconomy(
    private val windowKm: Double = 300.0,
    private val minKm: Double = 50.0,
    private val bucketKm: Double = 10.0,
) {
    private data class Bucket(var km: Double, var liters: Double)

    private val buckets = ArrayDeque<Bucket>()
    private var lastMs: Long? = null

    /** Nguồn xăng của mẫu gần nhất (để hiện trong Cài đặt). */
    var source: String? = null
        private set

    val km: Double get() = buckets.sumOf { it.km }
    val liters: Double get() = buckets.sumOf { it.liters }

    /** Mức tiêu hao đã học; null khi chưa đủ [minKm] km. */
    fun litersPer100(): Double? = km.takeIf { it >= minKm }?.let { liters / it * 100 }

    /** Thêm một mẫu (gọi mỗi giây). Trả true nếu có cộng thêm dữ liệu. */
    fun tick(now: Long, speedKmh: Double?, fuelRateLph: Double?, mafGs: Double?): Boolean {
        val prev = lastMs
        lastMs = now
        if (prev == null) return false
        val dt = now - prev
        if (dt <= 0 || dt > 5_000) return false   // mất số lâu (tắt máy, mất OBD): bỏ khoảng này
        val lph = fuelRateLph?.takeIf { it in 0.0..40.0 }?.also { source = "OBD 0x5E" }
            ?: mafGs?.takeIf { it in 0.0..400.0 }?.let { mafToLph(it) }?.also { source = "MAF" }
            ?: return false
        val sp = speedKmh?.takeIf { it in 0.0..250.0 } ?: return false
        val h = dt / 3_600_000.0
        val b = buckets.lastOrNull()?.takeIf { it.km < bucketKm } ?: Bucket(0.0, 0.0).also { buckets.addLast(it) }
        b.km += sp * h
        b.liters += lph * h
        while (buckets.size > 1 && km - buckets.first().km >= windowKm) buckets.removeFirst()
        return true
    }

    fun reset() { buckets.clear(); lastMs = null; source = null }

    /** Lưu: "km,lít;km,lít;…" */
    fun encode(): String = buckets.joinToString(";") { String.format(Locale.ROOT, "%.3f,%.4f", it.km, it.liters) }

    fun restore(s: String?) {
        buckets.clear()
        s?.split(';')?.forEach { p ->
            val a = p.split(',')
            val k = a.getOrNull(0)?.toDoubleOrNull()
            val l = a.getOrNull(1)?.toDoubleOrNull()
            if (k != null && l != null && k >= 0 && l >= 0) buckets.addLast(Bucket(k, l))
        }
    }

    companion object {
        /** MAF (g/s) → lít xăng mỗi giờ. */
        fun mafToLph(mafGs: Double): Double = mafGs / 14.7 / 745.0 * 3600.0

        /**
         * Mức tiêu hao dùng để tính quãng đường còn lại: số đã học × hệ số hiệu chỉnh (khớp đồng hồ xe),
         * chưa học đủ thì dùng số người dùng đặt.
         */
        fun effective(learned: Double?, calibration: Double, fallback: Double): Double =
            learned?.let { it * calibration.coerceIn(0.5, 2.0) } ?: fallback

        /** Hệ số hiệu chỉnh từ số trên đồng hồ xe; null nếu chưa học hoặc số không hợp lý. */
        fun calibrationFor(dashboard: Double, learned: Double?): Double? {
            if (learned == null || learned <= 0 || dashboard !in 2.0..30.0) return null
            return (dashboard / learned).takeIf { it in 0.5..2.0 }
        }
    }
}
