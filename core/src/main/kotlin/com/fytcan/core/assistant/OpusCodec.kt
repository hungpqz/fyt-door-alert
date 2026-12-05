package com.fytcan.core.assistant

import io.github.jaredmdobson.concentus.OpusApplication
import io.github.jaredmdobson.concentus.OpusDecoder
import io.github.jaredmdobson.concentus.OpusEncoder

/** Mã hóa giọng mic thành gói Opus (mono, 16 bit). Concentus: bản Opus thuần Java, không cần thư viện C. */
class OpusFrameEncoder(val sampleRate: Int = Xiaozhi.MIC_RATE, frameMs: Int = Xiaozhi.FRAME_MS) {
    val frameSamples = sampleRate * frameMs / 1000
    private val enc = OpusEncoder(sampleRate, 1, OpusApplication.OPUS_APPLICATION_VOIP).apply {
        bitrate = 24_000
        complexity = 5
    }
    private val out = ByteArray(1500)

    /** [pcm] phải đúng [frameSamples] mẫu. */
    fun encode(pcm: ShortArray): ByteArray {
        require(pcm.size == frameSamples) { "Cần $frameSamples mẫu, có ${pcm.size}" }
        val n = enc.encode(pcm, 0, frameSamples, out, 0, out.size)
        return out.copyOf(n)
    }
}

/** Giải mã gói Opus của máy chủ (giọng đọc TTS) thành PCM 16 bit mono. */
class OpusFrameDecoder(val sampleRate: Int) {
    private val dec = OpusDecoder(sampleRate, 1)
    // Gói Opus dài tối đa 120 ms.
    private val buf = ShortArray(sampleRate * 120 / 1000)

    fun decode(packet: ByteArray): ShortArray {
        val n = dec.decode(packet, 0, packet.size, buf, 0, buf.size, false)
        return buf.copyOf(n)
    }
}
