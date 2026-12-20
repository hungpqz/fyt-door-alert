package com.fytcan.dooralert.profile

import android.content.Context
import android.util.Log
import com.fytcan.core.Defaults
import com.fytcan.core.Door
import com.fytcan.core.DoorProfile
import com.fytcan.core.DoorSignal
import com.fytcan.core.ValueSignal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.File

/**
 * Hồ sơ xe đang dùng, lưu ở Android/data/com.fytcan.dooralert/files/door_profile.json.
 * Chưa có file thì dùng mặc định Fiesta/Raise (Defaults.fiestaRaise, isGuess = true).
 * Mọi thay đổi (màn Cửa, Wizard, Debug) đi qua save() và service nhận ngay.
 */
class ProfileRepository(context: Context) {
    val file = File(com.fytcan.dooralert.AppDirs.data(context), "door_profile.json")
    private val _profile = MutableStateFlow(load() ?: Defaults.fiestaRaise())
    val profile: StateFlow<DoorProfile> = _profile

    val hasSavedFile: Boolean get() = file.exists()

    fun save(p: DoorProfile) {
        file.writeText(ProfileJson.encode(p).toString(2))
        _profile.value = p
    }

    fun update(f: (DoorProfile) -> DoorProfile) = save(f(_profile.value))

    fun resetToDefaults() {
        file.delete()
        _profile.value = Defaults.fiestaRaise()
    }

    private fun load(): DoorProfile? = runCatching {
        if (!file.exists()) return@runCatching null
        val o = JSONObject(file.readText())
        val p = ProfileJson.decode(o)
        // Hồ sơ cũ: ghi lại ngay ở định dạng mới để lần sau không phải nâng nữa.
        if (o.optInt("schema", 1) < Defaults.SCHEMA) file.writeText(ProfileJson.encode(p).toString(2))
        p
    }.onFailure { Log.e("DoorAlert", "door_profile.json hỏng, dùng mặc định", it) }.getOrNull()
}

/** Định dạng door_profile.json (xem SPEC.md). openValue/bit = null nghĩa là "≠ 0" / không dùng bit. */
object ProfileJson {
    fun encode(p: DoorProfile): JSONObject {
        val doors = JSONObject()
        for (d in Door.entries) doors.put(d.name.lowercase(), p.doors[d]?.let(::signal) ?: JSONObject.NULL)
        return JSONObject()
            .put("schema", Defaults.SCHEMA)
            .put("car", p.car)
            .put("isGuess", p.isGuess)
            .put("doors", doors)
            .put("speed", p.speed?.let(::value) ?: JSONObject.NULL)
            .put("voltage", p.voltage?.let(::value) ?: JSONObject.NULL)
            .put("reverse", p.reverse?.let(::signal) ?: JSONObject.NULL)
            .put("rpm", p.rpm?.let(::value) ?: JSONObject.NULL)
            .put("lights", p.lights?.let(::signal) ?: JSONObject.NULL)
    }

    fun decode(o: JSONObject): DoorProfile {
        val doors = o.getJSONObject("doors")
        val p = DoorProfile(
            car = o.optString("car"),
            doors = Door.entries.associateWith { d -> doors.optJSONObject(d.name.lowercase())?.let(::signal) },
            speed = o.optJSONObject("speed")?.let(::value),
            voltage = o.optJSONObject("voltage")?.let(::value),
            reverse = o.optJSONObject("reverse")?.let(::signal),
            rpm = o.optJSONObject("rpm")?.let(::value),
            lights = o.optJSONObject("lights")?.let(::signal),
            isGuess = o.optBoolean("isGuess", false),
        )
        return Defaults.migrate(p, o.optInt("schema", 1))
    }

    private fun signal(s: DoorSignal) = JSONObject()
        .put("module", s.module).put("code", s.code).put("index", s.index)
        .put("bit", s.bit ?: JSONObject.NULL).put("openValue", s.openValue ?: JSONObject.NULL)

    private fun signal(o: JSONObject) = DoorSignal(
        module = o.getInt("module"),
        code = o.getInt("code"),
        index = o.optInt("index", 0),
        bit = if (o.isNull("bit")) null else o.getInt("bit"),
        openValue = if (o.isNull("openValue")) null else o.getInt("openValue"),
    )

    private fun value(v: ValueSignal) = JSONObject()
        .put("module", v.module).put("code", v.code).put("index", v.index)
        .put("scale", v.scale).put("offset", v.offset)

    private fun value(o: JSONObject) = ValueSignal(
        module = o.getInt("module"),
        code = o.getInt("code"),
        index = o.optInt("index", 0),
        scale = o.optDouble("scale", 1.0),
        offset = o.optDouble("offset", 0.0),
    )
}
