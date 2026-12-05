package com.fytcan.core

/**
 * Câu đọc cảnh báo cửa bằng tiếng Việt và lịch nói (thuần Kotlin, test được).
 * Nói ngay khi có cửa MỚI mở; nhắc lại mỗi [repeatMs] khi vẫn còn mở và chưa tắt tiếng.
 */
class DoorSpeech(private val repeatMs: Long = 20_000) {
    private var lastSaid: Set<Door> = emptySet()
    private var lastAt = 0L

    /** Câu cần nói lúc này, hoặc null. [alerting] = đang cảnh báo có tiếng (không bị tắt tiếng). */
    fun next(open: Set<Door>, alerting: Boolean, moving: Boolean, nowMs: Long): String? {
        if (open.isEmpty() || !alerting) {
            if (open.isEmpty()) lastSaid = emptySet()
            return null
        }
        val newlyOpened = (open - lastSaid).isNotEmpty()
        if (!newlyOpened && nowMs - lastAt < repeatMs) return null
        lastSaid = open; lastAt = nowMs
        return phrase(open, moving)
    }

    companion object {
        val NAMES = mapOf(
            Door.FRONT_LEFT to "cửa tài", Door.FRONT_RIGHT to "cửa phụ",
            Door.REAR_LEFT to "cửa sau trái", Door.REAR_RIGHT to "cửa sau phải",
            Door.TRUNK to "cốp", Door.HOOD to "capô",
        )

        fun phrase(open: Set<Door>, moving: Boolean = false): String {
            val names = Door.entries.filter { it in open }.map { NAMES.getValue(it) }
            val list = when (names.size) {
                0 -> return ""
                1 -> names[0]
                else -> names.dropLast(1).joinToString(", ") + " và " + names.last()
            }
            val s = list.replaceFirstChar { it.uppercase() } + " đang mở"
            return if (moving) "Chú ý, xe đang chạy. $s" else s
        }
    }
}
