package com.fytcan.core.assistant

import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * Âm báo của Xiaozhi, tạo bằng sóng sin (PCM 16 bit, mono) để biết chính xác lúc nào phát xong
 * rồi mới mở micro (micro không thu lại âm báo).
 * - [ready]: hai nốt đi lên (sẵn sàng nghe lệnh).
 * - [error]: hai nốt đi xuống, trầm (không kết nối được).
 */
object Chime {
    const val RATE = 22_050

    fun ready(rate: Int = RATE): ShortArray = notes(rate, listOf(880.0 to 110, 1318.5 to 170))
    fun error(rate: Int = RATE): ShortArray = notes(rate, listOf(523.3 to 160, 349.2 to 240))

    /** Thời lượng (ms) của một đoạn PCM. */
    fun durationMs(pcm: ShortArray, rate: Int = RATE): Long = pcm.size * 1000L / rate

    private fun notes(rate: Int, list: List<Pair<Double, Int>>, gap: Int = 25, amp: Double = 0.6): ShortArray {
        val out = ArrayList<Short>()
        for ((i, n) in list.withIndex()) {
            val (f, ms) = n
            val len = rate * ms / 1000
            val fade = min(len / 4, rate * 12 / 1000)   // vào/ra 12 ms cho êm, không lách tách
            for (k in 0 until len) {
                val env = when {
                    k < fade -> k.toDouble() / fade
                    k > len - fade -> (len - k).toDouble() / fade
                    else -> 1.0
                }
                out.add((sin(2 * PI * f * k / rate) * env * amp * Short.MAX_VALUE).toInt().toShort())
            }
            if (i < list.size - 1) repeat(rate * gap / 1000) { out.add(0) }
        }
        return out.toShortArray()
    }
}
