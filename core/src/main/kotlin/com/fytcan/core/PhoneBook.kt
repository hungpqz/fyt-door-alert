package com.fytcan.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Danh sách điện thoại màn xe nhớ để nhận tin / cuộc gọi Zalo ("Zalo qua xe").
 * Mỗi máy có mã ghép nối 12 số riêng (mã cũng là khóa mã hóa), Bluetooth tùy chọn.
 * Xe thử nối mọi máy đã lưu cùng lúc, máy nào có trong xe thì nối được máy đó.
 */
data class PairedPhone(val id: String, val name: String, val code: String, val btAddress: String? = null, val btName: String? = null)

object PhoneBook {
    const val MAX = 5
    private val JSON = Json { ignoreUnknownKeys = true }

    fun encode(list: List<PairedPhone>): String = buildJsonArray {
        for (p in list) add(buildJsonObject {
            put("id", JsonPrimitive(p.id)); put("name", JsonPrimitive(p.name)); put("code", JsonPrimitive(p.code))
            p.btAddress?.let { put("bt", JsonPrimitive(it)) }
            p.btName?.let { put("btName", JsonPrimitive(it)) }
        })
    }.toString()

    /** Đọc danh sách; mục hỏng hoặc trùng mã bị bỏ. */
    fun decode(s: String?): List<PairedPhone> {
        if (s.isNullOrBlank()) return emptyList()
        val arr = runCatching { JSON.parseToJsonElement(s) as? JsonArray }.getOrNull() ?: return emptyList()
        val out = ArrayList<PairedPhone>()
        for (e in arr) {
            val o = e as? JsonObject ?: continue
            fun str(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull
            val code = str("code")?.takeIf { c -> c.length == 12 && c.all { it in '0'..'9' } } ?: continue
            if (out.any { it.code == code }) continue
            out += PairedPhone(str("id") ?: code, str("name")?.takeIf { it.isNotBlank() } ?: defaultName(out), code, str("bt"), str("btName"))
        }
        return out.take(MAX)
    }

    /** Bản cũ chỉ nhớ một máy (code, bt_address, bt_name riêng lẻ): chuyển thành danh sách một máy. */
    fun migrate(code: String?, btAddress: String?, btName: String?): List<PairedPhone> {
        val c = code?.takeIf { it.length == 12 && it.all { ch -> ch in '0'..'9' } } ?: return emptyList()
        return listOf(PairedPhone(c, btName ?: "Điện thoại 1", c, btAddress, btName))
    }

    fun defaultName(existing: List<PairedPhone>): String {
        var n = existing.size + 1
        while (existing.any { it.name == "Điện thoại $n" }) n++
        return "Điện thoại $n"
    }

    /** Thêm máy mới; trùng mã thì chỉ đổi tên. Null nếu đã đủ [MAX] máy. */
    fun add(list: List<PairedPhone>, name: String, code: String, id: String): List<PairedPhone>? {
        val n = name.trim().ifEmpty { defaultName(list) }
        list.indexOfFirst { it.code == code }.takeIf { it >= 0 }?.let { i ->
            return list.toMutableList().also { it[i] = it[i].copy(name = n) }
        }
        if (list.size >= MAX) return null
        return list + PairedPhone(id, n, code)
    }

    fun update(list: List<PairedPhone>, id: String, f: (PairedPhone) -> PairedPhone) = list.map { if (it.id == id) f(it) else it }
    fun remove(list: List<PairedPhone>, id: String) = list.filterNot { it.id == id }
}
