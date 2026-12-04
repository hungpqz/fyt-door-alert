package com.fytcan.dooralert.debug

import com.fytcan.core.CanEvent
import com.fytcan.core.CanKey

/** Một dòng của màn Debug CAN. current.timeMs = lần ĐỔI giá trị gần nhất. */
data class DebugRow(
    val key: CanKey,
    val current: CanEvent,
    val previous: CanEvent?,
    val changeCount: Int,
)

object DebugFormat {
    fun int(v: Int): String = "$v  0x${Integer.toHexString(v)}  0b${Integer.toBinaryString(v)}"

    fun values(ev: CanEvent): String = buildString {
        append("ints: ")
        append(if (ev.ints.isEmpty()) "—" else ev.ints.joinToString(" | ") { int(it) })
        if (ev.flts.isNotEmpty()) append("\nflts: ").append(ev.flts.joinToString())
        if (ev.strs.isNotEmpty()) append("\nstrs: ").append(ev.strs.joinToString())
    }
}
