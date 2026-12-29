package com.fytcan.dooralert.msg

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.fytcan.core.link.LinkMessage

/**
 * Cuộc gọi Zalo trên màn xe (thêm 2026-12-29): app "Zalo qua xe" báo trạng thái qua PhoneLink, thẻ nổi hiện tên người gọi
 * và nút Nghe / Từ chối / Gác máy; bấm thì gửi CallAction về điện thoại, điện thoại bấm hộ nút trên thông báo Zalo.
 * Không cần cuộc gọi giả qua HFP nên Zalo không tự cúp. Trong lúc gọi: giữ audio focus để nhạc trên màn tạm dừng.
 * Không ghi tên người gọi vào log.
 */
class CallCard(private val ctx: Context) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val am = ctx.getSystemService(AudioManager::class.java)
    private var root: View? = null
    private var name: TextView? = null
    private var status: TextView? = null
    private var row: LinearLayout? = null
    private var shownState: String? = null
    private var focus: AudioFocusRequest? = null

    /** Nguồn FYT trước khi chuyển sang điện thoại BT (null = chưa chuyển). */
    private var switched = false
    private var prevSource: Int? = null

    fun update(c: LinkMessage.Call?) {
        if (c == null || c.state == LinkMessage.CALL_NONE) { hide(); return }
        holdFocus()
        // Đang nói (hoặc đang gọi đi): đưa nguồn FYT sang điện thoại BT để tiếng thoại Bluetooth ra loa xe.
        if (!switched && c.state != LinkMessage.CALL_RINGING) {
            switched = true
            prevSource = com.fytcan.dooralert.launcher.FytSources.source.value
            android.util.Log.i("DoorAlert", "Cuộc gọi Zalo: nguồn FYT $prevSource -> điện thoại BT")
            com.fytcan.dooralert.bridge.FytRadioControl.callAudioOn(ctx)
        }
        if (!Settings.canDrawOverlays(ctx)) return
        if (root == null) attach()
        name?.text = c.name.ifBlank { "Zalo" }
        status?.text = when (c.state) {
            LinkMessage.CALL_RINGING -> "Cuộc gọi Zalo đến"
            LinkMessage.CALL_DIALING -> "Đang gọi Zalo…"
            else -> "Đang nói chuyện Zalo"
        }
        if (shownState != c.state) { shownState = c.state; buttons(c.state) }
    }

    fun hide() {
        if (switched) {
            switched = false
            android.util.Log.i("DoorAlert", "Cuộc gọi Zalo xong: trả nguồn FYT $prevSource")
            com.fytcan.dooralert.bridge.FytRadioControl.callAudioRestore(ctx, prevSource)
        }
        root?.let { runCatching { wm.removeView(it) } }
        root = null; name = null; status = null; row = null; shownState = null
        focus?.let { am.abandonAudioFocusRequest(it) }
        focus = null
    }

    private fun holdFocus() {
        if (focus != null) return
        val f = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .build()
        am.requestAudioFocus(f)
        focus = f
    }

    private fun dp(v: Int) = (v * ctx.resources.displayMetrics.density).toInt()

    private fun button(text: String, color: Int, action: String) = TextView(ctx).apply {
        this.text = text
        setTextColor(0xFFFFFFFF.toInt()); textSize = 22f; gravity = Gravity.CENTER
        setPadding(dp(28), dp(14), dp(28), dp(14))
        background = GradientDrawable().apply { setColor(color); cornerRadius = dp(32).toFloat() }
        setOnClickListener { PhoneLink.sendAction(action) }
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(8), 0, dp(8), 0) }
    }

    private fun buttons(state: String) {
        val r = row ?: return
        r.removeAllViews()
        if (state == LinkMessage.CALL_RINGING) {
            r.addView(button("Từ chối", 0xFFE53935.toInt(), LinkMessage.ACT_REJECT))
            r.addView(button("Nghe", 0xFF43A047.toInt(), LinkMessage.ACT_ANSWER))
        } else {
            r.addView(button("Gác máy", 0xFFE53935.toInt(), LinkMessage.ACT_HANGUP))
        }
    }

    private fun attach() {
        val dm = ctx.resources.displayMetrics
        val t1 = TextView(ctx).apply { setTextColor(0xFF80DEEA.toInt()); textSize = 16f; maxLines = 1 }
        val t2 = TextView(ctx).apply {
            setTextColor(0xFFFFFFFF.toInt()); textSize = 30f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val r = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(16), 0, 0) }
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(18), dp(24), dp(18))
            background = GradientDrawable().apply { setColor(0xF2172026.toInt()); cornerRadius = dp(22).toFloat() }
            addView(t1); addView(t2); addView(r)
        }
        val lp = WindowManager.LayoutParams(
            (dm.widthPixels * 0.5f).toInt(), WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(90) }
        runCatching { wm.addView(box, lp) }.onFailure { return }
        root = box; status = t1; name = t2; row = r
    }
}
