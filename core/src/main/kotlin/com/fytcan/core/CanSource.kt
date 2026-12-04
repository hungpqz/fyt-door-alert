package com.fytcan.core

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Nguồn dữ liệu CAN, CHỈ ĐỌC. Có ba bản cài đặt dự kiến:
 *  - SyuBridge (app): bind com.syu.ms qua Binder
 *  - FakeSyuSource (app): phát lại log CSV, chạy được trên emulator
 *  - UartSource (tương lai, cần root): phương án dự phòng
 *
 * Interface này cố ý KHÔNG có hàm gửi lệnh nào.
 */
interface CanSource {
    val events: Flow<CanEvent>
    val connection: StateFlow<ConnectionState>

    /** Nghe các mã này (thêm vào tập đang nghe). */
    fun listen(keys: Collection<CanKey>)

    /** Bỏ nghe. */
    fun stopListening(keys: Collection<CanKey>)

    fun start()
    fun stop()
}

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Connecting : ConnectionState
    data object Connected : ConnectionState
    /** Ví dụ: chưa điền mã transaction trong SyuIpcSpec, hoặc không thấy com.syu.ms. */
    data class Unavailable(val reason: String) : ConnectionState
}
