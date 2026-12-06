package com.fytcan.core

import kotlin.math.abs

/**
 * Dò góc lái (để sau này vẽ vạch lùi cong). CHỈ ĐỌC, hai nguồn cùng lúc:
 *  - Hộp CAN Raise qua com.syu.ms (mọi mã module + khung thô 7:1019), xem hộp có gửi góc lái không.
 *  - Bộ ELM327 cắm cổng OBD: (a) NGHE thụ động bus HS-CAN (ATMA, ELM ở chế độ im lặng),
 *    (b) đọc mã Ford mode 22 (ReadDataByIdentifier, chỉ đọc) từ PSCM / ABS / túi khí.
 *
 * Người dùng giữ vô lăng ở Giữa → Hết trái → Hết phải → Về giữa; mỗi vị trí app chụp giá trị
 * của mọi "kênh". Kênh là góc lái nếu: đứng yên trong cùng vị trí, trái và phải khác hẳn nhau,
 * và giữa nằm giữa trái/phải (về giữa thì quay lại gần như cũ).
 */
object SteerProbe {
    enum class Pos(val vi: String, val detail: String) {
        CENTER("Giữa", "Để vô lăng thẳng (bánh xe thẳng). Bỏ tay ra rồi bấm Đo."),
        LEFT("Hết trái", "Đánh lái hết cỡ sang TRÁI và giữ yên, rồi bấm Đo."),
        RIGHT("Hết phải", "Đánh lái hết cỡ sang PHẢI và giữ yên, rồi bấm Đo."),
        CENTER2("Về giữa", "Trả vô lăng về thẳng, bỏ tay ra, rồi bấm Đo."),
    }

    /** Một mô-đun Ford trên HS-CAN: địa chỉ gửi, nhận = gửi + 8. */
    data class Ecu(val name: String, val tx: Int) {
        val rx: Int get() = tx + 8
        val hex: String get() = "%03X".format(tx)
    }

    /** Mô-đun có thể biết góc lái trên Fiesta Mk7: trợ lực điện (PSCM), ABS/ESP, túi khí. */
    val ECUS = listOf(
        Ecu("Trợ lực lái PSCM", 0x730),
        Ecu("ABS/ESP", 0x760),
        Ecu("Túi khí RCM", 0x737),
    )

    /** Mã dùng để biết mô-đun có trả lời không (VIN, số phần mềm, số linh kiện). */
    val PING_DIDS = listOf(0xF190, 0xF188, 0xF111)

    /**
     * Dải mã mode 22 quét lần đo đầu (vị trí Giữa). Ford để thông số "sống" chủ yếu ở 0x32xx–0x33xx,
     * thêm 0xDD00–0xDD1F (mã chung của Ford). Các lần đo sau chỉ đọc lại mã đã trả lời.
     */
    val SWEEP_DIDS: List<Int> = (0x3200..0x33FF) + (0xDD00..0xDD1F)

    /** Cửa sổ nghe thụ động: lọc theo dải ID (ATCF id / ATCM 700) để bộ ELM rẻ đỡ tràn bộ đệm. */
    val SNIFF_WINDOWS = listOf(0x000, 0x100, 0x200, 0x300, 0x400)

    /** ID ứng viên đã biết trên Ford cùng đời (Focus Mk3: 0x010, 2 byte cuối, 0x8000 = thẳng). Chưa xác minh trên Fiesta. */
    val KNOWN_CAN_IDS = listOf(0x010, 0x076, 0x080, 0x082, 0x083)

    /** Góc vô lăng tối đa ước chừng của Fiesta Mk7 (≈ 2,6 vòng từ hết trái tới hết phải). */
    const val LOCK_DEG = 470.0

    // ---- Phân tích ----

    data class Candidate(
        val channel: String,
        val center: Int,
        val left: Int,
        val right: Int,
        val center2: Int?,
        val spread: Int,
        val score: Double,
    ) {
        val leftIsLower get() = left < right
        /** Ước lượng số đơn vị cho 1 độ (giả sử hết lái ≈ LOCK_DEG). */
        val perDeg: Double get() = abs(right - left) / (2 * LOCK_DEG)
        fun text(): String {
            val c2 = center2?.let { " → về giữa $it" } ?: ""
            return "$channel: giữa $center, trái $left, phải $right$c2 (dao động ±$spread, ≈%.2f/độ)".format(perDeg)
        }
    }

    class Recorder {
        private val data = HashMap<Pos, HashMap<String, MutableList<Int>>>()

