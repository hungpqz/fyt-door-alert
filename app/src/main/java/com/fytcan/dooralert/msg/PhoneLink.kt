package com.fytcan.dooralert.msg

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.util.Log
import com.fytcan.core.PairedPhone
import com.fytcan.core.link.LinkMessage
import com.fytcan.core.link.LinkSpec
import com.fytcan.core.link.SecureLink
import com.fytcan.core.link.WrongCodeException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Nối tới app "Zalo qua xe" trên điện thoại để nhận tin nhắn và cuộc gọi Zalo. Màn xe là máy khách.
 * Nhớ nhiều điện thoại (mỗi người trong nhà một máy, mỗi máy một mã): mỗi máy một luồng riêng, chạy cùng lúc,
 * máy nào có trong xe thì nối được máy đó (cả hai cùng đi thì nối cả hai).
 * Mỗi luồng thử Bluetooth gốc của Android trước (cùng chip với bộ OBD, không đụng Bluetooth gọi điện của FYT),
 * không được thì tìm điện thoại trong mạng Wi-Fi. Mất kết nối thì tự nối lại (chờ 3 → 30 giây).
 */
@SuppressLint("MissingPermission")
object PhoneLink {
    private const val TAG = "PhoneLink"
    private val UUID_MSG: UUID = UUID.fromString(LinkSpec.BT_UUID)

    sealed interface Status {
        data object Off : Status
        data object NeedCode : Status
        data class Waiting(val detail: String) : Status
        data class Connected(val via: String) : Status
        data object WrongCode : Status
    }

    /** Trạng thái chung (đã nối máy nào chưa) cho thẻ trạng thái. */
    private val _status = MutableStateFlow<Status>(Status.Off)
    val status: StateFlow<Status> = _status

    /** Trạng thái từng máy, theo PairedPhone.id. */
    private val _each = MutableStateFlow<Map<String, Status>>(emptyMap())
    val each: StateFlow<Map<String, Status>> = _each

    /** Tăng mỗi lần bật/tắt: luồng của lần trước tự thoát. */
    @Volatile private var epoch = 0
    private val open = HashMap<String, Closeable>()
    private var names: Map<String, String> = emptyMap()

    /** Địa chỉ Wi-Fi đang nối với một máy: luồng của máy khác bỏ qua, khỏi bắt tay sai mã. */
    private val busy: MutableSet<InetAddress> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    @Synchronized
    fun start(ctx: Context, link: MsgPrefs.Link, onNote: (LinkMessage.Note) -> Unit) {
        stop()
        if (link.phones.isEmpty()) { _status.value = Status.NeedCode; return }
        val my = ++epoch
        val app = ctx.applicationContext
        names = link.phones.associate { it.id to it.name }
        _each.value = link.phones.associate { it.id to Status.Waiting("đang tìm điện thoại") }
        _status.value = Status.Waiting("đang tìm điện thoại")
        val many = link.phones.size > 1
        for (p in link.phones) thread(name = "phone-link-${p.id.takeLast(4)}") {
            run(my, app, p, LinkSpec.deriveKey(p.code), link.wifi, many, onNote)
        }
    }

    /** Cuộc gọi Zalo đang có trên điện thoại (app "Zalo qua xe" báo); null = không có. CallCard hiện theo. */
    private val _call = MutableStateFlow<LinkMessage.Call?>(null)
    val call: StateFlow<LinkMessage.Call?> = _call
    private val calls = LinkedHashMap<String, LinkMessage.Call>()
    private val live = HashMap<String, SecureLink>()
    @Volatile private var callPhone: String? = null

    /** Máy nào có cuộc gọi thì thẻ hiện cuộc gọi đó; hai máy cùng gọi thì ưu tiên máy đang nói / đổ chuông trước. */
    @Synchronized
    private fun setCall(id: String, c: LinkMessage.Call?) {
        if (c == null) calls.remove(id) else calls[id] = c
        val pick = calls.entries.firstOrNull { it.key == callPhone } ?: calls.entries.firstOrNull()
        callPhone = pick?.key
        _call.value = pick?.value
    }

    /** Nút trên màn xe: gửi về đúng điện thoại đang có cuộc gọi (Nghe / Từ chối / Gác máy). Luồng riêng. */
    fun sendAction(action: String) {
        val l = synchronized(this) { callPhone?.let { live[it] } } ?: return
        Thread {
            runCatching { synchronized(l) { l.send(LinkMessage.CallAction(action)) } }
                .onFailure { Log.w(TAG, "Gửi lệnh cuộc gọi lỗi: ${it.message}") }
        }.start()
    }

    @Synchronized
    fun stop() {
        epoch++
        open.values.forEach { runCatching { it.close() } }
        open.clear()
        busy.clear()
        live.clear(); calls.clear(); callPhone = null; _call.value = null
        _each.value = emptyMap()
        _status.value = Status.Off
    }

