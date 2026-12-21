package com.fytcan.dooralert.assistant

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.ToneGenerator
import android.util.Log
import com.fytcan.core.assistant.CarCommand
import com.fytcan.core.assistant.Chime
import com.fytcan.core.assistant.McpServer
import com.fytcan.core.assistant.ToolResult
import com.fytcan.core.assistant.Xiaozhi
import com.fytcan.core.assistant.XiaozhiOta
import com.fytcan.core.assistant.endsConversation
import com.fytcan.dooralert.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.util.concurrent.TimeUnit

/** Trạng thái trợ lý để vẽ màn hình/overlay. */
sealed interface AsstState {
    data object Idle : AsstState
    data object Connecting : AsstState
    /** Cần nhập [code] ở xiaozhi.me (Thêm thiết bị) để gắn máy vào tài khoản. */
    data class NeedActivation(val code: String, val message: String?) : AsstState
    data object Listening : AsstState
    data object Thinking : AsstState
    data object Speaking : AsstState
    data class Error(val message: String) : AsstState
}

data class ChatLine(val fromUser: Boolean, val text: String)

/**
 * Một phiên hội thoại với máy chủ Xiaozhi qua WebSocket:
 * bấm nút → (OTA/kích hoạt nếu cần) → hello → listen auto → gửi Opus mic → máy chủ nhận giọng (stt),
 * AI trả lời, có thể gọi công cụ (mcp tools/call) → giọng đọc (tts, Opus) → nghe tiếp hoặc kết thúc.
 * Mọi thay đổi trạng thái chạy trên [scope] (luồng Main).
 */
class XiaozhiSession(private val ctx: Context, private val scope: CoroutineScope) {
    private val prefs = AssistantPrefs.get(ctx)
    private val executor = CarToolExecutor(ctx)
    private val am = ctx.getSystemService(AudioManager::class.java)

    private val _state = MutableStateFlow<AsstState>(AsstState.Idle)
    val state: StateFlow<AsstState> = _state
    private val _lines = MutableStateFlow<List<ChatLine>>(emptyList())
    val lines: StateFlow<List<ChatLine>> = _lines
    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private var ws: WebSocket? = null
    private var sessionId: String? = null
    private var player: TtsPlayer? = null
    private var hello: CompletableDeferred<Xiaozhi.ServerMsg.Hello>? = null
    private var startJob: Job? = null
    private var silenceJob: Job? = null
    private var endAfterSpeech = false
    private var heardThisTurn = false
    private var focus: AudioFocusRequest? = null
    @Volatile private var closing = false

    private val mic = MicStreamer(
        onPacket = { pkt -> if (_state.value == AsstState.Listening) ws?.send(pkt.toByteString()) },
        onLevel = { _level.value = it },
        gain = { prefs.micGain.value },
        agc = { prefs.micAgc.value },
    )

    private val mcp = McpServer(
        config = { prefs.config() },
        execute = { cmd -> runTool(cmd) },
        name = "DoorAlert",
        version = BuildConfig.VERSION_NAME,
    )

    /** Nút nói: bắt đầu, nói chen khi trợ lý đang đọc, hoặc dừng. */
    fun toggle() {
        when (_state.value) {
            AsstState.Idle, is AsstState.Error -> start()
            is AsstState.NeedActivation, AsstState.Connecting -> stop()
            AsstState.Listening, AsstState.Thinking -> stop()
            AsstState.Speaking -> {
                // Nói chen: ngắt giọng đọc, nghe câu mới.
                send(Xiaozhi.abort(sessionId, "wake_word_detected"))
                player?.flush()
                endAfterSpeech = false
                beginListening()
            }
        }
    }

