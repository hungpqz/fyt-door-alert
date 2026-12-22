package com.fytcan.dooralert.launcher

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.flow.MutableStateFlow

/** Một app mở được từ màn HOME. */
data class AppEntry(val pkg: String, val label: String, val component: ComponentName)

/** Danh sách app, icon (có bộ nhớ đệm) và mở app. */
object Apps {
    private val iconCache = HashMap<String, ImageBitmap>()

    fun list(ctx: Context): List<AppEntry> {
        val pm = ctx.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(i, 0)
            .filter { it.activityInfo.packageName != ctx.packageName || it.activityInfo.name.endsWith("TalkActivity") }
            .map { AppEntry(it.activityInfo.packageName, it.loadLabel(pm).toString(),
                ComponentName(it.activityInfo.packageName, it.activityInfo.name)) }
            .distinctBy { it.component }
            .sortedBy { it.label.lowercase() }
    }

    fun installed(ctx: Context, pkg: String): Boolean =
        runCatching { ctx.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)

    fun label(ctx: Context, pkg: String): String = runCatching {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    fun icon(ctx: Context, pkg: String): ImageBitmap? = synchronized(iconCache) {
        iconCache[pkg] ?: runCatching {
            ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap()
        }.getOrNull()?.also { iconCache[pkg] = it }
    }

    fun launch(ctx: Context, pkg: String) {
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg)
        if (i == null) Toast.makeText(ctx, "Không mở được ${label(ctx, pkg)}", Toast.LENGTH_SHORT).show()
        else runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun launch(ctx: Context, c: ComponentName) {
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(c)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
        }.onFailure { launch(ctx, c.packageName) }
    }

    /** Các màn HOME khác trên máy (launcher FYT gốc...), trừ DoorAlert. */
    fun otherHomes(ctx: Context): List<AppEntry> {
        val pm = ctx.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return pm.queryIntentActivities(i, 0)
            .filter { it.activityInfo.packageName != ctx.packageName }
            .map { AppEntry(it.activityInfo.packageName, it.loadLabel(pm).toString(),
                ComponentName(it.activityInfo.packageName, it.activityInfo.name)) }
    }

    /** DoorAlert có đang là màn HOME mặc định không. */
    fun isDefaultHome(ctx: Context): Boolean {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val r = ctx.packageManager.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)
        return r?.activityInfo?.packageName == ctx.packageName
    }
}

/** Host widget của launcher (một host cho cả app). */
object Widgets {
    const val HOST_ID = 4242
    @Volatile private var inst: AppWidgetHost? = null

    fun host(ctx: Context): AppWidgetHost = inst ?: synchronized(this) {
        inst ?: AppWidgetHost(ctx.applicationContext, HOST_ID).also { inst = it }
    }

    fun manager(ctx: Context): AppWidgetManager = AppWidgetManager.getInstance(ctx)
}

/** Lệnh gửi tới màn HOME từ nơi khác (phím xe, cài đặt). */
object LauncherBus {
    /** Đang ở màn tối. */
    val night = MutableStateFlow(false)
    /** Yêu cầu mở chế độ sửa màn chính. */
    val edit = MutableStateFlow(false)
    /** Yêu cầu mở ngăn Tất cả app. */
    val drawer = MutableStateFlow(false)
    /** Yêu cầu mở hộp tìm bài YouTube Music. */
    val musicSearch = MutableStateFlow(false)
    /** Đang mở bảng hướng dẫn lệnh Xiaozhi (giữ nút micro). */
    val guide = MutableStateFlow(false)
    /** Đang mở bảng Trợ giúp (trợ lý A.I + tính năng launcher). */
    val help = MutableStateFlow(false)
    /** Mở Cài đặt launcher ở mục này (tên SettingsCat), vd. từ bảng Trợ giúp. */
    val settingsCat = MutableStateFlow<String?>(null)
    /** Yêu cầu hỏi địa chỉ Nhà / Công ty (id của SavedPlace). */
    val askPlace = MutableStateFlow<String?>(null)
    /** Yêu cầu chuyển màn (tên enum Screen), MainActivity đọc rồi đặt lại null. */
    val goto = MutableStateFlow<String?>(null)
    /** Cỡ đo được của vùng widget trên màn chính (dp hệ thống), cho dòng thông tin ở Cài đặt launcher. */
    val zoneSize = MutableStateFlow<Map<String, Pair<Int, Int>>>(emptyMap())
}
