package com.fytcan.core.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MicGainTest {
    @Test
    fun quietSpeechIsAmplifiedLinearly() {
        val f = shortArrayOf(1000, -1000, 500)
        MicGain.apply(f, 3f)
        assertEquals(3000.0, f[0].toDouble(), 1.0)
        assertEquals(-3000.0, f[1].toDouble(), 1.0)
        assertEquals(1500.0, f[2].toDouble(), 1.0)
    }

    @Test
    fun loudSpeechIsSoftLimitedNotClipped() {
        val f = shortArrayOf(20000, -30000)
        val peak = MicGain.apply(f, 6f)
        assertTrue(f[0] in 24000..32767)
        assertTrue(f[1] in -32768..-24000)
        assertTrue(peak <= 1f)
        // Nén mềm vẫn giữ thứ tự: to hơn thì ra to hơn.
        assertTrue(MicGain.soft(0.9f) < MicGain.soft(1.5f))
    }

    @Test
    fun gainIsClampedToRange() {
        val f = shortArrayOf(1000)
        MicGain.apply(f, 0.1f)
        assertEquals(1000.0, f[0].toDouble(), 1.0)
    }
}
