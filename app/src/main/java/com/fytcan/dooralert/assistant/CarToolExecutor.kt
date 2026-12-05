package com.fytcan.dooralert.assistant

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import android.view.KeyEvent
import com.fytcan.core.Door
import com.fytcan.core.ObdPids
import com.fytcan.core.assistant.AppMatcher
import com.fytcan.core.assistant.CarCommand
import com.fytcan.core.assistant.InstalledApp
import com.fytcan.core.assistant.MediaAction
import com.fytcan.core.assistant.ToolResult
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.alert.DoorAlertService
import com.fytcan.dooralert.obd.ObdManager
import kotlin.math.roundToInt

/**
 * Chạy lệnh của trợ lý bằng intent Android (mở app từ nền được vì app có quyền overlay).
 * KHÔNG gửi gì xuống CAN. Câu trả về là gợi ý để AI nói lại với người dùng.
 */
class CarToolExecutor(private val ctx: Context) {
    private val prefs = AssistantPrefs.get(ctx)
    private val am = ctx.getSystemService(AudioManager::class.java)

    fun execute(cmd: CarCommand): ToolResult {
        Log.i(TAG, "lệnh: $cmd")
        return when (cmd) {
            is CarCommand.PlaySong -> playSong(cmd.query)
            is CarCommand.Media -> media(cmd.action)
            is CarCommand.Navigate -> navigate(cmd.destination, cmd.destination)
            is CarCommand.NavigateSaved -> {
                val manual = prefs.places.value[cmd.place].orEmpty().trim()
                when (val target = cmd.place.navTarget(manual)) {
                    null -> ToolResult("Chưa lưu địa chỉ ${cmd.place.labelVi}. Hãy nhập trong app DoorAlert, mục Trợ lý giọng nói.", true)
                    // Không nhập tay: Google Maps tự dùng Nhà riêng/Cơ quan đã lưu trong tài khoản.
                    else -> navigate(target, if (manual.isEmpty()) "${cmd.place.labelVi} (đã lưu trong Google Maps)" else "${cmd.place.labelVi} ($manual)")
                }
            }
            is CarCommand.SetVolume -> setVolume(cmd.percent)
            is CarCommand.ChangeVolume -> setVolume(volumePercent() + cmd.deltaPercent)
            is CarCommand.OpenYoutube -> youtube(cmd.query)
            is CarCommand.OpenApp -> openApp(cmd.name)
            is CarCommand.CarStatus -> ToolResult(carStatus())
            is CarCommand.Climate -> ToolResult(
                "Xe chưa hỗ trợ chỉnh điều hòa bằng giọng nói (đang chờ xác định mã điều hòa của hộp CAN). " +
                    "Hãy nói người dùng chỉnh trên bảng điều hòa.", true)
        }
    }

    private fun playSong(q: String): ToolResult {
        // 1) Phát luôn theo tìm kiếm (cách trợ lý giọng nói chuẩn của Android).
        val play = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .setPackage(YT_MUSIC)
            .putExtra(SearchManager.QUERY, q)
            .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
        if (start(play)) return ToolResult("Đã mở YouTube Music và phát \"$q\".")
        // 2) Mở trang tìm kiếm trong YouTube Music.
        val search = Uri.parse("https://music.youtube.com/search?q=" + Uri.encode(q))
        if (start(Intent(Intent.ACTION_VIEW, search).setPackage(YT_MUSIC))) return ToolResult("Đã tìm \"$q\" trên YouTube Music.")
        // 3) Không có YouTube Music: tìm trên YouTube.
        if (installed(YOUTUBE) && youtube(q).isError.not()) return ToolResult("Máy không có YouTube Music, đã tìm \"$q\" trên YouTube.")
        return ToolResult("Máy chưa cài YouTube Music.", true)
    }

