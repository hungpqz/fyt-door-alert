package com.fytcan.dooralert.msg

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.session.MediaController
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.fytcan.core.MessageSpeech
import com.fytcan.core.ReadMode
import com.fytcan.core.ReadQueue
import com.fytcan.core.link.LinkMessage
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.alert.DoorAlertService
import com.fytcan.dooralert.alert.DoorVoice
import com.fytcan.dooralert.assistant.Assistant
import com.fytcan.dooralert.assistant.AsstState
import com.fytcan.dooralert.launcher.NowPlaying
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Đọc tin nhắn bằng giọng tiếng Việt. Trước khi đọc: giành âm thanh độc quyền để app đang phát im hẳn
 * (tạm dừng), app nào vẫn phát thì bấm tạm dừng qua MediaSession; đọc xong trả lại cho phát tiếp.
 * Nhường cảnh báo cửa và Xiaozhi: chờ họ xong mới đọc, đang đọc mà họ cần thì ngừng rồi đọc lại sau.
 * Chỉ dùng trên luồng Main ([scope] là Main).
 */
class MsgReader(private val ctx: Context, private val scope: CoroutineScope) {
    private val am = ctx.getSystemService(AudioManager::class.java)
    private val prefs = MsgPrefs.get(ctx)
    private val queue = ReadQueue()
    private val card = MsgCard(ctx) { skip() }
    private var job: Job? = null
    private var ready = false
    private var tts: TextToSpeech? = null
    private var speaking: CompletableDeferred<End>? = null

    /** App đã bị bấm tạm dừng hộ: chỉ cho phát lại khi không còn cảnh báo cửa / Xiaozhi / cuộc gọi. */
    private val held = ArrayList<MediaController>()

    private enum class End { DONE, SKIPPED, INTERRUPTED }

