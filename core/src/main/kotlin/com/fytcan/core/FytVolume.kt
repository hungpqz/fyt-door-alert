package com.fytcan.core

/**
 * Âm lượng thật của màn FYT: do MCU/bộ khuếch đại giữ, đi qua com.syu.ms module âm thanh (4).
 * AudioManager.STREAM_MUSIC của Android gần như không đổi được tiếng nghe thấy.
 * Hằng số theo com.syu.ipc.data.FinalSound trong launcher gốc (launcher17).
 * Người dùng duyệt 2026-12-29: được GỬI lệnh C_VOL, chỉ 5 kiểu dưới (isValid).
 */
object FytVolume {
    const val MODULE = 4
    /** Lệnh ghi: cmd(C_VOL, [giá trị]). */
    const val CMD_VOL = 0
    /** Mã cập nhật (đọc): âm lượng hiện tại, tắt tiếng. */
    const val U_VOL = 2
    const val U_MUTE = 3

    const val VOL_UP = -1
    const val VOL_DOWN = -2
    const val VOL_MUTE = -3
    const val VOL_UNMUTE = -4

    /** Trần an toàn cho giá trị tuyệt đối (màn FYT thường 0–40). */
    const val ABS_LIMIT = 60

    /** Cách gửi: bấm từng nấc (VOL_UP/VOL_DOWN) hay gửi thẳng mức. Tự dò lần đầu, nhớ cách chạy được. */
    enum class Mode { STEP, ABSOLUTE }

    /** Chỉ đúng 1 số: VOL_UP, VOL_DOWN, VOL_MUTE, VOL_UNMUTE hoặc mức 0..ABS_LIMIT. */
    fun isValid(ints: IntArray): Boolean =
        ints.size == 1 && (ints[0] in VOL_UNMUTE..VOL_UP || ints[0] in 0..ABS_LIMIT)

    /** % → mức (0..max). */
    fun levelOf(percent: Int, max: Int): Int = (percent.coerceIn(0, 100) * max.coerceAtLeast(1) / 100.0).let { Math.round(it).toInt() }

    /** Đổi % → số nấc (ít nhất 1 nấc theo dấu, trừ 0). */
    fun stepsOf(deltaPercent: Int, max: Int): Int {
        if (deltaPercent == 0) return 0
        val s = Math.round(deltaPercent * max.coerceAtLeast(1) / 100.0).toInt()
        return if (s == 0) (if (deltaPercent > 0) 1 else -1) else s
    }

    fun percentOf(level: Int, max: Int): Int = Math.round(level * 100.0 / max.coerceAtLeast(1)).toInt().coerceIn(0, 100)

    /** Số nấc mỗi lần trợ lý tăng/giảm (cài đặt, mặc định 2). */
    const val DEFAULT_STEP = 2
    fun clampStep(v: Int) = v.coerceIn(1, 5)

    /** Mức đích từ lệnh "đặt âm lượng": [value] là mức (0..max) hoặc % . */
    fun setTarget(value: Int, percent: Boolean, max: Int): Int =
        if (percent) levelOf(value, max) else value.coerceIn(0, max.coerceAtLeast(1))

    /** Mức đích sau khi đổi [steps] nấc. */
    fun target(current: Int, steps: Int, max: Int): Int = (current + steps).coerceIn(0, max)
}
