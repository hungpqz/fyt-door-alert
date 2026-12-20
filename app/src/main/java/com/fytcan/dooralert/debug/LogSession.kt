package com.fytcan.dooralert.debug

import android.content.Context
import android.util.Log
import com.fytcan.core.ActionChecklist
import com.fytcan.core.AirProbe
import com.fytcan.core.ActionStep
import com.fytcan.core.CanKey
import com.fytcan.core.Defaults
import com.fytcan.core.StepRecorder
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.bridge.ScanSets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Phiên ghi log theo checklist: bấm Bắt đầu → làm từng bước → Tiếp → … → Dừng.
 * Log CSV có mốc "BƯỚC n BẮT ĐẦU/KẾT THÚC", cột note giải mã (phím, cửa, điện áp…).
 * Khi dừng: lưu steps_<thời điểm>.json + .txt cạnh file CSV trong canlog/ (có trong Xuất zip).
 * Điều khiển được cả từ app lẫn từ bảng nổi (MonitorService). CHỈ ĐỌC: chỉ listen/stopListening.
 */
object LogSession {
    data class State(
        val active: Boolean = false,
        val steps: List<ActionStep> = ActionChecklist.default,
        val index: Int = -1,
        val startedMs: Long = 0,
        val stepStartMs: Long = 0,
        val csv: String? = null,
        val summary: List<StepRecorder.StepSummary> = emptyList(),
        val savedTo: String? = null,
        /** Phiên dò mã điều hòa (AirProbe): báo cáo phân tích sau khi xong. */
        val airProbe: Boolean = false,
        val airReport: String? = null,
    ) {
        val step: ActionStep? get() = steps.getOrNull(index)
        val finished: Boolean get() = !active && summary.isNotEmpty()
    }

    private const val TAG = "DoorAlert"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    private var app: Context? = null
    private var logger: CanLogger? = null
    private var recorder: StepRecorder? = null
    private var probe: AirProbe? = null
    private var job: Job? = null
    private var keys: List<CanKey> = emptyList()

    /** Bắt đầu bài dò mã điều hòa: ghi log như checklist, đồng thời AirProbe tự phân tích. */
    fun startAirProbe(ctx: Context) = synchronized(lock) {
        if (_state.value.active) return
        val p = AirProbe()
        start(ctx, AirProbe.asChecklist(p.steps))
        probe = p
        p.start()
        _state.value = _state.value.copy(airProbe = true)
    }

    /** Ghi chú cho bước của bài dò AC (vd số độ đang hiện). */
    fun noteAir(step: Int, text: String) = synchronized(lock) { probe?.note(step, text) }

    /** Số kênh đã đổi trong bước hiện tại của bài dò AC (để người dùng thấy app có nhận). */
    fun airChanged(): Int = synchronized(lock) { probe?.let { it.changedCount(it.current) } ?: 0 }

    fun start(ctx: Context, steps: List<ActionStep> = ActionChecklist.default) = synchronized(lock) {
        if (_state.value.active) return
        probe = null
        val c = ctx.applicationContext
        app = c
        val source = Graph.source(c)
        val board = Graph.board(c)
        val log = CanLogger(c) { ev -> board.noteFor(ev) }
        val rec = StepRecorder(steps)
        logger = log; recorder = rec
        // Mã hồ sơ + khung Raise trước, rồi dải quét rộng (đăng ký mất vài giây, nằm trong bước "ngồi yên").
        keys = (LiveBoard.keys(Graph.profiles(c).profile.value) + Defaults.RAISE_RAW).toList() + ScanSets.learn
        source.start()
        source.listen(keys)
        job = scope.launch {
            source.events.collect { ev ->
                synchronized(lock) {
                    logger?.log(ev)
                    recorder?.onEvent(ev)
                    probe?.onEvent(ev)
                }
            }
        }
        val now = System.currentTimeMillis()
        log.mark("BẮT ĐẦU GHI THEO CHECKLIST (${steps.size} bước)")
        rec.start(now)
        log.mark(stepMark(steps, 0, "BẮT ĐẦU"))
        _state.value = State(active = true, steps = steps, index = 0, startedMs = now, stepStartMs = now,
            csv = log.currentFile?.name)
    }

    /** Xong bước hiện tại, sang bước sau. Hết bước thì tự dừng. */
    fun next() = advance(skip = false)

    fun skip() = advance(skip = true)

