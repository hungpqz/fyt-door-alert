package com.fytcan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertStateMachineTest {
    private val fl = setOf(Door.FRONT_LEFT)

    @Test fun shortBlipDoesNotAlert() {
        val sm = AlertStateMachine()
        sm.update(fl, 0)
        sm.update(emptySet(), 1_000)
        assertFalse(sm.tick(3_000).showOverlay)
    }

    @Test fun alertsAfterDebounceAndClearsAfterClose() {
        val sm = AlertStateMachine()
        sm.update(fl, 0)
        assertFalse(sm.tick(1_400).showOverlay)
        val on = sm.tick(1_500)
        assertTrue(on.showOverlay); assertTrue(on.beep); assertEquals(fl, on.openDoors)
        sm.update(emptySet(), 5_000)
        assertTrue(sm.tick(5_900).showOverlay)
        assertFalse(sm.tick(6_000).showOverlay)
    }

    @Test fun fastBeepWhenMoving() {
        val sm = AlertStateMachine()
        sm.update(fl, 0)
        assertEquals(2_000L, sm.tick(2_000).beepIntervalMs)
        sm.setSpeed(30.0)
        assertEquals(500L, sm.tick(2_100).beepIntervalMs)
    }

    @Test fun muteSilencesFor60sButKeepsOverlay() {
        val sm = AlertStateMachine()
        sm.update(fl, 0); sm.tick(2_000)
        val muted = sm.mute(2_000)
        assertTrue(muted.showOverlay); assertFalse(muted.beep)
        assertFalse(sm.tick(61_999).beep)
        assertTrue(sm.tick(62_000).beep)
    }
}
