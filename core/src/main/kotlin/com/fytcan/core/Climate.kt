package com.fytcan.core

/**
 * Trạng thái điều hòa giải mã từ khung Raise 0x21 (2E 21 0A d0..d9 cs).
 * Đã xác minh trên Fiesta bằng bài Dò mã điều hòa 2026-12-06 (log can_1796554453774.csv):
 *   d0 bit 0x80 bật cả hệ thống (= 7:10), 0x40 máy nén AC (= 7:11, chưa bấm thử riêng),
 *      0x20 lấy gió trong (= 7:12), 0x02 sấy kính trước (= 7:15)
 *   d1 bit 0x80 thổi kính (= 7:18), 0x40 thổi mặt (= 7:19), 0x10 thổi chân (chỉ có ở khung thô),
 *      4 bit thấp = nấc quạt 0..7 (= 7:21)
 *   d2/d3 nhiệt độ trái/phải = °C × 2 (46 = 23,0 °C; = 7:27/7:28 là °C × 10)
 */
data class ClimateState(
    val power: Boolean,
    val ac: Boolean,
    val recirc: Boolean,
    val frontDefrost: Boolean,
    val window: Boolean,
    val face: Boolean,
    val foot: Boolean,
    val fan: Int,
    val tempLeft: Double,
    val tempRight: Double,
) {
    /** Hướng thổi dạng chữ: "mặt + chân", "kính + chân"… */
    fun modeText(): String = listOfNotNull(
        "kính".takeIf { window }, "mặt".takeIf { face }, "chân".takeIf { foot },
    ).joinToString(" + ").ifEmpty { "—" }

    /** Một dòng tóm tắt cho ô dashboard. */
    fun summary(): String = if (!power) "Đang tắt" else listOfNotNull(
        "AC".takeIf { ac },
        if (recirc) "gió trong" else "gió ngoài",
        "sấy kính".takeIf { frontDefrost },
        modeText(),
    ).joinToString(" · ")
}

object Climate {
    /** Giải mã dữ liệu khung 0x21 (đã bỏ đầu 2E/lệnh/độ dài và checksum). null nếu quá ngắn. */
    fun decode(data: IntArray): ClimateState? {
        if (data.size < 4) return null
        val d0 = data[0]
        val d1 = data[1]
        return ClimateState(
            power = d0 and 0x80 != 0,
            ac = d0 and 0x40 != 0,
            recirc = d0 and 0x20 != 0,
            frontDefrost = d0 and 0x02 != 0,
            window = d1 and 0x80 != 0,
            face = d1 and 0x40 != 0,
            foot = d1 and 0x10 != 0,
            fan = d1 and 0x0F,
            tempLeft = data[2] / 2.0,
            tempRight = data[3] / 2.0,
        )
    }

    /** "23,5" (dấu phẩy kiểu Việt), bỏ ",0" khi tròn số. */
    fun tempText(c: Double): String =
        if (c % 1.0 == 0.0) "%.0f".format(c) else "%.1f".format(c).replace('.', ',')
}

/**
 * Lệnh "bấm phím" điều hòa gửi xuống hộp Raise Ford qua com.syu.ms module 7:
 * cmd(CMD_CODE, [KEY_GROUP, phím]) rồi sau RELEASE_DELAY_MS gửi cmd(CMD_CODE, [KEY_GROUP, 0]) (nhả phím).
 * Lấy từ thông tin màn điều hòa Raise Ford của app gốc com.syu.canbus (Mondeo). Trong app gốc, cmd(1, [x, …])
 * của module canbus = gửi khung Raise lệnh x xuống hộp (0xA3 cài đặt xe, 0xAC = 172 phím điều hòa).
 * Lần thử đầu trên Fiesta (b24) chưa thấy chạy, nên có nhiều cách gửi (AirSend) để thử.
 */
object AirKeys {
    const val CMD_CODE = 1
    const val KEY_GROUP = 172
    const val RELEASE_DELAY_MS = 100L

    const val POWER = 1
    const val AC = 2
    const val RECIRC = 3
    const val REAR_DEFROST = 6
    const val AUTO = 23
    const val DUAL = 24
    const val FRONT_DEFROST = 25
    const val TEMP_LEFT_UP = 26
    const val TEMP_LEFT_DOWN = 27
    const val TEMP_RIGHT_UP = 28
    const val TEMP_RIGHT_DOWN = 29
    const val FAN_UP = 30
    const val FAN_DOWN = 31
    const val MODE_WINDOW = 32
    const val MODE_FACE = 33
    const val MODE_FOOT = 34

    /** Chỉ những phím này được phép gửi (đúng phạm vi người dùng đã duyệt: điều hòa). */
    val ALLOWED = setOf(
        POWER, AC, RECIRC, REAR_DEFROST, AUTO, DUAL, FRONT_DEFROST, TEMP_LEFT_UP, TEMP_LEFT_DOWN,
        TEMP_RIGHT_UP, TEMP_RIGHT_DOWN, FAN_UP, FAN_DOWN, MODE_WINDOW, MODE_FACE, MODE_FOOT,
    )

    fun press(key: Int): IntArray {
        require(key in ALLOWED) { "Phím điều hòa không hợp lệ: $key" }
        return intArrayOf(KEY_GROUP, key)
    }