    fun start() {
        if (startJob?.isActive == true) return
        closing = false
        startJob = scope.launch {
            _state.value = AsstState.Connecting
            requestFocus()   // dừng / tắt tiếng app khác ngay khi bấm, trả lại khi xong (stop)
            val focusAt = System.currentTimeMillis()
            val cfg = ensureConfig() ?: return@launch
            if (!open(cfg)) {
                // Token có thể đã hết hạn: hỏi lại OTA một lần.
                prefs.wsUrl = null
                val again = ensureConfig() ?: return@launch
                if (!open(again)) { fail("Không kết nối được máy chủ Xiaozhi"); return@launch }
            }
            // Cho app khác kịp im hẳn, rồi phát âm báo sẵn sàng; phát xong mới mở micro.
            val wait = FOCUS_SETTLE_MS - (System.currentTimeMillis() - focusAt)
            if (wait > 0) delay(wait)
            playChime(Chime.ready())
            beginListening(beep = false)
        }
    }

    fun stop() {
        closing = true
        startJob?.cancel()
        silenceJob?.cancel()
        mic.stop()
        _level.value = 0f
        if (sessionId != null) send(Xiaozhi.abort(sessionId))
        ws?.close(1000, "bye")
        ws = null
        sessionId = null
        player?.release()
        player = null
        endAfterSpeech = false
        abandonFocus()
        _state.value = AsstState.Idle
    }

    fun clearError() { if (_state.value is AsstState.Error) _state.value = AsstState.Idle }

    // ---------- OTA + kích hoạt ----------

    private data class WsCfg(val url: String, val token: String?)

    private suspend fun ensureConfig(): WsCfg? {
        val cached = prefs.wsUrl
        if (cached != null && System.currentTimeMillis() - lastOta < OTA_REFRESH_MS) return WsCfg(cached, prefs.wsToken)
        val res = withContext(Dispatchers.IO) { runCatching { otaCheck() } }.getOrElse {
            Log.w(TAG, "OTA lỗi", it)
            // Mất mạng mà đã có cấu hình cũ: thử dùng luôn.
            if (cached != null) return WsCfg(cached, prefs.wsToken)
            fail("Không tới được máy chủ Xiaozhi: ${it.message}"); return null
        }
        res.ws?.let { prefs.wsUrl = it.url; prefs.wsToken = it.token }
        val act = res.activation
        if (act?.code != null) {
            if (!activate(act)) return null
            val again = withContext(Dispatchers.IO) { runCatching { otaCheck() } }.getOrNull()
            again?.ws?.let { prefs.wsUrl = it.url; prefs.wsToken = it.token }
        }
        lastOta = System.currentTimeMillis()
        val url = prefs.wsUrl ?: run {
            fail(if (res.hasMqtt) "Máy chủ chỉ cấp MQTT, app chỉ hỗ trợ WebSocket" else "Máy chủ không cấp địa chỉ WebSocket")
            return null
        }
        return WsCfg(url, prefs.wsToken)
    }

    private suspend fun activate(act: XiaozhiOta.Activation): Boolean {
        abandonFocus()   // chờ kích hoạt có thể lâu: trả âm thanh cho app khác
        _state.value = AsstState.NeedActivation(act.code!!, act.message)
        say("Mã kích hoạt ${act.code}. Vào xiaozhi.me, Thêm thiết bị, nhập mã này.", fromUser = false)
        beep(ToneGenerator.TONE_PROP_ACK)
        val deadline = System.currentTimeMillis() + ACTIVATION_WAIT_MS
        while (scope.isActive && System.currentTimeMillis() < deadline && _state.value is AsstState.NeedActivation) {
            val code = withContext(Dispatchers.IO) { runCatching { otaActivate() }.getOrDefault(-1) }
            if (code == 200) {
                say("Đã kích hoạt xong.", fromUser = false)
                _state.value = AsstState.Connecting
                requestFocus()
                return true
            }
            delay(5_000)
        }
        if (_state.value is AsstState.NeedActivation) fail("Hết giờ chờ kích hoạt. Bấm nói lại để lấy mã mới.")
        return false
    }

