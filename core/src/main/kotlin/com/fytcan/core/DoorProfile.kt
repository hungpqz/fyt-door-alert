package com.fytcan.core

/** Các vị trí cần cảnh báo. hood (capo) có thể không được hộp CAN gửi lên. */
enum class Door(val labelVi: String) {
    FRONT_LEFT("Cửa lái"),
    FRONT_RIGHT("Cửa phụ trước"),
    REAR_LEFT("Cửa sau trái"),
    REAR_RIGHT("Cửa sau phải"),
    TRUNK("Cốp"),
    HOOD("Capo"),
}

/**
 * Cách đọc một trạng thái bật/tắt (cửa mở, số lùi…) từ một mã CAN.
 * - index: phần tử ints[index]
 * - bit: nếu khác null, lấy bit đó của ints[index] (0 = bit thấp nhất)
 * - openValue: giá trị nghĩa là "đang mở". null = mọi giá trị khác 0 là mở
 *   (đúng như app gốc com.syu.canbus làm với cửa).
 */
data class DoorSignal(
    val module: Int,
    val code: Int,
    val index: Int = 0,
    val bit: Int? = null,
    val openValue: Int? = null,
) {
    val key get() = CanKey(module, code)

    /** null = sự kiện không thuộc mã này hoặc mảng quá ngắn. */
    fun isOpen(ev: CanEvent): Boolean? {
        if (ev.module != module || ev.code != code) return null
        val raw = ev.ints.getOrNull(index) ?: return null
        val v = if (bit != null) (raw shr bit) and 1 else raw
        return if (openValue == null) v != 0 else v == openValue
    }

    override fun toString(): String =
        "$module:$code" + (if (index != 0 || bit != null) "[$index]" else "") +
            (bit?.let { " bit $it" } ?: "") + (openValue?.let { " = $it" } ?: " ≠ 0")
}

/** Cách đọc một giá trị số (tốc độ, điện áp…): (ints[index] + offset) × scale. */
data class ValueSignal(
    val module: Int,
    val code: Int,
    val index: Int = 0,
    val scale: Double = 1.0,
    val offset: Double = 0.0,
) {
    val key get() = CanKey(module, code)

    fun read(ev: CanEvent): Double? {
        if (ev.module != module || ev.code != code) return null
        val raw = ev.ints.getOrNull(index) ?: return null
        return (raw + offset) * scale
    }
}

/**
 * Hồ sơ xe (door_profile.json). Mọi mã đều chỉnh được trong app.
 * doors[door] == null nghĩa là không theo dõi cửa đó.
 */
data class DoorProfile(
    val car: String,
    val doors: Map<Door, DoorSignal?>,
    val speed: ValueSignal? = null,
    val voltage: ValueSignal? = null,
    val reverse: DoorSignal? = null,
    val rpm: ValueSignal? = null,
    /** Đèn (pha/cốt). Log thật cho thấy hộp Raise này không báo đèn: mặc định null. */
    val lights: DoorSignal? = null,
    /** true = giá trị mặc định chưa kiểm trên xe. Đổi thành false sau khi hiệu chỉnh. */
    val isGuess: Boolean = false,
) {
    val keys: Set<CanKey>
        get() = (doors.values.filterNotNull().map { it.key } +
            listOfNotNull(speed?.key, voltage?.key, reverse?.key, rpm?.key, lights?.key)).toSet()

    fun withDoor(door: Door, signal: DoorSignal?) =
        copy(doors = doors + (door to signal))
}

object Defaults {
    /**
     * Mặc định cho Ford Fiesta + hộp Raise (firmware FORD-RZ-10-0032-B1).
     *
     * Cửa: theo app gốc com.syu.canbus (Callback_0334_RZC, dịch ngược trong FYT-Launcher-Mod),
     *   module 7: capo 0, lái 1, phụ 2, sau trái 3, sau phải 4, cốp 5; mở khi ints[0] ≠ 0.
     *   ĐÃ XÁC NHẬN trên xe ngày 2026-12-04.
     * Điện áp 0:114 × 0,1 (log thật: thô 118–121 khi tắt máy = 11,8–12,1 V).
     * Số lùi 0:12 = 1 khi lùi (log thật).
     * Tốc độ 7:113: theo app gốc, CHƯA thấy trong log. Vòng tua: hộp Raise này không gửi (log
     * checklist có nổ máy, 7:114 luôn 0) → để null. Máy nổ suy ra từ điện áp ≥ 13,2 V.
     */
    fun fiestaRaise() = DoorProfile(
        car = "Ford Fiesta 2014 / Raise",
        doors = mapOf(
            Door.HOOD to DoorSignal(7, 0),
            Door.FRONT_LEFT to DoorSignal(7, 1),
            Door.FRONT_RIGHT to DoorSignal(7, 2),
            Door.REAR_LEFT to DoorSignal(7, 3),
            Door.REAR_RIGHT to DoorSignal(7, 4),
            Door.TRUNK to DoorSignal(7, 5),
        ),
        speed = ValueSignal(7, 113),
        voltage = ValueSignal(0, 114, scale = 0.1),
        reverse = DoorSignal(0, 12),
        rpm = null,
        lights = null,
        isGuess = false,
    )

    /** Mã khung thô của hộp Raise (xem RaiseFrames). */
    val RAISE_RAW = CanKey(7, 1019)

    /** Phiên bản định dạng door_profile.json hiện tại. */
    const val SCHEMA = 3

    /** Điện áp từ ngưỡng này trở lên coi như máy đang nổ (log thật: 12,5 V tắt máy, 14,0 V nổ máy). */
    const val ENGINE_ON_VOLTS = 13.2

    /**
     * Nâng hồ sơ cũ (schema 1, bản 0.2.0) lên schema 2 theo log thật:
     * - điện áp 0:114 lỡ lưu offset +4 (hộp thoại cũ) → ×0,1, offset 0
     * - thiếu số lùi / điện áp → điền mặc định Fiesta/Raise
     * Schema < 3: bỏ vòng tua 7:114 (hộp Raise này không gửi).
     * Mã cửa người dùng đã chỉnh được giữ nguyên.
     */
    fun migrate(p: DoorProfile, fromSchema: Int): DoorProfile {
        if (fromSchema >= SCHEMA) return p
        val d = fiestaRaise()
        val v = p.voltage
        val voltage = when {
            v == null -> d.voltage
            v.module == 0 && v.code == 114 && v.offset == 4.0 -> d.voltage
            else -> v
        }
        val rpm = p.rpm?.takeUnless { it.module == 7 && it.code == 114 }
        return p.copy(
            voltage = voltage,
            reverse = p.reverse ?: d.reverse,
            rpm = rpm,
        )
    }
}
