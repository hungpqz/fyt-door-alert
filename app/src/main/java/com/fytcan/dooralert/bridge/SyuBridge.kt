package com.fytcan.dooralert.bridge

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.util.Log
import com.fytcan.core.CanEvent
import com.fytcan.core.CanKey
import com.fytcan.core.CanSource
import com.fytcan.core.ConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Cầu nối CHỈ ĐỌC tới com.syu.ms.
 * - kiểm service tồn tại và DESCRIPTOR đúng trước khi làm gì khác
 * - bind, linkToDeath, bind lại với backoff 1, 2, 4… 30 s
 * - đăng ký lại mọi mã sau khi kết nối lại
 * - đăng ký theo đợt (256 mã / 200 ms) để không làm nghẽn com.syu.ms
 */
class SyuBridge(private val context: Context) : CanSource {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _events = MutableSharedFlow<CanEvent>(
        extraBufferCapacity = 4096,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val events: SharedFlow<CanEvent> = _events
    private val _connection = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val connection: StateFlow<ConnectionState> = _connection

    /** Mã nào đang được ai cần (đếm tham chiếu: service và màn Debug cùng nghe được). */
    private val wanted = ConcurrentHashMap<CanKey, Int>()
    private val registered: MutableSet<CanKey> = ConcurrentHashMap.newKeySet()
    private val modules = HashMap<Int, ReadOnlySyuModule?>()
    private val callbacks = HashMap<Int, ModuleCallbackBinder>()

    @Volatile private var toolkit: IBinder? = null
    @Volatile private var started = false
    @Volatile private var bound = false
    private var backoffMs = 1_000L
    private var registerJob: Job? = null

    /** Số mã đã đăng ký, để hiện trên màn hình. */
    val registeredCount: Int get() = registered.size

    private val deathRecipient = IBinder.DeathRecipient {
        Log.w(TAG, "com.syu.ms died")
        onLost()
    }

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service == null) return onLost()
            val desc = runCatching { service.interfaceDescriptor }.getOrNull()
            if (desc != SyuIpcSpec.DESCRIPTOR_TOOLKIT) {
                // Không đúng interface mong đợi: dừng hẳn, không gọi gì vào binder này.
                Log.e(TAG, "Sai DESCRIPTOR toolkit: $desc")
                _connection.value = ConnectionState.Unavailable(
                    "com.syu.ms trả về interface lạ ($desc). Đã dừng để an toàn.",
                )
                started = false
                unbindQuietly()
                return
            }
            Log.i(TAG, "connected $name")
            toolkit = service
            runCatching { service.linkToDeath(deathRecipient, 0) }
            synchronized(modules) { modules.clear(); callbacks.clear() }
            registered.clear()
            backoffMs = 1_000
            _connection.value = ConnectionState.Connected
            scheduleRegister()
        }

        override fun onServiceDisconnected(name: ComponentName?) = onLost()
    }

    override fun start() {
        if (started) return
        started = true
        bind()
    }

    override fun stop() {
        started = false
        registerJob?.cancel()
        unbindQuietly()
        toolkit = null
        registered.clear()
        _connection.value = ConnectionState.Disconnected
    }

    override fun listen(keys: Collection<CanKey>) {
        for (k in keys) wanted.merge(k, 1, Int::plus)
        scheduleRegister()
    }

    override fun stopListening(keys: Collection<CanKey>) {
        val drop = ArrayList<CanKey>()
        for (k in keys) {
            val left = wanted.computeIfPresent(k) { _, n -> if (n <= 1) null else n - 1 }
            if (left == null) drop += k
        }
        if (drop.isEmpty()) return
        scope.launch {
            for (k in drop) {
                if (!registered.remove(k)) continue
                val m = module(k.module) ?: continue
                runCatching { m.unregister(callback(k.module), k.code) }
            }
        }
    }

    private fun bind() {
        val component = ComponentName(SyuIpcSpec.SERVICE_PACKAGE, SyuIpcSpec.SERVICE_CLASS)
        val intent = Intent(SyuIpcSpec.BIND_ACTION).setComponent(component)
        val resolved = runCatching { context.packageManager.resolveService(intent, 0) }.getOrNull()
        if (resolved == null) {
            _connection.value = ConnectionState.Unavailable(
                "Không thấy ${component.flattenToShortString()} trên máy (không phải máy FYT?)",
            )
            retryLater()
            return
        }
        _connection.value = ConnectionState.Connecting
        val ok = runCatching { context.bindService(intent, conn, Context.BIND_AUTO_CREATE) }
            .getOrDefault(false)
        bound = ok
        if (!ok) {
            _connection.value = ConnectionState.Unavailable("bindService tới com.syu.ms thất bại")
            retryLater()
        }
    }

    private fun unbindQuietly() {
        if (bound) runCatching { context.unbindService(conn) }
        bound = false
    }

    private fun onLost() {
        toolkit = null
        registered.clear()
        if (_connection.value !is ConnectionState.Unavailable) {
            _connection.value = ConnectionState.Disconnected
        }
        unbindQuietly()
        retryLater()
    }

    private fun retryLater() {
        if (!started) return
        val wait = backoffMs
        backoffMs = (backoffMs * 2).coerceAtMost(30_000)
        scope.launch { delay(wait); if (started && toolkit == null) bind() }
    }

    private fun scheduleRegister() {
        if (toolkit == null) return
        if (registerJob?.isActive == true) return
        registerJob = scope.launch {
            while (true) {
                val batch = wanted.keys.filter { it !in registered }.sorted().take(BATCH)
                if (batch.isEmpty()) break
                for (k in batch) {
                    val m = module(k.module)
                    if (m != null) {
                        runCatching { m.register(callback(k.module), k.code) }
                            .onFailure { Log.w(TAG, "register $k failed", it) }
                    }
                    registered.add(k) // module không tồn tại cũng đánh dấu để khỏi thử lại
                }
                delay(BATCH_DELAY_MS)
            }
        }
    }

    /** Toolkit hiện tại (đã kiểm DESCRIPTOR), chỉ để AirControl lấy module 7. null khi chưa kết nối. */
    internal fun toolkitBinder(): IBinder? = toolkit

    private fun module(id: Int): ReadOnlySyuModule? = synchronized(modules) {
        if (id in modules) return modules[id]
        val tk = toolkit ?: return null
        val m = runCatching { ReadOnlySyuModule.fromToolkit(tk, id) }
            .onFailure { Log.e(TAG, "getRemoteModule($id) failed", it) }
            .getOrNull()
        modules[id] = m
        m
    }

    private fun callback(id: Int): ModuleCallbackBinder = synchronized(modules) {
        callbacks.getOrPut(id) {
            ModuleCallbackBinder(id) { module, code, ints, flts, strs ->
                // Luồng Binder: chỉ đẩy vào flow.
                _events.tryEmit(CanEvent(module, code, ints, flts, strs, System.currentTimeMillis()))
            }
        }
    }

    companion object {
        private const val TAG = "SyuBridge"
        private const val BATCH = 256
        private const val BATCH_DELAY_MS = 200L

        fun allScanKeys(): List<CanKey> =
            SyuIpcSpec.SCAN_MODULES.flatMap { m -> SyuIpcSpec.SCAN_CODES.map { c -> CanKey(m, c) } }
    }
}
