package com.fytcan.core.assistant

import kotlin.math.abs
import kotlin.math.tanh

/**
 * Tăng độ nhạy micro bằng phần mềm (mic đầu FYT thường nhỏ, nói khẽ thì máy chủ nghe không rõ).
 * Nhân mẫu PCM 16 bit với [gain]; phần vượt ~75 % thang được nén mềm (tanh) thay vì cắt cụt,
 * để giọng to không bị rè khi đặt gain cao.
 */
object MicGain {
    const val MIN = 1.0f
    const val MAX = 6.0f
    const val DEFAULT = 2.0f
    private const val KNEE = 0.75f

    /** Áp dụng tại chỗ lên [frame]. Trả về đỉnh sau khi tăng (0..1) để vẽ thanh mức. */
    fun apply(frame: ShortArray, gain: Float): Float {
        val g = gain.coerceIn(MIN, MAX)
        var peak = 0f
        for (i in frame.indices) {
            val x = frame[i] / 32768f * g
            val y = soft(x)
            frame[i] = (y * 32767f).toInt().coerceIn(-32768, 32767).toShort()
            peak = maxOf(peak, abs(y))
        }
        return peak
    }

    /** Tuyến tính tới KNEE, trên đó nén mềm tiệm cận 1. */
    fun soft(x: Float): Float {
        val a = abs(x)
        if (a <= KNEE) return x
        val over = (a - KNEE) / (1f - KNEE)
        val y = KNEE + (1f - KNEE) * tanh(over.toDouble()).toFloat()
        return if (x < 0) -y else y
    }
}
