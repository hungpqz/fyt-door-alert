package com.fytcan.core.assistant

/**
 * Tin mới từ RSS công khai của VnExpress: lấy tiêu đề + đoạn tóm tắt ngắn (bỏ HTML, ảnh),
 * đưa cho AI của Xiaozhi tóm tắt và đọc. Không chép bài đầy đủ.
 */
object News {
    data class Item(val title: String, val summary: String, val time: String)

    /** Mục RSS của VnExpress theo chủ đề nói. */
    val TOPICS = linkedMapOf(
        "tin-moi-nhat" to listOf("moi nhat", "tin moi", "tin tuc", "hom nay"),
        "thoi-su" to listOf("thoi su", "trong nuoc"),
        "the-gioi" to listOf("the gioi", "quoc te"),
        "kinh-doanh" to listOf("kinh doanh", "kinh te", "chung khoan", "gia vang"),
        "the-thao" to listOf("the thao", "bong da"),
        "giai-tri" to listOf("giai tri", "showbiz"),
        "phap-luat" to listOf("phap luat", "an ninh"),
        "suc-khoe" to listOf("suc khoe", "y te"),
        "so-hoa" to listOf("so hoa", "cong nghe"),
        "oto-xe-may" to listOf("oto", "o to", "xe may", "xe"),
    )

    fun topic(spoken: String?): String {
        val s = Vn.fold(spoken ?: "")
        if (s.isBlank()) return "tin-moi-nhat"
        TOPICS.keys.firstOrNull { it == s.trim() }?.let { return it }
        // Chủ đề cụ thể trước, "mới nhất / hôm nay" sau cùng ("giá vàng hôm nay" là kinh doanh).
        return TOPICS.entries.filter { it.key != "tin-moi-nhat" }.firstOrNull { (_, words) -> words.any { it in s } }?.key
            ?: "tin-moi-nhat"
    }

    fun url(topic: String) = "https://vnexpress.net/rss/$topic.rss"

    /** Đọc tối đa [max] mục từ XML RSS (không cần thư viện XML: RSS của VnExpress đơn giản). */
    fun parse(xml: String, max: Int = 6): List<Item> =
        Regex("<item>(.*?)</item>", RegexOption.DOT_MATCHES_ALL).findAll(xml).take(max).mapNotNull { m ->
            val body = m.groupValues[1]
            val title = clean(tag(body, "title"))
            if (title.isBlank()) return@mapNotNull null
            Item(title, clean(tag(body, "description")).take(240), tag(body, "pubDate").trim())
        }.toList()

    /** Văn bản gửi cho AI: đánh số, mỗi tin một dòng tiêu đề + tóm tắt. */
    fun forAssistant(topicLabel: String, items: List<Item>): String =
        if (items.isEmpty()) "Không lấy được tin $topicLabel lúc này."
        else "Tin $topicLabel trên VnExpress (hãy tóm tắt ngắn gọn bằng lời của bạn, đọc 3-5 tin chính):\n" +
            items.mapIndexed { i, it -> "${i + 1}. ${it.title}" + if (it.summary.isNotBlank()) " — ${it.summary}" else "" }
                .joinToString("\n")

    private fun tag(s: String, name: String): String =
        Regex("<$name>(.*?)</$name>", RegexOption.DOT_MATCHES_ALL).find(s)?.groupValues?.get(1) ?: ""

    private fun clean(s: String): String = s
        .replace("<![CDATA[", "").replace("]]>", "")
        .replace(Regex("<[^>]+>"), " ")
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
        .replace(Regex("\\s+"), " ").trim()
}
