package com.fytcan.core

import com.fytcan.core.assistant.FytApps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FytMediaTest {
    @Test fun freq() {
        assertEquals("FM" to "99.9 MHz", FytMedia.freqText(9990))
        assertEquals("FM" to "87.75 MHz", FytMedia.freqText(8775))
        assertEquals("AM" to "610 kHz", FytMedia.freqText(610))
    }

    @Test fun bytes() {
        assertEquals("850 MB", FytMedia.bytesText(850_000_000))
        assertEquals("1,2 GB", FytMedia.bytesText(1_230_000_000))
    }

    @Test fun apps() {
        assertEquals("camera360", FytApps.match("mở camera 360")?.id)
        assertEquals("dvr", FytApps.match("Mở camera hành trình")?.id)
        assertEquals("tpms", FytApps.match("xem áp suất lốp")?.id)
        assertEquals("eq", FytApps.match("mở chỉnh âm thanh")?.id)
        assertEquals("radio_fm", FytApps.match("mở radio FM")?.id)
        assertEquals("bt_music", FytApps.match("mở nhạc bluetooth")?.id)
        assertNull(FytApps.match("mở youtube"))
    }

    @Test fun radioCmd() {
        org.junit.Assert.assertTrue(FytMedia.radioCmdValid(1, 0, intArrayOf(0)))
        org.junit.Assert.assertTrue(FytMedia.radioCmdValid(1, 1, intArrayOf(0)))
        org.junit.Assert.assertTrue(FytMedia.radioCmdValid(0, 0, intArrayOf(1)))
        org.junit.Assert.assertTrue(FytMedia.radioCmdValid(0, 0, intArrayOf(0)))
        org.junit.Assert.assertFalse(FytMedia.radioCmdValid(0, 0, intArrayOf(10)))   // đổi kênh âm thanh: không
        org.junit.Assert.assertFalse(FytMedia.radioCmdValid(0, 18, intArrayOf(1)))   // tắt màn: không
        org.junit.Assert.assertFalse(FytMedia.radioCmdValid(1, 13, intArrayOf(9990))) // đặt tần số: không
        org.junit.Assert.assertFalse(FytMedia.radioCmdValid(4, 0, intArrayOf(-1)))
    }

    @Test fun callAudioCmd() {
        org.junit.Assert.assertTrue(FytMedia.callAudioCmdValid(0, 0, intArrayOf(2)))
        org.junit.Assert.assertTrue(FytMedia.callAudioCmdValid(0, 0, intArrayOf(10)))
        org.junit.Assert.assertFalse(FytMedia.callAudioCmdValid(0, 0, intArrayOf(5)))
        org.junit.Assert.assertFalse(FytMedia.callAudioCmdValid(0, 18, intArrayOf(2)))
        org.junit.Assert.assertFalse(FytMedia.callAudioCmdValid(1, 0, intArrayOf(2)))
    }

    @Test fun moNhacUsb() {
        org.junit.Assert.assertEquals(com.fytcan.core.assistant.FytApps.USB_MUSIC, com.fytcan.core.assistant.FytApps.match("mở nhạc USB")?.id)
        org.junit.Assert.assertEquals(com.fytcan.core.assistant.FytApps.USB_MUSIC, com.fytcan.core.assistant.FytApps.match("nghe nhạc offline")?.id)
        org.junit.Assert.assertEquals("bt_music", com.fytcan.core.assistant.FytApps.match("nhạc bluetooth")?.id)
    }
}
