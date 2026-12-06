package com.fytcan.core

/**
 * Bảng tín hiệu xe hiển thị thử (overlay + màn Ghi log). Thuần Kotlin để test trên máy tính.
 *
 * Nhận mọi CanEvent, đọc theo hồ sơ xe (điện áp, số lùi, đèn, tốc độ, vòng tua, cửa) và
 * giải mã khung Raise 7:1019 (phím, thân xe, cảm biến lùi, đồng hồ xe). Dòng nào vừa đổi
 * trong [freshMs] được đánh dấu để mắt thấy ngay.
 *
 * Không thread-safe: bên gọi tự đồng bộ.
 */
class SignalBoard(
    var profile: DoorProfile,
    private val freshMs: Long = 2_000,
    private val maxRecent: Int = 6,
    /** Tên người dùng đặt cho mã (labels.json), null nếu chưa đặt. */
    private val labelOf: (CanKey) -> String? = { null },
) {
    data class Line(val label: String, val value: String, val fresh: Boolean)

    data class Change(val key: CanKey, val old: IntArray?, val new: IntArray, val timeMs: Long) {
        fun text(label: String?): String =
            "$key " + (old?.joinToString(";") ?: "—") + " → " + new.joinToString(";") +
                (label?.let { " ($it)" } ?: "")
    }

    private val last = HashMap<CanKey, CanEvent>()
    private val changedAt = HashMap<CanKey, Long>()
    private val frames = HashMap<Int, RaiseFrame>()
    private val frameAt = HashMap<Int, Long>()
    private var lastKey: RaiseFrame.KeyPress? = null
    private var lastKeyAt = 0L
    private val recent = ArrayDeque<Change>()
    var eventCount = 0L
        private set

    fun onEvent(ev: CanEvent) {
        eventCount++
        val prev = last.put(ev.key, ev)
        val changed = !ev.sameValueAs(prev)
        if (changed) changedAt[ev.key] = ev.timeMs
        if (ev.key == Defaults.RAISE_RAW) {
            for (f in RaiseFrame.parse(ev.ints)) {
                if (!f.checksumOk) continue
                if (frames[f.cmd] != f) frameAt[f.cmd] = ev.timeMs
                frames[f.cmd] = f
                f.key()?.let { if (it.state != 0 || lastKey?.code != it.code) { lastKey = it; lastKeyAt = ev.timeMs } }
            }
            return
        }
        if (changed && prev != null && ev.key !in profile.keys) {
            recent.addFirst(Change(ev.key, prev.ints, ev.ints, ev.timeMs))
            while (recent.size > maxRecent) recent.removeLast()
        }
    }

    /** Ghi chú dễ đọc cho một sự kiện, dùng ở cột note của log CSV. "" nếu không biết nghĩa. */
    fun noteFor(ev: CanEvent): String {
        if (ev.key == Defaults.RAISE_RAW) {
            return RaiseFrame.parse(ev.ints).filter { it.checksumOk }.joinToString(" | ") { it.describe() }
        }
        val p = profile
        p.doors.entries.firstOrNull { it.value?.key == ev.key }?.let { (door, sig) ->
            return door.labelVi + " " + if (sig!!.isOpen(ev) == true) "MỞ" else "đóng"
        }
        p.voltage?.read(ev)?.let { return "Điện áp %.1f V".format(it) }
        p.reverse?.isOpen(ev)?.let { return if (it) "Số lùi: ĐANG LÙI" else "Số lùi: không" }
        p.lights?.isOpen(ev)?.let { return if (it) "Đèn: BẬT" else "Đèn: tắt" }
        p.speed?.read(ev)?.let { return "Tốc độ %.0f km/h".format(it) }
        p.rpm?.read(ev)?.let { return "Vòng tua %.0f".format(it) }
        return labelOf(ev.key).orEmpty()
    }

    fun lines(nowMs: Long): List<Line> {
        val p = profile
        val out = ArrayList<Line>()
        fun fresh(k: CanKey?) = k != null && (changedAt[k]?.let { nowMs - it < freshMs } ?: false)
        fun freshCmd(cmd: Int) = frameAt[cmd]?.let { nowMs - it < freshMs } ?: false

        out += value("Điện áp", p.voltage, "%.1f V", nowMs, ::fresh)
        engineOn()?.let { out += Line("Máy", if (it) "ĐANG NỔ (≥ ${Defaults.ENGINE_ON_VOLTS} V)" else "tắt", fresh(p.voltage?.key)) }
        out += onOff("Số lùi", p.reverse, "ĐANG LÙI", "không", ::fresh)
        // Hộp Raise này không báo đèn / vòng tua: chỉ hiện khi người dùng tự gán mã.
        if (p.lights != null) out += onOff("Đèn", p.lights, "BẬT", "tắt", ::fresh)
        out += value("Tốc độ", p.speed, "%.0f km/h", nowMs, ::fresh)
        if (p.rpm != null) out += value("Vòng tua", p.rpm, "%.0f v/ph", nowMs, ::fresh)

        val doorText = Door.entries.joinToString("  ") { d ->
            val sig = p.doors[d]
            val st = when {
                sig == null -> "—"
                else -> last[sig.key]?.let { sig.isOpen(it) }?.let { if (it) "MỞ" else "đóng" } ?: "?"
            }
            "${SHORT[d]} $st"
        }
        out += Line("Cửa", doorText, p.doors.values.any { fresh(it?.key) })

        val k = lastKey
        out += Line(
            "Phím xe",
            if (k == null) "chưa bấm" else "mã ${k.code}" + (RaiseFrame.KEY_NAMES[k.code]?.let { " ($it)" } ?: "") +
                " " + stateVi(k.state) + " · " + ago(nowMs - lastKeyAt),
            k != null && nowMs - lastKeyAt < freshMs,
        )
        frames[RaiseFrame.CMD_BODY]?.let { out += Line("Thân xe 0x24", it.data.joinToString(" ") { b -> "%02X".format(b) }, freshCmd(it.cmd)) }
        frames[RaiseFrame.CMD_AIR]?.let { out += Line("Điều hòa", Climate.decode(it.data)?.let { s -> AirTests.describe(s) } ?: it.data.joinToString(" ") { b -> "%02X".format(b) }, freshCmd(it.cmd)) }
        frames[RaiseFrame.CMD_REAR_PARK]?.let { out += Line("Cảm biến lùi", it.data.joinToString(";"), freshCmd(it.cmd)) }
        frames[RaiseFrame.CMD_FRONT_PARK]?.let { out += Line("Cảm biến trước", it.data.joinToString(";"), freshCmd(it.cmd)) }
        frames[RaiseFrame.CMD_STEER]?.let { out += Line("Vô lăng?", it.data.joinToString(";"), freshCmd(it.cmd)) }
        frames[RaiseFrame.CMD_CLOCK]?.let { out += Line("Đồng hồ xe", it.describe().removePrefix("Đồng hồ xe "), false) }

        for (c in recent) {
            out += Line("Mã đổi", c.text(labelOf(c.key)) + " · " + ago(nowMs - c.timeMs), nowMs - c.timeMs < freshMs)
        }
        return out
    }

    /** Điện áp ắc quy hiện tại (V), null nếu chưa có. */
    fun voltage(): Double? {
        val v = profile.voltage ?: return null
        return last[v.key]?.let { v.read(it) }
    }

    /** Khung thô Raise mới nhất theo lệnh và thời điểm nó đổi lần cuối (ms). */
    fun frame(cmd: Int): Pair<RaiseFrame, Long>? {
        val f = frames[cmd] ?: return null
        return f to (frameAt[cmd] ?: 0L)
    }

    /** Tốc độ theo CAN (km/h), null nếu không có mã hoặc chưa có dữ liệu. */
    fun speed(): Double? {
        val v = profile.speed ?: return null
        return last[v.key]?.let { v.read(it) }
    }

    /** Đang vào số lùi theo CAN, null nếu không có mã hoặc chưa có dữ liệu. */
    fun reverse(): Boolean? {
        val r = profile.reverse ?: return null
        return last[r.key]?.let { r.isOpen(it) }
    }

    /** null nếu không có mã điện áp hoặc chưa có dữ liệu. */
    fun engineOn(): Boolean? {
        val v = profile.voltage ?: return null
        val ev = last[v.key] ?: return null
        return (v.read(ev) ?: return null) >= Defaults.ENGINE_ON_VOLTS
    }

    private fun value(
        label: String, sig: ValueSignal?, fmt: String, nowMs: Long, fresh: (CanKey?) -> Boolean,
    ): Line {
        if (sig == null) return Line(label, "chưa có mã", false)
        val ev = last[sig.key] ?: return Line(label, "chưa có dữ liệu (${sig.key})", false)
        val v = sig.read(ev) ?: return Line(label, "mảng ngắn (${sig.key})", false)
        return Line(label, fmt.format(v) + "  [${sig.key}=${ev.ints.getOrNull(sig.index)}]", fresh(sig.key))
    }

    private fun onOff(
        label: String, sig: DoorSignal?, on: String, off: String, fresh: (CanKey?) -> Boolean,
        missing: String = "chưa có mã",
    ): Line {
        if (sig == null) return Line(label, missing, false)
        val ev = last[sig.key] ?: return Line(label, "chưa có dữ liệu (${sig.key})", false)
        val st = sig.isOpen(ev) ?: return Line(label, "mảng ngắn (${sig.key})", false)
        return Line(label, (if (st) on else off) + "  [${sig.key}]", fresh(sig.key))
    }

    companion object {
        val SHORT = mapOf(
            Door.FRONT_LEFT to "Lái", Door.FRONT_RIGHT to "Phụ", Door.REAR_LEFT to "SauT",
            Door.REAR_RIGHT to "SauP", Door.TRUNK to "Cốp", Door.HOOD to "Capo",
        )

        fun stateVi(s: Int) = when (s) { 1 -> "nhấn"; 0 -> "nhả"; 2 -> "giữ"; else -> "trạng thái $s" }

        fun ago(ms: Long): String = when {
            ms < 1_000 -> "vừa xong"
            ms < 60_000 -> "${ms / 1000} s trước"
            else -> "${ms / 60_000} ph trước"
        }
    }
}
