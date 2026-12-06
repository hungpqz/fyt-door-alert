package com.fytcan.dooralert.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.util.Log
import com.fytcan.core.ElmParser
import com.fytcan.core.ObdPid
import com.fytcan.core.ObdPids
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Đọc thông số OBD2 qua bộ ELM327 Bluetooth (cổng nối tiếp SPP). Tách hẳn khỏi com.syu.ms.
 * Chỉ gửi lệnh AT cấu hình bộ ELM và yêu cầu mode 01 (đọc thông số). Không xóa lỗi, không ghi gì.
 * Mất kết nối thì tự thử lại (tăng dần tới 30 s) khi đang bật.
 */
object ObdManager {
    private const val TAG = "DoorAlert"

    sealed interface Conn {
        data object Off : Conn
        data class Connecting(val step: String) : Conn
        data class Connected(val elm: String, val protocol: String) : Conn
        data class Error(val message: String) : Conn
    }

    data class Reading(val value: Double, val timeMs: Long)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _conn = MutableStateFlow<Conn>(Conn.Off)
    val conn: StateFlow<Conn> = _conn
    private val _values = MutableStateFlow<Map<Int, Reading>>(emptyMap())
    val values: StateFlow<Map<Int, Reading>> = _values
    private val _supported = MutableStateFlow<Set<Int>>(emptySet())
    val supported: StateFlow<Set<Int>> = _supported
    /** Vài dòng trao đổi gần nhất với ELM (để chẩn đoán). */
    private val _log = MutableStateFlow<List<String>>(emptyList())
    val log: StateFlow<List<String>> = _log

    private var job: Job? = null
    private var link: ElmLink? = null
    /** Giữ bộ ELM cho một việc: vòng đọc thông số, hoặc bài dò góc lái (exclusive). */
    private val busLock = Mutex()

    /** Truy cập ELM trực tiếp cho bài dò góc lái (chỉ lệnh AT, nghe bus, đọc mode 22). */
    interface Io {
        fun cmd(c: String, timeoutMs: Long = 2_000, quiet: Boolean = false): String
        /** Nghe bus (ATMA) trong [ms] mili giây, trả các dòng nhận được. ELM ở chế độ im lặng (không ACK). */
        fun monitor(ms: Long): List<String>
    }

    /**
     * Tạm dừng vòng đọc, cho [block] dùng riêng bộ ELM, rồi đặt lại ELM về mặc định (ATD) và cấu hình
     * như lúc kết nối. Trả null nếu chưa kết nối.
     */
    suspend fun <T> exclusive(block: suspend (Io) -> T): T? {
        if (_conn.value !is Conn.Connected) return null
        return busLock.withLock {
            val l = link ?: return@withLock null
            val io = object : Io {
                override fun cmd(c: String, timeoutMs: Long, quiet: Boolean) = this@ObdManager.cmd(l, c, timeoutMs, quiet)
                override fun monitor(ms: Long): List<String> = monitorRaw(l, ms)
            }
            try {
                block(io)
            } finally {
                runCatching {
                    cmd(l, "ATD", 3_000)
                    for (c in INIT) cmd(l, c, 2_000)
                }
            }
        }
    }

    @Synchronized
    fun start(ctx: Context, address: String, ble: Boolean) {
        if (job?.isActive == true) return
        val app = ctx.applicationContext
        job = scope.launch {
            var backoff = 2_000L
            while (isActive) {
                runCatching { session(app, address, ble); backoff = 2_000L }
                    .onFailure {
                        Log.w(TAG, "OBD lỗi", it)
                        _conn.value = Conn.Error(it.message ?: it.javaClass.simpleName)
                    }
                closeSocket()
                if (!isActive) break
                delay(backoff)
                backoff = (backoff * 2).coerceAtMost(30_000)
            }
        }
    }

    @Synchronized
    fun stop() {
        job?.cancel(); job = null
        closeSocket()
        _conn.value = Conn.Off
    }

    private fun adapter(ctx: Context): BluetoothAdapter? = ctx.getSystemService(BluetoothManager::class.java)?.adapter

