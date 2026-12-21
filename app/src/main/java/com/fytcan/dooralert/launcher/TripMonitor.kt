package com.fytcan.dooralert.launcher

import android.content.Context
import android.util.Log
import com.fytcan.core.ObdPids
import com.fytcan.core.TripRecorder
import com.fytcan.core.TripSummary
import com.fytcan.dooralert.alert.DoorAlertService
import com.fytcan.dooralert.obd.ObdManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * Chuyến đi theo máy: nổ máy là bắt đầu, tắt máy là kết thúc (core TripRecorder).
 * MonitorService gọi [tick] mỗi giây. Khi tắt máy: ghi trips.csv, đưa màn chính lên và
 * hiện bảng tổng kết ~10 s ([summary]).
 *
 * Máy nổ: vòng tua OBD (> 300) nếu có số mới, không thì điện áp sạc trên hộp CAN (≥ 13,2 V).
 * Tốc độ: OBD > hộp CAN > GPS. Xăng: MAF (OBD 0x10) > mức xăng đầu/cuối > ước theo L/100 km.
 */
object TripMonitor {
    /** Thẻ "Chuyến đi" trên màn chính: chuyến đang chạy, hoặc chuyến vừa xong khi máy tắt. */
    data class State(val km: Double, val drivingMs: Long, val avgKmh: Double?)

    /** Bảng tổng kết cần hiện. [previous] = chuyến cũ chưa kịp hiện (đầu FYT ngủ ngay khi tắt máy). */
    data class Shown(val trip: TripSummary, val previous: Boolean)

    private const val TAG = "DoorAlert"
    private const val PREFS = "trip"
    private const val K_LIVE = "live"

    private var recorder: TripRecorder? = null
    private var lastSaveMs = 0L

    private val _state = MutableStateFlow(State(0.0, 0, null))
    val state: StateFlow<State> = _state

    val summary = MutableStateFlow<Shown?>(null)

    fun tick(ctx: Context, now: Long, canEngineOn: Boolean?) {
        val r = recorder ?: init(ctx, now)
        val vals = ObdManager.values.value
        val obdOk = ObdManager.conn.value is ObdManager.Conn.Connected
        val rpmReading = vals[ObdPids.RPM.pid]
        val rpm = rpmReading?.takeIf { now - it.timeMs < 3_000 }?.value
        val engineOn = when {
            rpm != null -> rpm > 300
            canEngineOn != null -> canEngineOn
            // Không có điện áp CAN: ELM còn nối mà ECU thôi trả vòng tua > 10 s = máy đã tắt.
            obdOk && rpmReading != null && now - rpmReading.timeMs > 10_000 -> false
            else -> null
        }
        val obdSpeed = vals[ObdPids.SPEED.pid]?.takeIf { now - it.timeMs < 3_000 }?.value
        val gps = GpsSpeed.speed.value?.takeIf { now - it.second < 3_000 }?.first
        val speed = obdSpeed ?: DoorAlertService.speed.value ?: gps
        // MAF đọc thưa (vòng chậm), giữ số trong 10 s.
        val maf = vals[ObdPids.MAF.pid]?.takeIf { now - it.timeMs < 10_000 }?.value
        val fuel = FuelMonitor.state.value.pct

        // Học mức tiêu hao thật (chỉ khi số OBD còn mới, ≤ 3 s).
        val mafNow = vals[ObdPids.MAF.pid]?.takeIf { now - it.timeMs < 3_000 }?.value
        val rateNow = vals[ObdPids.FUEL_RATE.pid]?.takeIf { now - it.timeMs < 3_000 }?.value
        if (engineOn != false) FuelLearn.tick(ctx, now, speed, rateNow, mafNow)

        r.tick(engineOn, speed, maf, fuel, now)?.let { finished(ctx, it, previous = false) }

        r.live?.let { l ->
            _state.value = State(l.km, l.movingMs, if (l.movingMs < 30_000) null else l.km / (l.movingMs / 3_600_000.0))
            if (now - lastSaveMs > 15_000) save(ctx, now)
        }
    }

    private fun init(ctx: Context, now: Long): TripRecorder {
        val prefs = LauncherPrefs.get(ctx)
        val r = TripRecorder(tankL = { prefs.tankLiters.toDouble() }, litersPer100 = { FuelLearn.effective(ctx) })
        recorder = r
        val saved = TripRecorder.decode(sp(ctx).getString(K_LIVE, null))
        r.restore(saved, now)?.let { finished(ctx, it, previous = true) }
        return r
    }

    private fun finished(ctx: Context, t: TripSummary, previous: Boolean) {
        Log.i(TAG, "Kết thúc chuyến: ${t.csv()} (trước: $previous)")
        sp(ctx).edit().remove(K_LIVE).apply()
        lastSaveMs = 0
        _state.value = State(t.km, t.movingMs, t.avgMovingKmh)
        runCatching {
            val f = File(ctx.filesDir, "trips.csv")
            if (!f.exists()) f.writeText(TripSummary.CSV_HEADER + "\n")
            f.appendText(t.csv() + "\n")
        }.onFailure { Log.w(TAG, "Không ghi được trips.csv", it) }
        if (t.trivial || !LauncherPrefs.get(ctx).tripSummary.value) return
        summary.value = Shown(t, previous)
        // Đưa màn chính lên (đang mở Maps / YouTube…) để thấy bảng tổng kết.
        LauncherBus.night.value = false
        LauncherBus.goto.value = "Home"
        runCatching { Nav.showHome(ctx) }
    }

    private fun save(ctx: Context, now: Long) {
        lastSaveMs = now
        sp(ctx).edit().putString(K_LIVE, TripRecorder.encode(recorder?.live)).apply()
    }

    private fun sp(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Nút "Tính lại chuyến đi": xóa số trên thẻ (không đụng chuyến đang ghi). */
    fun reset() { _state.value = State(0.0, 0, null) }

    /** Xem thử bảng tổng kết (nút trong Cài đặt launcher). */
    fun demo() {
        val now = System.currentTimeMillis()
        summary.value = Shown(
            TripSummary(now - 42 * 60_000, now, 23.4, 35 * 60_000, 7 * 60_000, 78.0, 1.62, com.fytcan.core.FuelSource.MAF),
            previous = false,
        )
    }
}
