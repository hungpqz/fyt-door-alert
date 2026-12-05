package com.fytcan.core.assistant

/**
 * Tìm app cần mở theo câu nói. Ưu tiên lệnh tùy chỉnh của người dùng, rồi tới tên app đã cài.
 * So khớp bỏ dấu, bỏ các từ đệm như "mở", "app", "ứng dụng".
 */
object AppMatcher {
    data class Match(val packageName: String, val label: String, val score: Int, val custom: Boolean)

    private val filler = setOf("mo", "bat", "vao", "chay", "app", "ung", "dung", "cho", "toi", "minh", "giup", "di", "nhe", "open", "launch", "the")

    fun core(s: String): List<String> = Vn.words(s).filter { it !in filler }

    /** Điểm 0..100 giữa câu nói và một tên. */
    fun score(spoken: String, name: String): Int {
        val a = core(spoken)
        val b = core(name)
        if (a.isEmpty() || b.isEmpty()) return 0
        val sa = a.joinToString(" ")
        val sb = b.joinToString(" ")
        if (sa == sb) return 100
        // Tên dính liền ("youtube music" vs "youtubemusic")
        if (sa.replace(" ", "") == sb.replace(" ", "")) return 95
        if (" $sa ".contains(" $sb ") || " $sb ".contains(" $sa ")) return 80
        val common = a.toSet().intersect(b.toSet()).size
        val ratio = common.toDouble() / maxOf(a.toSet().size, b.toSet().size)
        return if (ratio >= 0.5) (ratio * 70).toInt() else 0
    }

    fun find(spoken: String, custom: List<CustomCommand>, apps: List<InstalledApp>, minScore: Int = 35): Match? {
        val c = custom.map { Match(it.packageName, it.appLabel, score(spoken, it.phrase), true) }
        val i = apps.map { Match(it.packageName, it.label, score(spoken, it.label), false) }
        // Lệnh tùy chỉnh thắng khi điểm bằng nhau.
        return (c + i).filter { it.score >= minScore }.maxWithOrNull(compareBy<Match> { it.score }.thenBy { if (it.custom) 1 else 0 })
    }
}
