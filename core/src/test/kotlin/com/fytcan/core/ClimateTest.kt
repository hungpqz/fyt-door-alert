package com.fytcan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Khung lấy thẳng từ log thật can_1796554453774.csv (Fiesta, 2026-12-06). */
class ClimateTest {
    private fun frame(vararg b: Int): ClimateState {
        val f = RaiseFrame.parse(b).single()
        assertTrue(f.checksumOk)
        assertEquals(RaiseFrame.CMD_AIR, f.cmd)
        return Climate.decode(f.data)!!
    }

    @Test fun normal() {
        val s = frame(0x2E, 0x21, 0x0A, 0xE0, 0x52, 0x2E, 0x2E, 0, 0x1F, 0, 0, 0, 0, 0x27)
        assertTrue(s.power && s.ac && s.recirc)
        assertFalse(s.frontDefrost)
        assertEquals(2, s.fan)
        assertEquals(23.0, s.tempLeft, 0.0)
        assertEquals(23.0, s.tempRight, 0.0)
        assertEquals("mặt + chân", s.modeText())
    }

    @Test fun offStep() {
        val s = frame(0x2E, 0x21, 0x0A, 0x40, 0x12, 0x2E, 0x2E, 0, 0x1F, 0, 0, 0, 0, 0x07)
        assertFalse(s.power)
        assertFalse(s.face)
        assertEquals("Đang tắt", s.summary())
    }

    @Test fun tempAndFan() {
        assertEquals(24.5, frame(0x2E, 0x21, 0x0A, 0xE0, 0x52, 0x31, 0x31, 0, 0x1F, 0, 0, 0, 0, 0x21).tempLeft, 0.0)
        assertEquals(4, frame(0x2E, 0x21, 0x0A, 0xE0, 0x54, 0x2E, 0x2E, 0, 0x1F, 0, 0, 0, 0, 0x25).fan)
    }

    @Test fun recircAndMode() {
        assertFalse(frame(0x2E, 0x21, 0x0A, 0xC0, 0x52, 0x2E, 0x2E, 0, 0x1F, 0, 0, 0, 0, 0x47).recirc)
        val w = frame(0x2E, 0x21, 0x0A, 0xE0, 0x92, 0x2E, 0x2E, 0, 0x1F, 0, 0, 0, 0, 0xE7)
        assertEquals("kính + chân", w.modeText())
        assertEquals("chân", frame(0x2E, 0x21, 0x0A, 0xE0, 0x12, 0x2E, 0x2E, 0, 0x1F, 0, 0, 0, 0, 0x67).modeText())
    }

    @Test fun defrost() {
        val s = frame(0x2E, 0x21, 0x0A, 0xC2, 0x17, 0x39, 0x39, 0, 0x1F, 0, 0, 0, 0, 0x6A)
        assertTrue(s.frontDefrost)
        assertFalse(s.recirc)
        assertEquals(7, s.fan)
        assertEquals(28.5, s.tempLeft, 0.0)
        assertEquals("28,5", Climate.tempText(s.tempLeft))
        assertEquals("23", Climate.tempText(23.0))
    }

    @Test fun shortData() = assertNull(Climate.decode(intArrayOf(1, 2)))

    @Test fun keys() {
        assertTrue(AirKeys.press(AirKeys.FAN_UP).contentEquals(intArrayOf(172, 30)))
        assertTrue(AirKeys.release().contentEquals(intArrayOf(172, 0)))
        assertTrue(runCatching { AirKeys.press(99) }.isFailure)
        for (v in AirSend.entries) assertTrue(v.steps(AirKeys.FAN_UP).all { AirKeys.isValid(it.first) })
        assertEquals(1, AirSend.PRESS_ONLY.steps(AirKeys.FAN_UP).size)
        assertTrue(AirSend.KEY_STATE.steps(AirKeys.AC)[1].first.contentEquals(intArrayOf(172, 2, 0)))
        assertFalse(AirKeys.isValid(intArrayOf(163, 2)))
        assertFalse(AirKeys.isValid(intArrayOf(172, 99)))
        assertEquals(AirSend.PRESS_RELEASE, AirSend.parse(null))
        assertEquals(AirSend.LONG_PRESS, AirSend.parse("LONG_PRESS"))
    }

    @Test fun airTests() {
        val b = frame(0x2E, 0x21, 0x0A, 0xE0, 0x52, 0x2E, 0x2E, 0, 0x1F, 0, 0, 0, 0, 0x27)
        val fan3 = b.copy(fan = 3)
        val up = AirTests.byId("fan_up")!!
        assertEquals(true, AirTests.detected(up, b, fan3))
        assertEquals(AirKeys.FAN_DOWN, AirTests.undoKey(up, b, fan3))
        assertEquals(false, AirTests.detected(up, b, b))
        assertNull(AirTests.undoKey(up, b, b))
        assertNull(AirTests.detected(up, null, b))
        val ac = AirTests.byId("ac")!!
        assertEquals(true, AirTests.detected(ac, b, b.copy(ac = false)))
        assertEquals(AirKeys.AC, AirTests.undoKey(ac, b, b.copy(ac = false)))
        assertEquals(AirTests.ALL.size, AirTests.ALL.map { it.id }.toSet().size)
        assertTrue(AirTests.ALL.all { it.key in AirKeys.ALLOWED && it.undoKey in AirKeys.ALLOWED })
        assertTrue(AirTests.describe(b).startsWith("23 °C · quạt 2"))
    }
}
