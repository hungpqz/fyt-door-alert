package com.fytcan.dooralert.alert

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.provider.Settings
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.fytcan.core.SignalBoard
import com.fytcan.dooralert.debug.LogSession

/**
 * Bảng tín hiệu nổi, kéo được (giữ thanh tiêu đề để kéo). Không chặn cảm ứng ngoài bảng
 * (FLAG_NOT_TOUCH_MODAL), không lấy bàn phím (FLAG_NOT_FOCUSABLE) nên dùng song song bản đồ,
 * camera lùi. Khi đang ghi log theo checklist, bảng hiện bước hiện tại và nút Tiếp/Bỏ qua/Dừng.
 * Dòng vừa đổi trong 2 giây được tô vàng và có dấu ●.
 */
class SignalPanel(private val context: Context, private val onClose: () -> Unit) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private var root: LinearLayout? = null
    private var lp: WindowManager.LayoutParams? = null
    private lateinit var body: TextView
    private lateinit var stepBox: LinearLayout
    private lateinit var stepTitle: TextView
    private lateinit var stepDetail: TextView
    private lateinit var minBtn: Button
    private var collapsed = false

    fun canShow() = Settings.canDrawOverlays(context)

    val isShown get() = root != null

    fun update(lines: List<SignalBoard.Line>, session: LogSession.State) {
        if (!canShow()) return
        if (root == null) attach()
        body.visibility = if (collapsed) View.GONE else View.VISIBLE
        if (!collapsed) body.text = render(lines)

        val step = session.step
        if (session.active && step != null) {
            stepBox.visibility = View.VISIBLE
            val secs = (System.currentTimeMillis() - session.stepStartMs) / 1000
            stepTitle.text = "Bước ${session.index + 1}/${session.steps.size}: ${step.title}  (${secs}s)"
            stepTitle.setTextColor(if (step.caution) 0xFFFF8A80.toInt() else 0xFFFFE082.toInt())
            stepDetail.text = step.detail
        } else if (session.finished) {
            stepBox.visibility = View.VISIBLE
            stepTitle.text = "Đã dừng ghi log"
            stepTitle.setTextColor(0xFFA5D6A7.toInt())
            stepDetail.text = "Đã lưu ${session.savedTo ?: session.csv ?: ""}. Mở app → Ghi log để xem tóm tắt."
        } else {
            stepBox.visibility = View.GONE
        }
        stepBox.findViewWithTag<View>("ctl")?.visibility = if (session.active) View.VISIBLE else View.GONE
    }

    fun hide() {
        root?.let { runCatching { wm.removeView(it) } }
        root = null; lp = null
    }

    private fun render(lines: List<SignalBoard.Line>): CharSequence {
        val sb = SpannableStringBuilder()
        for ((i, l) in lines.withIndex()) {
            if (i > 0) sb.append('\n')
            val start = sb.length
            sb.append(if (l.fresh) "● " else "  ")
            sb.append(l.label.padEnd(13)).append(l.value)
            if (l.fresh) {
                sb.setSpan(ForegroundColorSpan(0xFFFFEB3B.toInt()), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        return sb
    }

    private fun button(text: String, onClick: () -> Unit) = Button(context).apply {
        this.text = text
        textSize = 16f
        isAllCaps = false
        setOnClickListener { onClick() }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attach() {
        val dm = context.resources.displayMetrics
        val title = TextView(context).apply {
            text = "⠿ Tín hiệu xe (giữ để kéo)"
            setTextColor(0xFFFFFFFF.toInt()); textSize = 15f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(8, 8, 8, 8)
        }
        minBtn = button("Thu gọn") {
            collapsed = !collapsed
            minBtn.text = if (collapsed) "Mở rộng" else "Thu gọn"
            body.visibility = if (collapsed) View.GONE else View.VISIBLE
        }
        val close = button("✕") { onClose() }
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xFF37474F.toInt())
            addView(title); addView(minBtn); addView(close)
        }
        body = TextView(context).apply {
            typeface = Typeface.MONOSPACE
            textSize = 15f
            setTextColor(0xFFE0E0E0.toInt())
            setPadding(12, 8, 12, 8)
        }
        stepTitle = TextView(context).apply { textSize = 20f; setTypeface(typeface, Typeface.BOLD) }
        stepDetail = TextView(context).apply { textSize = 16f; setTextColor(0xFFFFFFFF.toInt()) }
        val ctl = LinearLayout(context).apply {
            tag = "ctl"
            orientation = LinearLayout.HORIZONTAL
            addView(button("Tiếp ▶") { LogSession.next() })
            addView(button("Bỏ qua") { LogSession.skip() })
            addView(button("■ Dừng") { LogSession.stop() })
        }
        stepBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF263238.toInt())
            setPadding(12, 8, 12, 8)
            addView(stepTitle); addView(stepDetail); addView(ctl)
            visibility = View.GONE
        }
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xE6121212.toInt())
            addView(header); addView(stepBox); addView(body)
        }
        val params = WindowManager.LayoutParams(
            (dm.widthPixels * 0.48f).toInt().coerceAtLeast(480),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dm.widthPixels - width - 16
            y = (dm.heightPixels * 0.27f).toInt() // dưới dải cảnh báo cửa (25% trên cùng)
        }
        // Kéo bằng thanh tiêu đề.
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0
        title.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = params.x; startY = params.y; true }
                MotionEvent.ACTION_MOVE -> {
                    params.x = (startX + (e.rawX - downX)).toInt().coerceIn(0, (dm.widthPixels - 100).coerceAtLeast(0))
                    params.y = (startY + (e.rawY - downY)).toInt().coerceIn(0, (dm.heightPixels - 100).coerceAtLeast(0))
                    runCatching { wm.updateViewLayout(layout, params) }
                    true
                }
                else -> true
            }
        }
        runCatching { wm.addView(layout, params) }.onFailure { return }
        root = layout; lp = params
    }
}
