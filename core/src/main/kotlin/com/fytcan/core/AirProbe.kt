package com.fytcan.core

/**
 * Bài dò mã điều hòa: người dùng làm từng thao tác AC theo bước, app ghi mọi "kênh" thay đổi
 * rồi tự suy ra kênh nào là nhiệt độ, quạt, bật/tắt AC... CHỈ ĐỌC: không gửi gì xuống xe.
 *
 * Kênh = một ô số: "m:c[i]" (phần tử i của mã module m, code c) hoặc "R21[i]" (byte i của khung thô
 * Raise lệnh 0x21 trong 7:1019). Bỏ khung phím 0x20 và đồng hồ 0x26 (tự đổi, không liên quan AC).
 */
class AirProbe(val steps: List<Step> = STEPS) {
    enum class Kind { BASELINE, TOGGLE, UP, DOWN, OTHER }

    /** group: các bước UP/DOWN cùng nhóm (vd "temp") được ghép để tìm kênh đi lên rồi đi xuống. */
    data class Step(val title: String, val detail: String, val kind: Kind, val group: String = "")

    /** Một kênh đổi trong một bước: giá trị lúc đầu bước và các giá trị lần lượt sau đó. */
    data class Trace(val channel: String, val start: Int?, val values: List<Int>) {
        val end: Int? get() = values.lastOrNull() ?: start
        val seq: List<Int> get() = listOfNotNull(start) + values
        fun monotonic(up: Boolean): Boolean {
            val s = seq
            return s.size >= 2 && s.zipWithNext().all { (a, b) -> if (up) b > a else b < a }
        }
        fun text() = seq.joinToString("→")
    }

    data class Candidate(val group: String, val channel: String, val up: Trace, val down: Trace?, val inverted: Boolean)
    data class Toggle(val stepTitle: String, val channel: String, val start: Int?, val other: Int, val bits: Int?)

    data class Result(
        val ranges: List<Candidate>,
        val toggles: List<Toggle>,
        val others: Map<String, List<Trace>>,
        val noisy: Set<String>,
        val notes: Map<Int, String>,
    )

    private val last = HashMap<String, Int>()
    private val perStep = ArrayList<LinkedHashMap<String, Trace>>()
    private val notes = HashMap<Int, String>()
    var current = -1
        private set

    val finished get() = current >= steps.size

    fun start() { if (current < 0) advance() }
    fun next() = advance()
    fun skip() { if (current in steps.indices) perStep[current].clear(); advance() }
    fun stop() { current = steps.size }

    /** Ghi chú người dùng nhập cho bước (vd số độ đang hiện trên bảng AC). */
    fun note(step: Int, text: String) { if (text.isBlank()) notes.remove(step) else notes[step] = text.trim() }

    private fun advance() {
        current++
        if (current < steps.size) perStep += LinkedHashMap()
    }

    fun onEvent(ev: CanEvent) {
        if (ev.key == Defaults.RAISE_RAW) {
            for (f in RaiseFrame.parse(ev.ints)) {
                if (!f.checksumOk || f.cmd == RaiseFrame.CMD_KEY || f.cmd == RaiseFrame.CMD_CLOCK) continue
                f.data.forEachIndexed { i, b -> put("R%02X[%d]".format(f.cmd, i), b) }
            }
        } else {
            ev.ints.take(MAX_INTS).forEachIndexed { i, v -> put("${ev.module}:${ev.code}[$i]", v) }
        }
    }

    private fun put(ch: String, v: Int) {
        val prev = last.put(ch, v)
        if (prev == v) return
        if (current !in steps.indices) return
        val m = perStep[current]
        val t = m[ch]
        // Lần đầu thấy kênh (prev == null) chỉ ghi làm giá trị đầu, chưa tính là "đổi".
        m[ch] = when {
            t != null -> t.copy(values = t.values + v)
            prev == null -> return
            else -> Trace(ch, prev, listOf(v))
        }
    }

    fun changedCount(step: Int): Int = perStep.getOrNull(step)?.size ?: 0

