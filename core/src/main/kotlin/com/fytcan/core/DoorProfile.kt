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
    /** true = giá trị mặc định chưa kiểm trên xe. Đổi thành false sau khi hiệu chỉnh. */
    val isGuess: Boolean = false,
) {
    val keys: Set<CanKey>
        get() = (doors.values.filterNotNull().map { it.key } +
            listOfNotNull(speed?.key, voltage?.key, reverse?.key)).toSet()

    fun withDoor(door: Door, signal: DoorSignal?) =
        copy(doors = doors + (door to signal))
}

object Defaults {
    /**
     * Mặc định cho Ford Fiesta + hộp Raise, lấy từ app gốc com.syu.canbus (dịch ngược, trong
     * FYT-Launcher-Mod): loại CAN "RZC New Fiesta" (983374) và "RZC Old Fiesta" (330) cùng dùng
     * Callback_0334_RZC_XP1_Focus2015, khai báo cửa ở module 7 (canbus):
     *   capo 0, lái 1, phụ 2, sau trái 3, sau phải 4, cốp 5; mở khi ints[0] ≠ 0.
     *   Tốc độ 7:113, vòng tua 7:114.
     * Vẫn là PHỎNG ĐOÁN cho tới khi kiểm trên xe (màn Cửa → Thử từng cửa).
     */
    fun fiestaRaise() = DoorProfile(
        car = "Ford Fiesta 2014 / Raise (mặc định theo com.syu.canbus, chưa kiểm)",
        doors = mapOf(
            Door.HOOD to DoorSignal(7, 0),
            Door.FRONT_LEFT to DoorSignal(7, 1),
            Door.FRONT_RIGHT to DoorSignal(7, 2),
            Door.REAR_LEFT to DoorSignal(7, 3),
            Door.REAR_RIGHT to DoorSignal(7, 4),
            Door.TRUNK to DoorSignal(7, 5),
        ),
        speed = ValueSignal(7, 113),
        voltage = null,
        reverse = null,
        isGuess = true,
    )
}
