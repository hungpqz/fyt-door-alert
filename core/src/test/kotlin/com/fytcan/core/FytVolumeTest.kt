package com.fytcan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FytVolumeTest {
    @Test fun valid() {
        for (v in intArrayOf(-1, -2, -3, -4, 0, 15, 40, 60)) assertTrue(FytVolume.isValid(intArrayOf(v)))
        assertFalse(FytVolume.isValid(intArrayOf(-5)))   // VOL_MUTE_SWITCH không cho
        assertFalse(FytVolume.isValid(intArrayOf(-6)))   // VOL_SHOW_UI không cho
        assertFalse(FytVolume.isValid(intArrayOf(61)))
        assertFalse(FytVolume.isValid(intArrayOf(1, 2)))
        assertFalse(FytVolume.isValid(IntArray(0)))
    }

    @Test fun mapping() {
        assertEquals(20, FytVolume.levelOf(50, 40))
        assertEquals(40, FytVolume.levelOf(120, 40))
        assertEquals(4, FytVolume.stepsOf(10, 40))
        assertEquals(1, FytVolume.stepsOf(1, 40))
        assertEquals(-1, FytVolume.stepsOf(-1, 40))
        assertEquals(0, FytVolume.stepsOf(0, 40))
        assertEquals(20, FytVolume.setTarget(20, false, 40))
        assertEquals(20, FytVolume.setTarget(50, true, 40))
        assertEquals(40, FytVolume.setTarget(90, false, 40))
        assertEquals(1, FytVolume.clampStep(0)); assertEquals(5, FytVolume.clampStep(9))
        assertEquals(10, FytVolume.percentOf(4, 40))
        assertEquals(0, FytVolume.target(2, -5, 40))
        assertEquals(40, FytVolume.target(38, 5, 40))
    }
}
