package com.fytcan.core

/**
 * Thuật toán dò mã cửa 3/3 (xem SPEC.md, mục "Dò mã cửa trên máy thực tế").
 *
 * Mỗi "phần tử" ứng viên là (module, code, index, bit?). Quy trình cho MỘT cửa:
 *   baseline = snapshot khi đóng hết
 *   lặp 3 lần: snapshot khi mở -> recordOpen(); snapshot khi đóng -> recordClose()
 *   candidates() trả về phần tử đổi khi mở VÀ trở về mốc khi đóng ở cả 3 lần.
 *
 * TODO(GĐ1/GĐ3): nối vào màn Wizard trong app; xử lý mã nhảy liên tục (tốc độ, vòng tua)
 * bằng cách loại các phần tử đổi cả khi không ai chạm vào cửa.
 */
class DoorDiscovery(private val baseline: Map<CanKey, IntArray>) {

    data class Candidate(val key: CanKey, val index: Int, val bit: Int?, val openValue: Int) {
        fun toSignal() = DoorSignal(key.module, key.code, index, bit, openValue)
    }

    private val hits = mutableMapOf<Candidate, Int>()
    private var pendingOpen: Set<Candidate> = emptySet()
    var rounds = 0
        private set

    fun recordOpen(snapshot: Map<CanKey, IntArray>) {
        pendingOpen = diff(baseline, snapshot)
    }

    fun recordClose(snapshot: Map<CanKey, IntArray>) {
        val stillChanged = diff(baseline, snapshot).map { it.copy(openValue = 0) }.toSet()
        rounds++
        for (c in pendingOpen) {
            if (stillChanged.none { it.key == c.key && it.index == c.index && it.bit == c.bit }) {
                hits[c] = (hits[c] ?: 0) + 1
            }
        }
        pendingOpen = emptySet()
    }

    fun candidates(required: Int = 3): List<Candidate> =
        hits.filterValues { it >= required }.keys.sortedBy { it.key }

    private fun diff(a: Map<CanKey, IntArray>, b: Map<CanKey, IntArray>): Set<Candidate> {
        val out = mutableSetOf<Candidate>()
        for ((key, now) in b) {
            val before = a[key] ?: continue
            for (i in now.indices) {
                val x = before.getOrNull(i) ?: continue
                val y = now[i]
                if (x == y) continue
                val changedBits = x xor y
                if (Integer.bitCount(changedBits) == 1) {
                    val bit = Integer.numberOfTrailingZeros(changedBits)
                    out += Candidate(key, i, bit, (y shr bit) and 1)
                } else {
                    out += Candidate(key, i, null, y)
                }
            }
        }
        return out
    }
}
