package com.fytcan.dooralert.debug

import com.fytcan.core.CanEvent
import com.fytcan.core.CanKey

/** Một dòng của màn Debug CAN. */
data class DebugRow(
    val key: CanKey,
    val current: CanEvent,
    val previous: CanEvent?,
    val changeCount: Int,
)

/** Gom sự kiện thành bảng (chỉ giữ dòng mới nhất cho mỗi module:code). */
class DebugTable {
    private val rows = LinkedHashMap<CanKey, DebugRow>()

    @Synchronized
    fun onEvent(ev: CanEvent) {
        val old = rows[ev.key]
        if (old != null && ev.sameValueAs(old.current)) return
        rows[ev.key] = DebugRow(ev.key, ev, old?.current, (old?.changeCount ?: 0) + 1)
    }

    @Synchronized
    fun snapshot(): List<DebugRow> = rows.values.sortedBy { it.key }

    companion object {
        fun formatInt(v: Int): String =
            "$v  0x${Integer.toHexString(v)}  0b${Integer.toBinaryString(v)}"
    }
}
