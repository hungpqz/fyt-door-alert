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
}
