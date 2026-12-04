package com.fytcan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RaiseFramesTest {
    private fun frame(cmd: Int, vararg data: Int): IntArray {
        val sum = (cmd + data.size + data.sum()) and 0xFF
        return intArrayOf(0x2E, cmd, data.size, *data, 0xFF - sum)
    }

    @Test fun parsesKeyPress() {
        val f = RaiseFrame.parse(frame(0x20, 84, 1)).single()
        assertTrue(f.checksumOk)
        assertEquals(RaiseFrame.KeyPress(84, 1), f.key())
        assertEquals("Phím 84 nhấn", f.describe())
    }

    @Test fun parsesTwoFramesAndSkipsEmpty() {
        val bytes = intArrayOf(255, 255) + frame(0x26, 26, 12, 4, 21, 7, 0) + frame(0x24, 64, 0, 19, 0, 0, 19, 192)
        val fs = RaiseFrame.parse(bytes)
        assertEquals(listOf(0x26, 0x24), fs.map { it.cmd })
        assertTrue(fs.all { it.checksumOk })
        assertEquals("Đồng hồ xe 2026-12-04 21:07", fs[0].describe())
    }

    @Test fun badChecksumIsFlagged() {
        val b = frame(0x20, 1, 1); b[b.size - 1] = 0
        assertEquals(false, RaiseFrame.parse(b).single().checksumOk)
    }
}
