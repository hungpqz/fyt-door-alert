package com.fytcan.dooralert.bridge

import android.content.Context
import android.media.AudioManager
import android.os.IBinder
import android.os.Parcel
import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import com.fytcan.core.CanKey
import com.fytcan.core.FytVolume
import com.fytcan.dooralert.Graph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Âm lượng thật của màn FYT (MCU), qua com.syu.ms module âm thanh (4).
 * Ngoại lệ người dùng duyệt 2026-12-29: chỗ thứ hai (sau AirControl) được gửi IRemoteModule.cmd, CHỈ module 4,
 * CHỈ mã FytVolume.CMD_VOL với giá trị FytVolume.isValid (tăng/giảm nấc, tắt/bật tiếng, đặt mức 0..ABS_LIMIT).
 * Đọc mức hiện tại qua update U_VOL / U_MUTE. Lần đầu tự dò cách gửi (từng nấc hay mức tuyệt đối) bằng cách xem
 * U_VOL có đổi không, rồi nhớ cách chạy được. Không có com.syu.ms (máy thường) thì dùng AudioManager như cũ.
 */
object VolumeControl {
    private const val TAG = "Volume"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    /** Mức hiện tại (theo U_VOL) và tắt tiếng (U_MUTE); null = chưa đọc được. */
    val level = mutableStateOf<Int?>(null)
    val muted = mutableStateOf<Boolean?>(null)
    /** Nhật ký thử/gửi (mới nhất trên cùng), hiện trong Cài đặt trợ lý. */
    val log = mutableStateListOf<String>()

    private var started = false

    data class Result(val ok: Boolean, val level: Int?, val max: Int, val message: String)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("fyt_volume", Context.MODE_PRIVATE)
    fun max(ctx: Context): Int = prefs(ctx).getInt("max", 40)
    fun setMax(ctx: Context, v: Int) = prefs(ctx).edit().putInt("max", v.coerceIn(5, FytVolume.ABS_LIMIT)).apply()
    /** Số nấc mỗi lần trợ lý "to lên / nhỏ lại" (mặc định 2). */
    fun step(ctx: Context): Int = FytVolume.clampStep(prefs(ctx).getInt("step", FytVolume.DEFAULT_STEP))
    fun setStep(ctx: Context, v: Int) = prefs(ctx).edit().putInt("step", FytVolume.clampStep(v)).apply()
    fun mode(ctx: Context): FytVolume.Mode? = prefs(ctx).getString("mode", null)?.let { runCatching { FytVolume.Mode.valueOf(it) }.getOrNull() }
    fun resetMode(ctx: Context) = prefs(ctx).edit().remove("mode").apply()
    private fun saveMode(ctx: Context, m: FytVolume.Mode) = prefs(ctx).edit().putString("mode", m.name).apply()

    /** Nghe U_VOL / U_MUTE (register gửi ngay giá trị hiện tại). Gọi nhiều lần không sao. */
    fun start(ctx: Context) {
        val app = ctx.applicationContext
        synchronized(this) { if (started) return; started = true }
        val src = Graph.source(app)
        src.listen(listOf(CanKey(FytVolume.MODULE, FytVolume.U_VOL), CanKey(FytVolume.MODULE, FytVolume.U_MUTE)))
        scope.launch {
            src.events.collect { e ->
                if (e.module != FytVolume.MODULE) return@collect
                val v = e.ints.firstOrNull() ?: return@collect
                when (e.code) {
                    FytVolume.U_VOL -> { level.value = v; if (v > max(app)) setMax(app, v) }
                    FytVolume.U_MUTE -> muted.value = v != 0
                }
            }
        }
    }

    private fun note(s: String) {
        val t = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        Log.i(TAG, s)
        scope.launch(Dispatchers.Main) { log.add(0, "$t $s"); while (log.size > 20) log.removeAt(log.lastIndex) }
    }

    private fun bridge(ctx: Context): SyuBridge? = Graph.source(ctx.applicationContext) as? SyuBridge

