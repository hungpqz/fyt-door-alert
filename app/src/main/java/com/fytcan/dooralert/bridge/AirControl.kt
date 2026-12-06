package com.fytcan.dooralert.bridge

import android.os.IBinder
import android.os.Parcel
import android.util.Log
import com.fytcan.core.AirKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Chỗ DUY NHẤT trong app gửi lệnh xuống com.syu.ms (IRemoteModule.cmd).
 * Ngoại lệ người dùng duyệt 2026-12-05: CHỈ phím điều hòa (AirKeys.ALLOWED), CHỈ module 7,
 * và chỉ khi công tắc "Cho phép gửi lệnh điều hòa" đang bật (Settings.airControl, mặc định tắt).
 * Mỗi lần bấm = gửi [172, phím] rồi [172, 0] sau 100 ms, như nút trên màn điều hòa gốc.
 */
object AirControl {
    private const val TAG = "AirControl"

    sealed interface Result {
        data object Sent : Result
        data class Refused(val why: String) : Result
    }

    suspend fun press(bridge: SyuBridge?, enabled: Boolean, key: Int): Result = withContext(Dispatchers.IO) {
        if (!enabled) return@withContext Result.Refused("Công tắc gửi lệnh điều hòa đang tắt")
        if (key !in AirKeys.ALLOWED) return@withContext Result.Refused("Phím $key không phải phím điều hòa")
        if (bridge == null) return@withContext Result.Refused("Đang phát lại log, không có com.syu.ms")
        val tk = bridge.toolkitBinder() ?: return@withContext Result.Refused("Chưa kết nối com.syu.ms")
        val m = runCatching { moduleBinder(tk) }.getOrNull()
            ?: return@withContext Result.Refused("Không lấy được module canbus (7)")
        runCatching {
            cmd(m, AirKeys.press(key))
            delay(AirKeys.RELEASE_DELAY_MS)
            cmd(m, AirKeys.release())
        }.fold(
            { Log.i(TAG, "sent air key $key"); Result.Sent },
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
    private fun cmd(module: IBinder, ints: IntArray) {
        require(ints.size == 2 && ints[0] == AirKeys.KEY_GROUP && (ints[1] == 0 || ints[1] in AirKeys.ALLOWED))
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(SyuIpcSpec.DESCRIPTOR_MODULE)
            data.writeInt(AirKeys.CMD_CODE)
            data.writeIntArray(ints)
            data.writeFloatArray(null)
            data.writeStringArray(null)
            module.transact(SyuIpcSpec.TX_CMD, data, reply, 0)
            reply.readException()
        } finally {
            reply.recycle()
            data.recycle()
        }
    }
}
