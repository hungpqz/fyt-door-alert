package com.fytcan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickLearnTest {
    private fun ev(m: Int, c: Int, v: Int, t: Long) = CanEvent(m, c, intArrayOf(v), timeMs = t)

    @Test fun ignoresNoisyCodesAndFindsDoor() {
        val q = QuickLearn(startMs = 0, observeMs = 3_000)
        q.onEvent(ev(7, 113, 10, 100)); q.onEvent(ev(7, 113, 12, 500))   // tốc độ nhảy = nhiễu
        q.onEvent(ev(7, 2, 0, 600))
        q.onEvent(ev(7, 113, 15, 4_000))
        assertNull(q.result)
        q.onEvent(ev(7, 2, 1, 5_000))
        assertEquals(DoorSignal(7, 2, 0, 0, 1), q.result)
    }

    @Test fun multiBitChangeFromZeroMeansNonZero() {
        val q = QuickLearn(startMs = 0, observeMs = 1_000)
        q.onEvent(ev(7, 5, 0, 10))
        q.onEvent(ev(7, 5, 3, 2_000))
        assertEquals(DoorSignal(7, 5, 0, null, null), q.result)
    }
}
