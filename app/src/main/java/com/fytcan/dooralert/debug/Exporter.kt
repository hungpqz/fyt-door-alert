package com.fytcan.dooralert.debug

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Nén log CAN + labels.json + door_profile.json + báo cáo chẩn đoán vào thư mục Download
 * (thấy được bằng trình quản lý file, chép ra USB, hoặc adb pull /sdcard/Download/).
 */
object Exporter {
    fun export(context: Context): String {
        val root = context.getExternalFilesDir(null) ?: error("Không có bộ nhớ ngoài")
        val files = buildList {
            File(root, "canlog").listFiles()?.let { addAll(it) }
            listOf("labels.json", "door_profile.json", "diag_report.json", "keymap.json", "start_log.txt")
                .map { File(root, it) }.filter { it.exists() }.forEach { add(it) }
        }
        val name = "DoorAlert-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".zip"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("Không tạo được file trong Download")
        context.contentResolver.openOutputStream(uri)!!.use { os ->
            ZipOutputStream(os).use { zip ->
                for (f in files) {
                    zip.putNextEntry(ZipEntry(if (f.parentFile?.name == "canlog") "canlog/${f.name}" else f.name))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
        return "Download/$name (${files.size} file)"
    }
}
