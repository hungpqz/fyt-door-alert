package com.fytcan.dooralert.profile

import android.content.Context
import com.fytcan.core.Door
import com.fytcan.core.DoorProfile
import com.fytcan.core.DoorSignal
import org.json.JSONObject
import java.io.File

/**
 * Đọc/ghi door_profile.json (định dạng trong SPEC.md, mục "Định dạng hồ sơ").
 * Không có hồ sơ mặc định: phải chạy Wizard trên xe để tạo.
 */
class DoorProfileStore(context: Context) {
    val file = File(context.getExternalFilesDir(null), "door_profile.json")

    fun load(): DoorProfile? {
        if (!file.exists()) return null
        val o = JSONObject(file.readText())
        val doors = o.getJSONObject("doors")
        val map = Door.entries.associateWith { d ->
            val k = d.name.lowercase()
            if (!doors.has(k) || doors.isNull(k)) null else doors.getJSONObject(k).let {
                DoorSignal(
                    module = it.getInt("module"),
                    code = it.getInt("code"),
                    index = it.optInt("index", 0),
                    bit = if (it.isNull("bit") || !it.has("bit")) null else it.getInt("bit"),
                    openValue = it.optInt("openValue", 1),
                )
            }
        }
        return DoorProfile(o.optString("car"), map)
    }

    fun save(p: DoorProfile) {
        val doors = JSONObject()
        for (d in Door.entries) {
            val s = p.doors[d]
            doors.put(d.name.lowercase(), if (s == null) JSONObject.NULL else JSONObject().apply {
                put("module", s.module); put("code", s.code); put("index", s.index)
                put("bit", s.bit ?: JSONObject.NULL); put("openValue", s.openValue)
            })
        }
        file.writeText(JSONObject().put("car", p.car).put("doors", doors).toString(2))
    }
}
