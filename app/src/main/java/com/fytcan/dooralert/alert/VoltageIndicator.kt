package com.fytcan.dooralert.alert

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

/**
 * Điện áp ắc quy trên thanh trạng thái. App thường không thêm được biểu tượng hệ thống như wifi,
 * nên có hai cách (bật riêng được):
 *  1. [icon]: biểu tượng nhỏ của thông báo dịch vụ nền vẽ chữ số điện áp ("12.5"),
 *     hiện ở thanh trạng thái như các biểu tượng thông báo khác.
 *  2. [VoltageOverlay]: chữ nhỏ nằm đè lên thanh trạng thái (khi launcher FYT ẩn biểu tượng thông báo).
 */
object VoltageIndicator {
    /** Màu theo mức: đỏ < 11,8 V, vàng < 12,2 V, xanh khi máy nổ, trắng còn lại. */
    fun color(v: Double, engineOn: Boolean): Int = when {
        v < 11.8 -> 0xFFFF5252.toInt()
        v < 12.2 -> 0xFFFFD740.toInt()
        engineOn -> 0xFF69F0AE.toInt()
        else -> 0xFFFFFFFF.toInt()
    }

    fun text(v: Double) = "%.1f".format(java.util.Locale.US, v)

    /** Biểu tượng thông báo: chữ số điện áp, trắng trên nền trong suốt (Android tự tô màu). */
    fun icon(context: Context, v: Double): Icon {
        val px = (24 * context.resources.displayMetrics.density).toInt().coerceAtLeast(24)
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val s = text(v)
        // Chữ rộng hết ô: dò cỡ chữ cho vừa chiều ngang.
        p.textSize = px.toFloat()
        val w = p.measureText(s)
        if (w > px) p.textSize = px * px / w
        val y = px / 2f - (p.descent() + p.ascent()) / 2f
        c.drawText(s, px / 2f, y, p)
        return Icon.createWithBitmap(bmp)
    }
}

/** Chữ điện áp nhỏ đè lên thanh trạng thái, không chạm được (cảm ứng đi xuyên qua). */
class VoltageOverlay(private val context: Context) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private var view: TextView? = null
    private var pos = -1

    fun show(v: Double, engineOn: Boolean, position: Int) {
        if (!Settings.canDrawOverlays(context)) return
        if (view != null && pos != position) hide()
        val tv = view ?: attach(position) ?: return
        tv.text = "🔋 ${VoltageIndicator.text(v)} V"
        tv.setTextColor(VoltageIndicator.color(v, engineOn))
    }

    fun hide() {
        view?.let { runCatching { wm.removeView(it) } }
        view = null
    }

    private fun attach(position: Int): TextView? {
        val tv = TextView(context).apply {
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setShadowLayer(3f, 0f, 0f, 0xFF000000.toInt())
            setPadding(12, 0, 12, 0)
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or when (position) {
                0 -> Gravity.START
                2 -> Gravity.END
                else -> Gravity.CENTER_HORIZONTAL
            }
            y = 0
        }
        runCatching { wm.addView(tv, lp) }.onFailure { return null }
        view = tv; pos = position
        return tv
    }
}
