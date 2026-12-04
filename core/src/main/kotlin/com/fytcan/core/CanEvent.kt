package com.fytcan.core

/**
 * Một lần com.syu.ms gọi callback update(updateCode, ints, flts, strs).
 * module + code tạo thành địa chỉ "module:code", ví dụ "7:1".
 */
data class CanEvent(
    val module: Int,
    val code: Int,
    val ints: IntArray = IntArray(0),
    val flts: FloatArray = FloatArray(0),
    val strs: Array<String?> = emptyArray(),
    val timeMs: Long,
) {
    val key: CanKey get() = CanKey(module, code)

    /** So sánh giá trị (bỏ qua thời điểm) để biết mã có thực sự đổi không. */
    fun sameValueAs(other: CanEvent?): Boolean =
        other != null &&
            ints.contentEquals(other.ints) &&
            flts.contentEquals(other.flts) &&
            strs.contentEquals(other.strs)

    override fun equals(other: Any?): Boolean =
        other is CanEvent && module == other.module && code == other.code &&
            timeMs == other.timeMs && sameValueAs(other)

    override fun hashCode(): Int =
        31 * (31 * (31 * module + code) + ints.contentHashCode()) + timeMs.hashCode()
}

data class CanKey(val module: Int, val code: Int) : Comparable<CanKey> {
    override fun toString() = "$module:$code"
    override fun compareTo(other: CanKey) =
        compareValuesBy(this, other, CanKey::module, CanKey::code)
}
