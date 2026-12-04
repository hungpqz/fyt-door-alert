package com.fytcan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DoorSignalTest {
    @Test fun readsPlainValue() {
        val s = DoorSignal(7, 1)
        assertEquals(true, s.isOpen(CanEvent(7, 1, intArrayOf(1), timeMs = 0)))
        assertEquals(false, s.isOpen(CanEvent(7, 1, intArrayOf(0), timeMs = 0)))
        assertNull(s.isOpen(CanEvent(7, 2, intArrayOf(1), timeMs = 0)))
    }

    @Test fun readsBitInArray() {
        // Ví dụ Focus/Hiworld: 7:1049[6] bit 6 (giá trị 64)
        val s = DoorSignal(7, 1049, index = 6, bit = 6)
        val ints = IntArray(7).also { it[6] = 64 or 8 }
        assertEquals(true, s.isOpen(CanEvent(7, 1049, ints, timeMs = 0)))
        assertNull(s.isOpen(CanEvent(7, 1049, IntArray(3), timeMs = 0)))
    }

    @Test fun csvRoundTrip() {
        val ev = CanEvent(0, 114, intArrayOf(120, 3), floatArrayOf(1.5f), arrayOf("a"), 42)
        val back = CanCsv.parse(CanCsv.format(ev))!!
        assertEquals(ev, back)
    }
}