    fun release(): IntArray = intArrayOf(KEY_GROUP, 0)

    /** Kiểm một mảng lệnh có đúng dạng phím điều hòa không (chặn mọi thứ khác). */
    fun isValid(ints: IntArray): Boolean = ints.size in 2..3 && ints[0] == KEY_GROUP &&
        (ints[1] == 0 || ints[1] in ALLOWED) && (ints.size == 2 || ints[2] in 0..1)
}

/** Cách gửi một lần bấm phím điều hòa: danh sách (mảng lệnh, chờ ms sau khi gửi). */
enum class AirSend(val label: String) {
    PRESS_RELEASE("A: bấm rồi nhả (như app gốc)"),
    PRESS_ONLY("B: chỉ bấm, không nhả"),
    KEY_STATE("C: phím + trạng thái 1/0"),
    LONG_PRESS("D: giữ 0,5 s rồi nhả");

    fun steps(key: Int): List<Pair<IntArray, Long>> {
        val k = AirKeys.press(key)
        return when (this) {
            PRESS_RELEASE -> listOf(k to AirKeys.RELEASE_DELAY_MS, AirKeys.release() to 0L)
            PRESS_ONLY -> listOf(k to 0L)
            KEY_STATE -> listOf(intArrayOf(AirKeys.KEY_GROUP, key, 1) to AirKeys.RELEASE_DELAY_MS,
                intArrayOf(AirKeys.KEY_GROUP, key, 0) to 0L)
            LONG_PRESS -> listOf(k to 500L, AirKeys.release() to 0L)
        }
    }

    companion object {
        fun parse(s: String?): AirSend = entries.firstOrNull { it.name == s } ?: PRESS_RELEASE
    }
}

/**
 * Một bài thử điều khiển điều hòa trong Cài đặt: gửi [key], so trạng thái trước/sau (khung 0x21),
 * hỏi người dùng có hoạt động không, rồi gửi [undoKey] để trả lại như cũ nếu trạng thái đã đổi.
 */
data class AirTest(
    val id: String,
    val title: String,
    val key: Int,
    val undoKey: Int,
    val changed: (before: ClimateState, after: ClimateState) -> Boolean,
)

object AirTests {
    val ALL: List<AirTest> = listOf(
        AirTest("fan_up", "Tăng quạt 1 nấc", AirKeys.FAN_UP, AirKeys.FAN_DOWN) { b, a -> a.fan > b.fan },
        AirTest("fan_down", "Giảm quạt 1 nấc", AirKeys.FAN_DOWN, AirKeys.FAN_UP) { b, a -> a.fan < b.fan },
        AirTest("temp_up", "Tăng nhiệt độ 1 nấc", AirKeys.TEMP_LEFT_UP, AirKeys.TEMP_LEFT_DOWN) { b, a -> a.tempLeft > b.tempLeft },
        AirTest("temp_down", "Giảm nhiệt độ 1 nấc", AirKeys.TEMP_LEFT_DOWN, AirKeys.TEMP_LEFT_UP) { b, a -> a.tempLeft < b.tempLeft },
        AirTest("ac", "Bật/tắt máy nén AC", AirKeys.AC, AirKeys.AC) { b, a -> a.ac != b.ac },
        AirTest("recirc", "Đổi gió trong/ngoài", AirKeys.RECIRC, AirKeys.RECIRC) { b, a -> a.recirc != b.recirc },
        AirTest("mode_face", "Thổi mặt", AirKeys.MODE_FACE, AirKeys.MODE_FACE) { b, a -> a.face != b.face },
        AirTest("mode_foot", "Thổi chân", AirKeys.MODE_FOOT, AirKeys.MODE_FOOT) { b, a -> a.foot != b.foot },
        AirTest("mode_window", "Thổi kính", AirKeys.MODE_WINDOW, AirKeys.MODE_WINDOW) { b, a -> a.window != b.window },
        AirTest("front_defrost", "Sấy kính trước", AirKeys.FRONT_DEFROST, AirKeys.FRONT_DEFROST) { b, a -> a.frontDefrost != b.frontDefrost },
        AirTest("power", "Tắt/bật cả điều hòa", AirKeys.POWER, AirKeys.POWER) { b, a -> a.power != b.power },
    )

    fun byId(id: String): AirTest? = ALL.firstOrNull { it.id == id }

    /** Trạng thái có đổi đúng như bài thử mong đợi không. null = thiếu khung 0x21, không biết. */
    fun detected(t: AirTest, before: ClimateState?, after: ClimateState?): Boolean? =
        if (before == null || after == null) null else t.changed(before, after)

    /**
     * Phím cần gửi để trả lại trạng thái trước bài thử, hoặc null nếu không cần (không đổi gì,
     * hoặc không có khung để biết). Đổi bất kỳ (kể cả khác mong đợi) cũng trả lại.
     */
    fun undoKey(t: AirTest, before: ClimateState?, after: ClimateState?): Int? =
        if (before == null || after == null || before == after) null else t.undoKey

    fun describe(s: ClimateState?): String = s?.let {
        "${Climate.tempText(it.tempLeft)} °C · quạt ${it.fan} · ${it.summary()}"
    } ?: "chưa có khung điều hòa"
}
