package com.fytcan.core.assistant

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Kết quả một lệnh, [text] là câu AI sẽ dựa vào để trả lời người dùng. */
data class ToolResult(val text: String, val isError: Boolean = false)

/**
 * App là "MCP server" (giống firmware Xiaozhi): máy chủ Xiaozhi hỏi danh sách công cụ rồi gọi công cụ.
 * Nói theo bản giao thức 2024-11-05 (initialize → tools/list → tools/call). Bản mới 2026-07-28 bắt đầu
 * bằng server/discover: trả -32601 để máy chủ tự quay về bản cũ, đúng như tài liệu mcp-protocol.md mô tả.
 */
class McpServer(
    private val config: () -> AssistantConfig,
    private val execute: suspend (CarCommand) -> ToolResult,
    private val name: String = "DoorAlert",
    private val version: String = "1",
) {
    /** Lệnh vừa chạy gần nhất (để màn hình/overlay hiện). */
    var lastCommand: CarCommand? = null
        private set

    /** Xử lý payload JSON-RPC. Trả null với thông báo (không có id) vì không cần trả lời. */
    suspend fun handle(payload: JsonObject): JsonObject? {
        val id = payload["id"]
        val method = (payload["method"] as? JsonPrimitive)?.contentOrNull
        if (method == null) return null // là phản hồi hoặc rác: bỏ qua
        if (id == null || id is JsonNull) return null // notification, vd notifications/initialized
        val params = payload["params"] as? JsonObject
        return when (method) {
            "initialize" -> ok(id, buildJsonObject {
                put("protocolVersion", "2024-11-05")
                putJsonObject("capabilities") { putJsonObject("tools") {} }
                putJsonObject("serverInfo") { put("name", name); put("version", version) }
            })
            "tools/list" -> ok(id, buildJsonObject { put("tools", CarTools.list(config())) })
            "tools/call" -> {
                val toolName = (params?.get("name") as? JsonPrimitive)?.contentOrNull
                    ?: return error(id, -32602, "Missing tool name")
                val args = params["arguments"] as? JsonObject
                val res = CarTools.parse(toolName, args).fold(
                    onSuccess = { cmd ->
                        lastCommand = cmd
                        runCatching { execute(cmd) }.getOrElse { ToolResult("Lỗi khi chạy lệnh: ${it.message}", true) }
                    },
                    onFailure = { ToolResult(it.message ?: "Tham số không hợp lệ", true) },
                )
                ok(id, buildJsonObject {
                    putJsonArray("content") { add(buildJsonObject { put("type", "text"); put("text", res.text) }) }
                    put("isError", res.isError)
                })
            }
            "ping" -> ok(id, buildJsonObject {})
            else -> error(id, -32601, "Method not found: $method")
        }
    }

    private fun ok(id: JsonElement, result: JsonObject) = buildJsonObject {
        put("jsonrpc", "2.0"); put("id", id); put("result", result)
    }

    private fun error(id: JsonElement, code: Int, msg: String) = buildJsonObject {
        put("jsonrpc", "2.0"); put("id", id)
        putJsonObject("error") { put("code", code); put("message", msg) }
    }
}
