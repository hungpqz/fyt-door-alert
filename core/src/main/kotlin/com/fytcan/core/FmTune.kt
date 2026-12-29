package com.fytcan.core

/**
 * Radio FM/AM của xe theo tần số ("mở radio 95.6", "FM 99,9", "AM 610"): đổi câu nói thành mã tần số FYT
 * (FM: MHz × 100, AM: kHz — như U_FREQ), và cách gửi C_FREQ để thử (chưa chắc máy nhận MHz×100 hay MHz×10).
 */
object FmTune {
    /** Mã tần số FYT từ câu nói; null nếu không có tần số hợp lệ. */
    fun parse(text: String): Int? {
        val t = text.lowercase().replace(',', '.').replace(Regex("\\s*(chấm|cham|phẩy|phay)\\s*"), ".")
        val m = Regex("(\\d{2,4})(?:\\.(\\d{1,2}))?").find(t) ?: return null
        val whole = m.groupValues[1].toInt()
        val frac = m.groupValues[2]
        val am = Regex("\\bam\\b|khz").containsMatchIn(t)
        if (am && frac.isEmpty() && whole in 531..1629) return whole
        val mhz100 = when {
            frac.isNotEmpty() -> whole * 100 + (if (frac.length == 1) frac.toInt() * 10 else frac.toInt())
            whole in 875..1080 -> whole * 10          // "956" = 95.6
            whole in 88..108 -> whole * 100           // "99" = 99.0
            else -> return if (whole in 531..1629) whole else null
        }
        return mhz100.takeIf { it in 8750..10800 }
    }

    /** Hai khả năng mã hóa C_FREQ: thử [first] trước; [learned] = cách đã thấy chạy. */
    fun encodings(freq: Int, learned: Int? = null): List<Int> {
        if (freq !in 8750..10800) return listOf(freq)   // AM: kHz
        val all = listOf(freq, freq / 10)
        return if (learned == 10) all.reversed() else all
    }

    /** Hệ số của cách mã hóa đã chạy: 100 (MHz×100) hoặc 10 (MHz×10). */
    fun scaleOf(sent: Int): Int = if (sent in 875..1080) 10 else 100
}

/**
 * Tự chuyển nguồn màn FYT sang "Nhạc Bluetooth" khi điện thoại bắt đầu phát (không cần mở app Bluetooth FYT).
 * Chỉ khi trạng thái phát đổi từ dừng sang phát (hoặc, nếu màn chưa từng báo trạng thái, khi đổi bài),
 * nên người dùng chuyển sang FM / YouTube Music trong lúc điện thoại vẫn phát thì không bị kéo lại.
 */
class BtAutoSwitch(private val cooldownMs: Long = 8_000) {
    private var playing = false
    private var stateSeen = false
    private var title = ""
    private var last = Long.MIN_VALUE / 2

    /** Trả true nếu nên gửi chuyển nguồn sang BTAV ngay. */
    fun onState(nowPlaying: Boolean, source: Int?, enabled: Boolean, inCall: Boolean, now: Long): Boolean {
        stateSeen = true
        val edge = nowPlaying && !playing
        playing = nowPlaying
        return edge && ok(source, enabled, inCall, now)
    }

    fun onTitle(t: String, source: Int?, enabled: Boolean, inCall: Boolean, now: Long): Boolean {
        val changed = t.isNotBlank() && t != title
        title = t
        if (!changed || (stateSeen && !playing)) return false
        // Có báo trạng thái: chỉ khi đang phát mà vẫn chưa chuyển lần nào trong lượt phát này thì không cần (edge đã lo).
        return !stateSeen && ok(source, enabled, inCall, now)
    }

    private fun ok(source: Int?, enabled: Boolean, inCall: Boolean, now: Long): Boolean {
        if (!enabled || inCall) return false
        if (source == FytMedia.SRC_BTAV || source == FytMedia.SRC_BTPHONE) return false
        if (now - last < cooldownMs) return false
        last = now
        return true
    }
}
