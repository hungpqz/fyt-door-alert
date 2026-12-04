package com.fytcan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KeyMapperTest {
    private val play = KeyBinding(82, KeyAction.MEDIA_PLAY_PAUSE)
    private val volUp = KeyBinding(83, KeyAction.VOLUME_UP)
    private fun k(c: Int, s: Int) = RaiseFrame.KeyPress(c, s)

    @Test fun pressFiresOnceUntilRelease() {
        val m = KeyMapper(mapOf(82 to play))
        assertEquals(play, m.onKey(k(82, 1), 0))
        assertNull(m.onKey(k(82, 1), 100))     // khung nhấn lặp lại
        assertNull(m.onKey(k(82, 2), 300))     // giữ: play không lặp
        assertNull(m.onKey(k(82, 0), 400))
        assertEquals(play, m.onKey(k(82, 1), 600))
        assertNull(m.onKey(k(84, 1), 700))     // phím chưa gán
    }

    @Test fun volumeRepeatsWhileHeld() {
        val m = KeyMapper(mapOf(83 to volUp))
        assertEquals(volUp, m.onKey(k(83, 1), 0))
        assertNull(m.onKey(k(83, 2), 100))
        assertEquals(volUp, m.onKey(k(83, 2), 250))
        assertEquals(volUp, m.onKey(k(83, 2), 500))
    }

    @Test fun parsesRawFrame() {
        val m = KeyMapper(mapOf(82 to play))
        val f = intArrayOf(0x2E, 0x20, 2, 82, 1, 0xFF - ((0x20 + 2 + 83) and 0xFF))
        assertEquals(listOf(play), m.onRaw(CanEvent(7, 1019, f, timeMs = 0)))
    }
}
