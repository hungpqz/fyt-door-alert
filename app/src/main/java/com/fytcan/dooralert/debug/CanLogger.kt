package com.fytcan.dooralert.debug

import android.content.Context
import com.fytcan.core.CanCsv
import com.fytcan.core.CanEvent
import com.fytcan.core.CanKey
import java.io.File
import java.io.FileWriter

/**
 * Ghi log CSV vào Android/data/<app>/files/canlog/.
 * Chỉ ghi khi giá trị đổi, xoay file khi > 10 MB, giữ 5 file gần nhất.
 * [decode] (tùy chọn) điền cột note cho dòng đổi giá trị, ví dụ "Phím 84 nhấn", "Cửa lái MỞ".
 */
class CanLogger(context: Context, private val decode: ((CanEvent) -> String)? = null) {
    val dir: File = File(com.fytcan.dooralert.AppDirs.data(context), "canlog").apply { mkdirs() }
    private val last = HashMap<CanKey, CanEvent>()
    private var file: File? = null
    private var writer: FileWriter? = null

    @Synchronized
    fun log(ev: CanEvent, note: String = "") {
        if (note.isEmpty() && ev.sameValueAs(last[ev.key])) return
        last[ev.key] = ev
        val n = note.ifEmpty { decode?.let { d -> runCatching { d(ev) }.getOrDefault("") }.orEmpty() }
        val w = writer ?: open()
        w.write(CanCsv.format(ev, n)); w.write("\n"); w.flush()
        if ((file?.length() ?: 0) > MAX_BYTES) rotate()
    }

    /** Mốc thời gian do người dùng bấm, ví dụ "Vừa bật đèn pha". */
    fun mark(note: String) = log(CanEvent(-1, -1, timeMs = System.currentTimeMillis()), note)

    /** File CSV đang ghi (null nếu chưa ghi dòng nào). */
    val currentFile: File? get() = file

    @Synchronized
    fun close() { writer?.close(); writer = null; file = null }

    private fun open(): FileWriter {
        val f = File(dir, "can_${System.currentTimeMillis()}.csv")
        file = f
        return FileWriter(f, true).also {
            it.write(CanCsv.HEADER + "\n")
            writer = it
        }
    }

    private fun rotate() {
        close()
        dir.listFiles { f -> f.name.endsWith(".csv") }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(KEEP)
            ?.forEach { it.delete() }
    }

    private companion object {
        const val MAX_BYTES = 10L * 1024 * 1024
        const val KEEP = 5
    }
}
