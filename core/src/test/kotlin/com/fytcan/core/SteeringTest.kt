package com.fytcan.core

import com.fytcan.core.SteerProbe.Pos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SteeringTest {
    private fun frame(angle: Int, counter: Int) =
        intArrayOf(0x00, counter and 0xFF, 0x00, 0x00, 0x80, 0x00, (angle shr 8) and 0xFF, angle and 0xFF)

    @Test fun findsCanAngleAndIgnoresCounter() {
        val r = SteerProbe.Recorder()
        var ctr = 0
        val angles = mapOf(Pos.CENTER to 0x8000, Pos.LEFT to 0x8000 - 4700, Pos.RIGHT to 0x8000 + 4700, Pos.CENTER2 to 0x8003)
        for ((p, a) in angles) repeat(5) { r.addFrame(p, 0x010, frame(a + it, ctr++ * 37)) }
        // Kênh nhiễu: đổi nhưng không theo vô lăng (giữa không nằm giữa).
        for ((p, v) in mapOf(Pos.CENTER to 10, Pos.LEFT to 200, Pos.RIGHT to 100, Pos.CENTER2 to 10)) r.addBox(p, "7:50[0]", v)
        val c = r.analyse()
        assertEquals(c.joinToString { it.text() }, 1, c.size)
        assertEquals("CAN 010 b6-7", c[0].channel)
        assertTrue(c[0].leftIsLower)
        assertTrue(r.report().contains("Hộp Raise: KHÔNG gửi góc lái"))
    }

    @Test fun signedDidAndBox() {
        val r = SteerProbe.Recorder()
        val ecu = SteerProbe.ECUS[0]
        fun s16(v: Int) = intArrayOf((v shr 8) and 0xFF, v and 0xFF)
        for ((p, a) in mapOf(Pos.CENTER to -2, Pos.LEFT to -4700, Pos.RIGHT to 4690)) {
            r.addDid(p, ecu, 0x3302, s16(a))
            r.addBox(p, "7:30[0]", a / 10 + 500)
        }
        val c = r.analyse()
        assertTrue(c.joinToString { it.text() }, c.any { it.channel == "DID 730:3302 b0-1 có dấu" })
        assertTrue(c.any { it.channel == "BOX 7:30[0]" })
        assertTrue(r.report().contains("Hộp Raise CÓ"))
    }

    @Test fun missingPositions() {
        val r = SteerProbe.Recorder()
        r.addBox(Pos.CENTER, "x", 1)
        assertTrue(r.analyse().isEmpty())
        assertTrue(r.report().contains("Chưa đo đủ"))
    }

    @Test fun monitorLines() {
        val (id, d) = ElmCan.monitorLine("010 00 D5 00 00 80 00 80 AA")!!
        assertEquals(0x010, id); assertEquals(8, d.size); assertEquals(0xAA, d[7])
        assertEquals(null, ElmCan.monitorLine("BUFFER FULL"))
        assertEquals(null, ElmCan.monitorLine("201 12 34 <RX ERROR"))
        assertEquals(null, ElmCan.monitorLine("STOPPED"))
    }

    @Test fun didResponses() {
        val ok = ElmCan.did("62 33 02 80 10 \r\r>", 0x3302)
        assertEquals(listOf(0x80, 0x10), (ok as ElmCan.DidResult.Data).bytes.toList())
        val neg = ElmCan.did("7F2231\r", 0x3302)
        assertEquals(0x31, (neg as ElmCan.DidResult.Negative).nrc)
        assertEquals(ElmCan.DidResult.None, ElmCan.did("NO DATA\r", 0x3302))
        val multi = ElmCan.did("014\r0:62F19057463058\r1:58585847433344\r2:41313233343536\r", 0xF190)
        assertEquals(0x57, (multi as ElmCan.DidResult.Data).bytes[0])
    }
}