    @SuppressLint("MissingPermission")
    private suspend fun session(ctx: Context, address: String, ble: Boolean) {
        val ad = adapter(ctx) ?: error("Máy không có Bluetooth")
        check(ad.isEnabled) { "Bluetooth đang tắt" }
        _conn.value = Conn.Connecting("Đang nối Bluetooth…")
        val dev = ad.getRemoteDevice(address)
        runCatching { ad.cancelDiscovery() }
        val l: ElmLink = if (ble) BleLink.open(ctx, dev) else ClassicLink.open(dev)
        link = l

        _conn.value = Conn.Connecting("Khởi tạo ELM327…")
        val elm = cmd(l, "ATZ", 5_000).lines().firstOrNull { it.contains("ELM", true) }?.trim() ?: "ELM?"
        for (c in INIT) cmd(l, c, 2_000)

        _conn.value = Conn.Connecting("Đang dò giao thức xe (bật khóa ON)…")
        val sup = HashSet<Int>()
        var base = 0x00
        while (base <= 0x60) {
            val r = cmd(l, "01%02X".format(base), 10_000)
            val got = ElmParser.supported(r, base)
            if (got.isEmpty()) {
                if (base == 0x00) error("Xe không trả lời (${ElmParser.error(r) ?: r.trim()}). Bật khóa ON rồi thử lại.")
                break
            }
            sup += got
            if ((base + 0x20) !in got) break
            base += 0x20
        }
        _supported.value = sup
        val proto = cmd(l, "ATDP", 2_000).lines().firstOrNull { it.isNotBlank() && !it.contains('>') }?.trim() ?: "?"
        _conn.value = Conn.Connected(elm, proto)

        val pids = ObdPids.ALL.filter { it.pid in sup }
        val fast = pids.filter { it.pid in ObdPids.FAST }
        val slow = pids.filter { it.pid !in ObdPids.FAST }
        var slowIdx = 0
        while (scope.isActive && job?.isActive == true) {
            busLock.withLock {
                for (p in fast) read(l, p)
                if (slow.isNotEmpty()) { read(l, slow[slowIdx % slow.size]); slowIdx++ }
            }
            if (pids.isEmpty()) delay(500)
        }
    }

    private fun read(l: ElmLink, p: ObdPid) {
        val r = cmd(l, p.command, 3_000)
        val v = ElmParser.decode(r, p) ?: return
        _values.value = _values.value + (p.pid to Reading(v, System.currentTimeMillis()))
    }

    /** Gửi một lệnh, đọc tới dấu nhắc '>' hoặc hết giờ. */
    private fun cmd(l: ElmLink, c: String, timeoutMs: Long, quiet: Boolean = false): String {
        l.write(c + "\r")
        val sb = StringBuilder()
        val end = System.currentTimeMillis() + timeoutMs
        while (true) {
            val left = end - System.currentTimeMillis()
            if (left <= 0) break
            val ch = l.readByte(left)
            if (ch < 0 || ch == '>'.code) break
            sb.append(ch.toChar())
        }
        val resp = sb.toString()
        if (!quiet) _log.value = (_log.value + "$c → ${resp.replace('\r', ' ').trim()}").takeLast(30)
        return resp
    }

    /** ATMA trong [ms], rồi gửi một ký tự để dừng và đọc tới dấu nhắc. */
    private fun monitorRaw(l: ElmLink, ms: Long): List<String> {
        l.write("ATMA\r")
        val sb = StringBuilder()
        val end = System.currentTimeMillis() + ms
        while (true) {
            val left = end - System.currentTimeMillis()
            if (left <= 0) break
            val ch = l.readByte(left)
            if (ch < 0) continue
            if (ch == '>'.code) return sb.lines()      // ELM tự dừng (vd BUFFER FULL)
            sb.append(ch.toChar())
        }
        l.write("\r")
        val stopEnd = System.currentTimeMillis() + 1_500
        while (System.currentTimeMillis() < stopEnd) {
            val ch = l.readByte(stopEnd - System.currentTimeMillis())
            if (ch < 0 || ch == '>'.code) break
            sb.append(ch.toChar())
        }
        _log.value = (_log.value + "ATMA ${ms} ms → ${sb.count { it == '\r' }} dòng").takeLast(30)
        return sb.lines()
    }

    private fun StringBuilder.lines(): List<String> = toString().split('\r', '\n').map { it.trim() }.filter { it.isNotEmpty() }

    private val INIT = listOf("ATE0", "ATL0", "ATS0", "ATH0", "ATAT1", "ATSP0")

    private fun closeSocket() {
        runCatching { link?.close() }
        link = null
    }
}
