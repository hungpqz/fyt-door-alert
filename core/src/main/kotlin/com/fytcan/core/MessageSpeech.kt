package com.fytcan.core

import com.fytcan.core.link.LinkMessage

/** Đọc bao nhiêu của một tin nhắn. */
enum class ReadMode(val labelVi: String) {
    FULL("Đọc cả nội dung"),
    SENDER("Chỉ đọc tên người gửi");

    companion object {
        fun parse(s: String?) = entries.firstOrNull { it.name == s } ?: FULL
    }
}

/** Tin nhắn từ điện thoại → câu để đọc bằng giọng tiếng Việt. */
object MessageSpeech {
    /** Đọc tối đa chừng này ký tự (khoảng 25 giây). */
    const val MAX_CHARS = 300

    private val URL = Regex("""(?:https?://|www\.)\S+""", RegexOption.IGNORE_CASE)
    private val REPEAT = Regex("""([^\d\s])\1{3,}""")
    private val SPACE = Regex("""\s+""")

    /** Bỏ thứ không đọc được (biểu tượng cảm xúc, link). Rỗng = không còn gì để đọc. */
    fun clean(text: String): String {
        val noUrl = URL.replace(text, " đường link ")
        val sb = StringBuilder()
        noUrl.replace("\uFE0F", "").replace("\uFE0E", "").codePoints().forEach { c ->
            when (Character.getType(c).toByte()) {
                Character.OTHER_SYMBOL, Character.MODIFIER_SYMBOL, Character.SURROGATE, Character.PRIVATE_USE,
                Character.FORMAT, Character.ENCLOSING_MARK, Character.CONTROL, Character.LINE_SEPARATOR,
                Character.PARAGRAPH_SEPARATOR, Character.UNASSIGNED -> sb.append(' ')
                else -> sb.appendCodePoint(c)
            }
        }
        // "alooooo" → "aloo": số thì giữ nguyên ("1000000").
        val s = SPACE.replace(REPEAT.replace(sb, "$1$1"), " ").trim()
        return if (s.none { it.isLetterOrDigit() }) "" else s
    }

    private fun shorten(s: String): String {
        if (s.length <= MAX_CHARS) return s
        val cut = s.lastIndexOf(' ', MAX_CHARS).takeIf { it > MAX_CHARS / 2 } ?: MAX_CHARS
        return s.substring(0, cut).trimEnd(',', '.', ' ') + ". Tin còn dài, xem trên điện thoại"
    }

    /**
     * Câu đọc, hoặc null nếu tin không có nội dung đọc được.
     * [previous] = tin vừa đọc ngay trước: cùng người thì không nhắc lại tên.
     */
    fun phrase(n: LinkMessage.Note, mode: ReadMode, previous: LinkMessage.Note? = null): String? {
        val text = clean(n.text)
        if (text.isEmpty()) return null
        val sender = clean(n.sender)
        val group = clean(n.group)
        val same = previous != null && previous.pkg == n.pkg && previous.sender == n.sender && previous.group == n.group
        val who = when {
            sender.isEmpty() -> group
            group.isEmpty() || group == sender -> sender
            else -> "$sender trong nhóm $group"
        }
        if (mode == ReadMode.SENDER) {
            if (same) return null
            return if (who.isEmpty()) "Có thông báo từ ${n.app}" else "${n.app}. $who nhắn tin"
        }
        val body = shorten(text)
        return when {
            who.isEmpty() -> "${n.app}. $body"
            same -> "Nhắn tiếp: $body"
            else -> "${n.app}. $who nhắn: $body"
        }
    }
}

/**
 * Hàng đợi tin chờ đọc. Bỏ tin trùng (nối lại thì điện thoại có thể gửi lại), bỏ tin đã chờ quá lâu,
 * giữ tối đa [max] tin mới nhất. Không tự khóa: gọi từ một luồng.
 */
class ReadQueue(private val max: Int = 8, private val staleMs: Long = 3 * 60_000L) {
    private data class Item(val note: LinkMessage.Note, val atMs: Long)

    private val items = ArrayDeque<Item>()
    private val seen = LinkedHashSet<String>()

    val size: Int get() = items.size

    /** Trả false nếu tin này đã nhận rồi. */
    fun add(n: LinkMessage.Note, nowMs: Long): Boolean {
        if (!seen.add(n.id)) return false
        if (seen.size > 200) seen.remove(seen.first())
        items.addLast(Item(n, nowMs))
        while (items.size > max) items.removeFirst()
        return true
    }

    fun next(nowMs: Long): LinkMessage.Note? {
        while (true) {
            val i = items.removeFirstOrNull() ?: return null
            if (nowMs - i.atMs <= staleMs) return i.note
        }
    }

    fun clear() = items.clear()
}
