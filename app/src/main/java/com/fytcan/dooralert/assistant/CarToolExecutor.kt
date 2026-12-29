package com.fytcan.dooralert.assistant

import android.app.SearchManager
import com.fytcan.core.SwitchTarget
import com.fytcan.dooralert.launcher.Switcher
import com.fytcan.dooralert.launcher.NetControl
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
import com.fytcan.core.assistant.ScreenAction
import com.fytcan.core.assistant.Vn
import com.fytcan.core.QuickPlay
import com.fytcan.core.QuickPreset
import com.fytcan.dooralert.launcher.LauncherBus
import com.fytcan.dooralert.launcher.LauncherPrefs
import com.fytcan.dooralert.launcher.Music
import com.fytcan.dooralert.launcher.Nav
import com.fytcan.dooralert.launcher.NowPlaying
import com.fytcan.core.assistant.ToolResult
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.alert.DoorAlertService
import com.fytcan.dooralert.obd.ObdManager
import kotlin.math.roundToInt
import com.fytcan.core.AirSend
import com.fytcan.core.AirTests
import com.fytcan.core.Climate
import com.fytcan.core.RaiseFrame
import com.fytcan.core.assistant.ClimatePlan
import com.fytcan.dooralert.bridge.AirControl
import com.fytcan.dooralert.bridge.SyuBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import com.fytcan.core.FytVolume

/**
 * Chạy lệnh của trợ lý bằng intent Android (mở app từ nền được vì app có quyền overlay).
 * Không gửi gì xuống CAN, trừ phím điều hòa đã được người dùng xác nhận (qua AirControl, sau công tắc).
 * Câu trả về là gợi ý để AI nói lại với người dùng.
 */
class CarToolExecutor(private val ctx: Context) {
    private val prefs = AssistantPrefs.get(ctx)
    private val am = ctx.getSystemService(AudioManager::class.java)
    private val airScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init { com.fytcan.dooralert.bridge.VolumeControl.start(ctx) }

    fun execute(cmd: CarCommand): ToolResult {
        Log.i(TAG, "lệnh: $cmd")
        return when (cmd) {
            is CarCommand.PlaySong -> playSong(cmd.query)
            is CarCommand.Media -> media(cmd.action)
            is CarCommand.Navigate -> navigate(cmd.destination, cmd.destination)
            is CarCommand.NavigateSaved -> {
                val manual = prefs.places.value[cmd.place].orEmpty().trim()
                if (manual.isEmpty()) {
                    // Nhãn "Home"/"Work" của Google Maps không chạy trên màn xe: hỏi địa chỉ trên màn chính.
                    LauncherBus.askPlace.value = cmd.place.id
                    Nav.showHome(ctx)
                    ToolResult("Chưa lưu địa chỉ ${cmd.place.labelVi}. Đã mở ô nhập địa chỉ trên màn, hoặc nói 'lưu địa chỉ ${cmd.place.labelVi.lowercase()} là ...'.", true)
                } else navigate(manual, "${cmd.place.labelVi} ($manual)")
            }
            is CarCommand.SetVolume -> fytVolume { com.fytcan.dooralert.bridge.VolumeControl.set(ctx, FytVolume.setTarget(cmd.value, cmd.percent, it)) }
            is CarCommand.ChangeVolume -> fytVolume {
                val vc = com.fytcan.dooralert.bridge.VolumeControl
                vc.change(ctx, cmd.times * vc.step(ctx))
            }
            is CarCommand.OpenYoutube -> youtube(cmd.query)
            is CarCommand.OpenApp -> openApp(cmd.name)
            is CarCommand.CarStatus -> ToolResult(carStatus())
            is CarCommand.Climate -> climate(cmd.request)
            is CarCommand.PlayPlaylist -> playlist(cmd.name)
            is CarCommand.NowPlaying -> nowPlaying()
            is CarCommand.Mute -> fytVolume { com.fytcan.dooralert.bridge.VolumeControl.mute(ctx, cmd.on) }
            is CarCommand.Nearby -> nearby(cmd.what)
            is CarCommand.SavePlace -> {
                prefs.setPlace(cmd.place, cmd.address.trim())
                ToolResult("Đã lưu địa chỉ ${cmd.place.labelVi}: ${cmd.address.trim()}.")
            }
            is CarCommand.Screen -> screen(cmd.action)
            is CarCommand.PlayRadio -> radio(cmd.station)
            is CarCommand.FmRadio -> fm(cmd)
            is CarCommand.News -> news(cmd.topic)
            is CarCommand.Network -> ToolResult(
                when (cmd.action) {
                    com.fytcan.core.assistant.NetAction.WIFI_ON -> NetControl.setWifi(ctx, true)
                    com.fytcan.core.assistant.NetAction.WIFI_OFF -> NetControl.setWifi(ctx, false)
                    com.fytcan.core.assistant.NetAction.HOTSPOT_ON -> NetControl.setHotspot(ctx, true)
                    com.fytcan.core.assistant.NetAction.HOTSPOT_OFF -> NetControl.setHotspot(ctx, false)
                },
            )
        }
    }