    private fun otaRequest(url: String, body: String): Request {
        val b = Request.Builder().url(url).post(body.toRequestBody(JSON))
        XiaozhiOta.headers(prefs.mac, prefs.clientId, BuildConfig.VERSION_NAME).forEach { (k, v) -> b.header(k, v) }
        return b.build()
    }

    private fun otaCheck(): XiaozhiOta.Result {
        val body = XiaozhiOta.requestBody(prefs.mac, prefs.clientId, BuildConfig.VERSION_NAME)
        http.newCall(otaRequest(prefs.otaUrl, body)).execute().use { r ->
            val text = r.body?.string().orEmpty()
            Log.i(TAG, "OTA ${r.code}: ${text.take(300)}")
            if (!r.isSuccessful) error("HTTP ${r.code}")
            return XiaozhiOta.parse(text)
        }
    }

    /** 200 = đã gắn vào tài khoản, 202 = đang chờ người dùng nhập mã. */
    private fun otaActivate(): Int =
        http.newCall(otaRequest(XiaozhiOta.activateUrl(prefs.otaUrl), "{}")).execute().use { it.code }

    // ---------- WebSocket ----------

    private suspend fun open(cfg: WsCfg): Boolean {
        val req = Request.Builder().url(cfg.url)
            .header("Protocol-Version", Xiaozhi.PROTOCOL_VERSION.toString())
            .header("Device-Id", prefs.mac)
            .header("Client-Id", prefs.clientId)
            .apply { XiaozhiOta.authorization(cfg.token)?.let { header("Authorization", it) } }
            .build()
        val h = CompletableDeferred<Xiaozhi.ServerMsg.Hello>()
        hello = h
        ws = http.newWebSocket(req, listener)
        val got = withTimeoutOrNull(10_000) { h.await() }
        if (got == null) { ws?.cancel(); ws = null; return false }
        sessionId = got.sessionId
        player?.release()
        player = TtsPlayer(got.sampleRate).also { p -> p.onDrained = { scope.launch { onSpeechDone() } } }
        return true
    }

