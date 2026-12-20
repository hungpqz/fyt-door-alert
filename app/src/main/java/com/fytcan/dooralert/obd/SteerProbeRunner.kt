package com.fytcan.dooralert.obd

import android.content.Context
import android.util.Log
import com.fytcan.core.CanKey
import com.fytcan.core.Defaults
import com.fytcan.core.ElmCan
import com.fytcan.core.RaiseFrame
import com.fytcan.core.SteerProbe
import com.fytcan.core.SteerProbe.Pos
import com.fytcan.dooralert.Graph
import com.fytcan.dooralert.bridge.ScanSets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Chạy bài dò góc lái (logic phân tích ở core/SteerProbe). CHỈ ĐỌC:
 *  - hộp Raise: chỉ listen/stopListening như mọi màn log;
 *  - ELM327: lệnh AT, nghe bus (ATMA, chế độ im lặng mặc định của ELM), đọc mode 22 (ReadDataByIdentifier).
 * Kết quả + dòng thô lưu canlog/steer_probe_*.txt (có trong Xuất zip).
 */
object SteerProbeRunner {
    data class State(
        val active: Boolean = false,
        val busy: Pos? = null,
        val progress: String = "",
        val done: Set<Pos> = emptySet(),
        val obdNote: String = "",
        val report: String? = null,
        val savedTo: String? = null,
    )

    private const val TAG = "DoorAlert"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    private var rec = SteerProbe.Recorder()
    private val boxLast = HashMap<String, Int>()
    private var boxJob: Job? = null
    private var keys: List<CanKey> = emptyList()
    private var app: Context? = null
    /** Mô-đun đã thử ping (tx → có trả lời không) và mã mode 22 trả lời được. */
    private val ecuPresent = HashMap<Int, Boolean>()
    private val aliveDids = HashMap<Int, MutableList<Int>>()
    private val raw = StringBuilder()
    private val notes = ArrayList<String>()

    fun start(ctx: Context) {
        if (_state.value.active) return
        val c = ctx.applicationContext
        app = c
        rec = SteerProbe.Recorder()
        synchronized(boxLast) { boxLast.clear() }
        ecuPresent.clear(); aliveDids.clear(); raw.clear(); notes.clear()
        val source = Graph.source(c)
        keys = listOf(Defaults.RAISE_RAW) + ScanSets.learn
        source.start()
        source.listen(keys)
        boxJob = scope.launch {
            source.events.collect { ev ->
                synchronized(boxLast) {
                    if (ev.key == Defaults.RAISE_RAW) {
                        for (f in RaiseFrame.parse(ev.ints)) {
                            if (!f.checksumOk || f.cmd == RaiseFrame.CMD_KEY || f.cmd == RaiseFrame.CMD_CLOCK) continue
                            f.data.forEachIndexed { i, b -> boxLast["R%02X[%d]".format(f.cmd, i)] = b }
                        }
                    } else {
                        ev.ints.take(4).forEachIndexed { i, v -> boxLast["${ev.module}:${ev.code}[$i]"] = v }
                    }
                }
            }
        }
        val obd = ObdManager.conn.value is ObdManager.Conn.Connected
        _state.value = State(active = true, obdNote = if (obd) "OBD đã kết nối: đo cả qua OBD." else
            "OBD CHƯA kết nối: chỉ đo được hộp Raise. Cắm bộ ELM, bật khóa ON, đợi app báo Đã kết nối ở màn OBD2.")
    }

    fun measure(pos: Pos) {
        val s = _state.value
        if (!s.active || s.busy != null) return
        _state.value = s.copy(busy = pos, progress = "Đang đo hộp Raise…")
        scope.launch {
            runCatching {
                // Hộp Raise: 5 lần chụp cách 200 ms (để biết kênh có đứng yên không).
                repeat(5) {
                    val snap = synchronized(boxLast) { HashMap(boxLast) }
                    snap.forEach { (ch, v) -> rec.addBox(pos, ch, v) }
                    delay(200)
                }
                val r = ObdManager.exclusive { io -> obdMeasure(io, pos) }
                if (r == null) note("${pos.vi}: OBD chưa kết nối, bỏ qua phần OBD.")
            }.onFailure {
                Log.w(TAG, "Dò góc lái lỗi", it)
                note("${pos.vi}: lỗi ${it.message ?: it.javaClass.simpleName}")
            }
            val st = _state.value
            _state.value = st.copy(busy = null, progress = "", done = st.done + pos)
        }
    }

    private fun progress(t: String) { _state.value = _state.value.copy(progress = t) }

    private fun note(t: String) = synchronized(notes) { notes += t }

