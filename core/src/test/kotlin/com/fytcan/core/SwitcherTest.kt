package com.fytcan.core

import com.fytcan.core.SwitchTarget.GAUGES
import com.fytcan.core.SwitchTarget.HOME
import com.fytcan.core.SwitchTarget.MAPS
import com.fytcan.core.SwitchTarget.MUSIC
import org.junit.Assert.assertEquals
import org.junit.Test

class SwitcherTest {
    @Test
    fun cyclesInOrder() {
        val o = SwitchCycle.DEFAULT
        assertEquals(MAPS, SwitchCycle.next(o, HOME))
        assertEquals(GAUGES, SwitchCycle.next(o, MAPS))
        assertEquals(HOME, SwitchCycle.next(o, GAUGES))
    }

    @Test
    fun outsideCycleGoesToFirst() {
        assertEquals(HOME, SwitchCycle.next(SwitchCycle.DEFAULT, null))
        assertEquals(HOME, SwitchCycle.next(SwitchCycle.DEFAULT, MUSIC))
        assertEquals(MAPS, SwitchCycle.next(listOf(MAPS, MUSIC), GAUGES))
    }

    @Test
    fun encodeDecode() {
        assertEquals("HOME,MAPS,MUSIC", SwitchCycle.encode(setOf(MUSIC, HOME, MAPS)))
        assertEquals(listOf(HOME, MAPS, MUSIC), SwitchCycle.decode("HOME,MAPS,MUSIC"))
        assertEquals(SwitchCycle.DEFAULT, SwitchCycle.decode(null))
        assertEquals(SwitchCycle.DEFAULT, SwitchCycle.decode("HOME"))
        assertEquals(listOf(MAPS, GAUGES), SwitchCycle.decode("MAPS, lạ ,GAUGES"))
    }
}
