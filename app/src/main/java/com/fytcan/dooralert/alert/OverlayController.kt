package com.fytcan.dooralert.alert

import android.content.Context
import android.graphics.PixelFormat
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.fytcan.core.Door

/**
 * Dải đỏ phía trên (~25% chiều cao), đè lên mọi app, không chặn cảm ứng phần còn lại
 * (FLAG_NOT_TOUCH_MODAL) để vẫn dùng được bản đồ, camera lùi. Dùng View thường cho nhẹ.
 */
class OverlayController(private val context: Context, private val onMute: () -> Unit) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private var root: View? = null
    private var title: TextView? = null
    private var sub: TextView? = null
    private var car: CarTopView? = null

    fun canShow() = Settings.canDrawOverlays(context)

    fun show(open: Set<Door>, muted: Boolean, moving: Boolean, test: Boolean) {
        if (!canShow()) return
        if (root == null) attach()
        car?.openDoors = open
        val names = Door.entries.filter { it in open }.joinToString(", ") { it.labelVi }
        title?.text = if (test) "THỬ CẢNH BÁO" else "$names đang mở"
        sub?.text = buildString {
            if (test) append("$names (giả lập). ")
            if (moving) append("XE ĐANG CHẠY! ")
            if (muted) append("Đã tắt tiếng 60 giây.")
        }
    }

    fun hide() {
        root?.let { runCatching { wm.removeView(it) } }
        root = null; title = null; sub = null; car = null
    }

    private fun attach() {
        val dm = context.resources.displayMetrics
        val h = (dm.heightPixels * 0.25f).toInt().coerceAtLeast(160)
        val carView = CarTopView(context).apply {
            layoutParams = LinearLayout.LayoutParams((h * 0.75f).toInt(), LinearLayout.LayoutParams.MATCH_PARENT)
        }
        val t1 = TextView(context).apply { setTextColor(0xFFFFFFFF.toInt()); textSize = 30f }
        val t2 = TextView(context).apply { setTextColor(0xFFFFE082.toInt()); textSize = 18f }
        val texts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 0, 24, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(t1); addView(t2)
        }
        val btn = Button(context).apply {
            text = "Tắt tiếng 60 giây"
            textSize = 18f
            setOnClickListener { onMute() }
        }
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xEEC62828.toInt())
            setPadding(16, 8, 24, 8)
            addView(carView); addView(texts); addView(btn)
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, h,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP }
        runCatching { wm.addView(layout, lp) }.onFailure { return }
        root = layout; title = t1; sub = t2; car = carView
    }
}
