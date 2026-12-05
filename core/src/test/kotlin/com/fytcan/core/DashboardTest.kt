package com.fytcan.core

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

class DashboardTest {
    @Test fun obdWinsOverCanAndStaleIsDropped() {
        val obd = mapOf(
            ObdPids.SPEED.pid to (52.0 to 10_000L),
            ObdPids.RPM.pid to (2100.0 to 10_000L),
            ObdPids.COOLANT.pid to (88.0 to 1_000L), // cũ
        )
        val d = Dashboard.build(obd, canSpeed = 50.0, canVoltage = 14.1, reverse = null, openDoors = emptySet(), nowMs = 11_000)
        assertEquals(52.0, d.speed)
        assertEquals("OBD", d.speedSource)
        assertEquals(2100.0, d.rpm)
        assertNull(d.coolant)
        assertEquals(14.1, d.voltage)
        assertEquals(true, d.engineOn as Any?)
        assertFalse(d.reverse)
    }

    @Test fun canOnlyFallsBack() {
        val d = Dashboard.build(emptyMap(), canSpeed = 30.0, canVoltage = 12.4, reverse = true,
            openDoors = setOf(Door.TRUNK), nowMs = 0)
        assertEquals(30.0, d.speed)
        assertEquals("CAN", d.speedSource)
        assertNull(d.rpm)
        assertEquals(false, d.engineOn as Any?)
        assertTrue(d.reverse)
        assertEquals(setOf(Door.TRUNK), d.openDoors)
    }

    @Test fun nothingKnown() {
        val d = Dashboard.build(emptyMap(), null, null, null, emptySet(), 0)
        assertNull(d.speed); assertNull(d.speedSource); assertNull(d.engineOn)
    }

    @Test fun fractionAndLevels() {
        assertEquals(0.5f, Dashboard.fraction(110.0, 220.0), 0.001f)
        assertEquals(1f, Dashboard.fraction(300.0, 220.0), 0.001f)
        assertEquals(0f, Dashboard.fraction(null, 220.0), 0.001f)
        assertEquals(0, Dashboard.voltLevel(11.8)); assertEquals(1, Dashboard.voltLevel(12.6)); assertEquals(2, Dashboard.voltLevel(15.0))
        assertEquals(0, Dashboard.coolantLevel(40.0)); assertEquals(1, Dashboard.coolantLevel(90.0)); assertEquals(2, Dashboard.coolantLevel(108.0))
    }
}
