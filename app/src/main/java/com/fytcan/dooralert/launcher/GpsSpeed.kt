package com.fytcan.dooralert.launcher

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Tốc độ từ GPS của màn (km/h + thời điểm), dùng thay OBD khi bộ ELM327 chưa nối.
 * Chỉ nghe khi màn HOME đang mở (start/stop theo màn), cập nhật mỗi giây.
 */
object GpsSpeed {
    private val _speed = MutableStateFlow<Pair<Double, Long>?>(null)
    val speed: StateFlow<Pair<Double, Long>?> = _speed
    private var users = 0

    // Viết đủ các hàm: Android 10 (API 29) chưa có bản mặc định cho onStatusChanged/onProvider*.
    private val listener = object : LocationListener {
        override fun onLocationChanged(loc: Location) {
            if (loc.hasSpeed()) _speed.value = (loc.speed * 3.6).coerceAtLeast(0.0) to System.currentTimeMillis()
        }
        @Deprecated("API cũ")
        override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    fun granted(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @Synchronized
    fun start(ctx: Context) {
        if (!granted(ctx)) return
        if (users++ > 0) return
        runCatching {
            ctx.getSystemService(LocationManager::class.java)
                .requestLocationUpdates(LocationManager.GPS_PROVIDER, 1_000L, 0f, listener, Looper.getMainLooper())
        }.onFailure { Log.w("DoorAlert", "Không bật được GPS", it); users = 0 }
    }

    @Synchronized
    fun stop(ctx: Context) {
        if (users == 0) return
        if (--users == 0) runCatching { ctx.getSystemService(LocationManager::class.java).removeUpdates(listener) }
    }
}
