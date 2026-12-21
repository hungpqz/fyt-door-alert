package com.fytcan.dooralert.launcher

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.fytcan.core.assistant.RadioStation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Phát radio trực tuyến (VOV, VOH…) ngay trong DoorAlert. Có MediaSession nên khung Đang phát,
 * phím media trên vô lăng và lệnh "dừng nhạc" của Xiaozhi điều khiển được; app nhạc khác phát
 * thì radio tự dừng (mất audio focus).
 * Link: kênh có link chính thức thì dùng luôn, không thì tra Radio Browser (thư mục radio
 * cộng đồng, miễn phí) rồi nhớ lại để lần sau không phải tra.
 */
object RadioPlayer {
    private const val TAG = "DoorAlert"
    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var session: MediaSession? = null
    private var focus: AudioFocusRequest? = null
    private var current: RadioStation? = null
    @Volatile private var token = 0
    private var pausedByFocus = false

    /** Kênh gần nhất + trạng thái (PlaybackState.STATE_*) cho khung Radio. */
    data class Status(val station: RadioStation?, val state: Int)
    private val _status = MutableStateFlow(Status(null, PlaybackState.STATE_NONE))
    val status: StateFlow<Status> = _status

    fun play(ctx: Context, st: RadioStation) {
        val app = ctx.applicationContext
        stop(app)
        current = st
        val my = ++token
        session(app).apply {
            setMetadata(MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, st.name)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "Radio trực tuyến · ${st.city}")
                .build())
            isActive = true
        }
        state(PlaybackState.STATE_BUFFERING)
        attempt(app, st, 0, my)
    }

    /**
     * Thử link thứ [i] của nhà đài; hết link thì link đã nhớ / Radio Browser (i == urls.size).
     * Lỗi ở một link thì tự sang link sau, chỉ báo lỗi khi đã hết cách.
     */
    private fun attempt(app: Context, st: RadioStation, i: Int, my: Int) {
        if (my != token) return
        if (i < st.urls.size) { start(app, st.urls[i], my) { attempt(app, st, i + 1, my) }; return }
        if (i > st.urls.size) { fail(app, "Không phát được ${st.name}. Thử lại sau."); return }
        Thread({
            val url = runCatching { resolve(app, st) }.onFailure { Log.w(TAG, "Radio: không tra được link ${st.name}", it) }.getOrNull()
            main.post {
                if (my != token) return@post
                if (url == null) { fail(app, "Không tìm được luồng phát của ${st.name}."); return@post }
                start(app, url, my) {
                    prefs(app).edit().remove(st.id).apply()   // link đã nhớ chết: quên để lần sau tra lại
                    attempt(app, st, i + 1, my)
                }
            }
        }, "radio-resolve").start()
    }

    fun stop(ctx: Context) {
        token++
        release(ctx)
        if (current != null) state(PlaybackState.STATE_STOPPED)
        session?.isActive = false
    }

    private fun release(ctx: Context) {
        pausedByFocus = false
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        focus?.let { ctx.applicationContext.getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focus = null
    }

    val playingName: String? get() = current?.takeIf { player?.isPlaying == true }?.name

    private fun start(app: Context, url: String, my: Int, next: () -> Unit) {
        release(app)
        Log.i(TAG, "Radio: thử $url")
        val am = app.getSystemService(AudioManager::class.java)
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener({ change ->
                // App khác (YouTube Music…) phát: dừng radio. Xiaozhi nghe lệnh (mất tạm): tạm dừng, xong thì phát tiếp.
                // Chỉ đường đọc (được phép hạ âm): nhỏ lại.
                val p = player
                when (change) {
                    AudioManager.AUDIOFOCUS_LOSS -> stop(app)
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> if (p?.isPlaying == true) {
                        p.pause(); pausedByFocus = true; state(PlaybackState.STATE_PAUSED)
                    }
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> p?.setVolume(0.2f, 0.2f)
                    AudioManager.AUDIOFOCUS_GAIN -> {
                        p?.setVolume(1f, 1f)
                        if (pausedByFocus && p != null) { p.start(); state(PlaybackState.STATE_PLAYING) }
                        pausedByFocus = false
                    }
                }
            }, main).build()
        am.requestAudioFocus(req)
        focus = req
        val mp = MediaPlayer()
        player = mp
        runCatching {
            mp.setAudioAttributes(attrs)
            mp.setDataSource(url)
            mp.setOnPreparedListener { if (my == token) { it.start(); state(PlaybackState.STATE_PLAYING) } }
            mp.setOnErrorListener { _, what, extra ->
                Log.w(TAG, "Radio: lỗi $what/$extra ở $url")
                if (my == token) main.post(next)
                true
            }
            mp.prepareAsync()
        }.onFailure { Log.w(TAG, "Radio: không mở được $url", it); if (my == token) main.post(next) }
    }

    private fun fail(app: Context, msg: String) {
        Log.w(TAG, "Radio: $msg")
        Toast.makeText(app, msg, Toast.LENGTH_LONG).show()
        stop(app)
    }

    private fun state(s: Int) {
        _status.value = Status(current, s)
        session?.setPlaybackState(PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_STOP or PlaybackState.ACTION_PLAY_PAUSE)
            .setState(s, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f).build())
    }

    private fun session(app: Context): MediaSession = session ?: MediaSession(app, "DoorAlertRadio").also { s ->
        s.setCallback(object : MediaSession.Callback() {
            override fun onPlay() { current?.let { play(app, it) } }
            override fun onPause() = stop(app)
            override fun onStop() = stop(app)
        }, main)
        session = s
    }

    private fun prefs(app: Context) = app.getSharedPreferences("radio_urls", Context.MODE_PRIVATE)

    /** Link đã nhớ → tra Radio Browser (kênh Việt Nam, nhiều lượt nghe nhất, còn sống). */
    private fun resolve(app: Context, st: RadioStation): String? {
        prefs(app).getString(st.id, null)?.let { return it }
        val q = URLEncoder.encode(st.search, "UTF-8")
        val c = URL("https://all.api.radio-browser.info/json/stations/search?name=$q&countrycode=VN&hidebroken=true&order=clickcount&reverse=true&limit=5")
            .openConnection() as HttpURLConnection
        c.connectTimeout = 8_000; c.readTimeout = 8_000
        c.setRequestProperty("User-Agent", "DoorAlert/1.0")
        val body = c.inputStream.bufferedReader().use { it.readText() }
        val arr = JSONArray(body)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val u = o.optString("url_resolved").ifBlank { o.optString("url") }
            if (u.startsWith("http")) {
                Log.i(TAG, "Radio: ${st.name} → ${o.optString("name")} $u")
                prefs(app).edit().putString(st.id, u).apply()
                return u
            }
        }
        return null
    }
}