    private fun advance(skip: Boolean) = synchronized(lock) {
        val s = _state.value
        val rec = recorder ?: return
        if (!s.active) return
        val now = System.currentTimeMillis()
        logger?.mark(stepMark(s.steps, s.index, if (skip) "BỎ QUA" else "KẾT THÚC"))
        if (skip) rec.skip(now) else rec.next(now)
        probe?.let { if (skip) it.skip() else it.next() }
        if (rec.finished) {
            finish(now)
        } else {
            logger?.mark(stepMark(s.steps, rec.current, "BẮT ĐẦU"))
            _state.value = s.copy(index = rec.current, stepStartMs = now)
        }
    }

    fun stop() = synchronized(lock) {
        if (!_state.value.active) return
        val now = System.currentTimeMillis()
        logger?.mark(stepMark(_state.value.steps, _state.value.index, "DỪNG"))
        recorder?.stop(now)
        probe?.stop()
        finish(now)
    }

    /** Xóa kết quả cũ để ghi lượt mới. */
    fun reset() = synchronized(lock) { if (!_state.value.active) { probe = null; _state.value = State() } }

    private fun finish(now: Long) {
        val c = app ?: return
        val log = logger
        val rec = recorder
        log?.mark("KẾT THÚC GHI")
        val csv = log?.currentFile
        log?.close()
        job?.cancel()
        Graph.source(c).stopListening(keys)
        logger = null; recorder = null; job = null
        val summary = rec?.summary().orEmpty()
        val saved = runCatching { save(c, csv, summary, _state.value.steps) }
            .onFailure { Log.e(TAG, "Không lưu được tóm tắt", it) }.getOrNull()
        val air = probe?.let { p ->
            val text = p.report()
            runCatching {
                val dir = csv?.parentFile ?: File(com.fytcan.dooralert.AppDirs.data(c), "canlog").apply { mkdirs() }
                val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                File(dir, "air_probe_$stamp.txt").writeText("File log: ${csv?.name ?: "(không có)"}\n\n$text")
            }.onFailure { Log.e(TAG, "Không lưu được kết quả dò AC", it) }
            text
        }
        probe = null
        _state.value = _state.value.copy(active = false, summary = summary, savedTo = saved, csv = csv?.name, airReport = air)
    }

    private fun stepMark(steps: List<ActionStep>, i: Int, what: String) =
        "BƯỚC ${i + 1}/${steps.size} $what: ${steps.getOrNull(i)?.title.orEmpty()}"

    private fun save(c: Context, csv: File?, summary: List<StepRecorder.StepSummary>, steps: List<ActionStep>): String {
        val labels = Graph.labels(c)
        val dir = csv?.parentFile ?: File(com.fytcan.dooralert.AppDirs.data(c), "canlog").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val arr = JSONArray()
        val txt = StringBuilder("Ghi log theo checklist $stamp\nFile log: ${csv?.name ?: "(không có)"}\n\n")
        for (s in summary) {
            fun keyList(k: List<CanKey>) = JSONArray(k.map { key -> labels[key]?.let { "$key ($it)" } ?: key.toString() })
            arr.put(JSONObject()
                .put("step", s.index + 1)
                .put("title", s.step.title)
                .put("startMs", s.startMs)
                .put("endMs", s.endMs ?: JSONObject.NULL)
                .put("skipped", s.skipped)
                .put("changed", keyList(s.changed))
                .put("noisy", keyList(s.noisy))
                .put("keyPresses", JSONArray(s.keyPresses.map { it.code })))
            txt.append("Bước ${s.index + 1}: ${s.step.title}")
            if (s.skipped) txt.append(" (BỎ QUA)")
            s.endMs?.let { txt.append("  ${(it - s.startMs) / 1000} s") }
            txt.append("\n  Mã đổi: ").append(if (s.changed.isEmpty()) "không có" else s.changed.joinToString(", ") { k ->
                labels[k]?.let { "$k ($it)" } ?: k.toString()
            })
            if (s.keyPresses.isNotEmpty()) txt.append("\n  Phím: ").append(s.keyPresses.joinToString(", ") { it.code.toString() })
            if (s.noisy.isNotEmpty()) txt.append("\n  (Nhiễu, cũng đổi khi ngồi yên: ${s.noisy.size} mã)")
            txt.append("\n\n")
        }
        val json = File(dir, "steps_$stamp.json")
        json.writeText(JSONObject().put("csv", csv?.name ?: JSONObject.NULL).put("steps", arr).toString(2))
        File(dir, "steps_$stamp.txt").writeText(txt.toString())
        return "canlog/${json.name}"
    }
}
