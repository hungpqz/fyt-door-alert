package com.fytcan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalBoardTest {
    private fun ev(m: Int, c: Int, v: IntArray, t: Long) = CanEvent(m, c, v, timeMs = t)
    private fun frame(cmd: Int, vararg d: Int): IntArray {
        val sum = (cmd + d.size + d.sum()) and 0xFF
        return intArrayOf(0x2E, cmd, d.size, *d, 0xFF - sum)
    }

    @Test fun showsProfileValuesAndFreshness() {
        val b = SignalBoard(Defaults.fiestaRaise())
        b.onEvent(ev(0, 114, intArrayOf(120), 0))
        b.onEvent(ev(0, 12, intArrayOf(0), 0))
        b.onEvent(ev(7, 1, intArrayOf(0), 0))
        b.onEvent(ev(7, 1, intArrayOf(1), 5_000))
        val lines = b.lines(5_500).associateBy { it.label }
        assertTrue(lines["Điện áp"]!!.value.startsWith("12.0 V") || lines["Điện áp"]!!.value.startsWith("12,0 V"))
        assertEquals(false, lines["Điện áp"]!!.fresh)
        assertTrue(lines["Số lùi"]!!.value.startsWith("không"))
        assertTrue(lines["Cửa"]!!.value.contains("Lái MỞ"))
        assertEquals(true, lines["Cửa"]!!.fresh)
        assertTrue(lines["Đèn"]!!.value.startsWith("chưa có mã"))
        assertEquals("Cửa lái MỞ", b.noteFor(ev(7, 1, intArrayOf(1), 0)))
    }

    @Test fun decodesKeyPressAndUnknownChanges() {
        val b = SignalBoard(Defaults.fiestaRaise(), labelOf = { if (it == CanKey(0, 69)) "lùi 2" else null })
        b.onEvent(ev(7, 1019, frame(0x20, 84, 1), 1_000))
        b.onEvent(ev(0, 69, intArrayOf(0), 1_000))
        b.onEvent(ev(0, 69, intArrayOf(1), 1_200))
        val lines = b.lines(1_500)
        val key = lines.first { it.label == "Phím xe" }
        assertTrue(key.value.startsWith("mã 84 nhấn"))
        assertTrue(key.fresh)
        val ch = lines.first { it.label == "Mã đổi" }
        assertTrue(ch.value.startsWith("0:69 0 → 1 (lùi 2)"))
        assertEquals("Phím 84 nhấn", b.noteFor(ev(7, 1019, frame(0x20, 84, 1), 0)))
    }
}