    private fun media(a: MediaAction): ToolResult {
        val code = when (a) {
            MediaAction.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY
            MediaAction.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
            MediaAction.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
            MediaAction.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        }
        val t = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0))
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0))
        return ToolResult("Đã gửi lệnh ${a.name.lowercase()} cho trình phát nhạc.")
    }

    private fun navigate(dest: String, spoken: String): ToolResult {
        val nav = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(dest))).setPackage(MAPS)
        if (start(nav)) return ToolResult("Đã bắt đầu chỉ đường đến $spoken trên Google Maps.")
        val geo = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(dest)))
        if (start(geo)) return ToolResult("Đã mở bản đồ tìm $spoken.")
        return ToolResult("Máy chưa cài Google Maps.", true)
    }

    private fun volumePercent(): Int {
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return (am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100.0 / max).roundToInt()
    }

    private fun setVolume(percent: Int): ToolResult {
        val p = percent.coerceIn(0, 100)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, (p * max / 100.0).roundToInt(), AudioManager.FLAG_SHOW_UI)
        return ToolResult("Âm lượng bây giờ là ${volumePercent()}%.")
    }

    private fun youtube(q: String?): ToolResult {
        val i = if (q.isNullOrBlank()) ctx.packageManager.getLaunchIntentForPackage(YOUTUBE)
        else Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q))).setPackage(YOUTUBE)
        if (i != null && start(i)) return ToolResult(if (q.isNullOrBlank()) "Đã mở YouTube." else "Đã tìm \"$q\" trên YouTube.")
        return ToolResult("Máy chưa cài YouTube.", true)
    }

    private fun openApp(name: String): ToolResult {
        val m = AppMatcher.find(name, prefs.custom.value, installedApps())
            ?: return ToolResult("Không tìm thấy app nào tên \"$name\" trên màn.", true)
        val i = ctx.packageManager.getLaunchIntentForPackage(m.packageName)
            ?: return ToolResult("App ${m.label} không mở được.", true)
        return if (start(i)) ToolResult("Đã mở ${m.label}.") else ToolResult("Không mở được ${m.label}.", true)
    }

    private fun carStatus(): String = buildString {
        if (DoorAlertService.running.value) {
            val open = DoorAlertService.openDoors.value
            append(if (open.isEmpty()) "Các cửa đều đóng. " else "Đang mở: " + Door.entries.filter { it in open }.joinToString { it.labelVi } + ". ")
        }
        runCatching { Graph.board(ctx).voltage() }.getOrNull()?.let { (v, _) -> append("Điện áp ắc quy %.1f V. ".format(v)) }
        DoorAlertService.speed.value?.let { append("Tốc độ ${it.roundToInt()} km/h. ") }
        val obd = ObdManager.values.value
        val fresh = System.currentTimeMillis() - 60_000
        listOf(ObdPids.COOLANT, ObdPids.SPEED, ObdPids.RPM, ObdPids.FUEL_LEVEL, ObdPids.AMBIENT).forEach { p ->
            obd[p.pid]?.takeIf { it.timeMs > fresh }?.let { append("${p.nameVi} ${p.format(it.value)} ${p.unit}. ") }
        }
        if (isEmpty()) append("Chưa đọc được thông tin xe (dịch vụ cảnh báo cửa và OBD2 đang tắt).")
    }.trim()

    private fun installedApps(): List<InstalledApp> {
        val pm = ctx.packageManager
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { InstalledApp(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .filter { it.packageName != ctx.packageName }
    }

    private fun installed(pkg: String) = runCatching { ctx.packageManager.getPackageInfo(pkg, 0) }.isSuccess

    private fun start(i: Intent): Boolean {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (i.resolveActivity(ctx.packageManager) == null) return false
        return runCatching { ctx.startActivity(i) }.onFailure { Log.w(TAG, "không mở được $i", it) }.isSuccess
    }

    companion object {
        private const val TAG = "Assistant"
        const val YT_MUSIC = "com.google.android.apps.youtube.music"
        const val YOUTUBE = "com.google.android.youtube"
        const val MAPS = "com.google.android.apps.maps"
    }
}
