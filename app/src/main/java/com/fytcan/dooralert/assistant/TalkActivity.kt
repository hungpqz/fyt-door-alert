package com.fytcan.dooralert.assistant

import android.app.Activity
import android.os.Bundle

/**
 * Biểu tượng "Xiaozhi" riêng trên màn chính: bấm là nói ngay (không mở giao diện).
 * Cũng nhận ACTION_VOICE_COMMAND / ASSIST nếu người dùng chọn DoorAlert làm trợ lý mặc định.
 */
class TalkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AssistantService.talk(this)
        finish()
    }
}
