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

    private val dual = KeyBinding(84, KeyAction.OPEN_APP, "maps", "Maps", holdAction = KeyAction.FIND_GAS)
    private val dualVol = KeyBinding(85, KeyAction.MEDIA_NEXT, holdAction = KeyAction.VOLUME_UP)

    @Test fun shortPressWithHoldBindingFiresOnRelease() {
        val m = KeyMapper(mapOf(84 to dual))
        assertNull(m.onKey(k(84, 1), 0))
        assertNull(m.onKey(k(84, 1), 100))
        assertEquals(dual, m.onKey(k(84, 0), 200))
    }

    @Test fun holdFrameFiresHoldOnce() {
        val m = KeyMapper(mapOf(84 to dual))
        assertNull(m.onKey(k(84, 1), 0))
        assertEquals(dual.holdBinding(), m.onKey(k(84, 2), 700))
        assertNull(m.onKey(k(84, 2), 900))
        assertNull(m.onKey(k(84, 0), 1000))      // nhả sau khi giữ: không chạy bấm
        assertEquals(dual, m.onKey(k(84, 1), 1200).let { m.onKey(k(84, 0), 1300) })
    }

    @Test fun longReleaseWithoutHoldFrameIsHold() {
        val m = KeyMapper(mapOf(84 to dual))
        assertNull(m.onKey(k(84, 1), 0))
        assertEquals(KeyAction.FIND_GAS, m.onKey(k(84, 0), 800)?.action)
    }

    @Test fun holdVolumeRepeats() {
        val m = KeyMapper(mapOf(85 to dualVol))
        assertNull(m.onKey(k(85, 1), 0))
        assertEquals(KeyAction.VOLUME_UP, m.onKey(k(85, 2), 600)?.action)
        assertNull(m.onKey(k(85, 2), 700))
        assertEquals(KeyAction.VOLUME_UP, m.onKey(k(85, 2), 820)?.action)
        assertNull(m.onKey(k(85, 0), 900))
    }

    @Test fun flushFiresPressWhenNoRelease() {
        val m = KeyMapper(mapOf(84 to dual))
        assertNull(m.onKey(k(84, 1), 0))
        assertEquals(emptyList<KeyBinding>(), m.flush(1_000))
        assertEquals(listOf(dual), m.flush(1_600))
        assertEquals(emptyList<KeyBinding>(), m.flush(3_000))
    }
}
