package com.fytcan.core

import com.fytcan.core.SwitchTarget.GAUGES
import com.fytcan.core.SwitchTarget.HOME
import com.fytcan.core.SwitchTarget.MAPS
import com.fytcan.core.SwitchTarget.MUSIC
import com.fytcan.core.SwitchTarget.RADIO
import org.junit.Assert.assertEquals
import org.junit.Test

class SwitcherTest {
    @Test
    fun cyclesInOrder() {
        val o = SwitchCycle.DEFAULT
        assertEquals(MAPS, SwitchCycle.next(o, HOME))
        assertEquals(MUSIC, SwitchCycle.next(o, MAPS))
        assertEquals(RADIO, SwitchCycle.next(o, MUSIC))
        assertEquals(GAUGES, SwitchCycle.next(o, RADIO))
        assertEquals(HOME, SwitchCycle.next(o, GAUGES))
    }

    @Test
    fun outsideCycleGoesToFirst() {
        assertEquals(HOME, SwitchCycle.next(SwitchCycle.DEFAULT, null))
        assertEquals(HOME, SwitchCycle.next(listOf(HOME, MAPS, GAUGES), MUSIC))
        assertEquals(MAPS, SwitchCycle.next(listOf(MAPS, MUSIC), GAUGES))
    }

    @Test
    fun panelOrderSkipsHome() {
        assertEquals(listOf(MAPS, MUSIC, RADIO, GAUGES), SwitchCycle.panelOrder(SwitchCycle.DEFAULT))
        assertEquals(listOf(MAPS, GAUGES), SwitchCycle.panelOrder(listOf(HOME, MAPS, GAUGES)))
        assertEquals(listOf(MAPS, MUSIC, RADIO, GAUGES), SwitchCycle.panelOrder(listOf(HOME, MAPS)))
        assertEquals(RADIO, SwitchCycle.next(SwitchCycle.panelOrder(SwitchCycle.DEFAULT), MUSIC))
    }

    @Test
    fun encodeDecode() {
        assertEquals("HOME,MAPS,MUSIC", SwitchCycle.encode(setOf(MUSIC, HOME, MAPS)))
        assertEquals(listOf(HOME, MAPS, MUSIC), SwitchCycle.decode("HOME,MAPS,MUSIC"))
        assertEquals(SwitchCycle.DEFAULT, SwitchCycle.decode(null))
        assertEquals(SwitchCycle.DEFAULT, SwitchCycle.decode("HOME"))
        assertEquals(listOf(MAPS, GAUGES), SwitchCycle.decode("MAPS, lạ ,GAUGES"))
    }

    @Test
    fun upgradeAddsRadioOnce() {
        val old = listOf(HOME, MAPS, MUSIC, GAUGES)
        assertEquals(listOf(HOME, MAPS, MUSIC, RADIO, GAUGES), SwitchCycle.upgrade(old, 1))
        assertEquals(old, SwitchCycle.upgrade(old, SwitchCycle.VERSION))
    }
}
