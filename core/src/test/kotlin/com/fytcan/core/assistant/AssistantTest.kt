package com.fytcan.core.assistant

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class VnTest {
    @Test fun foldsVietnamese() {
        assertEquals("chi duong ve nha", Vn.fold("Chỉ đường về NHÀ!"))
        assertEquals("dang", Vn.fold("Đăng"))
    }

    @Test fun savedPlaceParse() {
        assertEquals(SavedPlace.HOME, SavedPlace.parse("nhà"))
        assertEquals(SavedPlace.WORK, SavedPlace.parse("Công ty"))
        assertEquals(SavedPlace.WORK, SavedPlace.parse("work"))
        assertEquals(SavedPlace.WORK, SavedPlace.parse("cơ quan"))
        assertEquals(SavedPlace.SCHOOL, SavedPlace.parse("trường học"))
        assertNull(SavedPlace.parse("Hồ Gươm"))
    }

    @Test fun navTargetPrefersManualThenMaps() {
        assertEquals("Home", SavedPlace.HOME.navTarget(""))
        assertEquals("Work", SavedPlace.WORK.navTarget(null))
        assertEquals("12 Lê Lợi", SavedPlace.HOME.navTarget(" 12 Lê Lợi "))
        assertNull(SavedPlace.SCHOOL.navTarget(""))
        assertEquals("THPT Lê Quý Đôn", SavedPlace.SCHOOL.navTarget("THPT Lê Quý Đôn"))
    }
}

class AppMatcherTest {
    private val apps = listOf(
        InstalledApp("YouTube", "com.google.android.youtube"),
        InstalledApp("YouTube Music", "com.google.android.apps.youtube.music"),
        InstalledApp("Radio", "com.syu.radio"),
        InstalledApp("Camera hành trình", "com.dvr.cam"),
    )

    @Test fun exactAndFiller() {
        assertEquals("com.syu.radio", AppMatcher.find("mở radio", emptyList(), apps)?.packageName)
        assertEquals("com.google.android.apps.youtube.music", AppMatcher.find("youtube music", emptyList(), apps)?.packageName)
        assertEquals("com.google.android.youtube", AppMatcher.find("Mở app YouTube", emptyList(), apps)?.packageName)
        assertEquals("com.dvr.cam", AppMatcher.find("camera hanh trinh", emptyList(), apps)?.packageName)
    }

    @Test fun customWins() {
        val custom = listOf(CustomCommand("mở camera", "com.custom.cam", "Cam lùi"))
        val m = AppMatcher.find("mở camera", custom, apps)
        assertEquals("com.custom.cam", m?.packageName)
        assertTrue(m!!.custom)
    }

    @Test fun noMatch() {
        assertNull(AppMatcher.find("mở zalo", emptyList(), apps))
    }
}

class CarToolsTest {
    private fun args(vararg p: Pair<String, Any>) = JsonObject(p.associate { (k, v) ->
        k to (if (v is Number) JsonPrimitive(v) else JsonPrimitive(v.toString()))
    })

    @Test fun listHasAllTools() {
        val cfg = AssistantConfig(mapOf(SavedPlace.HOME to "12 Lê Lợi"), listOf(CustomCommand("mở camera", "a.b", "Cam")),
            listOf("Bài đã thích", "Nhạc Trịnh", "Bolero", "Lofi chill", "Mix của tôi", "Tiếp tục nghe"))
        val tools = CarTools.list(cfg)
        val names = tools.map { it.jsonObject["name"]!!.jsonPrimitive.content }
        assertTrue(CarTools.PLAY_SONG in names && CarTools.NAVIGATE_SAVED in names && CarTools.CLIMATE in names)
        val open = tools.first { it.jsonObject["name"]!!.jsonPrimitive.content == CarTools.OPEN_APP }
        assertTrue(open.jsonObject["description"]!!.jsonPrimitive.content.contains("'mở camera' -> Cam"))
        val saved = tools.first { it.jsonObject["name"]!!.jsonPrimitive.content == CarTools.NAVIGATE_SAVED }
        assertTrue(saved.jsonObject["description"]!!.jsonPrimitive.content.contains("Available now: home, work"))
        // Firmware gốc giới hạn 8000 byte cho một trang tools/list.
        assertTrue(tools.toString().length < 8000)
    }

