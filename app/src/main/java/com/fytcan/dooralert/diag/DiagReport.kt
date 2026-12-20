package com.fytcan.dooralert.diag

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Lưu báo cáo chẩn đoán ra diag_report.json (được kèm khi Xuất). */
object DiagReport {
    fun save(context: Context, results: Map<String, DiagResult>): File {
        val arr = JSONArray()
        for (t in DiagRegistry.all) {
            val r = results[t.id] ?: continue
            arr.put(JSONObject().put("id", t.id).put("title", t.title)
                .put("status", r.status.name).put("detail", r.detail))
        }
        val f = File(com.fytcan.dooralert.AppDirs.data(context), "diag_report.json")
        f.writeText(JSONObject().put("time", System.currentTimeMillis()).put("results", arr).toString(2))
        return f
    }
}
