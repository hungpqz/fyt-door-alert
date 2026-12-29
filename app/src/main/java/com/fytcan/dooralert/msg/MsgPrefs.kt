package com.fytcan.dooralert.msg

import android.content.Context
import com.fytcan.core.PairedPhone
import com.fytcan.core.PhoneBook
import com.fytcan.core.ReadMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Cài đặt đọc tin nhắn điện thoại. File prefs riêng nên SettingsTransfer tự chuyển sang bản hệ thống. */
class MsgPrefs private constructor(ctx: Context) {
    private val sp = ctx.getSharedPreferences("messages", Context.MODE_PRIVATE)

    /** Các điện thoại đã ghép nối + dự phòng Wi-Fi: đổi thì PhoneLink chạy lại. */
    data class Link(val phones: List<PairedPhone>, val wifi: Boolean)

    private val _enabled = MutableStateFlow(sp.getBoolean("enabled", false))
    val enabled: StateFlow<Boolean> = _enabled
    fun setEnabled(v: Boolean) { sp.edit().putBoolean("enabled", v).apply(); _enabled.value = v }

    private val _link = MutableStateFlow(Link(loadPhones(), sp.getBoolean("wifi", true)))
    val link: StateFlow<Link> = _link

    /** Bản cũ nhớ một máy (code, bt_address, bt_name): chuyển một lần sang danh sách "phones". */
    private fun loadPhones(): List<PairedPhone> {
        sp.getString("phones", null)?.let { return PhoneBook.decode(it) }
        val old = PhoneBook.migrate(sp.getString("code", null), sp.getString("bt_address", null), sp.getString("bt_name", null))
        sp.edit().putString("phones", PhoneBook.encode(old)).apply()
        return old
    }

    fun setPhones(v: List<PairedPhone>) {
        sp.edit().putString("phones", PhoneBook.encode(v)).apply()
        _link.value = _link.value.copy(phones = v)
    }

    fun setWifi(v: Boolean) {
        sp.edit().putBoolean("wifi", v).apply()
        _link.value = _link.value.copy(wifi = v)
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
