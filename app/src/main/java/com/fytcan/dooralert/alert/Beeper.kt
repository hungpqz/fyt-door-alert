package com.fytcan.dooralert.alert

import android.media.AudioManager
import android.media.ToneGenerator

/**
 * Tiếng bíp qua luồng ALARM. Giả định cần thử trên xe: khi đang nghe radio
 * (âm analog qua MCU) kênh Android có thể bị nhỏ hoặc tắt.
 * TODO(GĐ2): đổi sang SoundPool/AudioTrack với AudioAttributes.USAGE_ALARM nếu cần.
 */
class Beeper {
    private var tone: ToneGenerator? = null

    fun beep() {
        val t = tone ?: runCatching { ToneGenerator(AudioManager.STREAM_ALARM, 100) }.getOrNull()
            ?.also { tone = it } ?: return
        t.startTone(ToneGenerator.TONE_PROP_BEEP2, 300)
    }

    fun release() { tone?.release(); tone = null }
}
