package com.fytcan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DoorSpeechTest {
    @Test fun phrases() {
        assertEquals("Cửa tài đang mở", DoorSpeech.phrase(setOf(Door.FRONT_LEFT)))
        assertEquals("Cửa tài, cửa phụ và cốp đang mở", DoorSpeech.phrase(setOf(Door.TRUNK, Door.FRONT_RIGHT, Door.FRONT_LEFT)))
        assertEquals("Chú ý, xe đang chạy. Cốp đang mở", DoorSpeech.phrase(setOf(Door.TRUNK), moving = true))
    }

    @Test fun speaksOnNewDoorAndRepeats() {
        val s = DoorSpeech(repeatMs = 20_000)
        assertEquals("Cửa tài đang mở", s.next(setOf(Door.FRONT_LEFT), true, false, 0))
        assertNull(s.next(setOf(Door.FRONT_LEFT), true, false, 5_000))
        assertEquals("Cửa tài và cốp đang mở", s.next(setOf(Door.FRONT_LEFT, Door.TRUNK), true, false, 6_000))
        assertNull(s.next(setOf(Door.FRONT_LEFT, Door.TRUNK), false, false, 30_000)) // tắt tiếng
        assertEquals("Cửa tài và cốp đang mở", s.next(setOf(Door.FRONT_LEFT, Door.TRUNK), true, false, 30_000))
        assertNull(s.next(emptySet(), true, false, 31_000))
        assertEquals("Cửa tài đang mở", s.next(setOf(Door.FRONT_LEFT), true, false, 32_000))
    }
}
