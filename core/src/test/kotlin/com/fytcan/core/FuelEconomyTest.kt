package com.fytcan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FuelEconomyTest {
    /** Chạy [seconds] giây đều ở [kmh] với lưu lượng xăng [lph]. */
    private fun FuelEconomy.drive(start: Long, seconds: Int, kmh: Double, lph: Double? = null, maf: Double? = null): Long {
        var t = start
        repeat(seconds) { t += 1000; tick(t, kmh, lph, maf) }
        return t
    }

    @Test
    fun learnsFromFuelRate() {
        val f = FuelEconomy()
        f.tick(0, 60.0, 4.2, null)
        // 60 km/h, 4,2 L/h → 7 L/100 km; 1 giờ = 60 km.
        f.drive(0, 3600, 60.0, lph = 4.2)
        assertEquals(60.0, f.km, 0.1)
        assertEquals(7.0, f.litersPer100()!!, 0.01)
        assertEquals("OBD 0x5E", f.source)
    }

    @Test
    fun needsMinimumDistanceAndSkipsGaps() {
        val f = FuelEconomy(minKm = 50.0)
        f.tick(0, 60.0, 4.2, null)
        var t = f.drive(0, 1800, 60.0, lph = 4.2)   // 30 km
        assertNull(f.litersPer100())
        // Mất số 10 phút: không cộng khoảng đó.
        t += 600_000
        f.tick(t, 60.0, 4.2, null)
        assertEquals(30.0, f.km, 0.1)
        f.drive(t, 1800, 60.0, lph = 4.2)
        assertEquals(60.0, f.km, 0.1)
    }

    @Test
    fun mafAndIdleAndWindow() {
        assertEquals(1.0, FuelEconomy.mafToLph(14.7 * 745.0 / 3600.0), 1e-9)
        val f = FuelEconomy(windowKm = 100.0, minKm = 10.0, bucketKm = 10.0)
        f.tick(0, 0.0, null, 1.0)
        // Đứng yên nổ máy: tốn xăng, không thêm km.
        var t = f.drive(0, 600, 0.0, maf = 1.0)
        assertEquals(0.0, f.km, 1e-9)
        assertEquals("MAF", f.source)
        // Chạy 200 km ở 8 L/100 → chỉ giữ ~100 km gần nhất, phần đứng yên rơi khỏi cửa sổ.
        t = f.drive(t, 7200, 100.0, lph = 8.0)
        assertEquals(100.0, f.km, 10.0)
        assertEquals(8.0, f.litersPer100()!!, 0.05)
        // Lưu và đọc lại.
        val g = FuelEconomy(windowKm = 100.0, minKm = 10.0)
        g.restore(f.encode())
        assertEquals(f.km, g.km, 0.01)
        assertEquals(f.litersPer100()!!, g.litersPer100()!!, 0.01)
        g.reset()
        assertNull(g.litersPer100())
    }

    @Test
    fun calibrationAndEffective() {
        assertEquals(1.1, FuelEconomy.calibrationFor(7.7, 7.0)!!, 1e-9)
        assertNull(FuelEconomy.calibrationFor(7.7, null))
        assertNull(FuelEconomy.calibrationFor(50.0, 7.0))
        assertEquals(7.7, FuelEconomy.effective(7.0, 1.1, 6.5), 1e-9)
        assertEquals(6.5, FuelEconomy.effective(null, 1.1, 6.5), 1e-9)
    }
}
