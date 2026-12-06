package com.fytcan.core

/** Một bước trong checklist ghi log. */
data class ActionStep(val title: String, val detail: String = "", val caution: Boolean = false)

/**
 * Checklist hành động mặc định để ghi log có thứ tự. Mỗi bước được đánh dấu bắt đầu/kết thúc
 * trong log CSV, và StepRecorder tóm tắt mã nào đổi trong từng bước.
 */
object ActionChecklist {
    val default: List<ActionStep> = listOf(
        ActionStep("Ngồi yên 15 giây", "Bật khóa điện (ACC/ON), máy chưa nổ, đóng hết cửa. Không chạm gì: bước này để app biết mã nào tự nhảy."),
        ActionStep("Cửa lái", "Mở cửa lái, đợi 3 giây, đóng lại."),
        ActionStep("Cửa phụ trước", "Mở, đợi 3 giây, đóng."),
        ActionStep("Cửa sau trái", "Mở, đợi 3 giây, đóng."),
        ActionStep("Cửa sau phải", "Mở, đợi 3 giây, đóng."),
        ActionStep("Cốp", "Mở cốp, đợi 3 giây, đóng."),
        ActionStep("Capo", "Mở nắp capo, đợi 3 giây, đóng."),
        ActionStep("Phanh tay", "Nhả phanh tay, đợi 3 giây, kéo lại (giữ chân phanh)."),
        ActionStep("Dây an toàn tài xế", "Cài dây, đợi 3 giây, tháo ra."),
        ActionStep("Đèn", "Bật đèn vị trí, đèn cốt, đèn pha (high), rồi tắt. Mỗi nấc đợi 3 giây."),
        ActionStep("Xi nhan", "Xi nhan trái 3 giây, phải 3 giây, đèn khẩn cấp 3 giây, tắt."),
        ActionStep("Phím vô lăng", "Bấm lần lượt từng phím vô lăng, mỗi phím cách nhau 2 giây. Nhớ thứ tự để đối chiếu."),
        ActionStep("Đạp phanh", "Đạp phanh 3 giây, nhả."),
        ActionStep("Nổ máy", "Nổ máy, để chạy không tải 30 giây."),
        ActionStep("Tăng ga", "Xe đứng yên số P/N: đạp ga lên khoảng 2000 v/ph 3 giây, nhả."),
        // Vô lăng: tách 3 bước, mỗi vị trí giữ yên để thấy hộp Raise có gửi góc lái không.
        ActionStep("Vô lăng: hết trái", "Máy đang nổ, xe đứng yên: đánh lái hết cỡ sang TRÁI, giữ yên 5 giây."),
        ActionStep("Vô lăng: hết phải", "Đánh lái hết cỡ sang PHẢI, giữ yên 5 giây."),
        ActionStep("Vô lăng: về giữa", "Trả vô lăng về thẳng, bỏ tay ra 5 giây."),
        ActionStep("Số lùi", "Đạp phanh, vào số lùi 5 giây, về N/P."),
        ActionStep("Chạy chậm", "CHỈ khi an toàn và có người khác bấm: chạy 0 → 20 → 0 km/h.", caution = true),
        // Điều hòa: chỉ để xem hộp Raise có gửi dữ liệu AC lên màn không (app vẫn chỉ đọc).
        ActionStep("Điều hòa: bật/tắt", "Máy đang nổ: tắt AC 5 giây, bật lại. Mỗi lần đợi 3 giây."),
        ActionStep("Điều hòa: nhiệt độ", "Bấm tăng nhiệt độ 3 nấc, rồi giảm 3 nấc, mỗi nấc cách 2 giây. Ghi lại số độ hiện trên bảng AC."),
        ActionStep("Điều hòa: quạt", "Tăng quạt 2 nấc rồi giảm 2 nấc, mỗi nấc cách 2 giây."),
        ActionStep("Tắt máy", "Tắt máy, để ACC 10 giây."),
    )
}

/**
 * Ghi nhận mã nào đổi trong từng bước của checklist (thuần Kotlin, test được).
 * Bước 0 (ngồi yên) xác định mã "tự nhảy" để đánh dấu là nhiễu ở các bước sau.
 */
class StepRecorder(private val steps: List<ActionStep>) {
    data class StepSummary(
        val index: Int,
        val step: ActionStep,
        val startMs: Long,
        val endMs: Long?,
        val changed: List<CanKey>,
        val noisy: List<CanKey>,
        val keyPresses: List<RaiseFrame.KeyPress>,
        val skipped: Boolean,
    )

    private val last = HashMap<CanKey, IntArray>()
    private val changedIn = ArrayList<LinkedHashSet<CanKey>>()
    private val keysIn = ArrayList<MutableList<RaiseFrame.KeyPress>>()
    private val starts = ArrayList<Long>()
    private val ends = ArrayList<Long?>()
    private val skipped = HashSet<Int>()
    var current = -1
        private set

    val finished get() = current >= steps.size

    fun start(nowMs: Long) = advance(nowMs, skip = false)

    /** Kết thúc bước hiện tại, sang bước sau. */
    fun next(nowMs: Long) = advance(nowMs, skip = false)

    fun skip(nowMs: Long) = advance(nowMs, skip = true)

    private fun advance(nowMs: Long, skip: Boolean) {
        if (current in steps.indices) {
            ends[current] = nowMs
            if (skip) skipped.add(current)
        }
        current++
        if (current < steps.size) {
            starts.add(nowMs); ends.add(null)
            changedIn.add(LinkedHashSet()); keysIn.add(ArrayList())
        }
    }

    fun stop(nowMs: Long) {
        if (current in steps.indices) ends[current] = nowMs
        current = steps.size
    }

    fun onEvent(ev: CanEvent) {
        val prev = last.put(ev.key, ev.ints)
        if (current !in steps.indices) return
        if (ev.key == Defaults.RAISE_RAW) {
            RaiseFrame.parse(ev.ints).mapNotNull { it.key() }.filter { it.state == 1 }.forEach { keysIn[current].add(it) }
        }
        if (prev != null && !prev.contentEquals(ev.ints)) changedIn[current].add(ev.key)
    }

    fun summary(): List<StepSummary> {
        val noise = changedIn.getOrNull(0).orEmpty()
        return starts.indices.map { i ->
            val all = changedIn[i].toList()
            StepSummary(
                index = i, step = steps[i], startMs = starts[i], endMs = ends[i],
                changed = if (i == 0) all else all.filter { it !in noise },
                noisy = if (i == 0) emptyList() else all.filter { it in noise },
                keyPresses = keysIn[i].toList(), skipped = i in skipped,
            )
        }
    }
}
