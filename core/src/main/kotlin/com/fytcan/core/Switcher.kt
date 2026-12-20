package com.fytcan.core

/** Các màn chuyển nhanh bằng một phím / một câu lệnh Xiaozhi. */
enum class SwitchTarget(val labelVi: String) {
    HOME("Màn chính"),
    MAPS("Google Maps"),
    MUSIC("YouTube Music"),
    GAUGES("Bảng đồng hồ (tốc độ, vòng tua, xăng)"),
}

/**
 * Phím "Chuyển vòng": mỗi lần bấm sang màn kế tiếp trong vòng đã chọn
 * (mặc định Màn chính → Maps → Bảng đồng hồ → Màn chính…).
 * [current] = màn đang ở (null nếu đang ở app khác ngoài vòng): khi đó về màn đầu tiên của vòng.
 */
object SwitchCycle {
    val DEFAULT = listOf(SwitchTarget.HOME, SwitchTarget.MAPS, SwitchTarget.GAUGES)

    fun next(order: List<SwitchTarget>, current: SwitchTarget?): SwitchTarget {
        val o = order.ifEmpty { DEFAULT }
        val i = o.indexOf(current)
        return if (i < 0) o.first() else o[(i + 1) % o.size]
    }

    /** Lưu theo thứ tự cố định của enum (dễ đọc lại, bỏ tên lạ). */
    fun encode(order: Collection<SwitchTarget>): String =
        SwitchTarget.entries.filter { it in order }.joinToString(",") { it.name }

    fun decode(s: String?): List<SwitchTarget> {
        if (s == null) return DEFAULT
        val l = s.split(',').mapNotNull { n -> SwitchTarget.entries.firstOrNull { it.name == n.trim() } }
        return if (l.size < 2) DEFAULT else l
    }
}
