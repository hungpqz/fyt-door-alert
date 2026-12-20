package com.fytcan.core

/** Các màn chuyển nhanh bằng một phím / một câu lệnh Xiaozhi. */
enum class SwitchTarget(val labelVi: String) {
    HOME("Màn chính"),
    MAPS("Google Maps"),
    MUSIC("YouTube Music"),
    RADIO("Radio (kênh đang nghe, chọn kênh)"),
    GAUGES("Bảng đồng hồ (tốc độ, vòng tua, xăng)"),
}

/**
 * Phím "Chuyển vòng": mỗi lần bấm sang màn kế tiếp trong vòng đã chọn
 * (mặc định Màn chính → Maps → Bảng đồng hồ → Màn chính…).
 * [current] = màn đang ở (null nếu đang ở app khác ngoài vòng): khi đó về màn đầu tiên của vòng.
 */
object SwitchCycle {
    val DEFAULT = listOf(SwitchTarget.HOME, SwitchTarget.MAPS, SwitchTarget.MUSIC, SwitchTarget.RADIO, SwitchTarget.GAUGES)

    /** Phiên bản danh sách màn: tăng khi thêm màn mới, để vòng đã lưu của người dùng tự có màn mới. */
    const val VERSION = 2

    /** Vòng lưu từ phiên bản [from] cũ hơn: thêm các màn ra đời sau đó (v2: Radio). */
    fun upgrade(order: List<SwitchTarget>, from: Int): List<SwitchTarget> {
        if (from >= VERSION || SwitchTarget.RADIO in order) return order
        return decode(encode(order + SwitchTarget.RADIO))
    }

    /** Vòng trong khung giữa (bản hệ thống): bỏ Màn chính; ít hơn 2 màn thì dùng Maps → nhạc → đồng hồ. */
    fun panelOrder(order: List<SwitchTarget>): List<SwitchTarget> =
        order.filter { it != SwitchTarget.HOME }.takeIf { it.size >= 2 }
            ?: listOf(SwitchTarget.MAPS, SwitchTarget.MUSIC, SwitchTarget.RADIO, SwitchTarget.GAUGES)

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

/**
 * Ngăn PiP ghim của firmware FYT (Android 10): app chỉ vào được ngăn ghim khi nó KHÔNG có cửa sổ (task)
 * nào nằm ngoài ngăn đó; có thì firmware đưa app ra toàn màn hình. Ngăn ghim của FYT là chế độ cửa sổ 6
 * (riêng của FYT), PiP chuẩn Android là 2. Số âm = không đọc được, không kết luận gì.
 */
object PinnedStack {
    const val MODE_PINNED = 2
    const val MODE_FYT_PINNED = 6

    fun inPinned(windowingMode: Int, displayId: Int): Boolean =
        (windowingMode == MODE_FYT_PINNED || windowingMode == MODE_PINNED) && displayId <= 0

    fun outsidePinned(windowingMode: Int, displayId: Int): Boolean =
        (displayId > 0) || (windowingMode >= 0 && windowingMode != MODE_FYT_PINNED && windowingMode != MODE_PINNED)

    /**
     * Phải dừng app trước khi mở vào ngăn ghim: khung đổi chỗ / cỡ, hoặc app đang có cửa sổ ngoài ngăn.
     * Chỉ đổi app trong khung (xoay vòng) thì không dừng, để nhạc / dẫn đường không bị ngắt.
     */
    fun needsRestart(rectChanged: Boolean, anyOutside: Boolean, running: Boolean): Boolean =
        running && (rectChanged || anyOutside)
}
