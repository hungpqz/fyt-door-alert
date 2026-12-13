package com.fytcan.dooralert.launcher

import com.fytcan.core.ObdPids
import com.fytcan.core.TripMeter
import com.fytcan.dooralert.alert.DoorAlertService
import com.fytcan.dooralert.obd.ObdManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Thẻ "Chuyến đi": MonitorService gọi [tick] mỗi giây (tốc độ OBD > hộp CAN > GPS). */
object TripMonitor {
    data class State(val km: Double, val drivingMs: Long, val avgKmh: Double?)

    private val meter = TripMeter()
    private val _state = MutableStateFlow(State(0.0, 0, null))
    val state: StateFlow<State> = _state

    fun tick(now: Long) {
        val obd = ObdManager.values.value[ObdPids.SPEED.pid]?.takeIf { now - it.timeMs < 3_000 }?.value
        val gps = GpsSpeed.speed.value?.takeIf { now - it.second < 3_000 }?.first
        meter.update(obd ?: DoorAlertService.speed.value ?: gps, now)
        _state.value = State(meter.distanceKm, meter.drivingMs, meter.averageKmh())
    }

    fun reset() { meter.reset(System.currentTimeMillis()); _state.value = State(0.0, 0, null) }
}