    @Test fun parses() {
        assertEquals(CarCommand.PlaySong("Lạc trôi"), CarTools.parse(CarTools.PLAY_SONG, args("query" to " Lạc trôi ")).getOrThrow())
        assertEquals(CarCommand.FmRadio(FmAction.TUNE, 9560), CarTools.parse(CarTools.FM, args("action" to "tune", "frequency" to "95.6 MHz")).getOrThrow())
        assertEquals(CarCommand.FmRadio(FmAction.TUNE, 9560), CarTools.parse(CarTools.FM, args("action" to "on", "frequency" to "95,6")).getOrThrow())
        assertEquals(CarCommand.FmRadio(FmAction.NEXT, null), CarTools.parse(CarTools.FM, args("action" to "next")).getOrThrow())
        assertEquals(CarCommand.FmRadio(FmAction.TUNE, 9560), CarTools.parse(CarTools.RADIO, args("station" to "95.6")).getOrThrow())
        assertTrue(CarTools.parse(CarTools.FM, args("action" to "tune")).isFailure)
        assertEquals(CarCommand.FmRadio(FmAction.TUNE, 9560), CarTools.parse(CarTools.RADIO, args("station" to "FM 95.6 MHz")).getOrThrow())
        assertTrue(CarTools.parse(CarTools.RADIO, args("station" to "VOH 95.6")).getOrThrow() is CarCommand.PlayRadio)
        assertEquals(CarCommand.Navigate("Bến Thành"), CarTools.parse(CarTools.NAVIGATE, args("destination" to "Bến Thành")).getOrThrow())
        assertEquals(CarCommand.NavigateSaved(SavedPlace.HOME), CarTools.parse(CarTools.NAVIGATE, args("destination" to "nhà")).getOrThrow())
        assertEquals(CarCommand.NavigateSaved(SavedPlace.SCHOOL), CarTools.parse(CarTools.NAVIGATE_SAVED, args("place" to "school")).getOrThrow())
        assertEquals(CarCommand.SetVolume(100), CarTools.parse(CarTools.SET_VOLUME, args("volume" to 150)).getOrThrow())
        assertEquals(CarCommand.SetVolume(40, true), CarTools.parse(CarTools.SET_VOLUME, args("volume" to "40%")).getOrThrow())
        assertEquals(CarCommand.SetVolume(20, false), CarTools.parse(CarTools.SET_VOLUME, args("volume" to 20)).getOrThrow())
        assertEquals(CarCommand.SetVolume(50, true), CarTools.parse(CarTools.SET_VOLUME, args("volume" to 50, "percent" to "true")).getOrThrow())
        assertEquals(CarCommand.ChangeVolume(-1), CarTools.parse(CarTools.CHANGE_VOLUME, args("delta" to -10)).getOrThrow())
        assertEquals(CarCommand.ChangeVolume(1), CarTools.parse(CarTools.CHANGE_VOLUME, null).getOrThrow())
        assertEquals(CarCommand.ChangeVolume(-2), CarTools.parse(CarTools.CHANGE_VOLUME, args("times" to -2)).getOrThrow())
        assertEquals(CarCommand.ChangeVolume(3), CarTools.parse(CarTools.CHANGE_VOLUME, args("times" to 9)).getOrThrow())
        assertEquals(CarCommand.OpenYoutube(null), CarTools.parse(CarTools.YOUTUBE, null).getOrThrow())
        assertEquals(CarCommand.Media(MediaAction.NEXT), CarTools.parse(CarTools.MEDIA, args("action" to "next")).getOrThrow())
        assertEquals(CarCommand.Climate("giảm 2 độ"), CarTools.parse(CarTools.CLIMATE, args("request" to "giảm 2 độ")).getOrThrow())
        assertEquals(CarCommand.PlayPlaylist("Nhạc Trịnh"), CarTools.parse(CarTools.PLAYLIST, args("name" to "Nhạc Trịnh")).getOrThrow())
        assertEquals(CarCommand.Mute(false), CarTools.parse(CarTools.MUTE, args("mute" to "off")).getOrThrow())
        assertEquals(CarCommand.Nearby("cây xăng"), CarTools.parse(CarTools.NEARBY, args("what" to "cây xăng")).getOrThrow())
        assertEquals(CarCommand.SavePlace(SavedPlace.HOME, "12 Láng Hạ"),
            CarTools.parse(CarTools.SAVE_PLACE, args("place" to "home", "address" to "12 Láng Hạ")).getOrThrow())
        assertEquals(CarCommand.Screen(ScreenAction.NIGHT_ON), CarTools.parse(CarTools.SCREEN, args("action" to "night_on")).getOrThrow())
    }

