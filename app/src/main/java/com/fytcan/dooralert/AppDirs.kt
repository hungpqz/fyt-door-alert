package com.fytcan.dooralert

import android.content.Context
import java.io.File

/**
 * Thư mục dữ liệu của app (hồ sơ cửa, phím, log CAN…): bộ nhớ ngoài riêng của app như trước;
 * nếu không ghi được (bản hệ thống chạy uid 1000 có thể không có bộ nhớ ngoài) thì dùng bộ nhớ trong.
 */
object AppDirs {
    @Volatile private var cached: File? = null

    fun data(ctx: Context): File = cached ?: run {
        val ext = runCatching { com.fytcan.dooralert.AppDirs.data(ctx) }.getOrNull()
            ?.takeIf { (it.isDirectory || it.mkdirs()) && it.canWrite() }
        (ext ?: ctx.filesDir).also { cached = it }
    }
}
