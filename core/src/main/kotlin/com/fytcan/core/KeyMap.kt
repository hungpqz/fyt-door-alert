package com.fytcan.core

/** Nhóm chức năng (để màn Gán phím chia mục). */
enum class KeyGroup(val labelVi: String) {
    ASSIST("Trợ lý"), MEDIA("Nhạc"), LAUNCHER("Launcher"), NAV("Dẫn đường"), APP("Mở app"), CAR("Xe"),
}

/** Chức năng có thể gán cho một phím xe. Thực thi phía Android, không gửi gì xuống CAN. */
enum class KeyAction(
    val labelVi: String,
    val group: KeyGroup,
    val repeatOnHold: Boolean = false,
    val needsArg: Boolean = false,
) {
    XIAOZHI("Xiaozhi: nói / dừng", KeyGroup.ASSIST),
    VOICE_ASSIST("Trợ lý giọng nói của máy (Google)", KeyGroup.ASSIST),
    READ_MESSAGES("Đọc tin nhắn: bật / tắt (đang đọc thì dừng)", KeyGroup.ASSIST),
    MEDIA_PLAY_PAUSE("Phát / tạm dừng", KeyGroup.MEDIA),
    MEDIA_NEXT("Bài tiếp", KeyGroup.MEDIA),
    MEDIA_PREV("Bài trước", KeyGroup.MEDIA),
    VOLUME_UP("Tăng âm lượng", KeyGroup.MEDIA, repeatOnHold = true),
    VOLUME_DOWN("Giảm âm lượng", KeyGroup.MEDIA, repeatOnHold = true),
    VOLUME_MUTE("Tắt / bật tiếng", KeyGroup.MEDIA),
    MUSIC_SEARCH("Tìm bài trên YouTube Music", KeyGroup.MEDIA),
    QUICK_1("Phát nhanh nút 1", KeyGroup.MEDIA),
    QUICK_2("Phát nhanh nút 2", KeyGroup.MEDIA),
    QUICK_3("Phát nhanh nút 3", KeyGroup.MEDIA),
    QUICK_4("Phát nhanh nút 4", KeyGroup.MEDIA),
    QUICK_5("Phát nhanh nút 5", KeyGroup.MEDIA),
    QUICK_6("Phát nhanh nút 6", KeyGroup.MEDIA),
    HOME("Về màn chính", KeyGroup.LAUNCHER),
    SWITCH_NEXT("Chuyển vòng: màn chính → Maps → bảng đồng hồ…", KeyGroup.LAUNCHER),
    GO_GAUGES("Chuyển sang bảng đồng hồ (tốc độ, vòng tua, xăng)", KeyGroup.LAUNCHER),
    TOGGLE_WIFI("Bật / tắt Wi-Fi", KeyGroup.LAUNCHER),
    TOGGLE_HOTSPOT("Bật / tắt phát Wi-Fi", KeyGroup.LAUNCHER),
    NIGHT_MODE("Màn tối bật/tắt", KeyGroup.LAUNCHER),
    ALL_APPS("Tất cả app", KeyGroup.LAUNCHER),
    EDIT_HOME("Sửa màn chính", KeyGroup.LAUNCHER),
    LAUNCHER_SETTINGS("Cài đặt launcher", KeyGroup.LAUNCHER),
    APP_SETTINGS("Cài đặt DoorAlert", KeyGroup.LAUNCHER),
    NAV_HOME("Về nhà", KeyGroup.NAV),
    NAV_WORK("Đến công ty", KeyGroup.NAV),
    FIND_GAS("Tìm cây xăng", KeyGroup.NAV),
    GO_MAPS("Chuyển sang Google Maps", KeyGroup.APP),
    GO_MUSIC("Chuyển sang YouTube Music", KeyGroup.APP),
    GO_RADIO("Chuyển sang Radio (chọn kênh)", KeyGroup.APP),
    OPEN_APP("Mở app…", KeyGroup.APP, needsArg = true),
    MUTE_DOOR_ALERT("Tắt tiếng cảnh báo cửa 60 giây", KeyGroup.CAR),
    TOGGLE_PANEL("Bảng tín hiệu nổi bật/tắt", KeyGroup.CAR),
}

/**
 * Một phím đã gán. arg = tên gói app với OPEN_APP.
 * hold* = chức năng khi GIỮ LÂU (null = không gán: giữ phím chạy như bấm).
 */
data class KeyBinding(
    val code: Int,
    val action: KeyAction,
    val arg: String? = null,
    val argLabel: String? = null,
    val holdAction: KeyAction? = null,
    val holdArg: String? = null,
    val holdArgLabel: String? = null,
) {
    /** Bản ghi để chạy chức năng giữ lâu (cùng mã phím). */
    fun holdBinding(): KeyBinding? = holdAction?.let { KeyBinding(code, it, holdArg, holdArgLabel) }
}

/**
 * Biến luồng khung phím Raise (0x20: mã, 1 nhấn / 0 nhả / 2 giữ) thành lệnh cần chạy.
 * Phím CHỈ có chức năng bấm:
 * - Nhấn: chạy ngay một lần (bỏ qua khung "nhấn" lặp lại trong [repeatGapMs] mà chưa nhả).
 * - Giữ: chỉ lặp với chức năng repeatOnHold (âm lượng), cách nhau ít nhất [holdRepeatMs].
 * Phím có thêm chức năng GIỮ LÂU: chờ biết là bấm hay giữ.
 * - Có khung giữ (2), hoặc nhả sau ≥ [longPressMs]: chạy chức năng giữ (một lần; lặp nếu là âm lượng).
 * - Nhả sớm: chạy chức năng bấm.
 * - Hộp không gửi khung nhả: [flush] chạy chức năng bấm sau [repeatGapMs].
 * Thuần Kotlin, test được.
 */
