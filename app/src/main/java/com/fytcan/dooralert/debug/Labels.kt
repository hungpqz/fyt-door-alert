package com.fytcan.dooralert.debug

import android.content.Context
import com.fytcan.core.CanKey
import org.json.JSONObject
import java.io.File

/** labels.json: tên do bạn đặt cho từng module:code ("Cửa lái", "Điện áp"…). */
class Labels(context: Context) {
    private val file = File(context.getExternalFilesDir(null), "labels.json")
    private val map: MutableMap<String, String> = load()

    operator fun get(key: CanKey): String? = map[key.toString()]

    fun set(key: CanKey, name: String) {
        if (name.isBlank()) map.remove(key.toString()) else map[key.toString()] = name
        file.writeText(JSONObject(map as Map<*, *>).toString(2))
    }

    private fun load(): MutableMap<String, String> {
        if (!file.exists()) return mutableMapOf()
        val o = JSONObject(file.readText())
        return o.keys().asSequence().associateWith { o.getString(it) }.toMutableMap()
    }
}
