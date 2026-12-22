package com.fytcan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardTest {
    private val rpmPid = ObdPids.RPM.pid
    private val coolPid = ObdPids.COOLANT.pid
    private val speedPid = ObdPids.SPEED.pid

    @Test fun freshObdWinsOverCan() {
        val obd = mapOf(speedPid to (52.0 to 10_000L), rpmPid to (2100.0 to 10_000L))
        val d = Dashboard.build(obd, true, true, canSpeed = 50.0, canVoltage = 14.1, reverse = null, openDoors = emptySet(), nowMs = 11_000)
        assertEquals(DashValue(52.0), d.speed)
        assertEquals("OBD", d.speedSource)
        assertEquals(DashValue(2100.0), d.rpm)
        assertEquals(DashValue(14.1), d.voltage)
        assertEquals(true, d.engineOn as Any?)
        assertFalse(d.reverse)
    }

    @Test fun oldValuesAreKeptButMarkedStale() {
        // Vòng tua (nhanh) cũ 4 s → vàng; nước làm mát (chậm) cũ 10 s → vẫn mới.
        val obd = mapOf(rpmPid to (900.0 to 0L), coolPid to (88.0 to -6_000L), speedPid to (40.0 to 0L))
        val d = Dashboard.build(obd, true, true, canSpeed = 38.0, canVoltage = null, reverse = null, openDoors = emptySet(), nowMs = 4_000)
        assertEquals(DashValue(900.0, stale = true), d.rpm)
        assertEquals(DashValue(88.0, stale = false), d.coolant)
        // OBD tốc độ đã cũ → dùng CAN.
        assertEquals("CAN", d.speedSource)
        assertEquals(DashValue(38.0), d.speed)
    }

    @Test fun obdDisconnectedHoldsThenDrops() {
        val obd = mapOf(rpmPid to (800.0 to 0L))
        val held = Dashboard.build(obd, false, true, null, null, null, emptySet(), nowMs = 30_000)
        assertEquals(DashValue(800.0, stale = true), held.rpm)
        val gone = Dashboard.build(obd, false, true, null, null, null, emptySet(), nowMs = 61_000)
        assertNull(gone.rpm)
    }

    @Test fun canLostIsStaleAndEngineFromVoltage() {
        val d = Dashboard.build(emptyMap(), false, false, canSpeed = 30.0, canVoltage = 12.4, reverse = true,
            openDoors = setOf(Door.TRUNK), nowMs = 0)
        assertEquals(DashValue(30.0, stale = true), d.speed)
        assertEquals(false, d.engineOn as Any?)
        assertTrue(d.reverse)
        assertEquals(setOf(Door.TRUNK), d.openDoors)
    }

    @Test fun nothingKnown() {
        val d = Dashboard.build(emptyMap(), false, false, null, null, null, emptySet(), 0)
        assertNull(d.speed); assertNull(d.speedSource); assertNull(d.engineOn)
    }

    @Test fun fractionAndLevels() {
        assertEquals(0.5f, Dashboard.fraction(110.0, 220.0), 0.001f)
        assertEquals(1f, Dashboard.fraction(300.0, 220.0), 0.001f)
        assertEquals(0f, Dashboard.fraction(null, 220.0), 0.001f)
        assertEquals(0, Dashboard.voltLevel(11.8)); assertEquals(1, Dashboard.voltLevel(12.6)); assertEquals(2, Dashboard.voltLevel(15.0))
        assertEquals(0, Dashboard.coolantLevel(40.0)); assertEquals(1, Dashboard.coolantLevel(90.0)); assertEquals(2, Dashboard.coolantLevel(108.0))
    }

    @Test fun gpsSpeedWhenNoFreshObd() {
        val gps = 47.0 to 10_000L
        // Không có OBD: dùng GPS.
        val a = Dashboard.build(emptyMap(), false, false, null, null, null, emptySet(), 11_000, gpsSpeed = gps)
        assertEquals(DashValue(47.0), a.speed)
        assertEquals("GPS", a.speedSource)
        // OBD mới thắng GPS.
        val obd = mapOf(speedPid to (52.0 to 10_500L))
        val b = Dashboard.build(obd, true, false, null, null, null, emptySet(), 11_000, gpsSpeed = gps)
        assertEquals("OBD", b.speedSource)
        // GPS cũ (> 3 s) nhường CAN.
        val c = Dashboard.build(emptyMap(), false, true, 30.0, null, null, emptySet(), 20_000, gpsSpeed = gps)
        assertEquals("CAN", c.speedSource)
        // GPS quá 60 s thì bỏ.
        val d = Dashboard.build(emptyMap(), false, false, null, null, null, emptySet(), 80_000, gpsSpeed = gps)
        assertNull(d.speed)
    }

    @Test fun doorsUnknownWithoutCan() {
        val off = Dashboard.build(emptyMap(), false, false, null, null, null, emptySet(), 0)
        assertEquals(false, off.doorsKnown)
        val on = Dashboard.build(emptyMap(), false, true, null, null, null, emptySet(), 0)
        assertEquals(true, on.doorsKnown)
    }
}
