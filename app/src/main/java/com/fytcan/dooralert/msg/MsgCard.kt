package com.fytcan.dooralert.msg

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.fytcan.core.ReadMode
import com.fytcan.core.link.LinkMessage

/** Thẻ nhỏ ở mép trên trong lúc đọc tin. Chạm vào thẻ = dừng đọc. Chế độ chỉ đọc tên thì không hiện nội dung. */
class MsgCard(private val ctx: Context, private val onTap: () -> Unit) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private var root: View? = null
    private var title: TextView? = null
    private var body: TextView? = null

    fun show(n: LinkMessage.Note, mode: ReadMode) {
        if (!Settings.canDrawOverlays(ctx)) return
        if (root == null) attach()
        title?.text = listOf(n.app, n.sender, n.group).filter { it.isNotEmpty() }.joinToString(" · ")
        body?.text = if (mode == ReadMode.FULL) n.text else "Tin nhắn mới"
    }

    fun hide() {
        root?.let { runCatching { wm.removeView(it) } }
        root = null; title = null; body = null
    }

    private fun attach() {
        val dm = ctx.resources.displayMetrics
        fun dp(v: Int) = (v * dm.density).toInt()
        val t1 = TextView(ctx).apply { setTextColor(0xFF80DEEA.toInt()); textSize = 16f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        val t2 = TextView(ctx).apply { setTextColor(0xFFFFFFFF.toInt()); textSize = 20f; maxLines = 2; ellipsize = TextUtils.TruncateAt.END }
        val t3 = TextView(ctx).apply { setTextColor(0xFF90A4AE.toInt()); textSize = 13f; text = "Chạm để dừng đọc" }
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(12))
            background = GradientDrawable().apply { setColor(0xF0172026.toInt()); cornerRadius = dp(18).toFloat() }
            addView(t1); addView(t2); addView(t3)
            setOnClickListener { onTap() }
        }
        val lp = WindowManager.LayoutParams(
            (dm.widthPixels * 0.6f).toInt(), WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(12) }
        runCatching { wm.addView(box, lp) }.onFailure { return }
        root = box; title = t1; body = t2
    }
}