    private fun obdMeasure(io: ObdManager.Io, pos: Pos) {
        raw.append("\n=== ${pos.vi} ===\n")
        val dp = io.cmd("ATDPN").trim()
        if (!dp.contains("6")) {
            note("${pos.vi}: giao thức OBD đang là '$dp', chuyển sang CAN 11 bit 500k (ATSP6) để đo.")
        }
        // (a) Nghe thụ động HS-CAN theo từng dải ID.
        for (c in listOf("ATE0", "ATL0", "ATSP6", "ATH1", "ATS1", "ATCAF0")) io.cmd(c)
        var frames = 0
        for (w in SteerProbe.SNIFF_WINDOWS) {
            progress("Nghe bus OBD: ID %03X–%03X…".format(w, w + 0xFF))
            io.cmd("ATCF %03X".format(w)); io.cmd("ATCM 700")
            val lines = io.monitor(700)
            for (l in lines) {
                val (id, data) = ElmCan.monitorLine(l) ?: continue
                rec.addFrame(pos, id, data); frames++
            }
            raw.append("-- ATMA %03X: ${lines.size} dòng\n".format(w))
            lines.take(400).forEach { raw.append(it).append('\n') }
        }
        // ID đã biết trên Ford cùng đời: nghe riêng từng ID cho chắc.
        for (id in SteerProbe.KNOWN_CAN_IDS) {
            io.cmd("ATCRA %03X".format(id))
            val lines = io.monitor(300)
            for (l in lines) { val (i, d) = ElmCan.monitorLine(l) ?: continue; rec.addFrame(pos, i, d); frames++ }
            raw.append("-- ATCRA %03X: ${lines.size} dòng\n".format(id))
            lines.take(20).forEach { raw.append(it).append('\n') }
        }
        note("${pos.vi}: nghe được $frames khung CAN qua OBD.")

        // (b) Mode 22 từ các mô-đun Ford.
        io.cmd("ATD", 3_000)
        for (c in listOf("ATE0", "ATL0", "ATS0", "ATH0", "ATSP6", "ATAT1")) io.cmd(c)
        for (ecu in SteerProbe.ECUS) {
            io.cmd("ATSH ${ecu.hex}"); io.cmd("ATCRA %03X".format(ecu.rx))
            if (ecu.tx !in ecuPresent) {
                progress("Hỏi ${ecu.name} (${ecu.hex})…")
                val present = SteerProbe.PING_DIDS.any { d ->
                    ElmCan.did(io.cmd("22%04X".format(d), 1_000, quiet = true), d) != ElmCan.DidResult.None
                }
                ecuPresent[ecu.tx] = present
                if (!present) { note("${ecu.name} (${ecu.hex}): không trả lời."); continue }
                val alive = ArrayList<Int>()
                val all = SteerProbe.SWEEP_DIDS
                all.forEachIndexed { i, d ->
                    if (i % 16 == 0) progress("Quét mã ${ecu.name}: ${i * 100 / all.size}% (lần đầu, ~1 phút)")
                    val r = ElmCan.did(io.cmd("22%04X".format(d), 1_000, quiet = true), d)
                    if (r is ElmCan.DidResult.Data) { alive += d; rec.addDid(pos, ecu, d, r.bytes) }
                }
                aliveDids[ecu.tx] = alive
                note("${ecu.name} (${ecu.hex}): ${alive.size} mã trả lời: " + alive.joinToString(" ") { "%04X".format(it) })
            } else if (ecuPresent[ecu.tx] != true) continue
            val alive = aliveDids[ecu.tx].orEmpty()
            repeat(3) { round ->
                progress("Đọc ${alive.size} mã của ${ecu.name} (lượt ${round + 1}/3)…")
                for (d in alive) {
                    val resp = io.cmd("22%04X".format(d), 1_000, quiet = true)
                    val r = ElmCan.did(resp, d)
                    if (r is ElmCan.DidResult.Data) rec.addDid(pos, ecu, d, r.bytes)
                    if (round == 0) raw.append("${ecu.hex} 22%04X → ${resp.replace('\r', ' ').trim()}\n".format(d))
                }
            }
        }
    }

    /** Phân tích, lưu file, tắt nghe hộp Raise. */
    fun finish() {
        val s = _state.value
        if (!s.active || s.busy != null) return
        val c = app ?: return
        boxJob?.cancel(); boxJob = null
        runCatching { Graph.source(c).stopListening(keys) }
        val text = rec.report(synchronized(notes) { notes.toList() })
        val saved = runCatching {
            val dir = File(com.fytcan.dooralert.AppDirs.data(c), "canlog").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val f = File(dir, "steer_probe_$stamp.txt")
            f.writeText("Dò góc lái $stamp\n\n$text\n\n===== DỮ LIỆU THÔ =====\n$raw")
            "canlog/${f.name}"
        }.onFailure { Log.e(TAG, "Không lưu được kết quả dò góc lái", it) }.getOrNull()
        _state.value = s.copy(active = false, report = text, savedTo = saved)
    }

    fun reset() { if (!_state.value.active) _state.value = State() }
}
