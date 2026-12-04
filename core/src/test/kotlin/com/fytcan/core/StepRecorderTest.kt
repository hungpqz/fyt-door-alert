package com.fytcan.core

import org.junit.Assert.assertEquals
import org.junit.Test

class StepRecorderTest {
    private fun ev(m: Int, c: Int, v: Int, t: Long) = CanEvent(m, c, intArrayOf(v), timeMs = t)

    @Test fun separatesNoiseFromStepChanges() {
        val steps = listOf(ActionStep("idle"), ActionStep("door"), ActionStep("lights"))
        val r = StepRecorder(steps)
        r.onEvent(ev(0, 114, 120, 0)); r.onEvent(ev(7, 1, 0, 0))
        r.start(10)
        r.onEvent(ev(0, 114, 121, 11))           // nhảy khi ngồi yên = nhiễu
        r.next(20)
        r.onEvent(ev(7, 1, 1, 21)); r.onEvent(ev(0, 114, 119, 22))
        r.skip(30)
        r.stop(40)
        val s = r.summary()
        assertEquals(listOf(CanKey(0, 114)), s[0].changed)
        assertEquals(listOf(CanKey(7, 1)), s[1].changed)
        assertEquals(listOf(CanKey(0, 114)), s[1].noisy)
        assertEquals(true, s[1].skipped); assertEquals(false, s[2].skipped)
        assertEquals(40L, s[2].endMs)
    }

    @Test fun collectsKeyPressesFromRaiseFrames() {
        val r = StepRecorder(listOf(ActionStep("keys")))
        r.start(0)
        val f = intArrayOf(0x2E, 0x20, 2, 84, 1, 0xFF - ((0x20 + 2 + 85) and 0xFF))
        r.onEvent(CanEvent(7, 1019, f, timeMs = 1))
        assertEquals(listOf(RaiseFrame.KeyPress(84, 1)), r.summary()[0].keyPresses)
    }
}
