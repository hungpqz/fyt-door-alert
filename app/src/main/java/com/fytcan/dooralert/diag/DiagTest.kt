package com.fytcan.dooralert.diag

import android.content.Context

enum class DiagStatus { PASS, FAIL, CONFIRM, SKIP }

data class DiagResult(val status: DiagStatus, val detail: String)

/**
 * Một bài chẩn đoán. Mỗi bài trả về PASS / FAIL / CONFIRM (cần bạn xác nhận) / SKIP (+ lý do).
 * Không bài nào được gửi lệnh vào com.syu.ms: chỉ mở app gốc bằng Intent và nghe.
 */
interface DiagTest {
    val id: String
    val title: String
    suspend fun run(context: Context): DiagResult
}

/** Danh sách bài. Thêm dần theo bảng trong SPEC.md, mục "Module chẩn đoán phần cứng". */
object DiagRegistry {
    val all: List<DiagTest> = listOf(
        MemoryStorageTest,
        CpuThermalTest,
        NotImplementedTest("mic", "Micro"),
        NotImplementedTest("speaker", "Loa trái/phải"),
        NotImplementedTest("radio", "Radio (qua com.syu.ms)"),
        NotImplementedTest("bt", "Bluetooth"),
        NotImplementedTest("wifi", "WiFi"),
        NotImplementedTest("gps", "GPS"),
        NotImplementedTest("cell", "4G / SIM"),
        NotImplementedTest("usb", "USB, thẻ nhớ"),
        NotImplementedTest("rearcam", "Camera lùi"),
        NotImplementedTest("touch", "Cảm ứng"),
        NotImplementedTest("display", "Màn hình"),
        NotImplementedTest("keys", "Phím vô lăng, phím cứng"),
        NotImplementedTest("ill", "Đèn nền (ILL)"),
        NotImplementedTest("voltage", "Điện áp, ACC"),
    )
}

class NotImplementedTest(override val id: String, override val title: String) : DiagTest {
    override suspend fun run(context: Context) = DiagResult(DiagStatus.SKIP, "Chưa làm (GĐ3)")
}
