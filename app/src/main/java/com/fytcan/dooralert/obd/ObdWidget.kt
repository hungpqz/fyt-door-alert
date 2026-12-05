package com.fytcan.dooralert.obd

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.fytcan.core.Door
import com.fytcan.core.ObdPids
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.R
import com.fytcan.dooralert.alert.DoorAlertService
import com.fytcan.dooralert.alert.MonitorService
import com.fytcan.dooralert.ui.MainActivity

/**
 * Widget màn hình chính: 6 ô (tốc độ, vòng tua, nước làm mát, ắc quy, tải, nhiên liệu) + dòng
 * trạng thái (cửa đang mở, kết nối OBD). Số liệu OBD2 từ ObdManager; ắc quy lấy OBD nếu có,
 * không thì từ CAN (0:114). MonitorService cập nhật 1 giây/lần, chỉ gửi khi nội dung đổi.
 * Màu: xanh = bình thường, vàng = chú ý, đỏ = nguy hiểm, xanh dương = máy còn lạnh.
 */
class ObdWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        // Widget cần dịch vụ nền để có số liệu.
        MonitorService.start(ctx)
        last = null
        updateAll(ctx)
    }

    override fun onEnabled(ctx: Context) {
        ctx.getSharedPreferences("widget", Context.MODE_PRIVATE).edit().putBoolean("has", true).apply()
        MonitorService.start(ctx)
    }

    override fun onDisabled(ctx: Context) {
        ctx.getSharedPreferences("widget", Context.MODE_PRIVATE).edit().putBoolean("has", false).apply()
    }

    companion object {
        private const val WHITE = 0xFFFFFFFF.toInt()
        private const val GREEN = 0xFF69F0AE.toInt()
        private const val AMBER = 0xFFFFD740.toInt()
        private const val RED = 0xFFFF5252.toInt()
        private const val BLUE = 0xFF64B5F6.toInt()
        private const val GREY = 0xFF78909C.toInt()
        private const val STALE_MS = 5_000L

        @Volatile private var last: String? = null

        fun hasWidgets(ctx: Context): Boolean =
            ctx.getSharedPreferences("widget", Context.MODE_PRIVATE).getBoolean("has", false)

        private data class Cell(val text: String, val color: Int)

        fun updateAll(ctx: Context) {
            if (!hasWidgets(ctx)) return
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, ObdWidget::class.java))
            if (ids.isEmpty()) return
            val now = System.currentTimeMillis()
            val vals = ObdManager.values.value
            fun obd(pid: Int): Double? = vals[pid]?.takeIf { now - it.timeMs < STALE_MS }?.value

            val speed = obd(ObdPids.SPEED.pid)
            val rpm = obd(ObdPids.RPM.pid)
            val cool = obd(ObdPids.COOLANT.pid)
            val load = obd(ObdPids.LOAD.pid)
            val fuel = obd(ObdPids.FUEL_LEVEL.pid)
            val canVolt = runCatching { Graph.board(ctx).voltage() }.getOrNull()
            val volt = obd(ObdPids.MODULE_VOLT.pid) ?: canVolt?.first

            val cells = mapOf(
                R.id.v_speed to (speed?.let { Cell("%.0f".format(it), if (it > 120) RED else WHITE) } ?: Cell("--", GREY)),
                R.id.v_rpm to (rpm?.let { Cell("%.0f".format(it), when { it > 5000 -> RED; it > 3500 -> AMBER; else -> WHITE }) } ?: Cell("--", GREY)),
                R.id.v_coolant to (cool?.let { Cell("%.0f".format(it), when { it >= 105 -> RED; it >= 98 -> AMBER; it < 60 -> BLUE; else -> GREEN }) } ?: Cell("--", GREY)),
                R.id.v_volt to (volt?.let { Cell("%.1f".format(it), when { it < 11.8 -> RED; it < 12.2 -> AMBER; it >= 13.2 -> GREEN; else -> WHITE }) } ?: Cell("--", GREY)),
                R.id.v_load to (load?.let { Cell("%.0f".format(it), if (it > 85) AMBER else WHITE) } ?: Cell("--", GREY)),
                R.id.v_fuel to (fuel?.let { Cell("%.0f".format(it), when { it < 10 -> RED; it < 20 -> AMBER; else -> WHITE }) } ?: Cell("--", GREY)),
            )

            val open = DoorAlertService.openDoors.value
            val doors = if (open.isEmpty()) "Cửa: đóng hết" else "MỞ: " + Door.entries.filter { it in open }.joinToString(", ") { it.labelVi }
            val obdState = when (val c = ObdManager.conn.value) {
                is ObdManager.Conn.Connected -> "OBD ✓"
                is ObdManager.Conn.Connecting -> "OBD đang nối…"
                is ObdManager.Conn.Error -> "OBD chờ xe…"
                ObdManager.Conn.Off -> if (Graph.settings(ctx).obdAddress.value == null) "chưa chọn OBD" else "OBD tắt"
            }
            val status = "$doors   ·   $obdState"
            val statusColor = if (open.isEmpty()) 0xFFB0BEC5.toInt() else RED

            val key = cells.values.joinToString("|") { it.text + it.color } + status
            if (key == last) return
            last = key

            val rv = RemoteViews(ctx.packageName, R.layout.widget_obd)
            for ((id, c) in cells) { rv.setTextViewText(id, c.text); rv.setTextColor(id, c.color) }
            rv.setTextViewText(R.id.w_status, status)
            rv.setTextColor(R.id.w_status, statusColor)
            val pi = PendingIntent.getActivity(ctx, 7, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            rv.setOnClickPendingIntent(R.id.w_root, pi)
            runCatching { mgr.updateAppWidget(ids, rv) }
        }
    }
}