class KeyMapper(
    var bindings: Map<Int, KeyBinding>,
    private val repeatGapMs: Long = 1_500,
    private val holdRepeatMs: Long = 200,
    private val longPressMs: Long = 600,
) {
    private val lastState = HashMap<Int, Int>()
    private val lastFire = HashMap<Int, Long>()
    private val lastSeen = HashMap<Int, Long>()
    /** Phím có chức năng giữ đang được nhấn: mã → thời điểm nhấn. */
    private val pending = HashMap<Int, Long>()
    /** Đã chạy chức năng giữ trong lần nhấn này. */
    private val heldFired = HashSet<Int>()

    fun onKey(k: RaiseFrame.KeyPress, nowMs: Long): KeyBinding? {
        val prevState = lastState.put(k.code, k.state)
        val prevSeen = lastSeen.put(k.code, nowMs)
        val b = bindings[k.code] ?: return null
        val hold = b.holdBinding()
        if (hold == null) {
            return when (k.state) {
                1 -> {
                    val fresh = prevState != 1 || prevSeen == null || nowMs - prevSeen > repeatGapMs
                    if (fresh) fire(b, nowMs) else null
                }
                2 -> if (b.action.repeatOnHold && nowMs - (lastFire[k.code] ?: 0) >= holdRepeatMs) fire(b, nowMs) else null
                else -> null
            }
        }
        return when (k.state) {
            1 -> {
                val fresh = (prevState != 1 && prevState != 2) || prevSeen == null || nowMs - prevSeen > repeatGapMs
                if (fresh) { pending[k.code] = nowMs; heldFired.remove(k.code) }
                null
            }
            2 -> {
                if (k.code !in pending && k.code !in heldFired) pending[k.code] = nowMs
                when {
                    k.code !in heldFired -> { heldFired.add(k.code); pending.remove(k.code); fire(hold, nowMs) }
                    hold.action.repeatOnHold && nowMs - (lastFire[k.code] ?: 0) >= holdRepeatMs -> fire(hold, nowMs)
                    else -> null
                }
            }
            else -> {
                val start = pending.remove(k.code)
                val wasHeld = heldFired.remove(k.code)
                when {
                    wasHeld || start == null -> null
                    nowMs - start >= longPressMs -> fire(hold, nowMs)
                    else -> fire(b, nowMs)
                }
            }
        }
    }

    /** Gọi định kỳ: phím có chức năng giữ mà không thấy khung nhả quá [repeatGapMs] → coi là bấm. */
    fun flush(nowMs: Long): List<KeyBinding> {
        val out = ArrayList<KeyBinding>()
        val it = pending.entries.iterator()
        while (it.hasNext()) {
            val (code, _) = it.next()
            val seen = lastSeen[code] ?: continue
            if (nowMs - seen > repeatGapMs) {
                it.remove()
                bindings[code]?.let { b -> out.add(fire(b, nowMs)) }
            }
        }
        return out
    }

    /** Tiện: tách khung 7:1019 rồi gọi onKey cho mọi phím trong đó. */
    fun onRaw(ev: CanEvent): List<KeyBinding> {
        if (ev.key != Defaults.RAISE_RAW) return emptyList()
        return RaiseFrame.parse(ev.ints).filter { it.checksumOk }.mapNotNull { it.key() }
            .mapNotNull { onKey(it, ev.timeMs) }
    }

    private fun fire(b: KeyBinding, nowMs: Long): KeyBinding {
        lastFire[b.code] = nowMs
        return b
    }
}

/**
 * Phím vô lăng khi có cuộc gọi Zalo (người dùng yêu cầu 2026-12-29): mã 82 = nghe máy, 83 = gác máy / từ chối.
 * Chỉ có tác dụng lúc đang có cuộc gọi (khi đó 2 phím không chạy chức năng đã gán); không có cuộc gọi thì phím chạy như cũ.
 * Trả về lệnh LinkMessage.ACT_* gửi về điện thoại.
 */
class CallKeys(val answer: Int = ANSWER, val hangup: Int = HANGUP, private val repeatGapMs: Long = 1_500) {
    private val lastState = HashMap<Int, Int>()
    private val lastFire = HashMap<Int, Long>()

    /** Phím này thuộc về cuộc gọi lúc này (không đưa cho KeyMapper). */
    fun owns(code: Int, callState: String?): Boolean =
        callState != null && callState != com.fytcan.core.link.LinkMessage.CALL_NONE && (code == answer || code == hangup)

    fun onKey(k: RaiseFrame.KeyPress, callState: String?, nowMs: Long): String? {
        val prev = lastState.put(k.code, k.state)
        if (!owns(k.code, callState) || k.state != 1) return null
        if (prev == 1 && nowMs - (lastFire[k.code] ?: Long.MIN_VALUE / 2) < repeatGapMs) return null
        val ringing = callState == com.fytcan.core.link.LinkMessage.CALL_RINGING
        val act = when (k.code) {
            answer -> if (ringing) com.fytcan.core.link.LinkMessage.ACT_ANSWER else null
            else -> if (ringing) com.fytcan.core.link.LinkMessage.ACT_REJECT else com.fytcan.core.link.LinkMessage.ACT_HANGUP
        }
        if (act != null) lastFire[k.code] = nowMs
        return act
    }

    companion object {
        const val ANSWER = 82
        const val HANGUP = 83
    }
}
