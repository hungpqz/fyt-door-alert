package com.fytcan.core

import org.junit.Assert.assertEquals
import org.junit.Test

class MigrateTest {
    @Test fun fixesOldVoltageOffsetAndFillsMissing() {
        val old = Defaults.fiestaRaise().copy(
            voltage = ValueSignal(0, 114, offset = 4.0), reverse = null, rpm = null,
            doors = Defaults.fiestaRaise().doors + (Door.HOOD to null),
        )
        val m = Defaults.migrate(old, 1)
        assertEquals(ValueSignal(0, 114, scale = 0.1), m.voltage)
        assertEquals(DoorSignal(0, 12), m.reverse)
        assertEquals(null, m.rpm)                 // Raise không gửi vòng tua
        assertEquals(null, m.doors[Door.HOOD])   // giữ chỉnh sửa của người dùng
    }

    @Test fun currentSchemaUntouched() {
        val p = Defaults.fiestaRaise().copy(reverse = null)
        assertEquals(p, Defaults.migrate(p, Defaults.SCHEMA))
    }
}
