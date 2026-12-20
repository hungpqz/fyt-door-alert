package com.fytcan.dooralert.assistant

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Log
import com.fytcan.core.assistant.OpusFrameDecoder
import com.fytcan.core.assistant.OpusFrameEncoder
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Thu mic 16 kHz mono, cắt khung 60 ms, mã hóa Opus rồi gọi [onPacket] (trên luồng riêng).
 * [onLevel] báo độ to 0..1 để vẽ.
 */
class MicStreamer(
    private val onPacket: (ByteArray) -> Unit,
    private val onLevel: (Float) -> Unit = {},
    /** Hệ số tăng độ nhạy (Cài đặt trợ lý), đọc lại mỗi khung để đổi được ngay. */
    private val gain: () -> Float = { 1f },
    /** Bật bộ tự cân âm lượng + lọc ồn của Android (nếu máy có). */
    private val agc: () -> Boolean = { false },
) {
    private var effects: List<android.media.audiofx.AudioEffect> = emptyList()
    @Volatile private var running = false
    private var thread: Thread? = null

    val isRunning get() = running

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (running) return true
        val enc = OpusFrameEncoder()
        val rec = open() ?: return false
        running = true
        thread = Thread({
            val frame = ShortArray(enc.frameSamples)
            try {
                rec.startRecording()
                while (running) {
                    var off = 0
                    while (off < frame.size && running) {
                        val n = rec.read(frame, off, frame.size - off)
                        if (n <= 0) { Thread.sleep(5); continue }
                        off += n
                    }
                    if (!running) break
                    // Mức đo SAU khi tăng: đúng cái máy chủ nghe được.
                    onLevel(com.fytcan.core.assistant.MicGain.apply(frame, gain()))
                    onPacket(enc.encode(frame))
                }
            } catch (t: Throwable) {
                Log.e(TAG, "mic lỗi", t)
            } finally {
                runCatching { rec.stop() }
                effects.forEach { runCatching { it.release() } }
                effects = emptyList()
                rec.release()
            }
        }, "xiaozhi-mic").also { it.start() }
        return true
    }

    fun stop() {
        running = false
        thread?.join(500)
        thread = null
    }

    @SuppressLint("MissingPermission")
    private fun open(): AudioRecord? {
        val rate = 16_000
        val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        // VOICE_RECOGNITION: ít xử lý nhất, hợp nhận giọng. Một số máy xe chỉ có MIC.
        for (src in intArrayOf(MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC, MediaRecorder.AudioSource.VOICE_COMMUNICATION)) {
            val r = runCatching { AudioRecord(src, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, rate)) }.getOrNull()
            if (r != null && r.state == AudioRecord.STATE_INITIALIZED) {
                if (agc()) effects = listOfNotNull(
                    runCatching { android.media.audiofx.AutomaticGainControl.create(r.audioSessionId)?.apply { enabled = true } }.getOrNull(),
                    runCatching { android.media.audiofx.NoiseSuppressor.create(r.audioSessionId)?.apply { enabled = true } }.getOrNull(),
                ).also { Log.i(TAG, "mic: hiệu ứng ${it.map { e -> e.javaClass.simpleName }}") }
                return r
            }
            r?.release()
        }
        Log.e(TAG, "không mở được mic")
        return null
    }

    private companion object { const val TAG = "Assistant" }
}

/**
 * Phát giọng đọc của máy chủ: nhận gói Opus, giải mã và phát qua luồng Nhạc (loa xe).
 * [onDrained] gọi khi đã phát hết hàng đợi sau [finish].
 */
class TtsPlayer(private val sampleRate: Int) {
    private val queue = LinkedBlockingQueue<ByteArray>()
    @Volatile private var running = true
    @Volatile private var finishing = false
    @Volatile var onDrained: (() -> Unit)? = null
    private val track: AudioTrack
    private val thread: Thread

    init {
        val min = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder()
                // USAGE_MEDIA: trên FYT luồng Nhạc chắc chắn ra loa (luồng Báo thức từng bị câm).
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(maxOf(min, sampleRate / 5 * 2))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track.play()
        thread = Thread({
            val dec = OpusFrameDecoder(sampleRate)
            while (running) {
                val pkt = queue.poll(100, TimeUnit.MILLISECONDS)
                if (pkt == null) {
                    if (finishing) {
                        finishing = false
                        // Đợi phần đệm của AudioTrack phát nốt.
                        Thread.sleep(250)
                        onDrained?.invoke()
                    }
                    continue
                }
                val pcm = runCatching { dec.decode(pkt) }.getOrNull() ?: continue
                track.write(pcm, 0, pcm.size)
            }
        }, "xiaozhi-tts").also { it.start() }
    }

    fun enqueue(pkt: ByteArray) { finishing = false; queue.offer(pkt) }

    /** Máy chủ báo hết câu: phát nốt rồi gọi onDrained. */
    fun finish() { finishing = true }

    /** Ngắt ngay (người dùng bấm nói chen). */
    fun flush() {
        queue.clear()
        finishing = false
        runCatching { track.pause(); track.flush(); track.play() }
    }

    fun release() {
        running = false
        thread.join(300)
        runCatching { track.stop() }
        track.release()
    }
}
