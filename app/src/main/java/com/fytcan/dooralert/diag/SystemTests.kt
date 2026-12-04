package com.fytcan.dooralert.diag

import android.app.ActivityManager
import android.content.Context
import android.os.Environment
import android.os.StatFs
import java.io.File

object MemoryStorageTest : DiagTest {
    override val id = "mem"
    override val title = "RAM và bộ nhớ trong"

    override suspend fun run(context: Context): DiagResult {
        val am = context.getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val st = StatFs(Environment.getDataDirectory().path)
        val freePct = st.availableBytes * 100 / st.totalBytes
        val detail = "RAM trống ${mi.availMem / 1_048_576} / ${mi.totalMem / 1_048_576} MB, " +
            "bộ nhớ trống $freePct%"
        return DiagResult(if (freePct > 10) DiagStatus.PASS else DiagStatus.FAIL, detail)
    }
}

object CpuThermalTest : DiagTest {
    override val id = "thermal"
    override val title = "Nhiệt độ CPU"

    override suspend fun run(context: Context): DiagResult {
        val temps = File("/sys/class/thermal").listFiles { f -> f.name.startsWith("thermal_zone") }
            ?.mapNotNull { runCatching { File(it, "temp").readText().trim().toInt() }.getOrNull() }
            ?.map { if (it > 1000) it / 1000 else it }
            .orEmpty()
        if (temps.isEmpty()) return DiagResult(DiagStatus.SKIP, "Không đọc được /sys/class/thermal (SELinux?)")
        val max = temps.max()
        return DiagResult(if (max < 85) DiagStatus.PASS else DiagStatus.FAIL, "Cao nhất $max °C")
    }
}
