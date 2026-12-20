package com.fytcan.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinnedStackTest {
    @Test
    fun fytPinnedModeIsInside() {
        assertTrue(PinnedStack.inPinned(6, 0))
        assertFalse(PinnedStack.outsidePinned(6, 0))
        assertFalse(PinnedStack.outsidePinned(2, 0))
    }

    @Test
    fun fullscreenOrOtherDisplayIsOutside() {
        assertTrue(PinnedStack.outsidePinned(1, 0))   // toàn màn hình
        assertTrue(PinnedStack.outsidePinned(6, 3))   // màn ảo khác
        assertFalse(PinnedStack.inPinned(1, 0))
        assertFalse(PinnedStack.outsidePinned(-1, -1)) // không đọc được: không kết luận
    }

    @Test
    fun restartRules() {
        assertTrue(PinnedStack.needsRestart(rectOrAppChanged = false, anyOutside = true, running = true))
        assertTrue(PinnedStack.needsRestart(rectOrAppChanged = true, anyOutside = false, running = true))
        assertFalse(PinnedStack.needsRestart(rectOrAppChanged = false, anyOutside = false, running = true))
        assertFalse(PinnedStack.needsRestart(rectOrAppChanged = true, anyOutside = true, running = false))
    }
}
