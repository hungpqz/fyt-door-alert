package com.fytcan.core

/** Chức năng có thể gán cho một phím xe. Thực thi phía Android, không gửi gì xuống CAN. */
enum class KeyAction(val labelVi: String, val repeatOnHold: Boolean = false, val needsArg: Boolean = false) {
    MEDIA_PLAY_PAUSE("Phát / tạm dừng"),
    MEDIA_NEXT("Bài tiếp"),
    MEDIA_PREV("Bài trước"),
    VOLUME_UP("Tăng âm lượng", repeatOnHold = true),
    VOLUME_DOWN("Giảm âm lượng", repeatOnHold = true),
    VOLUME_MUTE("Tắt / bật tiếng"),
    HOME("Về màn hình chính"),
    OPEN_APP("Mở app…", needsArg = true),
    VOICE_ASSIST("Trợ lý giọng nói"),
    MUTE_DOOR_ALERT("Tắt tiếng cảnh báo cửa 60 giây"),
    TOGGLE_PANEL("Bật/tắt bảng tín hiệu nổi"),
    XIAOZHI("Trợ lý Xiaozhi: nói / dừng"),
    NIGHT_MODE("Bật/tắt màn tối (launcher)"),
}

/** Một phím đã gán. arg = tên gói app với OPEN_APP. */
data class KeyBinding(val code: Int, val action: KeyAction, val arg: String? = null, val argLabel: String? = null)

/**
 * Biến luồng khung phím Raise (0x20: mã, 1 nhấn / 0 nhả / 2 giữ) thành lệnh cần chạy.
 * - Nhấn: chạy một lần (bỏ qua khung "nhấn" lặp lại liên tiếp trong [repeatGapMs] mà chưa nhả).
 * - Giữ: chỉ lặp với chức năng repeatOnHold (âm lượng), cách nhau ít nhất [holdRepeatMs].
 * Thuần Kotlin, test được.
 */
class KeyMapper(
    var bindings: Map<Int, KeyBinding>,
    private val repeatGapMs: Long = 1_500,
    private val holdRepeatMs: Long = 200,
) {
    private val lastState = HashMap<Int, Int>()
    private val lastFire = HashMap<Int, Long>()
    private val lastSeen = HashMap<Int, Long>()

    fun onKey(k: RaiseFrame.KeyPress, nowMs: Long): KeyBinding? {
        val prevState = lastState.put(k.code, k.state)
        val prevSeen = lastSeen.put(k.code, nowMs)
        val b = bindings[k.code] ?: return null
        return when (k.state) {
            1 -> {
                val fresh = prevState != 1 || prevSeen == null || nowMs - prevSeen > repeatGapMs
                if (fresh) fire(b, nowMs) else null
            }
            2 -> if (b.action.repeatOnHold && nowMs - (lastFire[k.code] ?: 0) >= holdRepeatMs) fire(b, nowMs) else null
            else -> null
        }
    }

    /** Tiện: tách khung 7:1019 rồi gọi onKey cho mọi phím trong đó. */
    fun onRaw(ev: CanEvent): List<KeyBinding> {
        if (ev.key != Defaults.RAISE_RAW) return emptyList()
        return RaiseFrame.parse(ev.ints).filter { it.checksumOk }.mapNotNull { it.key() }
            .mapNotNull { onKey(it, ev.timeMs) }
    }

    private fun fire(b: KeyBinding, nowMs: Long): KeyBinding {
        lastFire[b.code] = nowMs
        return b
    }
}
