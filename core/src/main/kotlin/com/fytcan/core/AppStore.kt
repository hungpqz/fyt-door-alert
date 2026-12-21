package com.fytcan.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.net.URI

/**
 * Kho ứng dụng: danh sách app cài được lên màn (không cần USB).
 * Danh sách đọc từ apps.json ở trang phát hành công khai của DoorAlert (sửa được mà không build lại app),
 * không tải được thì dùng [DEFAULT]. Mỗi app trỏ tới version.json của nó (versionCode, versionName, notes, apk).
 */
object AppStore {
    data class Entry(
        /** Tên gói (khóa "package" trong apps.json). */
        val pkg: String,
        val name: String,
        val summary: String = "",
        /** Địa chỉ version.json của app. */
        val version: String,
        /** Biểu tượng (emoji) và màu nền ô (#RRGGBB). */
        val icon: String = "📦",
        val color: String = "#0E7490",
    )

    data class Version(
        val versionCode: Long,
        val versionName: String = "",
        val notes: String = "",
        val apk: String = "",
    )

    /** Danh sách có sẵn trong app (dùng khi chưa tải được apps.json). */
    val DEFAULT = listOf(
        Entry(
            pkg = "com.fytcan.radio",
            name = "Radio Việt",
            summary = "Nghe VOV, VOH, đài tỉnh và bản tin đọc thành tiếng; màn tối có đồng hồ, thời tiết, giá vàng.",
            version = "https://github.com/hungpqz/fyt-radio/releases/download/latest/version.json",
            icon = "📻",
            color = "#6D28D9",
        ),
    )

    const val CATALOG_URL = "https://github.com/hungpqz/fyt-door-alert-releases/releases/download/latest/apps.json"

    // Đọc JSON bằng JsonElement (module core không dùng plugin serialization).
    private val JSON = Json { isLenient = true }

    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull

    /** Đọc apps.json ({"apps":[{"package","name","summary","version","icon","color"}]}); lỗi hoặc rỗng → null. */
    fun parseCatalog(body: String): List<Entry>? = runCatching {
        val apps = JSON.parseToJsonElement(body).jsonObject["apps"] as? JsonArray ?: return null
        apps.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val pkg = o.str("package")?.trim().orEmpty()
            val ver = o.str("version")?.trim().orEmpty()
            if (pkg.isEmpty() || !ver.startsWith("http")) return@mapNotNull null
            Entry(
                pkg = pkg,
                name = o.str("name")?.takeIf { it.isNotBlank() } ?: pkg,
                summary = o.str("summary").orEmpty(),
                version = ver,
                icon = o.str("icon")?.takeIf { it.isNotBlank() } ?: "📦",
                color = o.str("color")?.takeIf { it.isNotBlank() } ?: "#0E7490",
            )
        }
    }.getOrNull()?.takeIf { it.isNotEmpty() }

    /** Gộp: danh sách tải về trước, thêm app có sẵn mà danh sách tải về chưa có. */
    fun merge(remote: List<Entry>?, builtIn: List<Entry> = DEFAULT): List<Entry> {
        val r = remote.orEmpty()
        return r + builtIn.filter { b -> r.none { it.pkg == b.pkg } }
    }

    fun parseVersion(body: String): Version? = runCatching {
        val o = JSON.parseToJsonElement(body).jsonObject
        Version(
            versionCode = (o["versionCode"] as? JsonPrimitive)?.longOrNull ?: 0,
            versionName = o.str("versionName").orEmpty(),
            notes = o.str("notes").orEmpty(),
            apk = o.str("apk").orEmpty(),
        )
    }.getOrNull()?.takeIf { it.versionCode > 0 && it.apk.isNotBlank() }

    /** Địa chỉ APK: "apk" là tên file (cùng thư mục với version.json) hoặc địa chỉ đầy đủ. */
    fun apkUrl(versionUrl: String, apk: String): String =
        if (apk.startsWith("http://") || apk.startsWith("https://")) apk else URI(versionUrl).resolve(apk).toString()

    enum class Status { NOT_INSTALLED, UPDATE, LATEST, UNKNOWN }

    /** So bản đang cài với bản mới nhất. [installed] = null: chưa cài; [latest] = null: chưa đọc được. */
    fun status(installed: Long?, latest: Long?): Status = when {
        installed == null && latest == null -> Status.UNKNOWN
        installed == null -> Status.NOT_INSTALLED
        latest == null -> Status.UNKNOWN
        latest > installed -> Status.UPDATE
        else -> Status.LATEST
    }

    /** "#6D28D9" → 0xFF6D28D9; sai định dạng → màu mặc định. */
    fun argb(color: String): Long {
        val hex = color.removePrefix("#")
        val v = hex.toLongOrNull(16) ?: return 0xFF0E7490
        return when (hex.length) {
            6 -> 0xFF000000 or v
            8 -> v
            else -> 0xFF0E7490
        }
    }
}
