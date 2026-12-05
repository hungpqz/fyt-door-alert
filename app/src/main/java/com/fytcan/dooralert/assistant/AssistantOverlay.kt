package com.fytcan.dooralert.assistant

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs

/**
 * Giao diện nổi kiểu Kiki:
 * - Icon micro nhỏ ở giữa cạnh dưới màn (kéo ngang để dời), hiện khi bật "nút nổi".
 * - Bấm icon (hoặc phím vô lăng) → bung bảng rộng ở dưới màn: trạng thái, hội thoại (người nói bên phải,
 *   Xiaozhi bên trái), nút micro lớn và nút đóng. Phiên kết thúc thì bảng tự thu lại sau vài giây.
 * Không chặn cảm ứng phần còn lại của màn (bản đồ vẫn dùng được).
 */
class AssistantOverlay(private val ctx: Context, private val onMic: () -> Unit, private val onClose: () -> Unit) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val sp = ctx.getSharedPreferences("assistant", Context.MODE_PRIVATE)
    private val dp = ctx.resources.displayMetrics.density
    private val main = Handler(Looper.getMainLooper())

    private var icon: TextView? = null

    private var panel: View? = null
    private var statusText: TextView? = null
    private var chat: LinearLayout? = null
    private var scroll: ScrollView? = null
    private var mic: TextView? = null
    private var shownLines = 0

    private var state: AsstState = AsstState.Idle
    private var floating = false
    private val collapse = Runnable { hidePanel(); syncIcon() }

    fun render(st: AsstState, lines: List<ChatLine>, floatingEnabled: Boolean) {
        val prev = state
        state = st
        floating = floatingEnabled
        if (!Settings.canDrawOverlays(ctx)) return
        if (st != AsstState.Idle) {
            main.removeCallbacks(collapse)
            if (panel == null) {
                // Bảng mới mở: chỉ hiện hội thoại từ đây trở đi.
                showPanel()
                shownLines = lines.size
            }
        } else if (panel != null && prev != AsstState.Idle) {
            // Để người dùng đọc nốt câu trả lời rồi mới thu lại.
            main.postDelayed(collapse, if (prev is AsstState.Error) 8_000 else 4_000)
        }
        if (panel != null) fill(st, lines)
        syncIcon()
    }

    fun level(v: Float) {
        val m = mic ?: return
        val s = if (state == AsstState.Listening) 1f + (v * 0.8f).coerceAtMost(0.3f) else 1f
        m.scaleX = s; m.scaleY = s
    }

    fun hide() {
        main.removeCallbacks(collapse)
        hidePanel()
        icon?.let { runCatching { wm.removeView(it) } }
        icon = null
    }

    // ---------- icon dưới màn ----------

    private fun syncIcon() {
        val want = floating && panel == null
        if (want && icon == null) attachIcon()
        if (!want && icon != null) { runCatching { wm.removeView(icon) }; icon = null }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachIcon() {
        val size = (60 * dp).toInt()
        val w = ctx.resources.displayMetrics.widthPixels
        val v = TextView(ctx).apply {
            text = "🎤"; textSize = 24f; gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL; setColor(0xE0263238.toInt()); setStroke((2 * dp).toInt(), 0xFF4FC3F7.toInt())
            }
            elevation = 8 * dp
        }
        val p = WindowManager.LayoutParams(size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.BOTTOM or Gravity.START
            // Mặc định giữa cạnh dưới (dashboard chừa trống chỗ này).
            x = sp.getInt(K_X, (w - size) / 2)
            y = (14 * dp).toInt()
        }
        var downX = 0f; var startX = 0; var moved = false
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; startX = p.x; moved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    if (abs(dx) > 12 * dp) moved = true
                    if (moved) {
                        p.x = (startX + dx).toInt().coerceIn(0, w - size)
                        runCatching { wm.updateViewLayout(v, p) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> { if (moved) sp.edit().putInt(K_X, p.x).apply() else onMic(); true }
                else -> false
            }
        }
        runCatching { wm.addView(v, p) }.onSuccess { icon = v }
    }

    // ---------- bảng hội thoại ----------

    private fun showPanel() {
        val dm = ctx.resources.displayMetrics
        val pad = (16 * dp).toInt()
        val status = TextView(ctx).apply { textSize = 20f; setTextColor(0xFFFFFFFF.toInt()) }
        val close = TextView(ctx).apply {
            text = "✕"; textSize = 26f; setTextColor(0xFFB0BEC5.toInt()); gravity = Gravity.CENTER
            setPadding(pad, 0, (4 * dp).toInt(), 0)
            setOnClickListener { main.removeCallbacks(collapse); hidePanel(); syncIcon(); onClose() }
        }
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(status, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(close)
        }
        val list = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val sc = ScrollView(ctx).apply { addView(list); isVerticalScrollBarEnabled = false }
        val micBtn = TextView(ctx).apply {
            text = "🎤"; textSize = 30f; gravity = Gravity.CENTER; setTextColor(0xFFFFFFFF.toInt())
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF455A64.toInt()) }
            setOnClickListener { onMic() }
        }
        val micBox = FrameLayout(ctx).apply {
            addView(micBtn, FrameLayout.LayoutParams((72 * dp).toInt(), (72 * dp).toInt(), Gravity.CENTER))
        }
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, (10 * dp).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 24 * dp; setColor(0xF01A1F24.toInt()); setStroke((1 * dp).toInt(), 0x554FC3F7)
            }
            elevation = 12 * dp
            addView(header)
            addView(sc, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = (8 * dp).toInt() })
            addView(micBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (84 * dp).toInt()))
        }
        val p = WindowManager.LayoutParams(
            (dm.widthPixels * 0.62f).toInt().coerceAtLeast((420 * dp).toInt()).coerceAtMost(dm.widthPixels),
            (dm.heightPixels * 0.55f).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; y = (8 * dp).toInt() }
        runCatching { wm.addView(root, p) }.onSuccess {
            panel = root; statusText = status; chat = list; scroll = sc; mic = micBtn
        }
    }

    private fun hidePanel() {
        panel?.let { runCatching { wm.removeView(it) } }
        panel = null; statusText = null; chat = null; scroll = null; mic = null
    }

    private fun fill(st: AsstState, lines: List<ChatLine>) {
        statusText?.text = when (st) {
            AsstState.Idle -> "Xiaozhi"
            AsstState.Connecting -> "Đang kết nối…"
            is AsstState.NeedActivation -> "Mã kích hoạt: ${st.code}  (xiaozhi.me → Thêm thiết bị)"
            AsstState.Listening -> "Đang nghe, anh nói đi…"
            AsstState.Thinking -> "Đang nghĩ…"
            AsstState.Speaking -> "Đang trả lời (bấm micro để nói chen)"
            is AsstState.Error -> "Lỗi: ${st.message}"
        }
        val color = when (st) {
            AsstState.Listening -> 0xFFD32F2F
            AsstState.Thinking -> 0xFF1976D2
            AsstState.Speaking -> 0xFF388E3C
            is AsstState.NeedActivation -> 0xFFF57C00
            is AsstState.Error -> 0xFF6D4C41
            else -> 0xFF455A64
        }.toInt()
        (mic?.background as? GradientDrawable)?.setColor(color)
        mic?.text = when (st) { AsstState.Speaking -> "🔊"; AsstState.Thinking -> "💭"; else -> "🎤" }

        val list = chat ?: return
        // Danh sách hội thoại giữ tối đa 40 dòng, dòng cũ bị cắt: vẽ lại từ đầu.
        if (lines.size < shownLines) { list.removeAllViews(); shownLines = 0 }
        for (i in shownLines until lines.size) list.addView(bubble(lines[i]))
        shownLines = lines.size
        while (list.childCount > 30) list.removeViewAt(0)
        scroll?.post { scroll?.fullScroll(View.FOCUS_DOWN) }
    }

    private fun bubble(l: ChatLine): View {
        val pad = (12 * dp).toInt()
        val t = TextView(ctx).apply {
            text = l.text
            textSize = if (l.fromUser) 19f else 21f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(pad, (8 * dp).toInt(), pad, (8 * dp).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 16 * dp
                setColor(if (l.fromUser) 0xFF1565C0.toInt() else 0xFF37474F.toInt())
            }
            maxWidth = (ctx.resources.displayMetrics.widthPixels * 0.45f).toInt()
        }
        return LinearLayout(ctx).apply {
            gravity = if (l.fromUser) Gravity.END else Gravity.START
            setPadding(0, (4 * dp).toInt(), 0, (4 * dp).toInt())
            addView(t)
        }
    }

    private companion object { const val K_X = "overlay_x" }
}
