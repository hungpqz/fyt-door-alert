package com.fytcan.core.assistant

/**
 * App riêng của màn FYT mà trợ lý mở được theo tên nói ("mở camera 360", "xem áp suất lốp"...).
 * Tên gói theo launcher gốc (launcher17: FytPackage). Thử lần lượt các gói, cái nào cài thì mở.
 */
object FytApps {
    data class App(val id: String, val labelVi: String, val packages: List<String>, val activity: String? = null, val aliases: List<String>)

    /** Nhạc USB (trình phát của FYT): mở xong thì phát và quay về màn chính để khung nhạc hiện bài. */
    const val USB_MUSIC = "usb_music"

    val ALL = listOf(
        App("camera360", "Camera 360", listOf("com.syu.camera360"), aliases = listOf("camera 360", "cam 360", "360", "camera toan canh", "toan canh")),
        App("dvr", "Camera hành trình", listOf("com.syu.dvr", "com.syu.exdvr"), aliases = listOf("camera hanh trinh", "hanh trinh", "dvr", "cam hanh trinh", "ghi hinh")),
        App("tpms", "Áp suất lốp", listOf("com.syu.tire"), aliases = listOf("ap suat lop", "lop xe", "tpms", "ap suat banh", "lop")),
        App("eq", "Chỉnh âm thanh (EQ)", listOf("com.syu.eq"), activity = "com.syu.eq.activity.MainActivity",
            aliases = listOf("eq", "equalizer", "chinh am", "chinh am thanh", "can bang am", "bass", "loa")),
        App("radio_fm", "Radio FM của xe", listOf("com.syu.radio"), aliases = listOf("radio fm", "fm", "am fm", "radio xe", "radio cua xe", "dai fm")),
        App("bt_music", "Nhạc Bluetooth", listOf("com.syu.bt"), activity = "com.syu.bt.act.ActBtAvStart",
            aliases = listOf("nhac bluetooth", "bluetooth music", "nhac dien thoai", "nhac bt", "bt music")),
        App(USB_MUSIC, "Nhạc USB", listOf("com.syu.music"),
            aliases = listOf("nhac usb", "usb", "nhac offline", "nhac trong usb", "nhac the nho", "nhac mp3", "mp3", "nhac luu trong may", "nhac may")),
    )

    /** Khớp câu nói (đã bỏ dấu) với app FYT; ưu tiên tên dài nhất khớp được. */
    fun match(spoken: String): App? {
        val s = " " + Vn.fold(spoken).replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim() + " "
        return ALL.flatMap { a -> a.aliases.map { a to it } }
            .filter { (_, al) -> s.contains(" $al ") }
            .maxByOrNull { (_, al) -> al.length }?.first
    }
}
