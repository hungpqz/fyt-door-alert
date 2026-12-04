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
 * Cách đọc trạng thái một cửa từ một mã CAN.
 * - index: phần tử ints[index]
 * - bit: nếu khác null, lấy bit đó của ints[index] (0 = bit thấp nhất); khi đó openValue so với 0/1
 * - openValue: giá trị nghĩa là "đang mở"
 */
data class DoorSignal(
    val module: Int,
    val code: Int,
    val index: Int = 0,
    val bit: Int? = null,
    val openValue: Int = 1,
) {
    val key get() = CanKey(module, code)

    /** null = không đọc được (mảng quá ngắn). */
    fun isOpen(ev: CanEvent): Boolean? {
        if (ev.module != module || ev.code != code) return null
        val raw = ev.ints.getOrNull(index) ?: return null
        val v = if (bit != null) (raw shr bit) and 1 else raw
        return v == openValue
    }
}

/**
 * Nội dung door_profile.json. KHÔNG có giá trị mặc định cho Fiesta:
 * hồ sơ chỉ được tạo bởi wizard dò 3/3 trên xe thật.
 * doors[door] == null nghĩa là xe/hộp CAN không báo cửa đó.
 */
data class DoorProfile(
    val car: String,
    val doors: Map<Door, DoorSignal?>,
) {
    val keys: Set<CanKey> get() = doors.values.filterNotNull().map { it.key }.toSet()
}
