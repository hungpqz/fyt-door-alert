package com.fytcan.core

/**
 * Nguồn phát của màn FYT, radio FM/AM và nhạc Bluetooth: CHỈ ĐỌC qua update của com.syu.ms.
 * Mã theo launcher gốc (launcher17: FinalMain / FinalRadio / FinalBt, Launcher.refreshMain / refreshRadioFreq / refreshBtInfo).
 */
object FytMedia {
    /** Module 0 (main), mã 0 = app/nguồn đang chạy. */
    const val MODULE_MAIN = 0
    const val U_APP_ID = 0
    const val SRC_RADIO = 1
    const val SRC_BTAV = 3
    const val SRC_PLAYER = 8

    /** Module 1 (radio): 0 = băng, 1 = tần số (FM: MHz × 100, AM: kHz). */
    const val MODULE_RADIO = 1
    const val U_BAND = 0
    const val U_FREQ = 1

    /** Module 2 (Bluetooth): tên bài, ca sĩ (strs), trạng thái phát (ints, 1 = đang phát). */
    const val MODULE_BT = 2
    const val U_BT_TITLE = 0
    const val U_BT_ARTIST = 1
    const val U_BT_STATE = 13

    /**
     * Lệnh radio (GHI, người dùng duyệt 2026-12-29 "triển khai mở kênh ở màn hình chính"), đúng như launcher gốc:
     * radio C_NEXT_CHANNEL / C_PREV_CHANNEL [0] (kênh đã lưu kế / trước); main C_APP_ID [1] bật radio, [0] tắt.
     */
    const val C_NEXT_CHANNEL = 0
    const val C_PREV_CHANNEL = 1
    const val C_APP_ID = 0

    /** Nguồn "điện thoại Bluetooth" (APP_ID_BTPHONE) và các nguồn được phép trả lại sau cuộc gọi. */
    const val SRC_BTPHONE = 2
    const val SRC_THIRD_PLAYER = 10
    val RESTORE_SOURCES = setOf(0, SRC_RADIO, SRC_BTAV, SRC_PLAYER, SRC_THIRD_PLAYER)

    /**
     * Cuộc gọi Zalo (duyệt 2026-12-29, "làm việc gọi Zalo"): điện thoại mở kênh thoại SCO nhưng màn FYT chỉ đưa
     * tiếng thoại Bluetooth ra loa khi nguồn là điện thoại BT. Chỉ cho main C_APP_ID [SRC_BTPHONE] và trả lại nguồn cũ.
     */
    fun callAudioCmdValid(module: Int, code: Int, ints: IntArray): Boolean =
        module == MODULE_MAIN && code == C_APP_ID && ints.size == 1 && (ints[0] == SRC_BTPHONE || ints[0] in RESTORE_SOURCES)

    fun radioCmdValid(module: Int, code: Int, ints: IntArray): Boolean = when (module) {
        MODULE_RADIO -> (code == C_NEXT_CHANNEL || code == C_PREV_CHANNEL) && ints.contentEquals(intArrayOf(0))
        MODULE_MAIN -> code == C_APP_ID && (ints.contentEquals(intArrayOf(0)) || ints.contentEquals(intArrayOf(SRC_RADIO)))
        else -> false
    }

    /**
     * Duyệt 2026-12-29 ("radio 95.6" bằng trợ lý + tự chuyển nhạc Bluetooth):
     * radio C_FREQ (13) với ĐÚNG 1 giá trị là tần số hợp lệ (FM MHz×100 8750..10800, hoặc MHz×10 875..1080, hoặc AM kHz 531..1629);
     * main C_APP_ID [SRC_BTAV] để tiếng điện thoại phát nhạc ra loa.
     */
    const val C_FREQ = 13

    fun freqCmdValid(module: Int, code: Int, ints: IntArray): Boolean =
        module == MODULE_RADIO && code == C_FREQ && ints.size == 1 && (ints[0] in 8750..10800 || ints[0] in 531..1629)

    fun btMusicCmdValid(module: Int, code: Int, ints: IntArray): Boolean =
        module == MODULE_MAIN && code == C_APP_ID && ints.contentEquals(intArrayOf(SRC_BTAV))

    /** Mọi lệnh FYT được phép gửi qua FytRadioControl. */
    fun mediaCmdValid(module: Int, code: Int, ints: IntArray): Boolean =
        radioCmdValid(module, code, ints) || callAudioCmdValid(module, code, ints) ||
            freqCmdValid(module, code, ints) || btMusicCmdValid(module, code, ints)

    val keys: List<CanKey> = listOf(
        CanKey(MODULE_MAIN, U_APP_ID),
        CanKey(MODULE_RADIO, U_BAND), CanKey(MODULE_RADIO, U_FREQ),
        CanKey(MODULE_BT, U_BT_TITLE), CanKey(MODULE_BT, U_BT_ARTIST), CanKey(MODULE_BT, U_BT_STATE),
    )

    /** Tần số → chữ hiện: FM "99.9 MHz", AM "610 kHz". Như launcher gốc: > 5000 là FM. */
    fun freqText(raw: Int): Pair<String, String> =
        if (raw > 5000) {
            val mhz = raw / 100.0
            val s = if (raw % 10 == 0) "%.1f".format(java.util.Locale.US, mhz) else "%.2f".format(java.util.Locale.US, mhz)
            "FM" to "$s MHz"
        } else "AM" to "$raw kHz"

    /** Số byte → "850 MB" / "1,2 GB" (kiểu Việt). */
    fun bytesText(b: Long): String = when {
        b < 1_000_000L -> "%d KB".format(b / 1000)
        b < 1_000_000_000L -> "%d MB".format(b / 1_000_000)
        else -> "%.1f GB".format(java.util.Locale.US, b / 1e9).replace('.', ',')
    }
}

/**
 * Nguồn nhạc của ô giữa màn chính: YouTube Music (app trong ngăn ghim) hoặc nguồn của màn FYT
 * (nhạc Bluetooth, nhạc USB, radio FM). Chỉ một nguồn phát: chọn nguồn FYT thì tạm dừng YouTube Music,
 * ngăn ghim không mở lại YouTube Music (nó tự phát, giành lại loa).
 */
enum class MusicKind { YT, BT, USB, FM }

object MusicSlot {
    const val BT_PKG = "com.syu.bt"
    const val RADIO_PKG = "com.syu.radio"
    const val USB_PKG = "com.syu.music"

    /** Nhạc Bluetooth dừng (hoặc điện thoại ngắt) quá lâu chừng này thì ô giữa về YouTube Music (không tự phát). */
    const val BT_IDLE_RETURN_MS = 10_000L

    /** Màn FYT đổi nguồn: theo luôn (null = giữ nguyên, ví dụ nguồn app ngoài / điện thoại khi đang gọi). */
    fun fromFyt(src: Int?): MusicKind? = when (src) {
        FytMedia.SRC_BTAV -> MusicKind.BT
        FytMedia.SRC_PLAYER -> MusicKind.USB
        FytMedia.SRC_RADIO -> MusicKind.FM
        else -> null
    }

    /** Bấm biểu tượng app FYT ở dock: thay vì mở app toàn màn, chọn nguồn đó cho ô giữa. */
    fun forPackage(pkg: String?): MusicKind? = when (pkg) {
        BT_PKG -> MusicKind.BT
        RADIO_PKG -> MusicKind.FM
        USB_PKG -> MusicKind.USB
        else -> null
    }
}
