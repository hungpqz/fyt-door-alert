package com.fytcan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherTest {
    @Test fun fuelBands() {
        assertEquals(FuelBand.GREEN, Fuel.band(100.0))
        assertEquals(FuelBand.GREEN, Fuel.band(50.0))
        assertEquals(FuelBand.YELLOW, Fuel.band(49.9))
        assertEquals(FuelBand.ORANGE, Fuel.band(24.0))
        assertEquals(FuelBand.ORANGE, Fuel.band(10.0))
        assertEquals(FuelBand.RED, Fuel.band(9.9))
    }

    @Test fun smootherUsesMedianOfWindow() {
        val s = FuelSmoother(windowMs = 30_000)
        assertEquals(20.0, s.add(20.0, 0), 0.0)
        assertEquals(15.0, s.add(10.0, 1_000), 0.0)   // trung vị 2 mẫu
        assertEquals(20.0, s.add(21.0, 2_000), 0.0)   // một mẫu lệch không kéo số
        // Sau 30 s các mẫu cũ rơi khỏi cửa sổ.
        assertEquals(8.0, s.add(8.0, 40_000), 0.0)
    }

    @Test fun warnerSpeaksOnceAt10ThenAt5() {
        val w = FuelWarner()
        assertNull(w.update(30.0))
        assertNotNull(w.update(9.0))
        assertNull(w.update(8.5))
        assertNull(w.update(11.0))        // nháy lên 11 % không cảnh báo lại
        assertNull(w.update(9.5))
        assertEquals("Sắp hết xăng, còn 4 phần trăm", w.update(4.2))
        assertNull(w.update(3.0))
        assertNull(w.update(60.0))        // đổ xăng: bắt đầu lại
        assertEquals(0, w.stage)
        assertNotNull(w.update(9.0))
    }

    @Test fun warnerJumpsStraightTo5() {
        val w = FuelWarner()
        assertNotNull(w.update(4.0))
        assertNull(w.update(3.0))
        assertTrue(w.active(4.0))
        assertFalse(w.active(10.0))
    }

    @Test fun dockRoundTrip() {
        val enc = Dock.encode(Dock.DEFAULT)
        assertEquals(Dock.DEFAULT, Dock.decode(enc))
        assertEquals(Dock.DEFAULT, Dock.decode(null))
        val short = Dock.decode("all;;pkg:a|b")
        assertEquals(Dock.SIZE, short.size)
        assertEquals(DockSlot.AllApps, short[0])
        assertEquals(DockSlot.Empty, short[1])
        assertEquals(DockSlot.App(listOf("a", "b")), short[2])
        assertEquals(DockSlot.Empty, short[7])
    }

    @Test fun dockResolvesFirstInstalled() {
        val slot = DockSlot.App(listOf("x", "y", "z"))
        assertEquals("y", Dock.resolve(slot, setOf("y", "z")::contains))
        assertNull(Dock.resolve(slot, emptySet<String>()::contains))
        assertNull(Dock.resolve(DockSlot.AllApps) { true })
        assertTrue(Dock.DEFAULT.none { it is DockSlot.App && it.packages.any { p -> "zalo" in p } })
    }

    @Test fun gridDefaultAndAdd() {
        val g = WidgetGrid()
        assertEquals(3, g.cells.size)
        assertNull(g.add(CellKind.APP_WIDGET, 8, 1, 1))     // mặc định đã kín
        // Thay ô gợi ý Maps bằng widget Maps thật cùng chỗ.
        g.remove(WidgetGrid.MAPS_HINT_ID)
        val c = g.add(CellKind.APP_WIDGET, 7, 2, 2)!!
        assertEquals(2 to 1, c.x to c.y)
    }

    @Test fun mapsHintAddedOnlyWhenFree() {
        val old = WidgetGrid(cells = WidgetGrid.DEFAULT.take(2))
        assertTrue(old.addIfFree(WidgetGrid.MAPS_HINT))
        assertFalse(old.addIfFree(WidgetGrid.MAPS_HINT))      // đã có
        val busy = WidgetGrid(cells = listOf(WidgetCell(CellKind.APP_WIDGET, 9, 3, 2, 1, 1)))
        assertFalse(busy.addIfFree(WidgetGrid.MAPS_HINT))     // chỗ đã có widget khác
    }

    @Test fun gridShrinksToFit() {
        val g = WidgetGrid(cells = listOf(WidgetCell(CellKind.NAV_SHORTCUTS, -1, 0, 0, 4, 2)))
        val c = g.add(CellKind.APP_WIDGET, 5, 4, 2)!!
        assertEquals(WidgetCell(CellKind.APP_WIDGET, 5, 0, 2, 4, 1), c)
    }

    @Test fun gridMoveAndResizeRejectOverlap() {
        val g = WidgetGrid()
        assertFalse(g.change(WidgetGrid.NAV_ID, dy = -1))          // đè ô nhạc
        assertFalse(g.change(WidgetGrid.NAV_ID, dx = 2))           // đè ô Maps
        g.remove(WidgetGrid.MAPS_HINT_ID)
        assertTrue(g.change(WidgetGrid.NAV_ID, dx = 2))            // sang phải
        assertFalse(g.change(WidgetGrid.NAV_ID, dx = 1))           // ra ngoài lưới
        assertTrue(g.change(WidgetGrid.NAV_ID, dw = -1, dh = -1))
        g.remove(WidgetGrid.MUSIC_HINT_ID)
        assertEquals(1, g.cells.size)
        val back = WidgetGrid.decode(g.encode())
        assertEquals(g.cells, back.cells)
    }

    @Test fun gridDropsCellsOutsideOnDecode() {
        val g = WidgetGrid.decode("APP_WIDGET,3,3,0,2,1;BAD;NAV_SHORTCUTS,-1,0,0,1,1")
        assertEquals(listOf(WidgetCell(CellKind.NAV_SHORTCUTS, -1, 0, 0, 1, 1)), g.cells)
    }

    @Test fun spanAndNightAuto() {
        assertEquals(4, WidgetGrid.span(250, 70, 4))
        assertEquals(1, WidgetGrid.span(40, 110, 3))
        assertEquals(3, WidgetGrid.span(900, 110, 3))
        assertFalse(NightAuto.shouldEnter(0, 0, 10_000_000))
        assertFalse(NightAuto.shouldEnter(5, 0, 299_999))
        assertTrue(NightAuto.shouldEnter(5, 0, 300_000))
    }

    @Test
    fun widgetFit() {
        assertEquals(WidgetFit.Result.FITS, WidgetFit.check(300, 200, 440, 400))
        assertEquals(WidgetFit.Result.TOO_WIDE, WidgetFit.check(500, 200, 440, 400))
        assertEquals(WidgetFit.Result.TOO_TALL, WidgetFit.check(300, 500, 440, 400))
        assertEquals(WidgetFit.Result.TOO_BIG, WidgetFit.check(500, 500, 440, 400))
    }
}
