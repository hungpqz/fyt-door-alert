package com.fytcan.dooralert.alert

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/**
 * Đọc cảnh báo cửa bằng Android TTS (giọng tiếng Việt), phát trên cùng luồng âm với tiếng bíp
 * (Settings.beepStream) để chắc nghe được trên FYT. Không có giọng Việt thì báo trạng thái để
 * màn hình hướng dẫn cài (Google TTS → gói tiếng Việt).
 */
class DoorVoice(context: Context, private val stream: () -> BeepStream) {
    private val app = context.applicationContext
    private var ready = false
    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(app) { status ->
            if (status != TextToSpeech.SUCCESS) {
                _status.value = "Máy không có bộ đọc giọng nói (TTS)"
                return@TextToSpeech
            }
            val t = tts ?: return@TextToSpeech
            val r = t.setLanguage(VI)
            ready = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
            _status.value = if (ready) "Sẵn sàng: ${t.defaultEngine ?: "TTS"} · tiếng Việt"
            else "Bộ đọc ${t.defaultEngine ?: ""} chưa có giọng tiếng Việt"
            _hasVietnamese.value = ready
        }
    }

    /** Trả về false nếu chưa đọc được (chưa sẵn sàng / thiếu giọng Việt). */
    fun speak(text: String): Boolean {
        val t = tts ?: return false
        if (!ready || text.isBlank()) return false
        t.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(stream().usage)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        val r = t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "door")
        if (r != TextToSpeech.SUCCESS) Log.w("DoorAlert", "TTS speak lỗi $r")
        return r == TextToSpeech.SUCCESS
    }

    val isSpeaking: Boolean get() = tts?.isSpeaking == true

    fun release() { runCatching { tts?.stop(); tts?.shutdown() }; tts = null }

    companion object {
        val VI: Locale = Locale("vi", "VN")
        private val _status = MutableStateFlow("Chưa khởi tạo")
        val status: StateFlow<String> = _status
        private val _hasVietnamese = MutableStateFlow(false)
        val hasVietnamese: StateFlow<Boolean> = _hasVietnamese

        /** Mở màn cài dữ liệu giọng của bộ TTS (Google TTS sẽ cho chọn tải tiếng Việt). */
        fun installVoiceIntent() = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        /** Mở cài đặt "Chuyển văn bản thành giọng nói" của Android. */
        fun ttsSettingsIntent() = Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
