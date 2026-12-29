package com.fytcan.core.assistant

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Lệnh mà AI (máy chủ Xiaozhi) yêu cầu app làm trên màn. Không lệnh nào ghi xuống CAN. */
sealed interface CarCommand {
    data class PlaySong(val query: String) : CarCommand
    data class Media(val action: MediaAction) : CarCommand
    data class Navigate(val destination: String) : CarCommand
    data class NavigateSaved(val place: SavedPlace) : CarCommand
    /** Đặt âm lượng: [value] là mức trên thanh âm lượng của màn (0..max), hoặc % nếu [percent]. */
    data class SetVolume(val value: Int, val percent: Boolean = false) : CarCommand
    /** Tăng/giảm [times] lần (dương = to lên); mỗi lần = số nấc đặt trong app (mặc định 2). */
    data class ChangeVolume(val times: Int) : CarCommand
    data class OpenYoutube(val query: String?) : CarCommand
    data class OpenApp(val name: String) : CarCommand
    data object CarStatus : CarCommand
    data class PlayPlaylist(val name: String) : CarCommand
    data object NowPlaying : CarCommand
    data class Mute(val on: Boolean) : CarCommand
    data class Nearby(val what: String) : CarCommand
    data class SavePlace(val place: SavedPlace, val address: String) : CarCommand
    data class Screen(val action: ScreenAction) : CarCommand
    /** Điều hòa: xe chưa hỗ trợ (app chỉ đọc CAN). Vẫn khai báo để AI trả lời đúng thay vì bịa. */
    data class Climate(val request: String) : CarCommand
    data class Network(val action: NetAction) : CarCommand
    /** Mở kênh radio trực tuyến (VOV, VOH…), [station] như người dùng nói. */
    data class PlayRadio(val station: String) : CarCommand
    /** Radio FM/AM của xe (bộ thu trong màn, không cần mạng). [freq] = mã FYT (MHz×100 / kHz) khi TUNE. */
    data class FmRadio(val action: FmAction, val freq: Int? = null) : CarCommand
    /** Tin mới VnExpress theo chủ đề (null = mới nhất) để AI tóm tắt và đọc. */
    data class News(val topic: String?) : CarCommand
}

/** Wi-Fi của đầu FYT (bắt mạng) và phát Wi-Fi (điểm phát sóng, chia sẻ 4G của SIM trong máy). */
enum class NetAction { WIFI_ON, WIFI_OFF, HOTSPOT_ON, HOTSPOT_OFF }

enum class FmAction { ON, OFF, NEXT, PREVIOUS, TUNE }

enum class MediaAction { PLAY, PAUSE, NEXT, PREVIOUS }

/** Lệnh màn hình launcher: màn tối, về màn chính, ngăn app, cài đặt launcher. */
/** GAUGES = bảng đồng hồ (tốc độ, vòng tua, xăng); MAPS / MUSIC = chuyển hẳn sang app; SWITCH_NEXT = màn kế tiếp trong vòng chuyển. */
enum class ScreenAction { NIGHT_ON, NIGHT_OFF, HOME, ALL_APPS, LAUNCHER_SETTINGS, GAUGES, MAPS, MUSIC, SWITCH_NEXT }

/**
 * Danh sách công cụ MCP mà app khai báo với máy chủ Xiaozhi (tên theo kiểu "self.*" của firmware gốc)
 * và cách đọc tham số AI gửi về thành [CarCommand].
 */
object CarTools {
    const val PLAY_SONG = "self.music.play_song"
    const val MEDIA = "self.music.control"
    const val NAVIGATE = "self.navigation.navigate_to"
    const val NAVIGATE_SAVED = "self.navigation.navigate_saved_place"
    const val SET_VOLUME = "self.audio_speaker.set_volume"
    const val CHANGE_VOLUME = "self.audio_speaker.change_volume"
    const val YOUTUBE = "self.youtube.open"
    const val OPEN_APP = "self.app.open"
    const val CAR_STATUS = "self.car.get_status"
    const val CLIMATE = "self.car.climate"
    const val PLAYLIST = "self.music.play_playlist"
    const val NOW_PLAYING = "self.music.now_playing"
    const val MUTE = "self.audio_speaker.mute"
    const val NEARBY = "self.navigation.find_nearby"
    const val SAVE_PLACE = "self.navigation.save_place"
    const val SCREEN = "self.screen.control"
    const val NETWORK = "self.network.control"
    const val RADIO = "self.radio.play"
    const val NEWS = "self.news.latest"
    const val FM = "self.radio.fm"

