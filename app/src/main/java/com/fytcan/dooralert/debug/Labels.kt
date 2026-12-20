package com.fytcan.dooralert.debug

import android.content.Context
import com.fytcan.core.CanKey
import org.json.JSONObject
import java.io.File

/** labels.json: tên do bạn đặt cho từng module:code ("Cửa lái", "Điện áp"…). */
class Labels(context: Context) {
    val file = File(com.fytcan.dooralert.AppDirs.data(context), "labels.json")
    private val map: MutableMap<String, String> = load()

    @Synchronized
    operator fun get(key: CanKey): String? = map[key.toString()]

    @Synchronized
    fun set(key: CanKey, name: String) {
        if (name.isBlank()) map.remove(key.toString()) else map[key.toString()] = name.trim()
        file.writeText(JSONObject(map.toMap()).toString(2))
    }

    private fun load(): MutableMap<String, String> = runCatching {
        val o = JSONObject(file.readText())
        o.keys().asSequence().associateWith { o.getString(it) }.toMutableMap()
    }.getOrDefault(mutableMapOf())
}
