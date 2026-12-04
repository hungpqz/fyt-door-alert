package com.fytcan.core

/**
 * Máy trạng thái cảnh báo, thuần Kotlin để test trên máy tính.
 * - Chống nhấp nháy: chỉ báo khi có cửa mở liên tục >= openDebounceMs,
 *   chỉ tắt khi đã đóng hết liên tục >= closeDebounceMs.
 * - Tắt tiếng: mute() tắt âm muteMs, overlay vẫn hiện tới khi đóng hết.
 *
 * Thời gian truyền vào từ ngoài (nowMs) để test được mà không cần đồng hồ thật.
 */
class AlertStateMachine(
    private val openDebounceMs: Long = 1_500,
    private val closeDebounceMs: Long = 1_000,
    private val muteMs: Long = 60_000,
) {
    data class Output(
        val showOverlay: Boolean,
        val beep: Boolean,
        val openDoors: Set<Door>,
    )

    private var rawOpen: Set<Door> = emptySet()
    private var rawChangedAt = 0L
    private var alerting = false
    private var mutedUntil = 0L

    fun update(openDoors: Set<Door>, nowMs: Long): Output {
        if (openDoors.isEmpty() != rawOpen.isEmpty()) rawChangedAt = nowMs
        rawOpen = openDoors
        return tick(nowMs)
    }

    fun mute(nowMs: Long): Output {
        mutedUntil = nowMs + muteMs
        return tick(nowMs)
    }

    /** Gọi định kỳ (ví dụ mỗi 250 ms) để debounce và hết hạn tắt tiếng chạy đúng. */
    fun tick(nowMs: Long): Output {
        val stableFor = nowMs - rawChangedAt
        if (!alerting && rawOpen.isNotEmpty() && stableFor >= openDebounceMs) alerting = true
        if (alerting && rawOpen.isEmpty() && stableFor >= closeDebounceMs) {
            alerting = false
            mutedUntil = 0
        }
        return Output(
            showOverlay = alerting,
            beep = alerting && nowMs >= mutedUntil,
            openDoors = if (alerting) rawOpen else emptySet(),
        )
    }
}
