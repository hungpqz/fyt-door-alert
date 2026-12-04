package com.fytcan.core

/**
 * Định dạng log CSV của màn Debug:
 *   thời_điểm_ms,module,code,ints,flts,strs,ghi_chú
 * Mảng ghi dạng phân cách bằng ';' ; strs được bỏ dấu ',' ';' và xuống dòng.
 */
object CanCsv {
    const val HEADER = "time_ms,module,code,ints,flts,strs,note"

    fun format(ev: CanEvent, note: String = ""): String = listOf(
        ev.timeMs.toString(),
        ev.module.toString(),
        ev.code.toString(),
        ev.ints.joinToString(";"),
        ev.flts.joinToString(";"),
        ev.strs.joinToString(";") { clean(it ?: "") },
        clean(note),
    ).joinToString(",")

    /** null nếu là dòng tiêu đề hoặc dòng hỏng. */
    fun parse(line: String): CanEvent? {
        val p = line.split(",")
        if (p.size < 6) return null
        val t = p[0].toLongOrNull() ?: return null
        return CanEvent(
            module = p[1].toIntOrNull() ?: return null,
            code = p[2].toIntOrNull() ?: return null,
            ints = p[3].splitNonEmpty().map { it.toInt() }.toIntArray(),
            flts = p[4].splitNonEmpty().map { it.toFloat() }.toFloatArray(),
            strs = p[5].splitNonEmpty().toTypedArray(),
            timeMs = t,
        )
    }

    private fun String.splitNonEmpty() = if (isEmpty()) emptyList() else split(";")
    private fun clean(s: String) = s.replace(Regex("[,;\\r\\n]"), " ")
}
