package com.fytcan.core

/**
 * Thông số OBD2 chuẩn (SAE J1979, mode 01) đọc qua bộ ELM327. Chỉ gửi yêu cầu ĐỌC (mode 01)
 * và lệnh cấu hình AT của chính bộ ELM; không có lệnh xóa lỗi hay ghi gì vào xe.
 */
data class ObdPid(
    val pid: Int,
    val nameVi: String,
    val unit: String,
    val bytes: Int,
    val decimals: Int = 0,
    val decode: (IntArray) -> Double,
) {
    val command: String get() = "01%02X".format(pid)
    fun format(v: Double): String = "%.${decimals}f".format(v)
}

object ObdPids {
    val SPEED = ObdPid(0x0D, "Tốc độ", "km/h", 1) { it[0].toDouble() }
    val RPM = ObdPid(0x0C, "Vòng tua", "v/ph", 2) { (it[0] * 256 + it[1]) / 4.0 }
    val COOLANT = ObdPid(0x05, "Nước làm mát", "°C", 1) { it[0] - 40.0 }
    val LOAD = ObdPid(0x04, "Tải động cơ", "%", 1) { it[0] * 100.0 / 255 }
    val THROTTLE = ObdPid(0x11, "Bướm ga", "%", 1) { it[0] * 100.0 / 255 }
    val INTAKE_TEMP = ObdPid(0x0F, "Nhiệt khí nạp", "°C", 1) { it[0] - 40.0 }
    val MAP = ObdPid(0x0B, "Áp suất cổ hút", "kPa", 1) { it[0].toDouble() }
    val MAF = ObdPid(0x10, "Lưu lượng khí", "g/s", 2, 1) { (it[0] * 256 + it[1]) / 100.0 }
    /** Lưu lượng xăng (L/h): ít xe đời cũ hỗ trợ; có thì dùng để học mức tiêu hao. */
    val FUEL_RATE = ObdPid(0x5E, "Lưu lượng xăng", "L/h", 2, 1) { (it[0] * 256 + it[1]) / 20.0 }
    val FUEL_LEVEL = ObdPid(0x2F, "Nhiên liệu", "%", 1) { it[0] * 100.0 / 255 }
    val MODULE_VOLT = ObdPid(0x42, "Điện áp ECU", "V", 2, 1) { (it[0] * 256 + it[1]) / 1000.0 }
    val AMBIENT = ObdPid(0x46, "Nhiệt độ ngoài", "°C", 1) { it[0] - 40.0 }
    val OIL_TEMP = ObdPid(0x5C, "Nhiệt độ dầu", "°C", 1) { it[0] - 40.0 }
    val TIMING = ObdPid(0x0E, "Góc đánh lửa sớm", "°", 1, 1) { it[0] / 2.0 - 64 }
    val RUNTIME = ObdPid(0x1F, "Thời gian nổ máy", "s", 2) { (it[0] * 256 + it[1]).toDouble() }
    val STFT1 = ObdPid(0x06, "Bù nhiên liệu ngắn", "%", 1, 1) { it[0] * 100.0 / 128 - 100 }
    val LTFT1 = ObdPid(0x07, "Bù nhiên liệu dài", "%", 1, 1) { it[0] * 100.0 / 128 - 100 }

    /** Thứ tự đọc: thông số đổi nhanh trước. */
    val ALL = listOf(SPEED, RPM, COOLANT, LOAD, THROTTLE, MODULE_VOLT, FUEL_LEVEL, INTAKE_TEMP,
        MAP, MAF, FUEL_RATE, AMBIENT, OIL_TEMP, TIMING, STFT1, LTFT1, RUNTIME)

    /** Đọc nhanh mỗi vòng; còn lại đọc thưa hơn (đổi chậm). */
    val FAST = setOf(0x0D, 0x0C, 0x04, 0x11, 0x10, 0x5E)   // MAF, lưu lượng xăng: học mức tiêu hao

    fun byPid(pid: Int) = ALL.firstOrNull { it.pid == pid }
}

/** Tách phản hồi văn bản của ELM327 (có/không có dấu cách, có thể nhiều dòng, có "SEARCHING..."). */
object ElmParser {
    private val NO_DATA = listOf("NO DATA", "UNABLE TO CONNECT", "CAN ERROR", "BUS INIT", "ERROR", "STOPPED", "?")

    /** Lỗi của ELM trong phản hồi, null nếu không có. */
    fun error(resp: String): String? {
        val up = resp.uppercase()
        return NO_DATA.firstOrNull { e -> up.lines().any { it.trim().startsWith(e) } }
    }

    /** Các dòng hex thuần (bỏ prompt '>', "SEARCHING...", tiếng vọng lệnh) thành mảng byte. */
    fun hexLines(resp: String): List<IntArray> = resp.replace(">", "").split('\r', '\n')
        .map { it.trim().replace(" ", "") }
        .filter { it.isNotEmpty() && it.length % 2 == 0 && it.all { c -> c.isDigit() || c.uppercaseChar() in 'A'..'F' } }
        .map { l -> IntArray(l.length / 2) { i -> l.substring(i * 2, i * 2 + 2).toInt(16) } }

    /** Dữ liệu của mode 01 PID [pid]: các byte sau "41 PID" (lấy ECU đầu tiên trả lời). */
    fun mode01(resp: String, pid: Int): IntArray? {
        for (b in hexLines(resp)) {
            val i = (0 until b.size - 1).firstOrNull { b[it] == 0x41 && b[it + 1] == pid } ?: continue
            return b.copyOfRange(i + 2, b.size)
        }
        return null
    }

    fun decode(resp: String, p: ObdPid): Double? {
        val d = mode01(resp, p.pid) ?: return null
        if (d.size < p.bytes) return null
        return p.decode(d)
    }

    /** PID hỗ trợ từ phản hồi 0100/0120/0140… (4 byte bitmask, bit cao nhất = PID base+1). */
    fun supported(resp: String, base: Int): Set<Int> {
        val d = mode01(resp, base) ?: return emptySet()
        if (d.size < 4) return emptySet()
        val out = HashSet<Int>()
        for (byte in 0 until 4) for (bit in 0 until 8) {
            if ((d[byte] shr (7 - bit)) and 1 == 1) out += base + byte * 8 + bit + 1
        }
        return out
    }
}
