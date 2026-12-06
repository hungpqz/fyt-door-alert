package com.fytcan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AirProbeTest {
    private var t = 0L
    private fun ev(m: Int, c: Int, vararg v: Int) = CanEvent(m, c, v, timeMs = t++)

    /** Khung Raise thô 0x2E, cmd, len, data, checksum. */
    private fun raw(cmd: Int, vararg d: Int): CanEvent {
        val cs = 0xFF - ((cmd + d.size + d.sum()) and 0xFF)
        return CanEvent(7, 1019, intArrayOf(0x2E, cmd, d.size, *d, cs), timeMs = t++)
    }

    @Test fun findsTemperatureFanAndToggles() {
        val p = AirProbe()
        p.start()
        // Ngồi yên: kênh 7:50 tự nhảy (nhiễu), khung AC xuất hiện lần đầu.
        p.onEvent(raw(0x21, 0x40, 3, 44)); p.onEvent(ev(7, 50, 1)); p.onEvent(ev(7, 50, 2))
        p.next() // Tắt rồi bật AC: bit 0x40 byte0
        p.onEvent(raw(0x21, 0x00, 3, 44)); p.onEvent(raw(0x21, 0x40, 3, 44)); p.onEvent(ev(7, 50, 3))
        p.next() // Tăng nhiệt độ: byte2 44→46→48→50
        p.note(2, "22")
        listOf(46, 48, 50).forEach { p.onEvent(raw(0x21, 0x40, 3, it)) }
        p.next() // Giảm
        listOf(48, 46, 44).forEach { p.onEvent(raw(0x21, 0x40, 3, it)) }
        p.next() // Quạt lên: byte1
        listOf(4, 5).forEach { p.onEvent(raw(0x21, 0x40, it, 44)) }
        p.next() // Quạt xuống
        listOf(4, 3).forEach { p.onEvent(raw(0x21, 0x40, it, 44)) }
        p.next(); p.skip(); p.skip(); p.skip()
        assertTrue(p.finished)

        val r = p.result()
        assertTrue("7:50[0]" in r.noisy)
        val temp = r.ranges.first { it.group == "temp" }
        assertEquals("R21[2]", temp.channel)
        assertEquals(listOf(44, 46, 48, 50), temp.up.seq)
        assertEquals(listOf(50, 48, 46, 44), temp.down!!.seq)
        assertFalse(temp.inverted)
        assertEquals("R21[1]", r.ranges.first { it.group == "fan" }.channel)
        val ac = r.toggles.first { it.stepTitle == "Tắt rồi bật AC" }
        assertEquals("R21[0]", ac.channel)
        assertEquals(0x40, ac.bits)
        assertTrue(r.toggles.none { it.channel == "7:50[0]" })
        assertEquals("22", r.notes[2])
        val text = p.report()
        assertTrue(text.contains("R21[2]: lên 44→46→48→50 | xuống 50→48→46→44"))
    }

    @Test fun nonMonotonicIsNotARange() {
        val p = AirProbe()
        p.start(); p.onEvent(ev(7, 60, 10)); p.next(); p.next()
        listOf(12, 11, 13).forEach { p.onEvent(ev(7, 60, it)) }
        assertTrue(p.result().ranges.isEmpty())
    }
}
