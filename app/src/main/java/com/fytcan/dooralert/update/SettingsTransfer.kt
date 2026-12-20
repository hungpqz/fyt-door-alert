package com.fytcan.dooralert.update

import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Chuyển cài đặt từ bản thường sang bản hệ thống (hai gói khác nhau, không đọc dữ liệu của nhau được):
 * bản thường xuất zip vào Download (prefs/<tên>.xml + files/<tên>.json), bản hệ thống chọn file đó để nhập.
 */
object SettingsTransfer {
    private const val TAG = "DoorAlert"
    const val OLD_PACKAGE = "com.fytcan.dooralert"
    /** Không chuyển: trạng thái cập nhật của từng bản. */
    private val SKIP_PREFS = setOf("update.xml")

    fun export(ctx: Context): String {
        val prefsDir = File(ctx.applicationInfo.dataDir, "shared_prefs")
        val files = com.fytcan.dooralert.AppDirs.data(ctx)
        val entries = buildList {
            prefsDir.listFiles()?.filter { it.name.endsWith(".xml") && it.name !in SKIP_PREFS }?.forEach { add("prefs/${it.name}" to it) }
            files?.listFiles()?.filter { it.isFile && it.name.endsWith(".json") }?.forEach { add("files/${it.name}" to it) }
        }
        val name = "DoorAlert-caidat-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".zip"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("Không tạo được file trong Download")
        ctx.contentResolver.openOutputStream(uri)!!.use { os ->
            ZipOutputStream(os).use { zip ->
                for ((path, f) in entries) {
                    zip.putNextEntry(ZipEntry(path)); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
                }
            }
        }
        return "Download/$name (${entries.size} file)"
    }

    /** Nhập rồi khởi động lại app (cài đặt đọc lại từ đầu). Trả về số file đã nhập. */
    fun import(ctx: Context, uri: Uri): Int {
        val n = ctx.contentResolver.openInputStream(uri)?.use { unzip(ctx, it) } ?: error("Không mở được file")
        check(n > 0) { "File không có cài đặt DoorAlert" }
        Log.i(TAG, "Đã nhập $n file cài đặt, khởi động lại app")
        Handler(Looper.getMainLooper()).postDelayed({ Process.killProcess(Process.myPid()) }, 1_500)
        return n
    }

    private fun unzip(ctx: Context, input: InputStream): Int {
        val prefsDir = File(ctx.applicationInfo.dataDir, "shared_prefs").apply { mkdirs() }
        val files = com.fytcan.dooralert.AppDirs.data(ctx)
        var n = 0
        ZipInputStream(input).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val name = e.name.substringAfterLast('/')
                // Chỉ tên file đơn giản, không cho đường dẫn lạ ("../").
                if (e.isDirectory || name.isBlank() || name.startsWith(".") || name.contains("..")) continue
                val dst = when {
                    e.name == "prefs/$name" && name.endsWith(".xml") && name !in SKIP_PREFS -> File(prefsDir, name)
                    e.name == "files/$name" && name.endsWith(".json") -> File(files, name)
                    else -> null
                } ?: continue
                dst.outputStream().use { zip.copyTo(it) }
                n++
            }
        }
        return n
    }

    fun oldInstalled(ctx: Context): Boolean =
        runCatching { ctx.packageManager.getPackageInfo(OLD_PACKAGE, 0); true }.getOrDefault(false)

    fun oldEnabled(ctx: Context): Boolean = runCatching {
        val s = ctx.packageManager.getApplicationEnabledSetting(OLD_PACKAGE)
        s == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT || s == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    }.getOrDefault(false)

    /** Bản hệ thống tắt / bật lại bản thường (không xóa dữ liệu, bật lại được bất cứ lúc nào). */
    fun setOldEnabled(ctx: Context, on: Boolean) {
        ctx.packageManager.setApplicationEnabledSetting(
            OLD_PACKAGE,
            if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER,
            0,
        )
    }
}
