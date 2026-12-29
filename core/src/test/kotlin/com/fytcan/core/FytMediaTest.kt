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

    @Test fun nguonOGiua() {
        assertEquals(MusicKind.BT, MusicSlot.fromFyt(FytMedia.SRC_BTAV))
        assertEquals(MusicKind.USB, MusicSlot.fromFyt(FytMedia.SRC_PLAYER))
        assertEquals(MusicKind.FM, MusicSlot.fromFyt(FytMedia.SRC_RADIO))
        assertNull(MusicSlot.fromFyt(FytMedia.SRC_THIRD_PLAYER))
        assertNull(MusicSlot.fromFyt(FytMedia.SRC_BTPHONE))
        assertEquals(MusicKind.BT, MusicSlot.forPackage("com.syu.bt"))
        assertNull(MusicSlot.forPackage("com.google.android.youtube"))
    }

    @Test fun dockMacDinhMoi() {
        assertEquals(listOf(Dock.MAPS, Dock.YOUTUBE, "com.syu.bt", "com.syu.radio"),
            Dock.DEFAULT.take(4).map { (it as DockSlot.App).packages.first() })
        // Dock cũ chưa sửa → mặc định mới; dock đã sửa giữ nguyên.
        val d = Dock.DEFAULT
        val old = Dock.encode(listOf(d[0], d[4], d[2], d[3], d[1]) + d.drop(5))
        assertEquals(Dock.DEFAULT, Dock.decode(old))
        val mine = Dock.encode(listOf(d[4], d[0]) + d.drop(2))
        assertEquals(Dock.YT_MUSIC, (Dock.decode(mine)[0] as DockSlot.App).packages.first())
    }
}
