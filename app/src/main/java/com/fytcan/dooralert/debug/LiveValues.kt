package com.fytcan.dooralert.debug

import com.fytcan.core.CanEvent
import com.fytcan.core.CanKey
import com.fytcan.core.CanSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/** Lưu sự kiện mới nhất của mỗi module:code, kèm sự kiện trước đó và số lần đổi. */
class LiveValues(private val source: CanSource) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val rows = ConcurrentHashMap<CanKey, DebugRow>()
    @Volatile var eventCount = 0L
        private set

    init {
        scope.launch { source.events.collect { onEvent(it) } }
    }

    private fun onEvent(ev: CanEvent) {
        eventCount++
        rows.compute(ev.key) { _, old ->
            when {
                old == null -> DebugRow(ev.key, ev, null, 1)
                ev.sameValueAs(old.current) -> old.copy(current = ev.copy(timeMs = old.current.timeMs))
                else -> DebugRow(ev.key, ev, old.current, old.changeCount + 1)
            }
        }
    }

    operator fun get(key: CanKey): CanEvent? = rows[key]?.current

    fun snapshot(): List<DebugRow> = rows.values.sortedBy { it.key }

    /** Ảnh chụp giá trị ints[] hiện tại của mọi mã (cho Wizard 3/3). */
    fun intsSnapshot(): Map<CanKey, IntArray> = rows.mapValues { it.value.current.ints }

    fun close() = scope.cancel()
}