    init {
        active = this
        tts = TextToSpeech(ctx.applicationContext) { st ->
            val t = tts
            if (st == TextToSpeech.SUCCESS && t != null) {
                val r = t.setLanguage(DoorVoice.VI)
                ready = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
            }
            if (!ready) Log.w(TAG, "Chưa có giọng đọc tiếng Việt")
        }.apply {
            setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) = Unit
                override fun onDone(id: String?) = finish(id)
                @Deprecated("API cũ") override fun onError(id: String?) = finish(id)
                override fun onError(id: String?, code: Int) = finish(id)
                private fun finish(id: String?) { scope.launch { if (id == utterance) speaking?.complete(End.DONE) } }
            })
        }
    }

    private var utterance = ""
    private var counter = 0

    fun onNote(n: LinkMessage.Note) {
        _last.value = n.app + (if (n.sender.isEmpty()) "" else " · " + n.sender)
        if (!queue.add(n, SystemClock.elapsedRealtime())) return
        if (job?.isActive != true) job = scope.launch { drain() }
    }

    /** Dừng câu đang đọc và bỏ các tin đang chờ. */
    fun skip() {
        queue.clear()
        speaking?.complete(End.SKIPPED)
        runCatching { tts?.stop() }
    }

    fun release() {
        if (active === this) active = null
        skip()
        job?.cancel()
        resumeHeld()
        card.hide()
        runCatching { tts?.shutdown() }
        tts = null
    }

    private suspend fun drain() {
        while (true) {
            waitQuiet()
            val first = queue.next(SystemClock.elapsedRealtime()) ?: return
            if (!ready) { delay(1_500) }   // bộ đọc có thể đang khởi động
            if (!ready) { Log.w(TAG, "Bỏ tin: không có giọng tiếng Việt"); continue }
            var again: LinkMessage.Note? = null
            var prev: LinkMessage.Note? = null
            withSilence {
                var n: LinkMessage.Note? = first
                while (n != null) {
                    // Xét lại từng tin: chế độ có thể vừa đổi, tin không có chữ đọc được thì bỏ.
                    val say = MessageSpeech.phrase(n, prefs.mode, prev)
                    if (say != null) {
                        when (speak(n, say)) {
                            End.DONE -> prev = n
                            End.INTERRUPTED -> { again = n; return@withSilence }
                            End.SKIPPED -> return@withSilence
                        }
                        delay(350)
                    }
                    n = queue.next(SystemClock.elapsedRealtime())
                }
            }
            // Bị cảnh báo cửa / Xiaozhi / cuộc gọi chen ngang: chờ yên rồi đọc lại tin đó một lần.
            again?.let { n ->
                waitQuiet()
                withSilence { MessageSpeech.phrase(n, prefs.mode)?.let { speak(n, it) } }
            }
            while (held.isNotEmpty() && busy()) delay(500)
            resumeHeld()
        }
    }

    /** Cảnh báo cửa đang kêu hoặc Xiaozhi đang nghe / nói. */
    private fun mustYield(): Boolean {
        val asst = Assistant.session(ctx).state.value
        return DoorAlertService.alerting.value || (asst != AsstState.Idle && asst !is AsstState.Error)
    }

    private fun busy() = mustYield() || am.mode != AudioManager.MODE_NORMAL

    private fun resumeHeld() {
        held.forEach { runCatching { it.transportControls.play() } }
        held.clear()
    }

    /** Chờ tới 2 phút cho cảnh báo cửa / Xiaozhi / cuộc gọi xong. */
    private suspend fun waitQuiet() {
        val end = SystemClock.elapsedRealtime() + 120_000
        while (busy() && SystemClock.elapsedRealtime() < end) delay(500)
    }

    /** Làm im mọi app khác trong lúc chạy [block], rồi trả âm thanh lại ([resumeHeld] cho app bị dừng hộ phát tiếp). */
    private suspend fun withSilence(block: suspend () -> Unit) {
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(attrs())
            .setOnAudioFocusChangeListener { c ->
                if (c == AudioManager.AUDIOFOCUS_LOSS) held.clear()   // người dùng vừa mở app nhạc khác: không phát lại app cũ
                if (c == AudioManager.AUDIOFOCUS_LOSS || c == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) interrupt()
            }.build()
        try {
            val r = am.requestAudioFocus(req)
            if (r != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) Log.w(TAG, "Không giành được âm thanh ($r)")
            delay(SETTLE_MS)
            // App không chịu nhường: bấm tạm dừng hộ, đọc xong bấm phát lại.
            val paused = NowPlaying.playing(ctx).filter { it.packageName != ctx.packageName }
            paused.forEach { runCatching { it.transportControls.pause() } }
            held += paused
            if (paused.isNotEmpty()) delay(250)
            block()
        } finally {
            card.hide()
            runCatching { am.abandonAudioFocusRequest(req) }
        }
    }

    private fun interrupt() {
        speaking?.complete(End.INTERRUPTED)
        runCatching { tts?.stop() }
    }

    private suspend fun speak(n: LinkMessage.Note, say: String): End {
        val t = tts ?: return End.SKIPPED
        if (mustYield()) return End.INTERRUPTED
        val done = CompletableDeferred<End>()
        speaking = done
        utterance = "msg${counter++}"
        t.setAudioAttributes(attrs())
        if (prefs.card) card.show(n, prefs.mode)
        if (t.speak(say, TextToSpeech.QUEUE_FLUSH, null, utterance) != TextToSpeech.SUCCESS) return End.SKIPPED
        val watch = scope.launch {
            // Xiaozhi ở chế độ "chỉ giảm nhỏ" không báo mất âm thanh hẳn nên phải tự theo dõi.
            while (!mustYield()) delay(100)
            interrupt()
        }
        // Có bộ TTS không báo đọc xong: hết giờ thì coi như xong để không giữ im app khác mãi.
        val end = withTimeoutOrNull(8_000L + say.length * 150L) { done.await() }
        watch.cancel()
        speaking = null
        if (end == null) runCatching { t.stop() }
        return end ?: End.DONE
    }

    /** Cùng luồng âm với tiếng báo cửa (người dùng đã chọn luồng nghe được trên FYT). */
    private fun attrs() = AudioAttributes.Builder().setUsage(Graph.settings(ctx).beepStream.usage)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()

    companion object {
        private const val TAG = "MsgReader"
        /** Từ lúc giành âm thanh tới lúc đọc: đủ để nhạc của app khác dừng hẳn. */
        private const val SETTLE_MS = 400L

        private var active: MsgReader? = null
        private val _last = MutableStateFlow<String?>(null)
        /** Tin gần nhất đã nhận (chỉ tên app và người gửi) cho màn Cài đặt. */
        val last: StateFlow<String?> = _last

        val isSpeaking: Boolean get() = active?.speaking != null
        fun skipCurrent() { active?.skip() }

        /** Đọc thử trên máy, không cần điện thoại. Trả false nếu dịch vụ chưa chạy. */
        fun test(): Boolean {
            val a = active ?: return false
            a.onNote(LinkMessage.Note("test${System.nanoTime()}", "Zalo", "test", "Lan", "", "Tối nay mấy giờ anh về", System.currentTimeMillis()))
            return true
        }
    }
}