    fun list(config: AssistantConfig): JsonArray = buildJsonArray {
        add(tool(PLAY_SONG,
            "Play a song, artist, album or playlist on YouTube Music. Use when the user says e.g. " +
                "'mở bài ...', 'phát nhạc ...', 'nghe bài ...', 'bật nhạc của ca sĩ ...'.",
            props = mapOf("query" to str("Song title and/or artist, as spoken by the user")), required = listOf("query")))
        val quick = if (config.quick.isEmpty()) "" else " Quick buttons: " + config.quick.joinToString { "'$it'" } + "."
        add(tool(PLAYLIST,
            "Play a playlist or mix on YouTube Music ('mở playlist ...', 'bật nhạc Trịnh', 'nghe bài đã thích').$quick",
            props = mapOf("name" to str("Playlist / quick button name as spoken")), required = listOf("name")))
        add(tool(NOW_PLAYING, "Tell which song is playing now ('bài gì đây').", props = emptyMap()))
        add(tool(MEDIA,
            "Control the music that is playing: play, pause, next track, previous track " +
                "('dừng nhạc', 'bài tiếp', 'bài trước', 'phát tiếp').",
            props = mapOf("action" to enumStr("play | pause | next | previous", MediaAction.entries.map { it.name.lowercase() })),
            required = listOf("action")))
        add(tool(NAVIGATE,
            "Start Google Maps turn-by-turn navigation to an address or place name ('chỉ đường đến ...', 'đi đến ...'). " +
                "Do NOT use for home, work/company or school: use $NAVIGATE_SAVED instead.",
            props = mapOf("destination" to str("Address or place name, in Vietnamese as spoken")), required = listOf("destination")))
        val saved = SavedPlace.entries.filter { it.navTarget(config.places[it]) != null }
        add(tool(NAVIGATE_SAVED,
            "Navigate to a place saved in settings: home ('về nhà'), work ('công ty', 'cơ quan') or school ('trường'). " +
                "Home and work come from the Google Maps saved places. Available now: " + saved.joinToString { it.id } + ".",
            props = mapOf("place" to enumStr("home | work | school", SavedPlace.entries.map { it.id })), required = listOf("place")))
        add(tool(SET_VOLUME,
            "Set the car volume to an exact level on its volume bar 0-${config.volumeMax} ('âm lượng 20', 'để mức 15'). " +
                "Only if the user says percent ('50 phần trăm') set percent=true.",
            props = mapOf("volume" to intSchema("Level 0-${config.volumeMax}, or 0-100 when percent", 0, 100),
                "percent" to buildJsonObject { put("type", "boolean"); put("description", "true only when the user said percent") }),
            required = listOf("volume")))
        add(tool(CHANGE_VOLUME,
            "Turn the volume up or down a little ('to lên', 'nhỏ lại', 'tăng âm lượng'). Each time moves a small fixed step. " +
                "Use times=1 or -1 normally; 2 or -2 only for 'to lên nhiều' / 'nhỏ hẳn'. For a specific level use $SET_VOLUME.",
            props = mapOf("times" to intSchema("Number of steps: positive = louder, negative = quieter", -3, 3)), required = listOf("times")))
        add(tool(MUTE, "Mute or unmute music ('tắt tiếng', 'bật tiếng').",
            props = mapOf("mute" to enumStr("on = mute, off = unmute", listOf("on", "off"))), required = listOf("mute")))
        add(tool(NEARBY, "Show nearby places on Google Maps ('cây xăng gần đây', 'tìm chỗ đỗ xe', 'quán cà phê gần nhất').",
            props = mapOf("what" to str("Kind of place, Vietnamese, e.g. 'cây xăng'")), required = listOf("what")))
        add(tool(SAVE_PLACE, "Save the address of home/work/school ('lưu địa chỉ nhà là ...').",
            props = mapOf("place" to enumStr("home | work | school", SavedPlace.entries.map { it.id }), "address" to str("Address")),
            required = listOf("place", "address")))
        add(tool(SCREEN, "Car screen: night mode (black screen, big clock) on/off, home screen, all apps, launcher settings; " +
            "switch the screen to the gauges (speed, rpm, fuel: 'chuyển sang đồng hồ'), to Google Maps ('chuyển sang bản đồ'), " +
            "to YouTube Music ('chuyển sang nhạc'), or to the next screen in the cycle ('chuyển màn hình').",
            props = mapOf("action" to enumStr("action", ScreenAction.entries.map { it.name.lowercase() })), required = listOf("action")))
        add(tool(NETWORK,
            "Turn the head unit's Wi-Fi on/off ('bật wifi', 'tắt wifi') or its Wi-Fi hotspot that shares the car's 4G " +
                "('phát wifi', 'bật phát sóng', 'mở điểm phát sóng', 'tắt phát wifi'). Turning the hotspot on turns Wi-Fi off.",
            props = mapOf("action" to enumStr("action", NetAction.entries.map { it.name.lowercase() })), required = listOf("action")))
        add(tool(RADIO,
            "Play a live Vietnamese radio station online ('mở VOV1', 'nghe VOH giao thông'). " +
                "Stations: ${Radio.names()}. Stop: music control pause. Frequency only (95.6) or 'radio FM': use $FM.",
            props = mapOf("station" to str("Station name as spoken, e.g. 'VOV giao thông', 'VOH 99.9'")), required = listOf("station")))
        add(tool(FM,
            "The car's own FM/AM radio tuner (offline, no internet): 'mở radio 95.6', 'bật FM 99.9', 'chuyển tần số 91 MHz', " +
                "'bật radio FM', 'kênh FM tiếp theo', 'kênh trước', 'tắt radio'. Use this whenever a frequency is given.",
            props = mapOf(
                "action" to enumStr("on | off | next | previous | tune", FmAction.entries.map { it.name.lowercase() }),
                "frequency" to str("For tune: the frequency as spoken, e.g. '95.6' (MHz) or 'AM 610'"),
            ), required = listOf("action")))
        add(tool(NEWS,
            "Latest VnExpress news headlines + summaries ('đọc tin mới', 'tin thể thao'). " +
                "Then summarize 3-5 main stories briefly in your own words.",
            props = mapOf("topic" to str("Topic as spoken (thể thao, kinh doanh…); empty = latest"))))
        add(tool(YOUTUBE,
            "Open YouTube to watch videos, optionally searching for something ('mở YouTube', 'xem video ...').",
            props = mapOf("query" to str("What to search for; empty to just open YouTube"))))
        val customText = if (config.custom.isEmpty()) "" else
            " User-defined commands (phrase -> app): " + config.custom.joinToString("; ") { "'${it.phrase}' -> ${it.appLabel}" } + "."
        add(tool(OPEN_APP,
            "Open an app installed on the car screen by its name ('mở app ...', 'mở camera', 'mở radio'). " +
                "Also the head unit's own apps: 'camera 360', 'camera hành trình' (DVR), 'áp suất lốp' (TPMS), 'chỉnh âm thanh' (EQ), " +
                "'radio FM', 'nhạc Bluetooth', 'nhạc USB' (offline music on USB: plays it).$customText",
            props = mapOf("name" to str("App name or the user's phrase")), required = listOf("name")))
        add(tool(CAR_STATUS,
            "Read car status from the CAN box / OBD2 (read-only): open doors, battery voltage, speed, engine temperature.",
            props = emptyMap()))
        add(tool(CLIMATE,
            "Air conditioner / temperature requests, including implied ones like 'hôm nay nóng quá' or 'lạnh quá'. " +
                "Can change temperature (0.5 °C steps), fan level, AC, fresh/recirculated air, defrost, airflow, power, " +
                "but only controls the user has confirmed in the app; otherwise the result explains why.",
            props = mapOf("request" to str("What the user wants, e.g. 'giảm 2 độ', 'bật điều hòa'")), required = listOf("request")))
    }

