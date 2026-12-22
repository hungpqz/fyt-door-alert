package com.fytcan.dooralert.msg

import android.content.Context
import com.fytcan.core.ReadMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Cài đặt đọc tin nhắn điện thoại. File prefs riêng nên SettingsTransfer tự chuyển sang bản hệ thống. */
class MsgPrefs private constructor(ctx: Context) {
    private val sp = ctx.getSharedPreferences("messages", Context.MODE_PRIVATE)

    /** Kết nối nào đang dùng: đổi thì PhoneLink chạy lại. */
    data class Link(val code: String?, val btAddress: String?, val btName: String?, val wifi: Boolean)

    private val _enabled = MutableStateFlow(sp.getBoolean("enabled", false))
    val enabled: StateFlow<Boolean> = _enabled
    fun setEnabled(v: Boolean) { sp.edit().putBoolean("enabled", v).apply(); _enabled.value = v }

    private val _link = MutableStateFlow(
        Link(sp.getString("code", null), sp.getString("bt_address", null), sp.getString("bt_name", null), sp.getBoolean("wifi", true)),
    )
    val link: StateFlow<Link> = _link
    fun setLink(v: Link) {
        sp.edit().putString("code", v.code).putString("bt_address", v.btAddress).putString("bt_name", v.btName)
            .putBoolean("wifi", v.wifi).apply()
        _link.value = v
    }

    var mode: ReadMode
        get() = ReadMode.parse(sp.getString("mode", null))
        set(v) = sp.edit().putString("mode", v.name).apply()

    /** Hiện thẻ tin trên màn trong lúc đọc. */
    var card: Boolean
        get() = sp.getBoolean("card", true)
        set(v) = sp.edit().putBoolean("card", v).apply()

    companion object {
        @Volatile private var inst: MsgPrefs? = null
        fun get(ctx: Context): MsgPrefs = inst ?: synchronized(this) {
            inst ?: MsgPrefs(ctx.applicationContext).also { inst = it }
        }
    }
}