    /**
     * Âm lượng màn FYT (MCU qua com.syu.ms, VolumeControl). execute() chạy trên luồng chính nên chờ tối đa ~4 s
     * ~2,5 s để có kết quả thật (mức sau khi đổi) cho AI nói lại.
     */
    private fun fytVolume(op: suspend (max: Int) -> com.fytcan.dooralert.bridge.VolumeControl.Result): ToolResult {
        val job = airScope.async { op(com.fytcan.dooralert.bridge.VolumeControl.max(ctx)) }
        val r = kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeoutOrNull(2_500) { job.await() } }
            ?: return ToolResult("Đang chỉnh âm lượng.")
        return ToolResult(r.message, !r.ok)
    }

    /**
     * Điều hòa: chỉ khi công tắc gửi lệnh điều hòa bật VÀ mọi lệnh cần dùng đã được người dùng xác nhận
     * trong Cài đặt (bài thử). Bấm phím chạy nền, cách gửi = cách đã xác nhận.
     */
    private fun climate(request: String): ToolResult {
        val settings = Graph.settings(ctx)
        val board = Graph.board(ctx)
        val now = board.frame(RaiseFrame.CMD_AIR)?.let { Climate.decode(it.first.data) }
        val status = now?.let { " Hiện tại: ${AirTests.describe(it)}." } ?: ""
        if (!settings.airControl.value) return ToolResult(
            "Chưa bật quyền chỉnh điều hòa (Cài đặt → Cho phép gửi lệnh điều hòa).$status", true)
        val plan = ClimatePlan.plan(request, now).getOrElse { return ToolResult((it.message ?: "Không hiểu yêu cầu điều hòa.") + status, true) }
        val missing = ClimatePlan.unconfirmed(plan, settings.airConfirmed.value)
        if (missing.isNotEmpty()) return ToolResult(
            "Lệnh điều hòa này chưa được xác nhận chạy được trên xe (" +
                missing.joinToString(", ") { AirTests.byId(it)?.title ?: it } +
                "). Hãy thử trong Cài đặt của DoorAlert trước.$status", true)
        if (plan.steps.isEmpty()) return ToolResult(plan.say + "." + status)
        val how = AirSend.parse(settings.airSend)
        val bridge = Graph.source(ctx) as? SyuBridge
        airScope.launch {
            for (st in plan.steps) {
                val key = AirTests.byId(st.testId)?.key ?: continue
                repeat(st.times) {
                    val r = AirControl.press(bridge, settings.airControl.value, key, how)
                    if (r is AirControl.Result.Refused) { Log.w(TAG, "điều hòa: ${r.why}"); return@launch }
                    delay(350)
                }
            }
        }
        return ToolResult(plan.say + "." + status)
    }

    private fun playlist(name: String): ToolResult {
        val quick = LauncherPrefs.get(ctx).quick.value
        val p = QuickPlay.match(name, quick)
            ?: if (Vn.fold(name).let { "da thich" in it || "yeu thich" in it || "liked" in it }) QuickPreset("Bài đã thích", QuickPlay.LIKED) else null
        if (p != null) return Music.play(ctx, p)?.let { ToolResult(it) } ?: ToolResult("Máy chưa cài YouTube Music.", true)
        return Music.playQuery(ctx, "playlist $name")?.let { ToolResult(it) } ?: ToolResult("Máy chưa cài YouTube Music.", true)
    }

    private fun nowPlaying(): ToolResult {
        if (!NowPlaying.granted(ctx)) return ToolResult("Chưa có quyền đọc bài đang phát (cấp quyền đọc thông báo trong Cài đặt launcher).", true)
        val t = NowPlaying.track.value ?: return ToolResult("Hiện không có bài nào đang phát.")
        val state = if (t.playing) "Đang phát" else "Đang tạm dừng"
        return ToolResult("$state: ${t.title}" + (if (t.artist.isNotBlank()) " - ${t.artist}" else "") + ".")
    }

    private fun nearby(what: String): ToolResult {
        val geo = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(what)))
        if (inPanel(Intent(geo).setPackage(MAPS))) return ToolResult("Đã mở bản đồ tìm $what gần đây (khung giữa).")
        if (start(Intent(geo).setPackage(MAPS)) || start(geo)) return ToolResult("Đã mở bản đồ tìm $what gần đây.")
        return ToolResult("Máy chưa cài Google Maps.", true)
    }

    private fun screen(a: ScreenAction): ToolResult {
        when (a) {
            ScreenAction.NIGHT_ON -> { LauncherBus.night.value = true; Nav.showHome(ctx) }
            ScreenAction.NIGHT_OFF -> LauncherBus.night.value = false
            ScreenAction.HOME -> { LauncherBus.night.value = false; LauncherBus.goto.value = "Home"; Nav.showHome(ctx) }
            ScreenAction.ALL_APPS -> { LauncherBus.goto.value = "Home"; LauncherBus.drawer.value = true; Nav.showHome(ctx) }
            ScreenAction.LAUNCHER_SETTINGS -> { LauncherBus.goto.value = "LauncherSettings"; Nav.showHome(ctx) }
            ScreenAction.GAUGES -> Switcher.go(ctx, SwitchTarget.GAUGES)
            ScreenAction.MAPS -> Switcher.go(ctx, SwitchTarget.MAPS)
            ScreenAction.MUSIC -> Switcher.go(ctx, SwitchTarget.MUSIC)
            ScreenAction.SWITCH_NEXT -> return ToolResult("Đã chuyển sang ${Switcher.next(ctx).labelVi}.")
        }
        return ToolResult(when (a) {
            ScreenAction.NIGHT_ON -> "Đã bật màn tối."
            ScreenAction.NIGHT_OFF -> "Đã tắt màn tối."
            ScreenAction.HOME -> "Đã về màn chính."
            ScreenAction.ALL_APPS -> "Đã mở danh sách app."
            ScreenAction.LAUNCHER_SETTINGS -> "Đã mở cài đặt launcher."
            ScreenAction.GAUGES -> "Đã chuyển sang bảng đồng hồ."
            ScreenAction.MAPS -> "Đã chuyển sang Google Maps."
            ScreenAction.MUSIC -> "Đã chuyển sang YouTube Music."
            ScreenAction.SWITCH_NEXT -> ""
        })
    }

    /** Radio FM/AM của xe (bộ thu FYT). Đặt tần số có thể mất vài giây: chờ tối đa 2,5 s rồi báo "đang chuyển". */
    private fun fm(cmd: CarCommand): ToolResult {
        val c = cmd as CarCommand.FmRadio
        com.fytcan.dooralert.launcher.RadioPlayer.stop(ctx)
        val radio = com.fytcan.dooralert.bridge.FytRadioControl
        return when (c.action) {
            com.fytcan.core.assistant.FmAction.OFF -> { radio.off(ctx); ToolResult("Đã tắt radio của xe.") }
            com.fytcan.core.assistant.FmAction.NEXT -> { airScope.launch { if (com.fytcan.dooralert.launcher.FmTuner.ensureOn(ctx)) radio.next(ctx) }; ToolResult("Đã chuyển kênh FM tiếp theo.") }
            com.fytcan.core.assistant.FmAction.PREVIOUS -> { airScope.launch { if (com.fytcan.dooralert.launcher.FmTuner.ensureOn(ctx)) radio.prev(ctx) }; ToolResult("Đã chuyển về kênh FM trước.") }
            com.fytcan.core.assistant.FmAction.ON -> { radio.on(ctx); ToolResult("Đã bật radio FM của xe.") }
            com.fytcan.core.assistant.FmAction.TUNE -> {
                val f = c.freq ?: return ToolResult("Chưa nghe rõ tần số.", true)
                val job = airScope.async { com.fytcan.dooralert.launcher.FmTuner.tune(ctx, f) }
                val r = kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeoutOrNull(2_500) { job.await() } }
                    ?: return ToolResult("Đang chuyển radio sang ${com.fytcan.core.FytMedia.freqText(f).second}.")
                ToolResult(r.message, !r.ok)
            }
        }
    }

    private fun radio(name: String): ToolResult {
        val st = com.fytcan.core.assistant.Radio.match(name)
            ?: return ToolResult("Chưa có kênh \"$name\". Các kênh có: ${com.fytcan.core.assistant.Radio.names()}.", true)
        com.fytcan.dooralert.launcher.RadioPlayer.play(ctx, st)
        return ToolResult("Đang mở ${st.name}.")
    }

    /** Tin VnExpress (gọi trên luồng nền: có mạng). */
    fun news(topicSpoken: String?): ToolResult = runCatching {
        val t = com.fytcan.core.assistant.News.topic(topicSpoken)
        val c = java.net.URL(com.fytcan.core.assistant.News.url(t)).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 8_000; c.readTimeout = 8_000
        c.setRequestProperty("User-Agent", "DoorAlert/1.0")
        val xml = c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val label = if (t == "tin-moi-nhat") "mới nhất" else (topicSpoken ?: t)
        ToolResult(com.fytcan.core.assistant.News.forAssistant(label, com.fytcan.core.assistant.News.parse(xml)))
    }.getOrElse {
        Log.w(TAG, "Lấy tin lỗi", it)
        ToolResult("Không lấy được tin lúc này (mạng?).", true)
    }

    private fun playSong(q: String): ToolResult {
        // 0) YouTube Music đang chạy: gửi "phát theo tìm kiếm" thẳng vào phiên phát nhạc của nó (như Android Auto),
        //    không mở app lên, nên app trong khung giữa (bản hệ thống) không bị kéo ra toàn màn hình.
        com.fytcan.dooralert.launcher.NowPlaying.controllerOf(ctx, YT_MUSIC)?.let { c ->
            val actions = c.playbackState?.actions ?: 0L
            val canSearch = actions and android.media.session.PlaybackState.ACTION_PLAY_FROM_SEARCH != 0L
            if (canSearch) {
                val extras = android.os.Bundle().apply {
                    putString(SearchManager.QUERY, q)
                    putString(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                }
                val ok = runCatching { c.transportControls.playFromSearch(q, extras) }
                    .onFailure { android.util.Log.w("Assistant", "playFromSearch lỗi", it) }.isSuccess
                if (ok) return ToolResult("Đã phát \"$q\" trên YouTube Music.")
            }
        }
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
        Music.control(ctx, a.name.lowercase())
        return ToolResult(when (a) {
            MediaAction.PLAY -> "Đã phát tiếp."
            MediaAction.PAUSE -> "Đã dừng nhạc."
            MediaAction.NEXT -> "Đã chuyển bài tiếp."
            MediaAction.PREVIOUS -> "Đã quay lại bài trước."
        })
    }

    /**
     * Bản hệ thống, khung giữa dùng app thật: đưa Google Maps vào khung giữa trước (như lệnh "chuyển sang bản đồ"),
     * rồi mới gửi intent, để Maps chạy trong khung thay vì phủ toàn màn hình. PinnedPip tự đưa lại vào khung nếu lọt ra.
     */
    private fun inPanel(intent: Intent): Boolean {
        if (!Switcher.panelMode(ctx) || !installed(MAPS)) return false
        Switcher.go(ctx, SwitchTarget.MAPS)
        airScope.launch { delay(1_500); kotlinx.coroutines.withContext(Dispatchers.Main) { start(intent) } }
        return true
    }

    private fun navigate(dest: String, spoken: String): ToolResult {
        val nav = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(dest))).setPackage(MAPS)
        if (inPanel(nav)) return ToolResult("Đã bắt đầu chỉ đường đến $spoken trên Google Maps (khung giữa).")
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

    /**
     * Nhạc USB: mở trình nhạc FYT (tự chuyển nguồn, thường phát tiếp bài cũ), chưa phát thì bấm phát,
     * rồi về màn chính để khung nhạc USB hiện bài. Chỉ intent, không gửi lệnh com.syu.ms.
     */
    private fun usbMusic(): ToolResult {
        if (!installed("com.syu.music")) return ToolResult("Màn này không có trình nhạc USB.", true)
        com.fytcan.dooralert.launcher.RadioPlayer.stop(ctx)
        val src = com.fytcan.dooralert.launcher.FytSources
        src.start(ctx)
        if (!src.openUsb(ctx)) return ToolResult("Không mở được trình nhạc USB.", true)
        airScope.launch {
            // Chờ app nhạc chuyển nguồn; vẫn chưa phát thì bấm phát một lần.
            kotlinx.coroutines.withTimeoutOrNull(4_000) { src.source.first { it == com.fytcan.core.FytMedia.SRC_PLAYER } }
            kotlinx.coroutines.delay(1_500)
            // Chỉ bấm khi app báo rõ là đang dừng (không báo gì thì app thường tự phát tiếp; bấm sẽ thành tạm dừng).
            if (src.usbPlaying.value == false) src.usbKey(ctx, "toggle")
            kotlinx.coroutines.delay(800)
            Nav.showHome(ctx)
        }
        return ToolResult("Đang mở nhạc USB.")
    }

    private fun openApp(name: String): ToolResult {
        // App riêng của màn FYT (camera 360, camera hành trình, áp suất lốp, EQ, radio FM, nhạc Bluetooth).
        com.fytcan.core.assistant.FytApps.match(name)?.let { a ->
            if (a.id == com.fytcan.core.assistant.FytApps.USB_MUSIC) return usbMusic()
            for (pkg in a.packages) if (installed(pkg) &&
                com.fytcan.dooralert.launcher.FytSources.open(ctx, pkg, a.activity.takeIf { pkg == a.packages.first() })
            ) return ToolResult("Đã mở ${a.labelVi}.")
            if (a.packages.none { installed(it) }) return ToolResult("Màn này không có ${a.labelVi}.", true)
        }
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
