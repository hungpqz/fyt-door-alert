package com.fytcan.dooralert.launcher

import com.fytcan.core.FuelSmoother
import com.fytcan.core.FuelWarner
import com.fytcan.core.ObdPids
import com.fytcan.dooralert.obd.ObdManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Mức xăng đã làm mượt + cảnh báo dưới 10 %. MonitorService gọi [tick] mỗi giây (chạy cả khi
 * không ở màn HOME); màn HOME đọc [state] để tô thanh và hiện băng cảnh báo.
 */
object FuelMonitor {
    data class State(val pct: Double?, val warning: Boolean, val dismissed: Boolean)

    private val smoother = FuelSmoother()
    private val warner = FuelWarner()
    private var lastSampleMs = 0L
    private var dismissedAtStage = -1

    private val _state = MutableStateFlow(State(null, false, false))
    val state: StateFlow<State> = _state

    /** Trả về câu cần đọc (null = không). Chỉ lấy mẫu OBD mới (≤ 30 s). */
    fun tick(nowMs: Long): String? {
        val r = ObdManager.values.value[ObdPids.FUEL_LEVEL.pid] ?: return null
        if (r.timeMs == lastSampleMs || nowMs - r.timeMs > 30_000) return null
        lastSampleMs = r.timeMs
        val pct = smoother.add(r.value, r.timeMs)
        val say = warner.update(pct)
        val warn = warner.active(pct)
        _state.value = State(pct, warn, warn && dismissedAtStage == warner.stage)
        return say
    }

    /** Bấm "Đã biết": ẩn băng tới khi xuống mức cảnh báo tiếp theo (5 %). */
    fun dismiss() {
        dismissedAtStage = warner.stage
        _state.value = _state.value.copy(dismissed = true)
    }
}
