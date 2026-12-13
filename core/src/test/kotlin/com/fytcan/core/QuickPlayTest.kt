package com.fytcan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickPlayTest {
    @Test
    fun urlForms() {
        assertEquals("https://music.youtube.com/playlist?list=LM", QuickPlay.url("LM"))
        assertEquals("https://music.youtube.com/playlist?list=PLabc_1", QuickPlay.url(" PLabc_1 "))
        assertEquals("https://music.youtube.com/playlist?list=PLx", QuickPlay.url("VLPLx"))
        assertEquals("https://music.youtube.com/watch?v=1", QuickPlay.url("https://music.youtube.com/watch?v=1"))
        assertNull(QuickPlay.url("nhạc bolero"))
    }

    @Test
    fun roundTripAndPad() {
        val l = listOf(QuickPreset("A", "x"), QuickPreset("B\tb", "y"))
        val d = QuickPlay.decode(QuickPlay.encode(l))
        assertEquals(QuickPlay.SIZE, d.size)
        assertEquals(QuickPreset("A", "x"), d[0])
        assertEquals("B b", d[1].label)
        assertEquals(QuickPlay.DEFAULT[2], d[2])
        assertEquals(QuickPlay.DEFAULT, QuickPlay.decode(null))
    }

    @Test
    fun matchSpoken() {
        val l = QuickPlay.DEFAULT
        assertEquals("Nhạc Trịnh", QuickPlay.match("bật nhạc trịnh", l)?.label)
        assertEquals("Bài đã thích", QuickPlay.match("Mở bài đã thích", l)?.label)
        assertEquals("Mix của tôi", QuickPlay.match("mix của tôi", l)?.label)
        assertEquals("Bolero", QuickPlay.match("bolero", l)?.label)
        assertNull(QuickPlay.match("Sơn Tùng", l))
    }

    @Test
    fun tripDistanceAndReset() {
        val t = TripMeter(resetGapMs = 60_000)
        var now = 1_000L
        t.update(0.0, now)
        repeat(3600) { now += 1_000; t.update(60.0, now) } // 1 giờ ở 60 km/h
        assertEquals(60.0, t.distanceKm, 0.1)
        assertEquals(60.0, t.averageKmh()!!, 0.1)
        now += 10_000; t.update(0.0, now)
        assertEquals(60.0, t.distanceKm, 0.1)
        // Mất tín hiệu lâu: không cộng quá 5 s.
        now += 30_000; t.update(60.0, now)
        assertEquals(60.0 + 60.0 * 5 / 3600, t.distanceKm, 0.01)
        // Đứng yên quá 1 phút rồi chạy lại: chuyến mới.
        now += 120_000; t.update(30.0, now)
        assertEquals(0.0, t.distanceKm, 0.001)
    }

    @Test
    fun range() {
        assertEquals(323.0, TripMeter.rangeKm(50.0, 42.0, 6.5)!!, 0.5)
        assertNull(TripMeter.rangeKm(50.0, 0.0, 6.5))
    }
}
