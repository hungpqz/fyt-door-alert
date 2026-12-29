package com.fytcan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FmTuneTest {
    @Test fun docTanSo() {
        assertEquals(9560, FmTune.parse("mở radio 95.6 mhz"))
        assertEquals(9560, FmTune.parse("FM 95,6"))
        assertEquals(9560, FmTune.parse("95 chấm 6"))
        assertEquals(9990, FmTune.parse("99.9"))
        assertEquals(9560, FmTune.parse("956"))
        assertEquals(9900, FmTune.parse("radio 99"))
        assertEquals(8750, FmTune.parse("87.5"))
        assertEquals(610, FmTune.parse("AM 610"))
        assertEquals(610, FmTune.parse("610 khz"))
        assertNull(FmTune.parse("VOV giao thông"))
        assertNull(FmTune.parse("120.5"))
    }

    @Test fun cachGui() {
        assertEquals(listOf(9560, 956), FmTune.encodings(9560))
        assertEquals(listOf(956, 9560), FmTune.encodings(9560, learned = 10))
        assertEquals(listOf(610), FmTune.encodings(610))
        assertEquals(10, FmTune.scaleOf(956)); assertEquals(100, FmTune.scaleOf(9560))
    }

    @Test fun kiemLenh() {
        assertTrue(FytMedia.freqCmdValid(1, 13, intArrayOf(9560)))
        assertTrue(FytMedia.freqCmdValid(1, 13, intArrayOf(956)))
        assertFalse(FytMedia.freqCmdValid(1, 13, intArrayOf(5000)))
        assertFalse(FytMedia.freqCmdValid(1, 13, intArrayOf(9560, 1)))
        assertFalse(FytMedia.freqCmdValid(0, 13, intArrayOf(9560)))
        assertTrue(FytMedia.btMusicCmdValid(0, 0, intArrayOf(3)))
        assertFalse(FytMedia.btMusicCmdValid(0, 0, intArrayOf(2)))
        assertFalse(FytMedia.mediaCmdValid(0, 18, intArrayOf(1)))
    }

    @Test fun tuChuyenBluetooth() {
        val a = BtAutoSwitch()
        assertTrue(a.onState(true, FytMedia.SRC_RADIO, enabled = true, inCall = false, now = 0))
        assertFalse(a.onState(true, FytMedia.SRC_RADIO, true, false, 20_000))   // vẫn phát: không kéo lại
        assertFalse(a.onState(false, FytMedia.SRC_RADIO, true, false, 21_000))
        assertTrue(a.onState(true, 10, true, false, 30_000))
        assertFalse(BtAutoSwitch().onState(true, FytMedia.SRC_BTAV, true, false, 0))
        assertFalse(BtAutoSwitch().onState(true, 1, true, inCall = true, now = 0))
        assertFalse(BtAutoSwitch().onState(true, 1, enabled = false, inCall = false, now = 0))
        // Màn chưa từng báo trạng thái: dùng đổi bài
        val b = BtAutoSwitch()
        assertTrue(b.onTitle("Bài A", 1, true, false, 0))
        assertFalse(b.onTitle("Bài A", 1, true, false, 10_000))
        assertTrue(b.onTitle("Bài B", 1, true, false, 10_000))
    }
}
