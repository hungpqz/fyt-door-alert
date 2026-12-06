package com.fytcan.dooralert.debug

import com.fytcan.core.CanEvent
import com.fytcan.core.CanKey
import com.fytcan.core.CanSource
import com.fytcan.core.Defaults
import com.fytcan.core.DoorProfile
import com.fytcan.core.SignalBoard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Một SignalBoard dùng chung cho overlay và màn Ghi log: nhận mọi sự kiện của nguồn CAN
 * (chỉ đọc), theo hồ sơ xe hiện tại. Callback Binder không chạm vào đây trực tiếp:
 * sự kiện đến qua SharedFlow của nguồn rồi xử lý trên Dispatchers.Default.
 */
class LiveBoard(source: CanSource, profile: StateFlow<DoorProfile>, labels: Labels) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val board = SignalBoard(profile.value, labelOf = { labels[it] })

    init {
        scope.launch { profile.collect { p -> synchronized(board) { board.profile = p } } }
        scope.launch { source.events.collect { ev -> synchronized(board) { board.onEvent(ev) } } }
    }

    fun lines(nowMs: Long = System.currentTimeMillis()): List<SignalBoard.Line> =
        synchronized(board) { board.lines(nowMs) }

    fun noteFor(ev: CanEvent): String = synchronized(board) { board.noteFor(ev) }

    /** Điện áp (V) và máy nổ hay không; null nếu chưa có dữ liệu. */
    fun voltage(): Pair<Double, Boolean>? = synchronized(board) {
        board.voltage()?.let { it to (board.engineOn() == true) }
    }

    /** Tốc độ (km/h) và số lùi theo CAN, cho màn dashboard. */
    fun speed(): Double? = synchronized(board) { board.speed() }
    fun frame(cmd: Int) = synchronized(board) { board.frame(cmd) }
    fun reverse(): Boolean? = synchronized(board) { board.reverse() }

    val eventCount: Long get() = synchronized(board) { board.eventCount }

    fun close() = scope.cancel()

    companion object {
        /** Mã bảng tín hiệu cần nghe: mã trong hồ sơ + khung thô Raise (phím, thân xe…). */
        fun keys(p: DoorProfile): Set<CanKey> = p.keys + Defaults.RAISE_RAW
    }
}