    private fun run(
        my: Int, ctx: Context, phone: PairedPhone, key: ByteArray, useWifi: Boolean, many: Boolean, onNote: (LinkMessage.Note) -> Unit,
    ) {
        val timer = Executors.newSingleThreadScheduledExecutor()
        try {
            var wait = 3_000L
            while (my == epoch) {
                val why = ArrayList<String>()
                var wrong = false
                var worked = false
                val ways = buildList<Pair<String, () -> Boolean>> {
                    phone.btAddress?.let { a -> add("Bluetooth" to { bluetooth(my, ctx, phone.id, key, a, timer, onNote) }) }
                    if (useWifi) add("Wi-Fi" to { wifi(my, ctx, phone.id, key, many, timer, onNote) })
                }
                for ((name, way) in ways) {
                    if (my != epoch) return
                    try {
                        if (way()) { worked = true; break }
                        why += "$name: không thấy điện thoại"
                    } catch (e: WrongCodeException) {
                        wrong = true
                    } catch (e: Exception) {
                        Log.i(TAG, "$name: ${e.message}")
                        why += "$name: ${e.message ?: e.javaClass.simpleName}"
                    }
                }
                set(my, phone.id, when {
                    wrong -> Status.WrongCode
                    worked -> Status.Waiting("vừa mất kết nối, đang nối lại")
                    ways.isEmpty() -> Status.Waiting("chưa chọn Bluetooth và đang tắt Wi-Fi")
                    else -> Status.Waiting(why.joinToString("; "))
                })
                wait = if (worked) 3_000L else (wait * 2).coerceAtMost(30_000)
                pause(my, if (wrong) 30_000 else wait)
            }
        } finally {
            timer.shutdownNow()
        }
    }

    // ---------- Bluetooth ----------

    private fun bluetooth(
        my: Int, ctx: Context, id: String, key: ByteArray, address: String, timer: ScheduledExecutorService, onNote: (LinkMessage.Note) -> Unit,
    ): Boolean {
        val ad = ctx.getSystemService(BluetoothManager::class.java)?.adapter ?: error("máy không có Bluetooth")
        check(ad.isEnabled) { "đang tắt" }
        val s = ad.getRemoteDevice(address).createInsecureRfcommSocketToServiceRecord(UUID_MSG)
        if (!hold(my, id, s)) return false
        try {
            s.connect()
            session(my, id, key, s.inputStream, s.outputStream, s, "Bluetooth", timer, onNote)
        } finally {
            runCatching { s.close() }
        }
        return true
    }

    // ---------- Wi-Fi ----------

    private class Found(val address: InetAddress, val network: Network?)

    private fun wifi(
        my: Int, ctx: Context, id: String, key: ByteArray, many: Boolean, timer: ScheduledExecutorService, onNote: (LinkMessage.Note) -> Unit,
    ): Boolean {
        var wrong: WrongCodeException? = null
        for (f in discover(ctx)) {
            if (f.address in busy) continue   // máy khác trong nhà đang nối ở địa chỉ này
            val s = Socket()
            if (!hold(my, id, s)) return false
            var mine = false
            try {
                f.network?.bindSocket(s)
                s.connect(InetSocketAddress(f.address, LinkSpec.TCP_PORT), 4_000)
                s.tcpNoDelay = true
                mine = busy.add(f.address)
                session(my, id, key, s.getInputStream(), s.getOutputStream(), s, "Wi-Fi", timer, onNote)
                return true
            } catch (e: WrongCodeException) {
                wrong = e   // có thể là điện thoại của người khác trong cùng mạng: thử máy tiếp theo
            } catch (e: java.io.IOException) {
                Log.i(TAG, "Wi-Fi ${f.address}: ${e.message}")
            } finally {
                if (mine) busy.remove(f.address)
                runCatching { s.close() }
            }
        }
        // Nhớ nhiều máy thì gặp máy khác mã trong mạng là chuyện thường (máy của người kia), không phải sai mã.
        if (!many) wrong?.let { throw it }
        return false
    }

    /** Hỏi "điện thoại ở đâu" trên mọi mạng Wi-Fi của máy (kể cả khi chính màn xe phát Wi-Fi). */
    private fun discover(ctx: Context): List<Found> {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val found = LinkedHashMap<InetAddress, Found>()
        val covered = HashSet<String>()
        @Suppress("DEPRECATION")
        for (n in cm.allNetworks) {
            if (cm.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true) continue
            val lp = cm.getLinkProperties(n) ?: continue
            lp.interfaceName?.let { covered += it }
            val targets = broadcasts(lp.interfaceName) + lp.routes.mapNotNull { it.gateway }.filter { it is Inet4Address && !it.isAnyLocalAddress }
            ask(n, targets).forEach { found.putIfAbsent(it, Found(it, n)) }
        }
        // Mạng do chính màn xe phát ra không nằm trong allNetworks: hỏi thẳng trên các giao diện còn lại.
        val own = interfaces().filter { it.name !in covered && it.name.contains(Regex("wlan|ap|softap")) }.flatMap { broadcasts(it.name) }
        ask(null, own).forEach { found.putIfAbsent(it, Found(it, null)) }
        return found.values.toList()
    }

