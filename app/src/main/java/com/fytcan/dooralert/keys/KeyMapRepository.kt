package com.fytcan.dooralert.keys

import android.content.Context
import android.util.Log
import com.fytcan.core.KeyAction
import com.fytcan.core.KeyBinding
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Phím xe đã gán, lưu ở files/keymap.json. */
class KeyMapRepository(context: Context) {
    val file = File(context.getExternalFilesDir(null), "keymap.json")
    private val _map = MutableStateFlow(load())
    val map: StateFlow<Map<Int, KeyBinding>> = _map

    /** true khi màn Gán phím đang mở: chỉ học phím, không chạy chức năng. */
    val learning = MutableStateFlow(false)

    fun set(b: KeyBinding) = save(_map.value + (b.code to b))

    fun remove(code: Int) = save(_map.value - code)

    private fun save(m: Map<Int, KeyBinding>) {
        val arr = JSONArray()
        m.values.sortedBy { it.code }.forEach {
            arr.put(JSONObject().put("code", it.code).put("action", it.action.name)
                .put("arg", it.arg ?: JSONObject.NULL).put("argLabel", it.argLabel ?: JSONObject.NULL))
        }
        file.writeText(JSONObject().put("keys", arr).toString(2))
        _map.value = m
    }

    private fun load(): Map<Int, KeyBinding> = runCatching {
        if (!file.exists()) return@runCatching emptyMap()
        val arr = JSONObject(file.readText()).getJSONArray("keys")
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val a = KeyAction.entries.firstOrNull { it.name == o.optString("action") } ?: return@mapNotNull null
            KeyBinding(o.getInt("code"), a,
                if (o.isNull("arg")) null else o.getString("arg"),
                if (o.isNull("argLabel")) null else o.getString("argLabel"))
        }.associateBy { it.code }
    }.onFailure { Log.e("DoorAlert", "keymap.json hỏng", it) }.getOrDefault(emptyMap())
}