    /** Đổi [steps] nấc (âm = giảm). */
    suspend fun change(ctx: Context, steps: Int): Result = lock.withLock { withContext(Dispatchers.IO) {
        start(ctx)
        val max = max(ctx)
        val b = bridge(ctx) ?: return@withContext android(ctx, steps = steps)
        val before = awaitLevel()
        val target = before?.let { FytVolume.target(it, steps, max) }
        when (mode(ctx)) {
            FytVolume.Mode.STEP -> { sendSteps(b, steps); finish(ctx, before, target, max) }
            FytVolume.Mode.ABSOLUTE -> {
                if (target == null) return@withContext Result(false, null, max, "Chưa đọc được âm lượng hiện tại của màn.")
                send(b, target); finish(ctx, before, target, max)
            }
            null -> detect(ctx, b, before, steps, target, max)
        }
    } }

    /** Đặt mức [target] (0..max). */
    suspend fun set(ctx: Context, target: Int): Result {
        start(ctx)
        val max = max(ctx)
        val t = target.coerceIn(0, max)
        if (bridge(ctx) == null) return lock.withLock { withContext(Dispatchers.IO) { android(ctx, absolute = t) } }
        if (mode(ctx) == FytVolume.Mode.ABSOLUTE) return lock.withLock { withContext(Dispatchers.IO) {
            val before = awaitLevel()
            send(bridge(ctx)!!, t); finish(ctx, before, t, max)
        } }
        val before = awaitLevel() ?: return Result(false, null, max, "Chưa đọc được âm lượng hiện tại của màn.")
        return change(ctx, t - before)
    }

    suspend fun mute(ctx: Context, on: Boolean): Result = lock.withLock { withContext(Dispatchers.IO) {
        start(ctx)
        val max = max(ctx)
        val b = bridge(ctx) ?: run {
            val am = ctx.getSystemService(AudioManager::class.java)
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (on) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
            return@withContext Result(true, null, max, if (on) "Đã tắt tiếng." else "Đã bật lại tiếng.")
        }
        send(b, if (on) FytVolume.VOL_MUTE else FytVolume.VOL_UNMUTE)
        val got = withTimeoutOrNull(1500) { while (muted.value != on) delay(50); true } == true
        Result(got || muted.value == null, level.value, max,
            when { got -> if (on) "Đã tắt tiếng." else "Đã bật lại tiếng, âm lượng ${level.value ?: "?"}."
                muted.value == null -> if (on) "Đã gửi lệnh tắt tiếng." else "Đã gửi lệnh bật tiếng."
                else -> "Màn không nhận lệnh tắt/bật tiếng." })
    } }

    /** Lần đầu: thử 1 nấc kiểu STEP, không đổi thì thử mức tuyệt đối; nhớ cách nào làm U_VOL đổi. */
    private suspend fun detect(ctx: Context, b: SyuBridge, before: Int?, steps: Int, target: Int?, max: Int): Result {
        if (steps == 0) return Result(true, before, max, "Âm lượng đang là ${before ?: "?"}.")
        val one = if (steps > 0) 1 else -1
        if (before != null && (before + one) !in 0..max) return Result(true, before, max, "Âm lượng đã ở mức ${before}.")
        send(b, if (one > 0) FytVolume.VOL_UP else FytVolume.VOL_DOWN)
        if (before == null || awaitChange(before)) {
            if (before != null) { saveMode(ctx, FytVolume.Mode.STEP); note("dò: cách STEP chạy được") }
            if (steps - one != 0) sendSteps(b, steps - one)
            return finish(ctx, before, target, max)
        }
        note("dò: STEP không đổi U_VOL, thử mức tuyệt đối")
        if (target == null) return Result(false, before, max, "Màn không nhận lệnh âm lượng.")
        send(b, target)
        if (awaitChange(before)) { saveMode(ctx, FytVolume.Mode.ABSOLUTE); note("dò: cách ABSOLUTE chạy được") }
        return finish(ctx, before, target, max)
    }