    fun result(): Result {
        val noisy = steps.indices.filter { steps[it].kind == Kind.BASELINE }
            .flatMap { perStep.getOrNull(it)?.keys.orEmpty() }.toSet()
        fun traces(i: Int) = perStep.getOrNull(i)?.values.orEmpty().filter { it.channel !in noisy }

        val ranges = ArrayList<Candidate>()
        for (g in steps.map { it.group }.filter { it.isNotEmpty() }.distinct()) {
            val upIdx = steps.indices.firstOrNull { steps[it].group == g && steps[it].kind == Kind.UP } ?: continue
            val downIdx = steps.indices.firstOrNull { steps[it].group == g && steps[it].kind == Kind.DOWN }
            val downs = downIdx?.let { traces(it) }.orEmpty().associateBy { it.channel }
            for (u in traces(upIdx)) {
                val dir = when { u.monotonic(true) -> true; u.monotonic(false) -> false; else -> continue }
                val d = downs[u.channel]
                if (downIdx != null && d != null && !d.monotonic(!dir)) continue
                ranges += Candidate(g, u.channel, u, d, inverted = !dir)
            }
        }
        // Có kênh khớp cả lên lẫn xuống thì xếp trước; trong nhóm, ít bước lẻ hơn (sát số nấc) xếp trước.
        ranges.sortWith(compareBy({ it.group }, { if (it.down != null) 0 else 1 }, { it.up.values.size }))

        val toggles = ArrayList<Toggle>()
        val others = LinkedHashMap<String, List<Trace>>()
        steps.forEachIndexed { i, s ->
            when (s.kind) {
                Kind.TOGGLE -> for (t in traces(i)) {
                    val other = t.values.firstOrNull { it != t.start } ?: continue
                    toggles += Toggle(s.title, t.channel, t.start, other, t.start?.let { it xor other })
                }
                Kind.OTHER -> others[s.title] = traces(i)
                else -> {}
            }
        }
        return Result(ranges, toggles, others, noisy, notes.toMap())
    }

    /** Báo cáo đọc được, tiếng Việt, để xem trên màn và gửi kèm khi phân tích. */
    fun report(): String = buildString {
        val r = result()
        appendLine("KẾT QUẢ DÒ MÃ ĐIỀU HÒA")
        appendLine("Kênh tự nhảy lúc ngồi yên (đã loại): ${r.noisy.size}")
        steps.forEachIndexed { i, s ->
            appendLine("Bước ${i + 1} ${s.title}: ${changedCount(i)} kênh đổi" + (r.notes[i]?.let { " · ghi chú: $it" } ?: ""))
        }
        appendLine()
        for (g in r.ranges.map { it.group }.distinct()) {
            appendLine("== ${GROUP_NAMES[g] ?: g}: kênh đổi đều theo nấc ==")
            for (c in r.ranges.filter { it.group == g }.take(6)) {
                append("• ${c.channel}: lên ${c.up.text()}")
                c.down?.let { append(" | xuống ${it.text()}") }
                if (c.inverted) append(" (ngược chiều)")
                appendLine()
            }
            appendLine()
        }
        if (r.ranges.isEmpty()) appendLine("Chưa thấy kênh nào đổi đều theo nấc nhiệt độ/quạt.\n")
        if (r.toggles.isNotEmpty()) {
            appendLine("== Bật/tắt ==")
            for (t in r.toggles.take(20)) {
                append("• ${t.stepTitle}: ${t.channel} ${t.start}→${t.other}")
                t.bits?.let { if (it != 0) append(" (bit đổi 0x%02X)".format(it)) }
                appendLine()
            }
            appendLine()
        }
        for ((title, ts) in r.others) {
            if (ts.isEmpty()) continue
            appendLine("== $title ==")
            ts.take(10).forEach { appendLine("• ${it.channel}: ${it.text()}") }
            appendLine()
        }
    }

    companion object {
        const val MAX_INTS = 8
        val GROUP_NAMES = mapOf("temp" to "Nhiệt độ", "fan" to "Quạt")

        val STEPS = listOf(
            Step("Ngồi yên 10 giây", "Máy nổ, AC đang bật, bảng AC đang hiện. Không chạm gì 10 giây.", Kind.BASELINE),
            Step("Tắt rồi bật AC", "Bấm nút A/C tắt, đợi 3 giây, bấm bật lại, đợi 3 giây.", Kind.TOGGLE),
            Step("Tăng nhiệt độ 3 nấc", "Ghi số độ đang hiện vào ô bên dưới trước khi bấm. Bấm tăng 3 nấc, mỗi nấc cách 2 giây.", Kind.UP, "temp"),
            Step("Giảm nhiệt độ 3 nấc", "Bấm giảm 3 nấc, mỗi nấc cách 2 giây (về lại số độ ban đầu).", Kind.DOWN, "temp"),
            Step("Tăng quạt 2 nấc", "Bấm tăng tốc độ quạt 2 nấc, mỗi nấc cách 2 giây.", Kind.UP, "fan"),
            Step("Giảm quạt 2 nấc", "Bấm giảm quạt 2 nấc, mỗi nấc cách 2 giây.", Kind.DOWN, "fan"),
            Step("Lấy gió trong/ngoài", "Bấm nút lấy gió trong (quay vòng) 1 lần, đợi 3 giây, bấm lại.", Kind.TOGGLE),
            Step("Chế độ thổi", "Bấm chuyển chế độ thổi (mặt, chân, kính…) qua từng chế độ, mỗi lần cách 2 giây, về lại chế độ đầu.", Kind.OTHER),
            Step("Sấy kính", "Bật sấy kính trước 3 giây rồi tắt. Xe không có thì bấm Bỏ qua.", Kind.TOGGLE),
        )

        fun asChecklist(steps: List<Step> = STEPS) = steps.map { ActionStep(it.title, it.detail) }
    }
}
