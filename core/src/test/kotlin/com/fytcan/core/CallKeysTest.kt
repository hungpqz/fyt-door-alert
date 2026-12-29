package com.fytcan.core

import com.fytcan.core.link.LinkMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallKeysTest {
    private fun k(code: Int, st: Int = 1) = RaiseFrame.KeyPress(code, st)

    @Test fun ngheVaGac() {
        val c = CallKeys()
        assertEquals(LinkMessage.ACT_ANSWER, c.onKey(k(82), LinkMessage.CALL_RINGING, 0))
        assertEquals(LinkMessage.ACT_REJECT, c.onKey(k(83), LinkMessage.CALL_RINGING, 10))
        assertEquals(LinkMessage.ACT_HANGUP, CallKeys().onKey(k(83), LinkMessage.CALL_ACTIVE, 0))
        assertEquals(LinkMessage.ACT_HANGUP, CallKeys().onKey(k(83), LinkMessage.CALL_DIALING, 0))
        assertNull(CallKeys().onKey(k(82), LinkMessage.CALL_ACTIVE, 0))   // đang nói: phím nghe không làm gì
    }

    @Test fun khongCoCuocGoiThiPhimChayNhuCu() {
        val c = CallKeys()
        assertFalse(c.owns(82, null)); assertFalse(c.owns(82, LinkMessage.CALL_NONE)); assertFalse(c.owns(5, LinkMessage.CALL_RINGING))
        assertTrue(c.owns(83, LinkMessage.CALL_ACTIVE))
        assertNull(c.onKey(k(82), null, 0))
    }

    @Test fun khungNhanLapLaiChiMotLan() {
        val c = CallKeys()
        assertEquals(LinkMessage.ACT_ANSWER, c.onKey(k(82), LinkMessage.CALL_RINGING, 0))
        assertNull(c.onKey(k(82), LinkMessage.CALL_RINGING, 300))
        assertNull(c.onKey(k(82, 0), LinkMessage.CALL_RINGING, 400))
        assertNull(c.onKey(k(82, 2), LinkMessage.CALL_RINGING, 500))
    }
}
