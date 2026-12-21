package com.fytcan.core.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ChimeTest {
    @Test
    fun readyLengthAndLevel() {
        val pcm = Chime.ready()
        assertEquals(305.0, Chime.durationMs(pcm).toDouble(), 2.0)
        val peak = pcm.maxOf { abs(it.toInt()) }
        assertTrue(peak in 15_000..20_000)
        // Bắt đầu và kết thúc ở 0 (có fade), không lách tách.
        assertTrue(abs(pcm.first().toInt()) < 100 && abs(pcm.last().toInt()) < 1_500)
    }

    @Test
    fun errorIsLonger() {
        assertTrue(Chime.durationMs(Chime.error()) > Chime.durationMs(Chime.ready()))
    }
}
