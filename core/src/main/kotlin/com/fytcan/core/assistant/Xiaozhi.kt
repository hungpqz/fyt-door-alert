package com.fytcan.core.assistant

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.random.Random

/**
 * Giao thức WebSocket của Xiaozhi (theo tài liệu công khai docs/websocket.md của 78/xiaozhi-esp32;
 * chỉ lấy định dạng thông điệp, không chép mã). Âm thanh: Opus mono, máy gửi 16 kHz khung 60 ms,
 * máy chủ báo tần số của nó trong hello (thường 24 kHz).
 */
object Xiaozhi {
    const val PROTOCOL_VERSION = 1
    const val MIC_RATE = 16_000
    const val FRAME_MS = 60

    private val json = Json { ignoreUnknownKeys = true }

    fun hello(): String = buildJsonObject {
        put("type", "hello")
        put("version", PROTOCOL_VERSION)
        putJsonObject("features") { put("mcp", true) }
        put("transport", "websocket")
        putJsonObject("audio_params") {
            put("format", "opus"); put("sample_rate", MIC_RATE); put("channels", 1); put("frame_duration", FRAME_MS)
        }
    }.toString()

    /** mode: "auto" = máy chủ tự nhận biết lúc người nói xong (VAD), "manual" = máy báo stop. */
    fun listenStart(sessionId: String?, mode: String = "auto") = msg(sessionId, "listen") { put("state", "start"); put("mode", mode) }
    fun listenStop(sessionId: String?) = msg(sessionId, "listen") { put("state", "stop") }
    fun abort(sessionId: String?, reason: String? = null) = msg(sessionId, "abort") { if (reason != null) put("reason", reason) }
    fun mcp(sessionId: String?, payload: JsonObject) = msg(sessionId, "mcp") { put("payload", payload) }

    private fun msg(sessionId: String?, type: String, body: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) = buildJsonObject {
        if (sessionId != null) put("session_id", sessionId)
        put("type", type)
        body()
    }.toString()

    sealed interface ServerMsg {
        data class Hello(val sessionId: String?, val sampleRate: Int, val frameMs: Int, val transport: String?) : ServerMsg
        data class Stt(val text: String) : ServerMsg
        data class Llm(val emotion: String?, val text: String?) : ServerMsg
        data object TtsStart : ServerMsg
        data class TtsSentence(val text: String) : ServerMsg
        data object TtsStop : ServerMsg
        data class Mcp(val payload: JsonObject) : ServerMsg
        data class Alert(val status: String?, val message: String?) : ServerMsg
        data class System(val command: String?) : ServerMsg
        data class Other(val type: String?) : ServerMsg
    }

    fun parse(text: String): ServerMsg? {
        val o = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
        fun s(k: String, src: JsonObject = o) = (src[k] as? JsonPrimitive)?.contentOrNull
        return when (val type = s("type")) {
            "hello" -> {
                val ap = o["audio_params"] as? JsonObject
                ServerMsg.Hello(
                    sessionId = s("session_id"),
                    sampleRate = (ap?.get("sample_rate") as? JsonPrimitive)?.intOrNull ?: 24_000,
                    frameMs = (ap?.get("frame_duration") as? JsonPrimitive)?.intOrNull ?: FRAME_MS,
                    transport = s("transport"),
                )
            }
            "stt" -> ServerMsg.Stt(s("text") ?: "")
            "llm" -> ServerMsg.Llm(s("emotion"), s("text"))
            "tts" -> when (s("state")) {
                "start" -> ServerMsg.TtsStart
                "stop" -> ServerMsg.TtsStop
                "sentence_start" -> ServerMsg.TtsSentence(s("text") ?: "")
                else -> ServerMsg.Other("tts")
            }
            "mcp" -> (o["payload"] as? JsonObject)?.let { ServerMsg.Mcp(it) } ?: ServerMsg.Other("mcp")
            "alert" -> ServerMsg.Alert(s("status"), s("message"))
            "system" -> ServerMsg.System(s("command"))
            else -> ServerMsg.Other(type)
        }
    }
}

/**
 * Bước OTA/kích hoạt (docs/ota.md): POST thông tin máy tới địa chỉ OTA, máy chủ trả cấu hình
 * WebSocket (url + token) và, nếu máy chưa gắn vào tài khoản, một mã kích hoạt 6 số để người dùng
 * nhập ở trang quản lý (xiaozhi.me). Sau đó POST .../activate cho tới khi được 200.
 */
object XiaozhiOta {
    const val DEFAULT_URL = "https://api.tenclass.net/xiaozhi/ota/"
    const val BOARD_TYPE = "doorAlert-android"

    data class Activation(val code: String?, val message: String?, val challenge: String?, val timeoutMs: Long?)
    data class WsConfig(val url: String, val token: String?)
    data class Result(val activation: Activation?, val ws: WsConfig?, val hasMqtt: Boolean)

    private val json = Json { ignoreUnknownKeys = true }

    fun headers(mac: String, clientId: String, appVersion: String, language: String = "vi-VN") = linkedMapOf(
        "Activation-Version" to "1",
        "Device-Id" to mac,
        "Client-Id" to clientId,
        "User-Agent" to "$BOARD_TYPE/$appVersion",
        "Accept-Language" to language,
        "Content-Type" to "application/json",
    )

    fun requestBody(mac: String, clientId: String, appVersion: String, language: String = "vi-VN"): String = buildJsonObject {
        put("version", 2)
        put("language", language)
        put("mac_address", mac)
        put("uuid", clientId)
        put("chip_model_name", "android")
        putJsonObject("application") {
            put("name", "xiaozhi")
            put("version", appVersion)
        }
        putJsonArray("partition_table") {}
        putJsonObject("board") {
            put("type", BOARD_TYPE)
            put("name", "DoorAlert")
            put("mac", mac)
        }
        putJsonObject("protocol") { putJsonObject("features") { put("mcp", true) } }
    }.toString()

    fun parse(text: String): Result {
        val o = json.parseToJsonElement(text) as JsonObject
        fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
        val act = (o["activation"] as? JsonObject)?.let {
            Activation(it.s("code"), it.s("message"), it.s("challenge"), (it["timeout_ms"] as? JsonPrimitive)?.longOrNull)
        }
        val ws = (o["websocket"] as? JsonObject)?.let { w -> w.s("url")?.let { WsConfig(it, w.s("token")) } }
        return Result(act, ws, o["mqtt"] is JsonObject)
    }

    fun activateUrl(otaUrl: String) = if (otaUrl.endsWith("/")) otaUrl + "activate" else "$otaUrl/activate"

    /** Địa chỉ MAC giả, cố định theo máy (bit "locally administered", không trùng card mạng thật). */
    fun randomMac(rnd: Random = Random.Default): String {
        val b = ByteArray(6).also { rnd.nextBytes(it) }
        b[0] = ((b[0].toInt() and 0xFC) or 0x02).toByte()
        return b.joinToString(":") { "%02x".format(it.toInt() and 0xFF) }
    }

    /** Header Authorization: thêm "Bearer " nếu token chưa có khoảng trắng (như firmware gốc). */
    fun authorization(token: String?): String? = token?.takeIf { it.isNotBlank() }?.let { if (' ' in it) it else "Bearer $it" }
}
