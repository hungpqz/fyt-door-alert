package com.fytcan.dooralert.alert

import android.content.Context
import android.graphics.Color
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
 * Dải đỏ phía trên (~25% chiều cao), đè lên mọi app, không chặn cảm ứng phần còn lại.
 * Dùng View thường (không Compose) cho nhẹ.
 * TODO(GĐ2): hình xe nhìn từ trên, tô sáng cửa đang mở.
 */
class OverlayController(private val context: Context, private val onMute: () -> Unit) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private var root: View? = null
    private var text: TextView? = null

    fun canShow() = Settings.canDrawOverlays(context)

    fun show(open: Set<Door>, muted: Boolean) {
        if (!canShow()) return
        if (root == null) attach()
        text?.text = open.joinToString(", ") { it.labelVi } + " đang mở" + if (muted) " (đã tắt tiếng)" else ""
    }

    fun hide() {
        root?.let { runCatching { wm.removeView(it) } }
        root = null; text = null
    }

    private fun attach() {
        val tv = TextView(context).apply {
            setTextColor(Color.WHITE); textSize = 28f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btn = Button(context).apply {
            text = "Tắt tiếng 60 giây"
            setOnClickListener { onMute() }
        }
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xE6C62828.toInt())
            setPadding(32, 16, 32, 16)
            addView(tv); addView(btn)
        }
        val h = (context.resources.displayMetrics.heightPixels * 0.25f).toInt()
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, h,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP }
        wm.addView(layout, lp)
        root = layout; text = tv
    }
}
