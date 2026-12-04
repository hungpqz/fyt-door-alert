package com.fytcan.dooralert

import android.content.Context
import com.fytcan.core.CanSource
import com.fytcan.dooralert.bridge.FakeSyuSource
import com.fytcan.dooralert.bridge.SyuBridge
import java.io.File

/**
 * Nơi giữ các đối tượng dùng chung (DI thủ công, đủ cho app nhỏ).
 * Một CanSource duy nhất cho cả service và màn Debug.
 */
object Graph {
    @Volatile private var src: CanSource? = null

    /** Đặt true để chạy bằng log CSV thay vì com.syu.ms (emulator / sửa lỗi ở nhà). */
    var useFake: Boolean = false

    fun source(ctx: Context): CanSource = src ?: synchronized(this) {
        src ?: run {
            val app = ctx.applicationContext
            if (useFake) FakeSyuSource(File(app.getExternalFilesDir(null), "replay.csv"))
            else SyuBridge(app)
        }.also { src = it }
    }
}
