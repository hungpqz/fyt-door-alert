package com.fytcan.core

import com.fytcan.core.assistant.Vn

/**
 * Nút "Phát nhanh" trên màn chính (bản nháp 3b): bấm một lần là phát, không phải gõ khi đang lái.
 * [target] là link playlist/album YouTube Music, mã playlist (ví dụ "LM" = Bài đã thích) hoặc từ khóa tìm.
 */
data class QuickPreset(val label: String, val target: String) {
    /** Link mở trong YouTube Music, null = phát theo từ khóa (MEDIA_PLAY_FROM_SEARCH). */
    fun url(): String? = QuickPlay.url(target)
}

object QuickPlay {
    const val SIZE = 6
    /** Playlist đặc biệt của YouTube Music. */
    const val LIKED = "LM"
    const val MIX = "RDTMAK5uy_kset8DisdE7LSD4TNjEVvrKRTmG7a56sY"

    val DEFAULT = listOf(
        QuickPreset("Bài đã thích", LIKED),
        QuickPreset("Nhạc Trịnh", "nhạc Trịnh Công Sơn"),
        QuickPreset("Bolero", "nhạc bolero"),
        QuickPreset("Lofi chill", "lofi chill Việt"),
        QuickPreset("Mix của tôi", "https://music.youtube.com/playlist?list=$MIX"),
        QuickPreset("Tiếp tục nghe", "https://music.youtube.com/"),
    )

    private val LIST_ID = Regex("^(LM|RD[\\w-]+|PL[\\w-]+|OLAK5uy_[\\w-]+|VL[\\w-]+)$")

    fun url(target: String): String? {
        val t = target.trim()
        if (t.startsWith("http://") || t.startsWith("https://")) return t
        if (LIST_ID.matches(t)) return "https://music.youtube.com/playlist?list=" + t.removePrefix("VL")
        return null
    }

    /** Lưu: mỗi nút một dòng "tên\tđích". */
    fun encode(list: List<QuickPreset>): String =
        list.joinToString("\n") { it.label.replace('\t', ' ').replace('\n', ' ') + "\t" + it.target.replace('\t', ' ').replace('\n', ' ') }

    fun decode(s: String?): List<QuickPreset> {
        if (s.isNullOrBlank()) return DEFAULT
        val out = s.split('\n').mapNotNull { line ->
            val p = line.split('\t')
            if (p.size < 2 || p[0].isBlank()) null else QuickPreset(p[0].trim(), p[1].trim())
        }
        return (out + DEFAULT.drop(out.size)).take(SIZE)
    }

    /** Tìm nút theo câu nói ("bật Nhạc Trịnh", "mở playlist bolero"). Null nếu không nút nào khớp. */
    fun match(spoken: String, list: List<QuickPreset>): QuickPreset? {
        val q = Vn.fold(spoken)
        if (q.isBlank()) return null
        list.firstOrNull { Vn.fold(it.label) == q }?.let { return it }
        // Câu nói chứa trọn tên nút: lấy nút có tên dài nhất (tránh "Mix" ăn "Mix của tôi").
        list.filter { Vn.fold(it.label).isNotBlank() && Vn.fold(it.label) in q }
            .maxByOrNull { it.label.length }?.let { return it }
        // Tên nút chứa trọn câu nói (người dùng nói tắt, ít nhất 3 ký tự).
        if (q.length >= 3) list.firstOrNull { q in Vn.fold(it.label) }?.let { return it }
        return null
    }
}

/**
 * Thẻ "Chuyến đi": cộng quãng đường từ tốc độ, đếm thời gian chạy. Đứng yên quá [resetGapMs]
 * (mặc định 30 phút, ví dụ tắt máy về nhà) thì lần chạy sau tính chuyến mới.
 */
class TripMeter(private val resetGapMs: Long = 30 * 60_000L) {
    var distanceKm = 0.0; private set
    var drivingMs = 0L; private set
    var startMs = 0L; private set
    private var lastMs = 0L
    private var lastMoveMs = 0L

    fun update(speedKmh: Double?, nowMs: Long) {
        val moving = speedKmh != null && speedKmh >= 1.0
        if (moving && lastMoveMs > 0 && nowMs - lastMoveMs > resetGapMs) reset(nowMs)
        if (moving && startMs == 0L) startMs = nowMs
        if (lastMs > 0 && moving) {
            // Bỏ khoảng hở lớn (mất tín hiệu): không cộng bừa quãng đường.
            val dt = (nowMs - lastMs).coerceIn(0, 5_000)
            distanceKm += speedKmh!! * dt / 3_600_000.0
            drivingMs += dt
        }
        if (moving) lastMoveMs = nowMs
        lastMs = nowMs
    }

    /** Tốc độ trung bình lúc chạy (km/h), null nếu chưa chạy. */
    fun averageKmh(): Double? = if (drivingMs < 30_000) null else distanceKm / (drivingMs / 3_600_000.0)

    fun reset(nowMs: Long) { distanceKm = 0.0; drivingMs = 0; startMs = 0; lastMoveMs = 0; lastMs = nowMs }

    companion object {
        /** Số km còn đi được ước lượng: % xăng × dung tích bình / mức tiêu hao. */
        fun rangeKm(fuelPct: Double, tankL: Double, litersPer100: Double): Double? {
            if (tankL <= 0 || litersPer100 <= 0) return null
            return fuelPct.coerceIn(0.0, 100.0) / 100.0 * tankL / litersPer100 * 100.0
        }
    }
}
