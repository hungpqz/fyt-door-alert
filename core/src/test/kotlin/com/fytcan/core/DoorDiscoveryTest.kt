package com.fytcan.core

import org.junit.Assert.assertEquals
import org.junit.Test

class DoorDiscoveryTest {
    private val door = CanKey(7, 3)
    private val speed = CanKey(0, 50)

    @Test fun findsCodeThatTogglesThreeTimes() {
        val base = mapOf(door to intArrayOf(0b0000), speed to intArrayOf(0))
        val d = DoorDiscovery(base)
        repeat(3) { i ->
            d.recordOpen(mapOf(door to intArrayOf(0b0100), speed to intArrayOf(10 + i)))
            d.recordClose(mapOf(door to intArrayOf(0b0000), speed to intArrayOf(20 + i)))
        }
        val c = d.candidates()
        assertEquals(1, c.size)
        assertEquals(DoorSignal(7, 3, index = 0, bit = 2, openValue = 1), c.single().toSignal())
    }
}
