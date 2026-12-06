package com.fytcan.core

/**
 * Giải mã khung thô của hộp Raise mà com.syu.ms chuyển tiếp ở mã 7:1019
 * (ints[] = từng byte). Dạng khung: 0x2E, lệnh, độ dài N, N byte dữ liệu, checksum,
 * với checksum = 0xFF − ((lệnh + N + tổng dữ liệu) and 0xFF). "255;255" là gói rỗng.
 * Ý nghĩa lệnh theo phân tích log thật trên Fiesta (2026-12-04):
 *   0x20 phím bấm trên xe (byte0 = mã phím, byte1 = 1 nhấn / 0 nhả / 2 giữ)
 *   0x22 cảm biến lùi sau, 0x23 cảm biến trước, 0x24 trạng thái thân xe (byte0 bit 0x40 = cửa lái)
 *   0x26 đồng hồ xe (năm-2000, tháng, ngày, giờ, phút, giây), 0x29 có thể là góc vô lăng (đoán)
 *   0x21 điều hòa (xác minh 2026-12-06, giải mã trong Climate.kt), 0x7D báo thay đổi, 0x51 chưa rõ
 */
data class RaiseFrame(val cmd: Int, val data: IntArray, val checksumOk: Boolean) {
    val name: String get() = NAMES[cmd] ?: "0x%02X".format(cmd)

    fun describe(): String = when (cmd) {
        CMD_KEY -> key()?.let { "Phím ${it.code}" + (KEY_NAMES[it.code]?.let { n -> " ($n)" } ?: "") + " " + when (it.state) { 1 -> "nhấn"; 0 -> "nhả"; 2 -> "giữ"; else -> "trạng thái ${it.state}" } }
            ?: raw()
        CMD_CLOCK -> if (data.size >= 5) "Đồng hồ xe 20%02d-%02d-%02d %02d:%02d".format(data[0], data[1], data[2], data[3], data[4]) else raw()
        CMD_BODY -> "Thân xe " + data.joinToString(" ") { "%02X".format(it) } +
            "  (bit: " + data.joinToString(" ") { Integer.toBinaryString(it).padStart(8, '0') } + ")"
        CMD_REAR_PARK -> "Cảm biến lùi " + data.joinToString(";")
        CMD_AIR -> Climate.decode(data)?.let { "Điều hòa " + AirTests.describe(it) } ?: raw()
        else -> raw()
    }

    fun key(): KeyPress? = if (cmd == CMD_KEY && data.size >= 2) KeyPress(data[0], data[1]) else null

    private fun raw() = "$name: " + data.joinToString(";")

    override fun equals(other: Any?) =
        other is RaiseFrame && cmd == other.cmd && checksumOk == other.checksumOk && data.contentEquals(other.data)

    override fun hashCode() = 31 * cmd + data.contentHashCode()

    data class KeyPress(val code: Int, val state: Int)

    companion object {
        const val HEADER = 0x2E
        const val CMD_KEY = 0x20
        const val CMD_AIR = 0x21
        const val CMD_REAR_PARK = 0x22
        const val CMD_FRONT_PARK = 0x23
        const val CMD_BODY = 0x24
        const val CMD_CLOCK = 0x26
        const val CMD_STEER = 0x29
        const val CMD_CHANGE = 0x7D
        val NAMES = mapOf(
            CMD_KEY to "Phím", CMD_REAR_PARK to "Cảm biến lùi", CMD_FRONT_PARK to "Cảm biến trước",
            CMD_BODY to "Thân xe", CMD_CLOCK to "Đồng hồ xe", CMD_STEER to "Vô lăng?",
            CMD_CHANGE to "Báo đổi", 0x51 to "0x51", CMD_AIR to "Điều hòa",
        )

        /** Phím vô lăng đã xác minh trên xe (log checklist 2026-12-04). 82/83/84 chưa rõ. */
        val KEY_NAMES = mapOf(1 to "tăng âm", 2 to "giảm âm", 5 to "trợ lý giọng nói")

        /** Tách mọi khung có trong một mảng byte. Bỏ qua byte rác và gói rỗng 255;255. */
        fun parse(bytes: IntArray): List<RaiseFrame> {
            val out = ArrayList<RaiseFrame>()
            var i = 0
            while (i < bytes.size) {
                if (bytes[i] and 0xFF != HEADER || i + 2 >= bytes.size) { i++; continue }
                val cmd = bytes[i + 1] and 0xFF
                val len = bytes[i + 2] and 0xFF
                val end = i + 3 + len // vị trí checksum
                if (end >= bytes.size) { i++; continue }
                val data = IntArray(len) { bytes[i + 3 + it] and 0xFF }
                val sum = (cmd + len + data.sum()) and 0xFF
                val ok = (0xFF - sum) == (bytes[end] and 0xFF)
                out += RaiseFrame(cmd, data, ok)
                i = end + 1
            }
            return out
        }
    }
}
