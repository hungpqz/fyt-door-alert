package com.fytcan.core.assistant

import com.fytcan.core.Climate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClimatePlanTest {
    /** Trạng thái thật trong log 2026-12-06: bật, AC, gió trong, chân, quạt 2, 24 °C. */
    private val now = Climate.decode(intArrayOf(0xE0, 0x12, 0x30, 0x30))!!

    private fun steps(s: String) = ClimatePlan.plan(s, now).getOrThrow().steps

    @Test fun temp() {
        assertEquals(listOf(ClimateStep("temp_down", 4)), steps("giảm 2 độ"))
        assertEquals(listOf(ClimateStep("temp_up", 2)), steps("tăng nhiệt độ"))
        assertEquals(listOf(ClimateStep("temp_down", 2)), steps("nóng quá"))
        assertEquals(listOf(ClimateStep("temp_up", 2)), steps("lạnh quá"))
        assertEquals(listOf(ClimateStep("temp_down", 2)), steps("đặt 23 độ"))
        assertEquals(listOf(ClimateStep("temp_up", 3)), steps("chỉnh nhiệt độ 25,5 độ"))
    }

    @Test fun fan() {
        assertEquals(listOf(ClimateStep("fan_up", 1)), steps("tăng gió"))
        assertEquals(listOf(ClimateStep("fan_down", 2)), steps("giảm quạt 2 nấc"))
    }

    @Test fun toggles() {
        assertEquals(listOf(ClimateStep("power", 1)), steps("tắt điều hòa"))
        assertTrue(steps("bật điều hòa").isEmpty())
        assertEquals(listOf(ClimateStep("recirc", 1)), steps("lấy gió ngoài"))
        assertTrue(steps("lấy gió trong").isEmpty())
        assertEquals(listOf(ClimateStep("ac", 1)), steps("tắt AC"))
    }

    @Test fun unknown() {
        assertTrue(ClimatePlan.plan("hát một bài", now).isFailure)
    }

    @Test fun unconfirmed() {
        val p = ClimatePlan.plan("giảm 1 độ", now).getOrThrow()
        assertEquals(listOf("temp_down"), ClimatePlan.unconfirmed(p, setOf("fan_up")))
        assertTrue(ClimatePlan.unconfirmed(p, setOf("temp_down")).isEmpty())
    }
}
