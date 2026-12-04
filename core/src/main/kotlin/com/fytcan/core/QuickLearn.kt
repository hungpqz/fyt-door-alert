package com.fytcan.core

/**
 * "Học nhanh" một cửa: bạn bấm Học, rồi mở đúng cửa đó.
 *
 * 1. Giai đoạn quan sát (observeMs, cửa vẫn đóng): mọi mã đổi giá trị trong lúc này bị coi
 *    là "nhiễu" (tốc độ, vòng tua, đồng hồ…) và bị loại.
 * 2. Giai đoạn chờ: mã đầu tiên (không nhiễu) đổi so với giá trị lúc bắt đầu chờ là ứng viên.
 *    Nếu ints[i] đổi đúng 1 bit thì ghi nhận bit đó.
 *
 * Kết quả chỉ là gợi ý: màn hình hỏi lại bạn trước khi lưu.
 */
class QuickLearn(private val startMs: Long, private val observeMs: Long = 3_000) {
    private val firstSeen = HashMap<CanKey, IntArray>()
    private val noisy = HashSet<CanKey>()
    private val armedBaseline = HashMap<CanKey, IntArray>()
    var result: DoorSignal? = null
        private set

    fun isObserving(nowMs: Long) = nowMs - startMs < observeMs

    /** Trả về true khi đã tìm được ứng viên. */
    fun onEvent(ev: CanEvent): Boolean {
        if (result != null) return true
        val k = ev.key
        if (isObserving(ev.timeMs)) {
            val prev = firstSeen.putIfAbsent(k, ev.ints)
            if (prev != null && !prev.contentEquals(ev.ints)) noisy += k
            return false
        }
        if (k in noisy) return false
        val base = armedBaseline[k] ?: firstSeen[k]
        if (base == null) {
            // Mã lần đầu xuất hiện sau khi quan sát: nhận làm mốc, chờ lần đổi sau.
            armedBaseline[k] = ev.ints
            return false
        }
        for (i in ev.ints.indices) {
            val before = base.getOrNull(i) ?: continue
            val now = ev.ints[i]
            if (before == now) continue
            val diff = before xor now
            result = if (Integer.bitCount(diff) == 1) {
                val bit = Integer.numberOfTrailingZeros(diff)
                DoorSignal(k.module, k.code, i, bit, (now shr bit) and 1)
            } else if (before == 0) {
                DoorSignal(k.module, k.code, i, null, null)
            } else {
                DoorSignal(k.module, k.code, i, null, now)
            }
            return true
        }
        return false
    }
}
