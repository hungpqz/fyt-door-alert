package com.fytcan.dooralert.bridge

import android.os.IBinder
import android.os.Parcel
import android.util.Log
import com.fytcan.core.AirKeys
import com.fytcan.core.AirSend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Chỗ DUY NHẤT trong app gửi lệnh xuống com.syu.ms (IRemoteModule.cmd).
 * Ngoại lệ người dùng duyệt 2026-12-05: CHỈ phím điều hòa (AirKeys.ALLOWED), CHỈ module 7,
 * và chỉ khi công tắc "Cho phép gửi lệnh điều hòa" đang bật (Settings.airControl, mặc định tắt).
 * Mỗi lần bấm gửi theo một cách AirSend (mặc định [172, phím] rồi [172, 0] sau 100 ms, như app gốc).
 * [log] nhận từng dòng mô tả lệnh đã gửi / lỗi, để ghi vào file air_test_*.txt.
 */
object AirControl {
    private const val TAG = "AirControl"

    sealed interface Result {
        data object Sent : Result
        data class Refused(val why: String) : Result
    }

    suspend fun press(
        bridge: SyuBridge?, enabled: Boolean, key: Int,
        how: AirSend = AirSend.PRESS_RELEASE, log: (String) -> Unit = {},
    ): Result = withContext(Dispatchers.IO) {
        val r = send(bridge, enabled, key, how, log)
        if (r is Result.Refused) log("TỪ CHỐI: ${r.why}")
        r
    }

    private suspend fun send(bridge: SyuBridge?, enabled: Boolean, key: Int, how: AirSend, log: (String) -> Unit): Result {
        if (!enabled) return Result.Refused("Công tắc gửi lệnh điều hòa đang tắt")
        if (key !in AirKeys.ALLOWED) return Result.Refused("Phím $key không phải phím điều hòa")
        if (bridge == null) return Result.Refused("Đang phát lại log, không có com.syu.ms")
        val tk = bridge.toolkitBinder() ?: return Result.Refused("Chưa kết nối com.syu.ms")
        val m = runCatching { moduleBinder(tk) }.onFailure { log("getRemoteModule(7) lỗi: $it") }.getOrNull()
            ?: return Result.Refused("Không lấy được module canbus (7)")
        return runCatching {
            for ((ints, wait) in how.steps(key)) {
                val ok = cmd(m, ints)
                log("cmd(${AirKeys.CMD_CODE}, [${ints.joinToString(",")}]) transact=$ok")
                if (wait > 0) delay(wait)
            }
        }.fold(
            { Log.i(TAG, "sent air key $key ${how.name}"); Result.Sent },
            { Log.w(TAG, "air key $key failed", it); Result.Refused("Lỗi gửi: ${it.message}") },
        )
    }

    private fun moduleBinder(toolkit: IBinder): IBinder? {
        check(toolkit.interfaceDescriptor == SyuIpcSpec.DESCRIPTOR_TOOLKIT)
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(SyuIpcSpec.DESCRIPTOR_TOOLKIT)
            data.writeInt(SyuIpcSpec.AIR_MODULE)
            toolkit.transact(SyuIpcSpec.TX_GET_REMOTE_MODULE, data, reply, 0)
            reply.readException()
            val b = reply.readStrongBinder() ?: return null
            return if (b.interfaceDescriptor == SyuIpcSpec.DESCRIPTOR_MODULE) b else null
        } finally {
            reply.recycle()
            data.recycle()
        }
    }

    /** IRemoteModule.cmd(code, ints, null, null). Mã lệnh cố định AirKeys.CMD_CODE. */
    private fun cmd(module: IBinder, ints: IntArray): Boolean {
        require(AirKeys.isValid(ints)) { "Lệnh không phải phím điều hòa" }
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(SyuIpcSpec.DESCRIPTOR_MODULE)
            data.writeInt(AirKeys.CMD_CODE)
            data.writeIntArray(ints)
            data.writeFloatArray(null)
            data.writeStringArray(null)
            val ok = module.transact(SyuIpcSpec.TX_CMD, data, reply, 0)
            reply.readException()
            return ok
        } finally {
            reply.recycle()
            data.recycle()
        }
    }
}
