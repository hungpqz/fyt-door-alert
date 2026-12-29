package com.fytcan.dooralert.assistant

import android.content.Context
import com.fytcan.core.assistant.AssistantConfig
import com.fytcan.core.assistant.CustomCommand
import com.fytcan.core.assistant.SavedPlace
import com.fytcan.core.assistant.XiaozhiOta
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Cài đặt trợ lý Xiaozhi: máy chủ, danh tính máy, địa chỉ đã lưu, lệnh tùy chỉnh. */
class AssistantPrefs private constructor(ctx: Context) {
    private val appCtx = ctx.applicationContext
    private val sp = ctx.getSharedPreferences("assistant", Context.MODE_PRIVATE)

    /** Địa chỉ OTA: mặc định máy chủ chính thức xiaozhi.me; đổi được sang máy chủ tự dựng. */
    var otaUrl: String
        get() = sp.getString(K_OTA, null)?.takeIf { it.isNotBlank() } ?: XiaozhiOta.DEFAULT_URL
        set(v) { sp.edit().putString(K_OTA, v.trim()).remove(K_WS_URL).remove(K_WS_TOKEN).apply() }

    /** MAC giả + UUID: danh tính của "thiết bị" này trên xiaozhi.me, tạo một lần rồi giữ. */
    val mac: String get() = sp.getString(K_MAC, null) ?: XiaozhiOta.randomMac().also { sp.edit().putString(K_MAC, it).apply() }
    val clientId: String get() = sp.getString(K_CID, null) ?: UUID.randomUUID().toString().also { sp.edit().putString(K_CID, it).apply() }

    var wsUrl: String?
        get() = sp.getString(K_WS_URL, null)
        set(v) { sp.edit().putString(K_WS_URL, v).apply() }
    var wsToken: String?
        get() = sp.getString(K_WS_TOKEN, null)
        set(v) { sp.edit().putString(K_WS_TOKEN, v).apply() }

    /** Đổi danh tính (khi muốn gắn lại vào tài khoản khác). */
    fun resetIdentity() {
        sp.edit().remove(K_MAC).remove(K_CID).remove(K_WS_URL).remove(K_WS_TOKEN).apply()
    }

    private val _places = MutableStateFlow(SavedPlace.entries.associateWith { sp.getString("place_${it.id}", "") ?: "" })
    val places: StateFlow<Map<SavedPlace, String>> = _places
    fun setPlace(p: SavedPlace, address: String) {
        sp.edit().putString("place_${p.id}", address.trim()).apply()
        _places.value = _places.value + (p to address.trim())
    }

    private val _custom = MutableStateFlow(loadCustom())
    val custom: StateFlow<List<CustomCommand>> = _custom
    fun setCustom(list: List<CustomCommand>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("phrase", it.phrase).put("pkg", it.packageName).put("label", it.appLabel)) }
        sp.edit().putString(K_CUSTOM, arr.toString()).apply()
        _custom.value = list
    }

    private fun loadCustom(): List<CustomCommand> = runCatching {
        val arr = JSONArray(sp.getString(K_CUSTOM, "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            CustomCommand(o.getString("phrase"), o.getString("pkg"), o.optString("label", o.getString("pkg")))
        }
    }.getOrDefault(emptyList())

    private val _floating = MutableStateFlow(sp.getBoolean(K_FLOAT, true))
    /** Nút micro nổi trên mọi app. */
    val floatingButton: StateFlow<Boolean> = _floating
    fun setFloating(v: Boolean) { sp.edit().putBoolean(K_FLOAT, v).apply(); _floating.value = v }

    /** Độ nhạy micro (hệ số tăng phần mềm, core MicGain). */
    private val _micGain = MutableStateFlow(sp.getFloat(K_MIC_GAIN, com.fytcan.core.assistant.MicGain.DEFAULT))
    val micGain: StateFlow<Float> = _micGain
    fun setMicGain(v: Float) {
        val g = v.coerceIn(com.fytcan.core.assistant.MicGain.MIN, com.fytcan.core.assistant.MicGain.MAX)
        sp.edit().putFloat(K_MIC_GAIN, g).apply(); _micGain.value = g
    }

    /** Bộ tự cân âm lượng + lọc ồn của Android cho micro. */
    private val _micAgc = MutableStateFlow(sp.getBoolean(K_MIC_AGC, false))
    val micAgc: StateFlow<Boolean> = _micAgc
    fun setMicAgc(v: Boolean) { sp.edit().putBoolean(K_MIC_AGC, v).apply(); _micAgc.value = v }

    /** Sau khi trợ lý trả lời thì nghe tiếp (hội thoại liên tục) thay vì dừng. */
    var continueConversation: Boolean
        get() = sp.getBoolean(K_CONT, true)
        set(v) { sp.edit().putBoolean(K_CONT, v).apply() }

    /** true = tắt tiếng app khác khi đang nói chuyện (như Kiki); false = chỉ giảm nhỏ. */
    var muteOthers: Boolean
        get() = sp.getBoolean(K_MUTE, true)
        set(v) { sp.edit().putBoolean(K_MUTE, v).apply() }

    fun config() = AssistantConfig(_places.value, _custom.value,
        com.fytcan.dooralert.launcher.LauncherPrefs.get(appCtx).quick.value.map { it.label },
        com.fytcan.dooralert.bridge.VolumeControl.max(appCtx))

    companion object {
        private const val K_OTA = "ota_url"
        private const val K_MAC = "mac"
        private const val K_CID = "client_id"
        private const val K_WS_URL = "ws_url"
        private const val K_WS_TOKEN = "ws_token"
        private const val K_CUSTOM = "custom_commands"
        private const val K_FLOAT = "floating_button"
        private const val K_MIC_GAIN = "mic_gain"
        private const val K_MIC_AGC = "mic_agc"
        private const val K_CONT = "continue_conversation"
        private const val K_MUTE = "mute_others"

        @Volatile private var inst: AssistantPrefs? = null
        fun get(ctx: Context): AssistantPrefs = inst ?: synchronized(this) {
            inst ?: AssistantPrefs(ctx.applicationContext).also { inst = it }
        }
    }
}
