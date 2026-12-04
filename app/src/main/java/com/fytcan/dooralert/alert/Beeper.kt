package com.fytcan.dooralert.alert

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.util.Log
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * Luồng âm thanh dùng cho tiếng bíp. FYT định tuyến/âm lượng từng luồng khác nhau:
 * bản 0.3.0 dùng ToneGenerator trên luồng ALARM và trên xe thật KHÔNG kêu (âm lượng luồng
 * báo thức của FYT thường = 0 hoặc không được trộn ra loa). Mặc định giờ là luồng nhạc,
 * vì núm âm lượng của máy điều khiển đúng luồng này.
 */
enum class BeepStream(val labelVi: String, val usage: Int, val legacyStream: Int) {
    MEDIA("Nhạc", AudioAttributes.USAGE_MEDIA, AudioManager.STREAM_MUSIC),
    NAVIGATION("Dẫn đường", AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE, AudioManager.STREAM_MUSIC),
    NOTIFICATION("Thông báo", AudioAttributes.USAGE_NOTIFICATION, AudioManager.STREAM_NOTIFICATION),
    ALARM("Báo thức", AudioAttributes.USAGE_ALARM, AudioManager.STREAM_ALARM),
    SYSTEM("Hệ thống", AudioAttributes.USAGE_ASSISTANCE_SONIFICATION, AudioManager.STREAM_SYSTEM),
    ;

    companion object {
        fun parse(s: String?) = entries.firstOrNull { it.name == s } ?: MEDIA
    }
}

/**
 * Tiếng bíp tự tạo bằng AudioTrack (PCM 2 nhịp 1,2 kHz), phát trên luồng chọn trong cài đặt.
 * Khi đang cảnh báo thì xin audio focus "tạm thời, cho phép nhỏ nhạc" để radio/nhạc Android
 * nhỏ lại (nếu bật duck). Không đổi âm lượng hệ thống, trừ khi người dùng bấm nút trong app.
 */
class Beeper(
    context: Context,
    private val volume: () -> Int,
    private val stream: () -> BeepStream,
    private val duck: () -> Boolean = { true },
) {
    private val am = context.getSystemService(AudioManager::class.java)
    private var track: AudioTrack? = null
    private var trackStream: BeepStream? = null
    private var focus: AudioFocusRequest? = null
    private val pcm: ShortArray = makePcm()

    /** Phát một tiếng bíp. Trả về mô tả lỗi, hoặc null nếu đã phát. */
    fun beep(): String? {
        val v = volume()
        if (v <= 0) return "Âm lượng bíp trong app = 0"
        val s = stream()
        val t = trackFor(s) ?: return "Không mở được AudioTrack trên luồng ${s.labelVi}"
        return runCatching {
            t.setVolume(v / 100f)
            if (t.playState == AudioTrack.PLAYSTATE_PLAYING) t.stop()
            t.reloadStaticData()
            t.play()
            null
        }.getOrElse {
            Log.e(TAG, "beep lỗi trên ${s.name}", it)
            release()
            "Lỗi phát âm: ${it.message}"
        }
    }

    /** Gọi true khi bắt đầu cảnh báo có tiếng, false khi hết. */
    fun setAlerting(on: Boolean) {
        if (on && focus == null && duck()) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs(stream()))
                .setOnAudioFocusChangeListener { }
                .build()
            val r = runCatching { am.requestAudioFocus(req) }.getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
            Log.i(TAG, "audio focus: $r")
            focus = req
        } else if (!on) {
            focus?.let { runCatching { am.abandonAudioFocusRequest(it) } }
            focus = null
        }
    }

    fun release() {
        setAlerting(false)
        track?.let { runCatching { it.stop() }; it.release() }
        track = null; trackStream = null
    }

    private fun trackFor(s: BeepStream): AudioTrack? {
        if (track != null && trackStream == s) return track
        track?.release()
        track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(attrs(s))
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.size * 2)
                .build()
                .also { it.write(pcm, 0, pcm.size) }
        }.onFailure { Log.e(TAG, "AudioTrack ${s.name}", it) }.getOrNull()
        trackStream = s
        return track
    }

    private fun attrs(s: BeepStream) = AudioAttributes.Builder()
        .setUsage(s.usage)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    companion object {
        private const val TAG = "DoorAlert"
        private const val RATE = 44_100

        /** Âm lượng hiện tại / tối đa của luồng (để màn hình cảnh báo khi = 0). */
        fun streamVolume(context: Context, s: BeepStream): Pair<Int, Int> {
            val am = context.getSystemService(AudioManager::class.java)
            return am.getStreamVolume(s.legacyStream) to am.getStreamMaxVolume(s.legacyStream)
        }

        /** Chỉ chạy khi người dùng bấm nút: đặt âm lượng luồng lên ít nhất 70 %. */
        fun raiseStreamVolume(context: Context, s: BeepStream) {
            val am = context.getSystemService(AudioManager::class.java)
            val max = am.getStreamMaxVolume(s.legacyStream)
            val target = (max * 0.7).toInt().coerceAtLeast(1)
            if (am.getStreamVolume(s.legacyStream) < target) {
                runCatching { am.setStreamVolume(s.legacyStream, target, AudioManager.FLAG_SHOW_UI) }
                    .onFailure { Log.e(TAG, "setStreamVolume", it) }
            }
        }

        /** Hai nhịp bíp 1,2 kHz × 120 ms, cách 60 ms, có vuốt đầu/cuối để không lụp bụp. */
        private fun makePcm(): ShortArray {
            val beep = RATE * 120 / 1000
            val gap = RATE * 60 / 1000
            val fade = RATE * 5 / 1000
            val out = ShortArray(beep * 2 + gap)
            for (b in 0 until 2) {
                val start = b * (beep + gap)
                for (i in 0 until beep) {
                    val env = min(1.0, min(i, beep - 1 - i).toDouble() / fade)
                    out[start + i] = (sin(2 * PI * 1200 * i / RATE) * env * 0.9 * Short.MAX_VALUE).toInt().toShort()
                }
            }
            return out
        }
    }
}
