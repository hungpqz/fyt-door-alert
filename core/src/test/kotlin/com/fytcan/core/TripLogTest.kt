package com.fytcan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripLogTest {
    /** Chạy từng giây từ [from] tới [to] (ms), trả về tổng kết đầu tiên (nếu có). */
    private fun run(r: TripRecorder, from: Long, to: Long, on: Boolean?, kmh: Double?, maf: Double? = null, fuel: Double? = null): TripSummary? {
        var out: TripSummary? = null
        var t = from
        while (t <= to) { r.tick(on, kmh, maf, fuel, t)?.let { if (out == null) out = it }; t += 1000 }
        return out
    }

    @Test
    fun startAfterDebounceAndEndOnEngineOff() {
        val r = TripRecorder()
        run(r, 0, 2_000, true, 0.0)
        assertNull("chưa đủ 3 s", r.live)
        run(r, 3_000, 3_000, true, 0.0)
        assertNotNull(r.live)
        assertEquals(0L, r.live!!.startMs)
        // 1 giờ chạy 60 km/h = 60 km.
        run(r, 4_000, 3_604_000, true, 60.0, maf = 10.0)
        // Tắt máy: chưa kết thúc trong 5 s chống nháy.
        assertNull(run(r, 3_605_000, 3_608_000, false, 0.0))
        val s = run(r, 3_609_000, 3_612_000, false, 0.0)
        assertNotNull(s)
        s!!
        assertEquals(60.0, s.km, 0.1)
        assertEquals(60.0, s.avgMovingKmh!!, 0.5)
        assertEquals(60.0, s.maxKmh, 0.0)
        assertEquals(FuelSource.MAF, s.fuelSource)
        // 10 g/s × 3600 s / 14,7 / 745 ≈ 3,29 L.
        assertEquals(3.29, s.fuelL!!, 0.03)
        assertEquals(5.48, s.litersPer100!!, 0.05)
        assertEquals(3_605_000, s.endMs)
        assertNull(r.live)
    }

    @Test
    fun shortOffBlipDoesNotEndTrip() {
        val r = TripRecorder()
        run(r, 0, 10_000, true, 30.0)
        assertNull(run(r, 11_000, 13_000, false, 0.0))
        run(r, 14_000, 20_000, true, 30.0)
        assertNotNull(r.live)
    }

    @Test
    fun unknownEngineStateKeepsTripGoing() {
        val r = TripRecorder()
        run(r, 0, 10_000, true, 30.0)
        assertNull(run(r, 11_000, 60_000, null, 30.0))
        assertNotNull(r.live)
    }

    @Test
    fun fuelFallbacks() {
        // Không có MAF, mức xăng tụt 5 % trên bình 40 L = 2 L.
        val r = TripRecorder(tankL = { 40.0 })
        run(r, 0, 600_000, true, 50.0, fuel = 50.0)
        run(r, 601_000, 602_000, true, 50.0, fuel = 45.0)
        val s = run(r, 603_000, 610_000, false, 0.0)!!
        assertEquals(FuelSource.LEVEL, s.fuelSource)
        assertEquals(2.0, s.fuelL!!, 0.01)

        // Không MAF, mức xăng gần như không đổi: ước theo 7 L/100 km.
        val r2 = TripRecorder(litersPer100 = { 7.0 })
        run(r2, 0, 360_000, true, 100.0, fuel = 50.0)
        val s2 = run(r2, 361_000, 370_000, false, 0.0)!!
        assertEquals(FuelSource.ESTIMATE, s2.fuelSource)
        assertEquals(s2.km * 0.07, s2.fuelL!!, 0.001)
    }

    @Test
    fun idleCountedAndTrivial() {
        val r = TripRecorder()
        run(r, 0, 60_000, true, 0.0)
        val s = run(r, 61_000, 70_000, false, null)!!
        assertEquals(0.0, s.km, 0.0)
        assertTrue(s.idleMs >= 55_000)
        assertTrue(s.trivial)
        assertNull(s.avgMovingKmh)
    }

    @Test
    fun snapshotRoundTripAndStaleRestore() {
        val r = TripRecorder()
        run(r, 0, 100_000, true, 36.0, maf = 5.0, fuel = 60.0)
        val saved = TripRecorder.decode(TripRecorder.encode(r.live))
        assertEquals(r.live, saved)

        // Chạy lại sau 2 phút: tiếp tục chuyến cũ.
        val r2 = TripRecorder()
        assertNull(r2.restore(saved, 220_000))
        assertNotNull(r2.live)

        // Chạy lại sau 1 giờ (đầu FYT ngủ): chuyến cũ kết thúc ở lần cập nhật cuối.
        val r3 = TripRecorder()
        val s = r3.restore(saved, 3_700_000)!!
        assertEquals(100_000, s.endMs)
        assertEquals(1.0, s.km, 0.05)
        assertNull(r3.live)
        assertNull(TripRecorder.decode("rác"))
    }

    @Test
    fun durationText() {
        assertEquals("45 giây", TripRecorder.duration(45_000))
        assertEquals("12 phút", TripRecorder.duration(12 * 60_000))
        assertEquals("1 giờ 05 phút", TripRecorder.duration(65 * 60_000))
    }
}
