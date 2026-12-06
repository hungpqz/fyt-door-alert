package com.fytcan.core.assistant

import com.fytcan.core.AirTests
import com.fytcan.core.ClimateState
import kotlin.math.abs
import kotlin.math.roundToInt

/** Một việc cần làm: bấm phím của bài thử [testId] [times] lần. */
data class ClimateStep(val testId: String, val times: Int)

/**
 * Đổi câu nói về điều hòa ("giảm 2 độ", "tăng gió", "nóng quá", "đặt 24 độ", "tắt điều hòa")
 * thành danh sách lần bấm phím, dựa trên trạng thái hiện tại [now] (khung 0x21). Thuần, có test.
 * Mỗi nấc nhiệt độ = 0,5 °C. Giới hạn [MAX_PRESS] lần bấm mỗi loại cho an toàn.
 */
object ClimatePlan {
    const val MAX_PRESS = 12
    const val STEP_C = 0.5

    data class Plan(val steps: List<ClimateStep>, val say: String)

    private val number = Regex("(\\d+(?:[.,]\\d+)?)")

    fun plan(request: String, now: ClimateState?): Result<Plan> = runCatching {
        val t = " " + Vn.fold(request) + " "
        fun has(vararg w: String) = w.any { t.contains(" $it ") }
        val num = number.find(request)?.value?.replace(',', '.')?.toDoubleOrNull()
        val up = has("tang", "manh", "len", "to", "lon", "cao", "nhieu")
        val down = has("giam", "nho", "yeu", "nhe", "xuong", "thap", "it")
        val steps = ArrayList<ClimateStep>()
        val say = ArrayList<String>()

        val off = has("tat") && has("dieu hoa", "may lanh", "dieu hoa di")
        val on = has("bat", "mo") && has("dieu hoa", "may lanh")
        if (off || on) {
            val want = on && !off
            if (now != null && now.power == want) say += if (want) "Điều hòa đang bật sẵn" else "Điều hòa đang tắt sẵn"
            else { steps += ClimateStep("power", 1); say += if (want) "Bật điều hòa" else "Tắt điều hòa" }
            return@runCatching Plan(steps, say.joinToString(". "))
        }
        if (has("ac", "may nen", "lam lanh")) {
            val want = !has("tat")
            if (now != null && now.ac == want) say += if (want) "AC đang bật sẵn" else "AC đang tắt sẵn"
            else { steps += ClimateStep("ac", 1); say += if (want) "Bật AC" else "Tắt AC" }
        }
        if (has("gio trong", "lay gio trong", "dong gio", "gio ngoai", "lay gio ngoai")) {
            val want = has("gio trong", "lay gio trong", "dong gio")
            if (now != null && now.recirc == want) say += "Đã là gió ${if (want) "trong" else "ngoài"}"
            else { steps += ClimateStep("recirc", 1); say += "Chuyển gió ${if (want) "trong" else "ngoài"}" }
        }
        if (has("say kinh", "suong", "mo kinh")) {
            steps += ClimateStep("front_defrost", 1); say += "Bật/tắt sấy kính"
        }
        val fanWords = has("quat", "gio") && !has("gio trong", "gio ngoai")
        if (fanWords && (up || down)) {
            val n = (num?.roundToInt() ?: 1).coerceIn(1, 7)
            steps += ClimateStep(if (up) "fan_up" else "fan_down", n)
            say += "${if (up) "Tăng" else "Giảm"} quạt $n nấc"
        }
        val tempWords = has("do", "nhiet", "nong", "lanh", "am", "mat")
        if (tempWords && !fanWords) {
            val target = if (num != null && has("dat", "chinh", "de", "cai", "muc") && num in 15.0..32.0 && now != null) num else null
            val deltaC: Double? = when {
                target != null -> target - now!!.tempLeft
                has("nong") -> -1.0
                has("lanh") && !has("lam lanh") -> 1.0
                up -> num?.takeIf { it <= 10 } ?: 1.0
                down -> -(num?.takeIf { it <= 10 } ?: 1.0)
                else -> null
            }
            if (deltaC != null && abs(deltaC) >= STEP_C / 2) {
                val n = (abs(deltaC) / STEP_C).roundToInt().coerceIn(1, MAX_PRESS)
                steps += ClimateStep(if (deltaC > 0) "temp_up" else "temp_down", n)
                say += "${if (deltaC > 0) "Tăng" else "Giảm"} nhiệt độ ${n * STEP_C} độ".replace(".0 độ", " độ").replace('.', ',')
            } else if (target != null) say += "Nhiệt độ đã là ${target} độ"
        }
        if (has("thoi mat", "huong mat")) { steps += ClimateStep("mode_face", 1); say += "Đổi thổi mặt" }
        if (has("thoi chan", "huong chan")) { steps += ClimateStep("mode_foot", 1); say += "Đổi thổi chân" }
        if (has("thoi kinh", "huong kinh")) { steps += ClimateStep("mode_window", 1); say += "Đổi thổi kính" }
        require(steps.isNotEmpty() || say.isNotEmpty()) { "Không hiểu yêu cầu điều hòa: \"$request\"" }
        require(steps.all { AirTests.byId(it.testId) != null })
        Plan(steps, say.joinToString(". "))
    }

    /** Các bước chưa được người dùng xác nhận chạy được (trong Cài đặt). */
    fun unconfirmed(p: Plan, confirmed: Set<String>): List<String> =
        p.steps.map { it.testId }.filter { it !in confirmed }.distinct()
}
