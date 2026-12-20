package com.fytcan.dooralert.diag

import android.content.Context

enum class DiagStatus(val vi: String) {
    PASS("Đạt"), FAIL("Không đạt"), CONFIRM("Cần bạn xác nhận"), SKIP("Không kiểm được"),
}

data class DiagResult(val status: DiagStatus, val detail: String)

/** AUTO: tự chạy. CONFIRM: app làm gì đó rồi hỏi bạn. SCREEN: mở màn hình kiểm riêng. */
enum class DiagKind { AUTO, CONFIRM, SCREEN }

/**
 * Một bài chẩn đoán. Mỗi bài trả về PASS / FAIL / CONFIRM / SKIP (+ lý do).
 * Không bài nào gửi lệnh vào com.syu.ms: chỉ dùng API Android và nghe mã CAN.
 */
interface DiagTest {
    val id: String
    val title: String
    val kind: DiagKind get() = DiagKind.AUTO
    /** Hướng dẫn hiện cho bạn trước/trong khi kiểm. */
    val hint: String get() = ""
    /** Quyền Android cần xin trước khi chạy. */
    val permissions: List<String> get() = emptyList()
    suspend fun run(context: Context): DiagResult
}

object DiagRegistry {
    val all: List<DiagTest> = listOf(
        FirmwareKeyTest,
        MemoryStorageTest,
        CpuThermalTest,
        RemovableStorageTest,
        WifiTest,
        GpsTest,
        CellTest,
        BluetoothTest,
        MicTest,
        SpeakerTest,
        TouchTest,
        DisplayTest,
        KeysTest,
        VoltageTest,
        ReverseCameraTest,
        IllTest,
        RadioTest,
    )
}