    /** Gửi từng nấc và chờ màn báo mức mới rồi mới gửi nấc sau (gửi dồn dễ mất nấc hoặc nhảy quá). */
    private suspend fun sendSteps(b: SyuBridge, steps: Int) {
        val v = if (steps > 0) FytVolume.VOL_UP else FytVolume.VOL_DOWN
        repeat(kotlin.math.abs(steps).coerceAtMost(FytVolume.ABS_LIMIT)) {
            val before = level.value
            send(b, v)
            if (before == null) delay(200) else withTimeoutOrNull(700) { while (level.value == before) delay(30) }
            delay(60)
        }
    }

    private suspend fun finish(ctx: Context, before: Int?, target: Int?, max: Int): Result {
        if (target != null && target != before) withTimeoutOrNull(1500) { while (level.value != target) delay(50) }
        else delay(400)
        val now = level.value
        val ok = before == null || target == null || now != before || target == before
        return Result(ok, now, max, when {
            !ok -> "Màn không nhận lệnh âm lượng (vẫn ${before})."
            now != null -> "Âm lượng bây giờ là $now (tối đa $max)."
            else -> "Đã gửi lệnh âm lượng."
        })
    }

    private suspend fun awaitLevel(): Int? = level.value ?: withTimeoutOrNull(1500) { while (level.value == null) delay(50); level.value }
    private suspend fun awaitChange(before: Int): Boolean = withTimeoutOrNull(1500) { while (level.value == before) delay(50); true } == true

    /** Không có com.syu.ms: AudioManager như cũ. */
    private fun android(ctx: Context, steps: Int = 0, absolute: Int? = null): Result {
        val am = ctx.getSystemService(AudioManager::class.java)
        val mx = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val t = absolute?.let { (it * mx / max(ctx).toDouble()).toInt() } ?: (cur + FytVolume.stepsOf(steps * 100 / max(ctx), mx))
        am.setStreamVolume(AudioManager.STREAM_MUSIC, t.coerceIn(0, mx), AudioManager.FLAG_SHOW_UI)
        val now = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        return Result(true, now, mx, "Âm lượng bây giờ là $now (tối đa $mx).")
    }

    private fun send(b: SyuBridge, value: Int) {
        val ints = intArrayOf(value)
        require(FytVolume.isValid(ints)) { "Giá trị âm lượng không hợp lệ: $value" }
        val tk = b.toolkitBinder() ?: run { note("chưa kết nối com.syu.ms"); return }
        runCatching {
            val m = moduleBinder(tk) ?: error("không lấy được module âm thanh (4)")
            val ok = cmd(m, ints)
            note("cmd(${FytVolume.CMD_VOL}, [$value]) transact=$ok")
        }.onFailure { note("gửi lỗi: ${it.message}") }
    }

    private fun moduleBinder(toolkit: IBinder): IBinder? {
        check(toolkit.interfaceDescriptor == SyuIpcSpec.DESCRIPTOR_TOOLKIT)
        val data = Parcel.obtain(); val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(SyuIpcSpec.DESCRIPTOR_TOOLKIT)
            data.writeInt(SyuIpcSpec.SOUND_MODULE)
            toolkit.transact(SyuIpcSpec.TX_GET_REMOTE_MODULE, data, reply, 0)
            reply.readException()
            val bnd = reply.readStrongBinder() ?: return null
            return if (bnd.interfaceDescriptor == SyuIpcSpec.DESCRIPTOR_MODULE) bnd else null
        } finally { reply.recycle(); data.recycle() }
    }

    /** IRemoteModule.cmd(C_VOL, [giá trị], null, null). */
    private fun cmd(module: IBinder, ints: IntArray): Boolean {
        require(FytVolume.isValid(ints))
        val data = Parcel.obtain(); val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(SyuIpcSpec.DESCRIPTOR_MODULE)
            data.writeInt(FytVolume.CMD_VOL)
            data.writeIntArray(ints)
            data.writeFloatArray(null)
            data.writeStringArray(null)
            val ok = module.transact(SyuIpcSpec.TX_CMD, data, reply, 0)
            reply.readException()
            return ok
        } finally { reply.recycle(); data.recycle() }
    }
}
