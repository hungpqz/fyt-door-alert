package com.fytcan.dooralert.bridge

import com.fytcan.core.CanCsv
import com.fytcan.core.CanEvent
import com.fytcan.core.CanKey
import com.fytcan.core.CanSource
import com.fytcan.core.ConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * Phát lại log CSV (do màn Debug ghi) theo đúng nhịp thời gian, lặp vô hạn.
 * Dùng trên emulator hoặc để sửa lỗi mà không cần ra xe.
 */
class FakeSyuSource(private val csv: File) : CanSource {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _events = MutableSharedFlow<CanEvent>(extraBufferCapacity = 1024)
    override val events: SharedFlow<CanEvent> = _events
    private val _connection = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val connection: StateFlow<ConnectionState> = _connection
    private var job: Job? = null

    override fun listen(keys: Collection<CanKey>) = Unit
    override fun stopListening(keys: Collection<CanKey>) = Unit

    override fun start() {
        if (job != null) return
        if (!csv.exists()) {
            _connection.value = ConnectionState.Unavailable("Không thấy file ${csv.path}")
            return
        }
        _connection.value = ConnectionState.Connected
        job = scope.launch {
            while (true) {
                val rows = csv.readLines().mapNotNull(CanCsv::parse)
                if (rows.isEmpty()) break
                val t0 = rows.first().timeMs
                val start = System.currentTimeMillis()
                for (ev in rows) {
                    val wait = (ev.timeMs - t0) - (System.currentTimeMillis() - start)
                    if (wait > 0) delay(wait)
                    _events.emit(ev.copy(timeMs = System.currentTimeMillis()))
                }
            }
        }
    }

    override fun stop() {
        job?.cancel(); job = null
        _connection.value = ConnectionState.Disconnected
    }
}