    private fun interfaces(): List<NetworkInterface> =
        runCatching { NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback } }.getOrDefault(emptyList())

    private fun broadcasts(name: String?): List<InetAddress> =
        interfaces().filter { it.name == name }.flatMap { it.interfaceAddresses }.mapNotNull { it.broadcast }

    private fun ask(net: Network?, targets: List<InetAddress>): Set<InetAddress> {
        if (targets.isEmpty()) return emptySet()
        val out = LinkedHashSet<InetAddress>()
        runCatching {
            DatagramSocket().use { s ->
                s.broadcast = true
                net?.bindSocket(s)
                val b = LinkSpec.UDP_ASK.toByteArray()
                for (t in targets.distinct()) runCatching { s.send(DatagramPacket(b, b.size, t, LinkSpec.UDP_PORT)) }
                val end = SystemClock.elapsedRealtime() + 1_200
                val buf = ByteArray(64)
                while (true) {
                    val left = end - SystemClock.elapsedRealtime()
                    if (left <= 0) break
                    s.soTimeout = left.toInt()
                    val p = DatagramPacket(buf, buf.size)
                    s.receive(p)   // hết giờ thì ném SocketTimeoutException, runCatching bên ngoài bắt
                    if (String(p.data, 0, p.length) == LinkSpec.UDP_HERE) out += p.address
                }
            }
        }
        return out
    }

    // ---------- Phiên đã nối ----------

    private fun session(
        my: Int, id: String, key: ByteArray, i: InputStream, o: OutputStream, sock: Closeable, via: String,
        timer: ScheduledExecutorService, onNote: (LinkMessage.Note) -> Unit,
    ) {
        val late = timer.schedule({ runCatching { sock.close() } }, LinkSpec.HANDSHAKE_MS, TimeUnit.MILLISECONDS)
        val link = try { SecureLink.client(i, o, key, sock) } finally { late.cancel(false) }
        Log.i(TAG, "Đã nối với điện thoại qua $via")
        synchronized(this) { if (my == epoch) live[id] = link }
        set(my, id, Status.Connected(via))
        var lastRx = SystemClock.elapsedRealtime()
        val rx = Any()
        // Bluetooth không có thời gian chờ khi đọc: im quá lâu thì tự đóng để nối lại.
        val dog = timer.scheduleWithFixedDelay({
            val quiet = SystemClock.elapsedRealtime() - synchronized(rx) { lastRx }
            if (quiet > LinkSpec.DEAD_MS) runCatching { sock.close() }
        }, 10, 10, TimeUnit.SECONDS)
        try {
            while (my == epoch) {
                val m = link.receive()
                synchronized(rx) { lastRx = SystemClock.elapsedRealtime() }
                when (m) {
                    is LinkMessage.Note -> if (my == epoch) onNote(m)
                    is LinkMessage.Call -> if (my == epoch) setCall(id, m.takeIf { it.state != LinkMessage.CALL_NONE })
                    LinkMessage.Ping -> synchronized(link) { link.send(LinkMessage.Pong) }
                    else -> Unit
                }
            }
        } catch (e: java.io.IOException) {
            Log.i(TAG, "Mất kết nối $via: ${e.message}")
        } finally {
            dog.cancel(false)
            synchronized(this) { if (live[id] === link) live.remove(id) }
            if (my == epoch) setCall(id, null)
        }
    }

    /** Nhớ ổ cắm đang mở của máy [id] để [stop] đóng được ngay cả khi đang chờ nối. False = đã bị tắt. */
    @Synchronized
    private fun hold(my: Int, id: String, s: Closeable): Boolean {
        if (my != epoch) { runCatching { s.close() }; return false }
        open[id] = s
        return true
    }

    /** Đổi trạng thái một máy rồi gộp: có máy nối → Đã nối (kèm tên); máy nào cũng sai mã → Sai mã; còn lại → Đang chờ. */
    @Synchronized
    private fun set(my: Int, id: String, st: Status) {
        if (my != epoch) return
        val m = _each.value + (id to st)
        _each.value = m
        val on = m.entries.filter { it.value is Status.Connected }
        _status.value = when {
            on.isNotEmpty() -> Status.Connected(on.joinToString(", ") {
                val v = (it.value as Status.Connected).via
                if (m.size > 1) "${names[it.key] ?: "?"} ($v)" else v
            })
            m.values.all { it == Status.WrongCode } -> Status.WrongCode
            m.size > 1 -> Status.Waiting(m.entries.joinToString(" · ") { e ->
                "${names[e.key] ?: "?"}: " + when (val v = e.value) {
                    Status.WrongCode -> "sai mã"; is Status.Waiting -> v.detail; else -> "đang chờ"
                }
            })
            else -> st
        }
    }

    private fun pause(my: Int, ms: Long) {
        val end = SystemClock.elapsedRealtime() + ms
        while (my == epoch && SystemClock.elapsedRealtime() < end) Thread.sleep(250)
    }
}