        fun add(pos: Pos, channel: String, value: Int) {
            data.getOrPut(pos) { HashMap() }.getOrPut(channel) { ArrayList() }.add(value)
        }

        /** Các byte của một khung CAN thụ động: kênh byte đơn + cặp 16 bit (lớn trước / nhỏ trước, có dấu). */
        fun addFrame(pos: Pos, id: Int, bytes: IntArray) = addBytes(pos, "CAN %03X".format(id), bytes)

        /** Dữ liệu trả lời mode 22 (sau 62 hi lo). */
        fun addDid(pos: Pos, ecu: Ecu, did: Int, bytes: IntArray) = addBytes(pos, "DID ${ecu.hex}:%04X".format(did), bytes)

        /** Kênh của hộp Raise (mã module hoặc byte khung thô), giá trị đơn. */
        fun addBox(pos: Pos, channel: String, value: Int) = add(pos, "BOX $channel", value)

        private fun addBytes(pos: Pos, prefix: String, b: IntArray) {
            for (i in b.indices) add(pos, "$prefix b$i", b[i])
            for (i in 0 until b.size - 1) {
                val be = (b[i] shl 8) or b[i + 1]
                val le = (b[i + 1] shl 8) or b[i]
                add(pos, "$prefix b$i-${i + 1}", be)
                add(pos, "$prefix b$i-${i + 1} có dấu", toSigned16(be))
                add(pos, "$prefix b${i + 1}-$i nhỏ trước", le)
                add(pos, "$prefix b${i + 1}-$i nhỏ trước có dấu", toSigned16(le))
            }
        }

        fun positions(): Set<Pos> = data.keys
        fun channelCount(pos: Pos): Int = data[pos]?.size ?: 0
        fun sources(pos: Pos): Map<String, Int> = data[pos].orEmpty().keys
            .groupingBy { it.substringBefore(' ') }.eachCount()

        /** Kênh có hành vi giống góc lái, tốt nhất trước. Cần đủ Giữa, Trái, Phải. */
        fun analyse(max: Int = 15): List<Candidate> {
            val c = data[Pos.CENTER] ?: return emptyList()
            val l = data[Pos.LEFT] ?: return emptyList()
            val r = data[Pos.RIGHT] ?: return emptyList()
            val c2 = data[Pos.CENTER2]
            val out = ArrayList<Candidate>()
            for ((ch, cv) in c) {
                val lv = l[ch] ?: continue
                val rv = r[ch] ?: continue
                val c2v = c2?.get(ch)
                val mc = median(cv); val ml = median(lv); val mr = median(rv)
                val span = abs(mr - ml)
                val wide = ch.contains('-')
                if (span < if (wide) 40 else 8) continue
                val spread = listOfNotNull(cv, lv, rv, c2v).maxOf { it.max() - it.min() }
                if (spread * 6 > span) continue                           // nhảy lung tung trong cùng vị trí
                val lo = minOf(ml, mr); val hi = maxOf(ml, mr)
                val margin = span / 10
                if (mc <= lo + margin || mc >= hi - margin) continue       // giữa phải nằm giữa trái/phải
                val m2 = c2v?.let { median(it) }
                if (m2 != null && abs(m2 - mc) * 4 > span) continue        // về giữa phải gần giữa
                // Ưu tiên: đối xứng quanh giữa, dải rộng, có kiểm về giữa, ít dao động.
                val sym = 1.0 - abs(abs(ml - mc) - abs(mr - mc)).toDouble() / span
                val score = sym * 2 + (if (m2 != null) 1.0 else 0.0) + (if (wide) 1.0 else 0.0) -
                    spread.toDouble() / span + (if (ch.startsWith("DID") || ch.startsWith("CAN")) 0.5 else 0.0)
                out += Candidate(ch, mc, ml, mr, m2, spread / 2, score)
            }
            // Một khung/mã có nhiều biến thể (byte đơn, cặp, có dấu…) cùng đạt: giữ biến thể điểm cao nhất.
            return out.sortedByDescending { it.score }
                .distinctBy { if (it.channel.startsWith("BOX")) it.channel else it.channel.substringBefore(" b") }
                .take(max)
        }