    private val listener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            webSocket.send(Xiaozhi.hello())
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            if (webSocket !== ws) return
            player?.enqueue(bytes.toByteArray())
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            val m = Xiaozhi.parse(text) ?: return
            scope.launch { if (webSocket === ws) onServer(m) }
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            scope.launch { if (webSocket === ws) ended(null) }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            Log.w(TAG, "WebSocket lỗi ${response?.code}", t)
            scope.launch {
                hello?.let { if (!it.isCompleted) it.cancel() }
                if (webSocket === ws) ended(if (closing) null else "Mất kết nối máy chủ (${response?.code ?: t.message})")
            }
        }
    }

    private suspend fun onServer(m: Xiaozhi.ServerMsg) {
        when (m) {
            is Xiaozhi.ServerMsg.Hello -> if (m.transport == null || m.transport == "websocket") hello?.complete(m)
            is Xiaozhi.ServerMsg.Stt -> if (m.text.isNotBlank()) {
                heardThisTurn = true
                silenceJob?.cancel()
                say(m.text, fromUser = true)
                _state.value = AsstState.Thinking
            }
            Xiaozhi.ServerMsg.TtsStart -> {
                silenceJob?.cancel()
                mic.stop()   // không có khử vọng: tắt mic khi loa đang đọc
                _level.value = 0f
                _state.value = AsstState.Speaking
            }
            is Xiaozhi.ServerMsg.TtsSentence -> if (m.text.isNotBlank()) say(m.text, fromUser = false)
            Xiaozhi.ServerMsg.TtsStop -> player?.finish() ?: onSpeechDone()
            is Xiaozhi.ServerMsg.Mcp -> {
                val resp = mcp.handle(m.payload)
                if (resp != null) send(Xiaozhi.mcp(sessionId, resp))
            }
            is Xiaozhi.ServerMsg.Alert -> say(listOfNotNull(m.status, m.message).joinToString(": "), fromUser = false)
            is Xiaozhi.ServerMsg.Llm, is Xiaozhi.ServerMsg.System, is Xiaozhi.ServerMsg.Other -> Unit
        }
    }

    private suspend fun runTool(cmd: CarCommand): ToolResult {
        // Tin tức cần mạng: chạy trên luồng nền; các lệnh khác trên luồng chính như trước.
        val r = if (cmd is com.fytcan.core.assistant.CarCommand.News) withContext(Dispatchers.IO) { executor.news(cmd.topic) }
        else withContext(Dispatchers.Main) { executor.execute(cmd) }
        if (!r.isError && cmd.endsConversation()) endAfterSpeech = true
        return r
    }

    private fun beginListening(beep: Boolean = true) {
        if (ws == null) return
        heardThisTurn = false
        send(Xiaozhi.listenStart(sessionId, "auto"))
        _state.value = AsstState.Listening
        if (beep) beep(ToneGenerator.TONE_PROP_BEEP)
        if (!mic.isRunning && !mic.start()) { fail("Không mở được micro (đã cấp quyền Micro chưa?)"); return }
        silenceJob?.cancel()
        silenceJob = scope.launch {
            delay(SILENCE_MS)
            if (_state.value == AsstState.Listening && !heardThisTurn) stop()
        }
    }

    private fun onSpeechDone() {
        if (_state.value != AsstState.Speaking) return
        if (endAfterSpeech || !prefs.continueConversation) stop() else beginListening()
    }

    private fun ended(error: String?) {
        if (closing) return
        if (error != null) fail(error) else stop()
    }

    private fun fail(msg: String) {
        Log.w(TAG, msg)
        scope.launch { playChime(Chime.error()) }
        stop()
        _state.value = AsstState.Error(msg)
    }

    private fun send(text: String) { ws?.send(text) }

    private fun say(text: String, fromUser: Boolean) {
        _lines.value = (_lines.value + ChatLine(fromUser, text)).takeLast(40)
    }

    private fun beep(tone: Int) {
        runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 70).apply { startTone(tone, 120) } }
            .onSuccess { tg -> scope.launch { delay(300); tg.release() } }
    }

    /** Phát âm báo (PCM của [Chime]) trên luồng Nhạc như giọng đọc; trả về khi đã phát xong. */
    private suspend fun playChime(pcm: ShortArray) {
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(Chime.RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        }.getOrNull() ?: return
        try {
            track.write(pcm, 0, pcm.size)
            track.play()
            delay(Chime.durationMs(pcm) + 80)
        } finally {
            runCatching { track.stop() }
            track.release()
        }
    }

    private fun requestFocus() {
        // Giống Kiki: các app khác tạm dừng/tắt tiếng khi đang nghe và trả lời (hoặc chỉ nhỏ lại nếu người dùng chọn).
        // Mặc định: app khác TẠM DỪNG (độc quyền âm thanh) cho tới khi Xiaozhi xong; tùy chọn "chỉ giảm nhỏ".
        val gain = if (prefs.muteOthers) AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
        else AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
        val req = AudioFocusRequest.Builder(gain)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setOnAudioFocusChangeListener { }
            .build()
        runCatching { am.requestAudioFocus(req) }
        focus = req
    }

    private fun abandonFocus() {
        focus?.let { runCatching { am.abandonAudioFocusRequest(it) } }
        focus = null
    }

    fun release() {
        stop()
        http.dispatcher.executorService.shutdown()
    }

    companion object {
        private const val TAG = "Assistant"
        private val JSON = "application/json".toMediaType()
        private const val SILENCE_MS = 8_000L
        /** Từ lúc giành âm thanh tới lúc phát âm báo: đủ để nhạc của app khác dừng hẳn. */
        private const val FOCUS_SETTLE_MS = 350L
        private const val ACTIVATION_WAIT_MS = 5 * 60_000L
        private const val OTA_REFRESH_MS = 6 * 3600_000L
        @Volatile private var lastOta = 0L
    }
}
