package com.fytcan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdTest {
    @Test fun decodesCommonPids() {
        assertEquals(1726.0, ElmParser.decode("41 0C 1A F8\r\r>", ObdPids.RPM)!!, 0.01)
        assertEquals(88.0, ElmParser.decode("410580\r>", ObdPids.COOLANT)!!, 0.01)
        assertEquals(60.0, ElmParser.decode("SEARCHING...\r41 0D 3C\r>", ObdPids.SPEED)!!, 0.01)
        assertEquals(14.2, ElmParser.decode("41 42 37 78", ObdPids.MODULE_VOLT)!!, 0.01)
    }

    @Test fun handlesErrorsAndEcho() {
        assertEquals("NO DATA", ElmParser.error("010C\rNO DATA\r>"))
        assertNull(ElmParser.decode("NO DATA\r>", ObdPids.RPM))
        // tiếng vọng lệnh "010C" không bị nhầm là dữ liệu
        assertEquals(1726.0, ElmParser.decode("010C\r41 0C 1A F8\r>", ObdPids.RPM)!!, 0.01)
    }

    @Test fun parsesSupportedBitmask() {
        // BE 3E B8 11: PID 01,03-07,0B-0F,10,11,12,14,1C,20
        val s = ElmParser.supported("41 00 BE 3E B8 11\r>", 0x00)
        assertTrue(s.containsAll(listOf(0x01, 0x04, 0x05, 0x0C, 0x0D, 0x11, 0x20)))
        assertTrue(0x02 !in s && 0x08 !in s && 0x0A !in s)
    }
}
