package com.fytcan.dooralert.alert

import android.media.AudioManager
import android.media.ToneGenerator

/**
 * Tiếng bíp qua luồng ALARM (không bị tắt khi tắt tiếng media).
 * Cần thử trên xe: khi đang nghe radio (âm analog qua MCU) kênh Android có thể bị nhỏ.
 */
class Beeper(private val volume: () -> Int) {
    private var tone: ToneGenerator? = null
    private var toneVolume = -1

    fun beep(durationMs: Int = 250) {
        val v = volume()
        if (v <= 0) return
        if (tone == null || v != toneVolume) {
            tone?.release()
            tone = runCatching { ToneGenerator(AudioManager.STREAM_ALARM, v) }.getOrNull()
            toneVolume = v
        }
        tone?.startTone(ToneGenerator.TONE_PROP_BEEP2, durationMs)
    }

    fun release() { tone?.release(); tone = null }
}