    /** Đọc lệnh từ tools/call. Lỗi trả về câu tiếng Việt để AI đọc lại cho người dùng. */
    fun parse(name: String, args: JsonObject?): Result<CarCommand> {
        val a = args ?: JsonObject(emptyMap())
        fun s(k: String) = (a[k] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        fun n(k: String) = (a[k] as? JsonPrimitive)?.let { it.doubleOrNull ?: it.contentOrNull?.trim()?.removeSuffix("%")?.toDoubleOrNull() }
        fun need(k: String) = s(k) ?: throw IllegalArgumentException("Thiếu tham số $k")
        return runCatching {
            when (name) {
                PLAY_SONG -> CarCommand.PlaySong(need("query"))
                MEDIA -> CarCommand.Media(
                    MediaAction.entries.firstOrNull { it.name.equals(need("action"), true) }
                        ?: throw IllegalArgumentException("Không hiểu thao tác nhạc ${s("action")}"))
                NAVIGATE -> {
                    val d = need("destination")
                    // AI đôi khi gửi "nhà"/"công ty" vào đây: đổi sang địa điểm đã lưu.
                    val saved = SavedPlace.parse(d)?.takeIf { Vn.words(d).size <= 3 }
                    if (saved != null) CarCommand.NavigateSaved(saved) else CarCommand.Navigate(d)
                }
                NAVIGATE_SAVED -> CarCommand.NavigateSaved(
                    SavedPlace.parse(need("place")) ?: throw IllegalArgumentException("Không có địa điểm đã lưu tên ${s("place")}"))
                SET_VOLUME -> {
                    val v = n("volume") ?: throw IllegalArgumentException("Thiếu tham số volume")
                    val pct = (a["percent"] as? JsonPrimitive)?.contentOrNull?.lowercase() == "true" || s("volume")?.endsWith("%") == true
                    CarCommand.SetVolume(v.toInt().coerceIn(0, 100), pct)
                }
                CHANGE_VOLUME -> {
                    // Bản cũ của máy chủ có thể còn gửi "delta" theo %: chỉ lấy dấu.
                    val t = n("times")?.toInt() ?: n("delta")?.let { if (it < 0) -1 else 1 } ?: 1
                    CarCommand.ChangeVolume(t.coerceIn(-3, 3).let { if (it == 0) 1 else it })
                }
                YOUTUBE -> CarCommand.OpenYoutube(s("query"))
                OPEN_APP -> CarCommand.OpenApp(need("name"))
                CAR_STATUS -> CarCommand.CarStatus
                CLIMATE -> CarCommand.Climate(s("request") ?: "")
                PLAYLIST -> CarCommand.PlayPlaylist(need("name"))
                NOW_PLAYING -> CarCommand.NowPlaying
                MUTE -> CarCommand.Mute(s("mute")?.lowercase().let { it == null || it == "on" || it == "true" || it == "1" })
                NEARBY -> CarCommand.Nearby(need("what"))
                SAVE_PLACE -> CarCommand.SavePlace(
                    SavedPlace.parse(need("place")) ?: throw IllegalArgumentException("Không có địa điểm tên ${s("place")}"), need("address"))
                SCREEN -> CarCommand.Screen(
                    ScreenAction.entries.firstOrNull { it.name.equals(need("action"), true) }
                        ?: throw IllegalArgumentException("Không hiểu lệnh màn hình ${s("action")}"))
                RADIO -> {
                    val st = need("station")
                    // AI đưa tần số vào radio trực tuyến ("95.6", "FM 95.6 MHz"): chỉ có tần số, không tên đài → FM của xe.
                    val f = com.fytcan.core.FmTune.parse(st)
                    val onlyFreq = Vn.fold(st).replace(Regex("\\b(fm|am|mhz|khz|radio|kenh|tan so|dai|offline|cua xe)\\b"), "")
                        .none { it.isLetter() }
                    if (f != null && (onlyFreq || Radio.match(st) == null)) CarCommand.FmRadio(FmAction.TUNE, f) else CarCommand.PlayRadio(st)
                }
                FM -> {
                    val f = s("frequency")?.let { com.fytcan.core.FmTune.parse(it) }
                    val act = FmAction.entries.firstOrNull { it.name.equals(s("action"), true) }
                        ?: if (f != null) FmAction.TUNE else throw IllegalArgumentException("Không hiểu lệnh radio ${s("action")}")
                    if (act == FmAction.TUNE && f == null) throw IllegalArgumentException("Không hiểu tần số ${s("frequency")}")
                    CarCommand.FmRadio(if (act == FmAction.ON && f != null) FmAction.TUNE else act, f)
                }
                NEWS -> CarCommand.News(s("topic"))
                NETWORK -> CarCommand.Network(
                    NetAction.entries.firstOrNull { it.name.equals(need("action"), true) }
                        ?: throw IllegalArgumentException("Không hiểu lệnh mạng ${s("action")}"))
                else -> throw NoSuchElementException("Không có công cụ $name")
            }
        }
    }

    private fun tool(name: String, desc: String, props: Map<String, JsonElement>, required: List<String> = emptyList()) =
        buildJsonObject {
            put("name", name)
            put("description", desc)
            putJsonObject("inputSchema") {
                put("type", "object")
                putJsonObject("properties") { props.forEach { (k, v) -> put(k, v) } }
                if (required.isNotEmpty()) putJsonArray("required") { required.forEach { add(JsonPrimitive(it)) } }
            }
        }

    private fun str(desc: String) = buildJsonObject { put("type", "string"); put("description", desc) }
    private fun enumStr(desc: String, values: List<String>) = buildJsonObject {
        put("type", "string"); put("description", desc)
        putJsonArray("enum") { values.forEach { add(JsonPrimitive(it)) } }
    }
    private fun intSchema(desc: String, min: Int, max: Int) = buildJsonObject {
        put("type", "integer"); put("description", desc); put("minimum", min); put("maximum", max)
    }
}

/** Sau lệnh mở app/nhạc/bản đồ thì kết thúc hội thoại để không giành loa và màn với app vừa mở. */
fun CarCommand.endsConversation(): Boolean = when (this) {
    is CarCommand.PlaySong, is CarCommand.Navigate, is CarCommand.NavigateSaved,
    is CarCommand.OpenYoutube, is CarCommand.OpenApp, is CarCommand.PlayPlaylist, is CarCommand.Nearby,
    is CarCommand.PlayRadio -> true
    is CarCommand.FmRadio -> action != FmAction.OFF
    is CarCommand.Screen -> action == ScreenAction.NIGHT_ON
    is CarCommand.Media -> action == MediaAction.PLAY || action == MediaAction.NEXT || action == MediaAction.PREVIOUS
    else -> false
}
