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

/**
 * Cầu nối CHỈ ĐỌC tới com.syu.ms.
 * - bind service, linkToDeath, bind lại với backoff 1, 2, 4… 30 s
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

    private val wanted = java.util.concurrent.ConcurrentHashMap.newKeySet<CanKey>()
    private val registered = java.util.concurrent.ConcurrentHashMap.newKeySet<CanKey>()
    private val modules = mutableMapOf<Int, ReadOnlySyuModule?>()
    private val callbacks = mutableMapOf<Int, ModuleCallbackBinder>()

    private var toolkit: IBinder? = null
    private var started = false
    private var backoffMs = 1_000L
    private var registerJob: Job? = null

    private val deathRecipient = IBinder.DeathRecipient {
        Log.w(TAG, "com.syu.ms died")
        onLost()
    }

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service == null) return onLost()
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
        runCatching { context.unbindService(conn) }
        toolkit = null
        _connection.value = ConnectionState.Disconnected
    }

    override fun listen(keys: Collection<CanKey>) {
        wanted.addAll(keys)
        scheduleRegister()
    }

    override fun stopListening(keys: Collection<CanKey>) {
        wanted.removeAll(keys.toSet())
        scope.launch {
            for (k in keys) {
                if (!registered.remove(k)) continue
                val m = module(k.module) ?: continue
                val cb = callback(k.module)
                runCatching { m.unregister(cb, k.code) }
            }
        }
    }

    private fun bind() {
        val problems = SyuIpcSpec.problems()
        if (problems.isNotEmpty()) {
            _connection.value = ConnectionState.Unavailable(problems.joinToString("; "))
            return
        }
        _connection.value = ConnectionState.Connecting
        val intent = Intent(SyuIpcSpec.BIND_ACTION)
            .setComponent(ComponentName(SyuIpcSpec.SERVICE_PACKAGE, SyuIpcSpec.SERVICE_CLASS))
        val ok = runCatching { context.bindService(intent, conn, Context.BIND_AUTO_CREATE) }
            .getOrDefault(false)
        if (!ok) {
            _connection.value = ConnectionState.Unavailable(
                "bindService thất bại (kiểm <queries> và BIND_ACTION)",
            )
            retryLater()
        }
    }

    private fun onLost() {
        toolkit = null
        registered.clear()
        _connection.value = ConnectionState.Disconnected
        runCatching { context.unbindService(conn) }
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
                val batch = wanted.filter { it !in registered }.sorted().take(BATCH)
                if (batch.isEmpty()) break
                for (k in batch) {
                    val m = module(k.module)
                    if (m == null) { registered.add(k); continue } // module không tồn tại: bỏ qua
                    runCatching { m.register(callback(k.module), k.code) }
                        .onFailure { Log.w(TAG, "register $k failed", it) }
                    registered.add(k)
                }
                delay(BATCH_DELAY_MS)
            }
        }
    }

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