        fun report(extra: List<String> = emptyList()): String {
            val sb = StringBuilder()
            for (p in Pos.entries) {
                val s = sources(p)
                if (s.isEmpty()) continue
                sb.append("${p.vi}: ").append(s.entries.joinToString(", ") { "${it.key} ${it.value} kênh" }).append('\n')
            }
            if (extra.isNotEmpty()) sb.append('\n').append(extra.joinToString("\n")).append('\n')
            val missing = listOf(Pos.CENTER, Pos.LEFT, Pos.RIGHT).filter { it !in data }
            if (missing.isNotEmpty()) {
                sb.append("\nChưa đo đủ: ").append(missing.joinToString { it.vi }).append(". Cần Giữa, Hết trái, Hết phải.\n")
                return sb.toString()
            }
            val cands = analyse()
            sb.append('\n')
            if (cands.isEmpty()) {
                sb.append("KHÔNG thấy kênh nào đổi theo vô lăng.\n")
                sb.append("Nghĩa là: hộp Raise không gửi góc lái, và qua OBD (bus nghe được + mã mode 22 đã quét) cũng chưa thấy.\n")
            } else {
                val box = cands.filter { it.channel.startsWith("BOX") }
                val obd = cands.filter { !it.channel.startsWith("BOX") }
                sb.append(if (box.isEmpty()) "Hộp Raise: KHÔNG gửi góc lái.\n" else "Hộp Raise CÓ kênh đổi theo vô lăng:\n")
                box.forEach { sb.append("  ").append(it.text()).append('\n') }
                sb.append(if (obd.isEmpty()) "OBD: chưa thấy kênh góc lái.\n" else "OBD CÓ kênh đổi theo vô lăng (tốt nhất trước):\n")
                obd.forEach { sb.append("  ").append(it.text()).append('\n') }
            }
            return sb.toString()
        }
    }

    fun toSigned16(v: Int): Int = if (v >= 0x8000) v - 0x10000 else v

    private fun median(v: List<Int>): Int = v.sorted()[v.size / 2]
}

/** Tách văn bản ELM327 cho bài dò góc lái. */
object ElmCan {
    /**
     * Một dòng khi nghe bus (ATMA, ATH1, ATS1): "010 00 D5 00 00 80 00 80 AA" → (0x010, byte).
     * Chấp nhận ID 11 bit (3 ký tự) và 29 bit ("18 DA F1 10" khi có dấu cách → bỏ qua cho gọn).
     * Bỏ dòng lỗi (BUFFER FULL, <RX ERROR, STOPPED…).
     */
    fun monitorLine(line: String): Pair<Int, IntArray>? {
        val t = line.trim().uppercase()
        if (t.isEmpty() || t.contains('<') || t.any { it !in "0123456789ABCDEF " }) return null
        val parts = t.split(' ').filter { it.isNotEmpty() }
        if (parts.size < 2 || parts[0].length != 3) return null
        if (parts.drop(1).any { it.length != 2 }) return null
        val id = parts[0].toInt(16)
        val data = IntArray(parts.size - 1) { parts[it + 1].toInt(16) }
        if (data.size > 8) return null
        return id to data
    }

    sealed interface DidResult {
        data class Data(val bytes: IntArray) : DidResult
        /** Trả lời từ chối (7F 22 mã): mô-đun có, mã này không. */
        data class Negative(val nrc: Int) : DidResult
        data object None : DidResult
    }

    /**
     * Trả lời mode 22 (ATH0, CAF1, có/không dấu cách, có thể nhiều khung "0:… 1:…").
     * Trả dữ liệu sau "62 hi lo".
     */
    fun did(resp: String, did: Int): DidResult {
        val hex = StringBuilder()
        for (raw in resp.replace(">", "").split('\r', '\n')) {
            var l = raw.trim().uppercase().replace(" ", "")
            if (l.isEmpty()) continue
            val colon = l.indexOf(':')
            if (colon in 1..2) l = l.substring(colon + 1)
            else if (l.length == 3 && l.all { it.isHex() }) continue      // dòng độ dài của khung nhiều phần
            if (l.length % 2 != 0 || !l.all { it.isHex() }) continue
            hex.append(l)
        }
        val b = IntArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16) }
        val hi = did shr 8; val lo = did and 0xFF
        for (i in 0 until b.size - 2) {
            if (b[i] == 0x62 && b[i + 1] == hi && b[i + 2] == lo) return DidResult.Data(b.copyOfRange(i + 3, b.size))
            if (b[i] == 0x7F && b[i + 1] == 0x22) return DidResult.Negative(b[i + 2])
        }
        return DidResult.None
    }

    private fun Char.isHex() = this in '0'..'9' || this in 'A'..'F'
}
