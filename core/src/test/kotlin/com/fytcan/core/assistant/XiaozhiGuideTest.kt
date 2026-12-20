package com.fytcan.core.assistant

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class XiaozhiGuideTest {
    @Test
    fun guideToolsExist() {
        val names = CarTools.list(AssistantConfig()).map { it.jsonObject["name"]!!.jsonPrimitive.content }.toSet()
        for (t in XiaozhiGuide.tools) assertTrue("thiếu công cụ $t", t in names)
        assertTrue(XiaozhiGuide.GROUPS.all { it.examples.isNotEmpty() })
    }

    @Test
    fun parseNetwork() {
        val r = CarTools.parse(CarTools.NETWORK, JsonObject(mapOf("action" to JsonPrimitive("hotspot_on"))))
        assertEquals(CarCommand.Network(NetAction.HOTSPOT_ON), r.getOrThrow())
        assertTrue(CarTools.parse(CarTools.NETWORK, JsonObject(mapOf("action" to JsonPrimitive("lạ")))).isFailure)
    }
}
