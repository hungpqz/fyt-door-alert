package com.fytcan.dooralert.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.os.ResultReceiver
import android.provider.Settings
import android.util.Log

/**
 * Bật/tắt Wi-Fi và phát Wi-Fi (điểm phát sóng chia sẻ 4G của SIM trong máy).
 * Android 10 chỉ cho app hệ thống làm việc này: bản hệ thống bật/tắt thẳng, bản thường mở trang cài đặt.
 * Phát Wi-Fi dùng IConnectivityManager.startTethering/stopTethering (Android 10, gọi qua phản chiếu).
 */
object NetControl {
    private const val TAG = "DoorAlert"
    private const val TETHERING_WIFI = 0

    fun wifiOn(ctx: Context): Boolean =
        runCatching { ctx.getSystemService(WifiManager::class.java).isWifiEnabled }.getOrDefault(false)

    fun hotspotOn(ctx: Context): Boolean = runCatching {
        val wm = ctx.getSystemService(WifiManager::class.java)
        wm.javaClass.getMethod("isWifiApEnabled").invoke(wm) as Boolean
    }.getOrDefault(false)

    /** Trả về câu báo kết quả (để hiện / để Xiaozhi đọc). */
    fun setWifi(ctx: Context, on: Boolean): String {
        if (SystemMode.isSystem) {
            val ok = runCatching {
                @Suppress("DEPRECATION")
                ctx.getSystemService(WifiManager::class.java).setWifiEnabled(on)
            }.onFailure { Log.w(TAG, "Không đổi được Wi-Fi", it) }.getOrDefault(false)
            if (ok) return if (on) "Đã bật Wi-Fi." else "Đã tắt Wi-Fi."
        }
        open(ctx, Intent(Settings.Panel.ACTION_WIFI))
        return "Đã mở bảng Wi-Fi, bạn bật hoặc tắt ở đó."
    }

    fun setHotspot(ctx: Context, on: Boolean): String {
        if (SystemMode.isSystem) {
            val r = runCatching {
                val cm = ctx.getSystemService(ConnectivityManager::class.java)
                val f = ConnectivityManager::class.java.getDeclaredField("mService").apply { isAccessible = true }
                val svc = f.get(cm)!!
                if (on) {
                    val rr = object : ResultReceiver(Handler(Looper.getMainLooper())) {
                        override fun onReceiveResult(resultCode: Int, resultData: android.os.Bundle?) {
                            Log.i(TAG, "Phát Wi-Fi: kết quả $resultCode (0 = thành công)")
                        }
                    }
                    val m = svc.javaClass.methods.first { it.name == "startTethering" && it.parameterTypes.size == 4 }
                    m.invoke(svc, TETHERING_WIFI, rr, false, ctx.packageName)
                } else {
                    val m = svc.javaClass.methods.first { it.name == "stopTethering" && it.parameterTypes.size == 2 }
                    m.invoke(svc, TETHERING_WIFI, ctx.packageName)
                }
            }.onFailure { Log.w(TAG, "Không đổi được phát Wi-Fi", it) }
            if (r.isSuccess) return if (on) "Đang bật phát Wi-Fi." else "Đã tắt phát Wi-Fi."
        }
        val tether = Intent().setComponent(ComponentName("com.android.settings", "com.android.settings.Settings\$TetherSettingsActivity"))
        if (!open(ctx, tether)) open(ctx, Intent(Settings.ACTION_WIRELESS_SETTINGS))
        return "Đã mở trang Điểm phát sóng, bạn bật hoặc tắt ở đó."
    }

    private fun open(ctx: Context, i: Intent): Boolean =
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)
}