    @Test fun parseErrors() {
        assertTrue(CarTools.parse(CarTools.PLAY_SONG, null).isFailure)
        assertTrue(CarTools.parse("self.unknown", null).isFailure)
        assertTrue(CarTools.parse(CarTools.MEDIA, args("action" to "explode")).isFailure)
    }

    @Test fun endsConversation() {
        assertTrue(CarCommand.PlaySong("x").endsConversation())
        assertFalse(CarCommand.CarStatus.endsConversation())
        assertFalse(CarCommand.ChangeVolume(1).endsConversation())
    }
}

class McpServerTest {
    private val ran = ArrayList<CarCommand>()
    private val server = McpServer({ AssistantConfig() }, { ran += it; ToolResult("ok") })
    private fun req(s: String) = Json.parseToJsonElement(s).jsonObject

    @Test fun legacyFlow() = runTest {
        val init = server.handle(req("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2024-11-05"}}"""))!!
        assertEquals("2024-11-05", init["result"]!!.jsonObject["protocolVersion"]!!.jsonPrimitive.content)
        assertNull(server.handle(req("""{"jsonrpc":"2.0","method":"notifications/initialized"}""")))
        val list = server.handle(req("""{"jsonrpc":"2.0","id":"list-1","method":"tools/list","params":{}}"""))!!
        assertEquals("list-1", list["id"]!!.jsonPrimitive.content)
        assertTrue((list["result"]!!.jsonObject["tools"] as JsonArray).size >= 9)
        val call = server.handle(req("""{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"self.music.play_song","arguments":{"query":"Hà Nội mùa thu"}}}"""))!!
        val res = call["result"]!!.jsonObject
        assertEquals("ok", res["content"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content)
        assertEquals(false, res["isError"]!!.jsonPrimitive.content.toBoolean())
        assertEquals(listOf<CarCommand>(CarCommand.PlaySong("Hà Nội mùa thu")), ran)
    }

    @Test fun discoverFallsBackToLegacy() = runTest {
        val r = server.handle(req("""{"jsonrpc":"2.0","id":10000,"method":"server/discover","params":{}}"""))!!
        assertEquals(-32601, r["error"]!!.jsonObject["code"]!!.jsonPrimitive.content.toInt())
    }

    @Test fun badCallIsToolError() = runTest {
        val r = server.handle(req("""{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"self.music.play_song","arguments":{}}}"""))!!
        assertEquals(true, r["result"]!!.jsonObject["isError"]!!.jsonPrimitive.content.toBoolean())
        assertTrue(ran.isEmpty())
    }
}

class XiaozhiTest {
    @Test fun helloShape() {
        val o = Json.parseToJsonElement(Xiaozhi.hello()).jsonObject
        assertEquals("hello", o["type"]!!.jsonPrimitive.content)
        assertEquals("websocket", o["transport"]!!.jsonPrimitive.content)
        assertEquals(16000, o["audio_params"]!!.jsonObject["sample_rate"]!!.jsonPrimitive.content.toInt())
        assertEquals("true", o["features"]!!.jsonObject["mcp"]!!.jsonPrimitive.content)
    }

    @Test fun listenAndAbort() {
        val l = Json.parseToJsonElement(Xiaozhi.listenStart("s1")).jsonObject
        assertEquals("s1", l["session_id"]!!.jsonPrimitive.content)
        assertEquals("start", l["state"]!!.jsonPrimitive.content)
        assertEquals("auto", l["mode"]!!.jsonPrimitive.content)
        assertNull(Json.parseToJsonElement(Xiaozhi.abort(null)).jsonObject["session_id"])
    }

    @Test fun parsesServer() {
        val h = Xiaozhi.parse("""{"type":"hello","transport":"websocket","session_id":"abc","audio_params":{"format":"opus","sample_rate":24000,"channels":1,"frame_duration":60}}""")
        assertEquals(Xiaozhi.ServerMsg.Hello("abc", 24000, 60, "websocket"), h)
        assertEquals(Xiaozhi.ServerMsg.Stt("xin chào"), Xiaozhi.parse("""{"type":"stt","text":"xin chào"}"""))
        assertEquals(Xiaozhi.ServerMsg.TtsStart, Xiaozhi.parse("""{"type":"tts","state":"start"}"""))
        assertEquals(Xiaozhi.ServerMsg.TtsSentence("Chào anh"), Xiaozhi.parse("""{"type":"tts","state":"sentence_start","text":"Chào anh"}"""))
        assertEquals(Xiaozhi.ServerMsg.TtsStop, Xiaozhi.parse("""{"type":"tts","state":"stop"}"""))
        assertTrue(Xiaozhi.parse("""{"type":"mcp","payload":{"jsonrpc":"2.0","id":1,"method":"tools/list"}}""") is Xiaozhi.ServerMsg.Mcp)
        assertNull(Xiaozhi.parse("not json"))
    }

    @Test fun otaParse() {
        val r = XiaozhiOta.parse("""{"server_time":{"timestamp":1},"activation":{"code":"123456","message":"xiaozhi.me\n123456","challenge":"c1","timeout_ms":30000},"websocket":{"url":"wss://api.tenclass.net/xiaozhi/v1/","token":"tok"},"firmware":{"version":"1.0.0","url":""}}""")
        assertEquals("123456", r.activation?.code)
        assertEquals("c1", r.activation?.challenge)
        assertEquals(XiaozhiOta.WsConfig("wss://api.tenclass.net/xiaozhi/v1/", "tok"), r.ws)
        val bound = XiaozhiOta.parse("""{"websocket":{"url":"wss://x/"}}""")
        assertNull(bound.activation)
        assertNull(bound.ws?.token)
    }

    @Test fun otaHelpers() {
        assertEquals("https://a/xiaozhi/ota/activate", XiaozhiOta.activateUrl("https://a/xiaozhi/ota/"))
        assertEquals("https://a/ota/activate", XiaozhiOta.activateUrl("https://a/ota"))
        val mac = XiaozhiOta.randomMac(Random(1))
        assertTrue(Regex("([0-9a-f]{2}:){5}[0-9a-f]{2}").matches(mac))
        assertEquals(2, mac.substring(0, 2).toInt(16) and 0x03)
        assertEquals("Bearer abc", XiaozhiOta.authorization("abc"))
        assertEquals("Token abc", XiaozhiOta.authorization("Token abc"))
        assertNull(XiaozhiOta.authorization(""))
        val body = Json.parseToJsonElement(XiaozhiOta.requestBody(mac, "u-1", "0.7.0")).jsonObject
        assertEquals("u-1", body["uuid"]!!.jsonPrimitive.content)
        assertNotNull(body["board"])
    }
}

class OpusTest {
    @Test fun roundTrip() {
        val enc = OpusFrameEncoder()
        val dec = OpusFrameDecoder(16_000)
        assertEquals(960, enc.frameSamples)
        var decoded = 0
        repeat(10) { f ->
            val pcm = ShortArray(960) { i -> (8000 * sin(2 * PI * 440 * (f * 960 + i) / 16000.0)).toInt().toShort() }
            val pkt = enc.encode(pcm)
            assertTrue(pkt.isNotEmpty() && pkt.size < 400)
            decoded += dec.decode(pkt).size
        }
        assertEquals(9600, decoded)
    }

    @Test fun decodes24k() {
        // Máy chủ thường gửi 24 kHz: giải mã gói 24 kHz khung 60 ms.
        val enc = OpusFrameEncoder(24_000, 60)
        val dec = OpusFrameDecoder(24_000)
        val out = dec.decode(enc.encode(ShortArray(1440)))
        assertEquals(1440, out.size)
    }
}
