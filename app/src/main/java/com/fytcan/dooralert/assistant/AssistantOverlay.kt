package com.fytcan.dooralert.assistant

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * Nút micro nổi (mép phải, kéo lên/xuống được) + bong bóng trạng thái khi đang nói chuyện.
 * Chạm nút = nói / nói chen / dừng. Không chặn cảm ứng phần còn lại của màn.
 */
class AssistantOverlay(private val ctx: Context, private val onTap: () -> Unit) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private var root: LinearLayout? = null
    private var bubble: TextView? = null
    private var button: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private var lastState: AsstState = AsstState.Idle

    fun render(st: AsstState, last: ChatLine?, floating: Boolean) {
        lastState = st
        val active = st != AsstState.Idle
        if (!floating && !active) { hide(); return }
        if (!Settings.canDrawOverlays(ctx)) return
        if (root == null) attach()
        val (label, color) = when (st) {
            AsstState.Idle -> "🎤" to 0xFF37474F.toInt()
            AsstState.Connecting -> "…" to 0xFF546E7A.toInt()
            is AsstState.NeedActivation -> "🔑" to 0xFFF57C00.toInt()
            AsstState.Listening -> "🎤" to 0xFFD32F2F.toInt()
            AsstState.Thinking -> "💭" to 0xFF1976D2.toInt()
            AsstState.Speaking -> "🔊" to 0xFF388E3C.toInt()
            is AsstState.Error -> "!" to 0xFF6D4C41.toInt()
        }
        button?.text = label
        (button?.background as? GradientDrawable)?.setColor(color)
        val text = when (st) {
            AsstState.Idle -> null
            AsstState.Connecting -> "Đang kết nối Xiaozhi…"
            is AsstState.NeedActivation -> "Mã kích hoạt: ${st.code}\nVào xiaozhi.me → Thêm thiết bị"
            AsstState.Listening -> if (last?.fromUser == false) "Đang nghe…\n${last.text}" else "Đang nghe…"
            AsstState.Thinking -> last?.text?.let { "“$it”" } ?: "Đang nghĩ…"
            AsstState.Speaking -> last?.text ?: "…"
            is AsstState.Error -> st.message
        }
        bubble?.text = text
        bubble?.visibility = if (text == null) View.GONE else View.VISIBLE
    }

    fun level(v: Float) {
        val b = button ?: return
        val s = if (lastState == AsstState.Listening) 1f + (v * 0.6f).coerceAtMost(0.35f) else 1f
        b.scaleX = s; b.scaleY = s
    }

    fun hide() {
        root?.let { runCatching { wm.removeView(it) } }
        root = null; bubble = null; button = null; params = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attach() {
        val dp = ctx.resources.displayMetrics.density
        val b = TextView(ctx).apply {
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF37474F.toInt()) }
            layoutParams = LinearLayout.LayoutParams((64 * dp).toInt(), (64 * dp).toInt())
        }
        val t = TextView(ctx).apply {
            textSize = 18f
            setTextColor(0xFFFFFFFF.toInt())
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = (ctx.resources.displayMetrics.widthPixels * 0.45f).toInt()
            setPadding((14 * dp).toInt(), (10 * dp).toInt(), (14 * dp).toInt(), (10 * dp).toInt())
            background = GradientDrawable().apply { cornerRadius = 16 * dp; setColor(0xE0212121.toInt()) }
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { marginEnd = (8 * dp).toInt() }
        }
        val r = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, (10 * dp).toInt(), 0)
            addView(t); addView(b)
        }
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.END or Gravity.TOP
            y = ctx.getSharedPreferences("assistant", Context.MODE_PRIVATE).getInt("overlay_y", (ctx.resources.displayMetrics.heightPixels * 0.4f).toInt())
        }
        // Chạm = nói; kéo dọc = dời nút.
        var downY = 0f; var startY = 0; var moved = false
        b.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { downY = e.rawY; startY = p.y; moved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dy = e.rawY - downY
                    if (abs(dy) > 12 * dp) moved = true
                    if (moved) { p.y = (startY + dy).toInt().coerceAtLeast(0); runCatching { wm.updateViewLayout(r, p) } }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) ctx.getSharedPreferences("assistant", Context.MODE_PRIVATE).edit().putInt("overlay_y", p.y).apply()
                    else onTap()
                    true
                }
                else -> false
            }
        }
        runCatching { wm.addView(r, p) }.onSuccess { root = r; bubble = t; button = b; params = p }
    }
}
