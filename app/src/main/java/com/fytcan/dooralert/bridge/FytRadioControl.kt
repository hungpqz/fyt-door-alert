package com.fytcan.dooralert.bridge

import android.content.Context
import android.os.IBinder
import android.os.Parcel
import android.util.Log
import com.fytcan.core.FytMedia
import com.fytcan.dooralert.Graph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Radio FM/AM của màn FYT trên màn hình chính, như launcher gốc (launcher17 bindOnclickListener):
 * kênh kế / trước (radio C_NEXT_CHANNEL / C_PREV_CHANNEL [0]), bật / tắt radio (main C_APP_ID [1] / [0]).
 * Ngoại lệ thứ ba được gửi IRemoteModule.cmd (duyệt 2026-12-29), CHỈ những lệnh FytMedia.radioCmdValid.
 */
object FytRadioControl {
    private const val TAG = "FytRadio"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun next(ctx: Context) = send(ctx, FytMedia.MODULE_RADIO, FytMedia.C_NEXT_CHANNEL, 0)
    fun prev(ctx: Context) = send(ctx, FytMedia.MODULE_RADIO, FytMedia.C_PREV_CHANNEL, 0)
    fun on(ctx: Context) = send(ctx, FytMedia.MODULE_MAIN, FytMedia.C_APP_ID, FytMedia.SRC_RADIO)
    fun off(ctx: Context) = send(ctx, FytMedia.MODULE_MAIN, FytMedia.C_APP_ID, 0)

    /** Cuộc gọi Zalo đang nói: chuyển nguồn FYT sang điện thoại BT để tiếng thoại SCO ra loa xe. */
    fun callAudioOn(ctx: Context) = send(ctx, FytMedia.MODULE_MAIN, FytMedia.C_APP_ID, FytMedia.SRC_BTPHONE)
    /** Hết gọi: trả nguồn cũ (chỉ các nguồn trong RESTORE_SOURCES; không biết thì nguồn app ngoài 10). */
    fun callAudioRestore(ctx: Context, prev: Int?) = send(ctx, FytMedia.MODULE_MAIN, FytMedia.C_APP_ID,
        prev?.takeIf { it in FytMedia.RESTORE_SOURCES } ?: FytMedia.SRC_THIRD_PLAYER)

    private fun send(ctx: Context, module: Int, code: Int, value: Int) {
        val ints = intArrayOf(value)
        require(FytMedia.radioCmdValid(module, code, ints) || FytMedia.callAudioCmdValid(module, code, ints)) { "Lệnh không được phép: $module/$code/$value" }
        val b = Graph.source(ctx.applicationContext) as? SyuBridge ?: return
        scope.launch {
            runCatching {
                val tk = b.toolkitBinder() ?: error("chưa kết nối com.syu.ms")
                val m = moduleBinder(tk, module) ?: error("không lấy được module $module")
                cmd(m, module, code, ints)
                Log.i(TAG, "cmd module $module, $code [$value]")
            }.onFailure { Log.w(TAG, "gửi lệnh radio lỗi", it) }
        }
    }

    private fun moduleBinder(toolkit: IBinder, module: Int): IBinder? {
        check(toolkit.interfaceDescriptor == SyuIpcSpec.DESCRIPTOR_TOOLKIT)
        check(module == SyuIpcSpec.RADIO_MODULE || module == SyuIpcSpec.MAIN_MODULE)
        val data = Parcel.obtain(); val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(SyuIpcSpec.DESCRIPTOR_TOOLKIT)
            data.writeInt(module)
            toolkit.transact(SyuIpcSpec.TX_GET_REMOTE_MODULE, data, reply, 0)
            reply.readException()
            val bnd = reply.readStrongBinder() ?: return null
            return if (bnd.interfaceDescriptor == SyuIpcSpec.DESCRIPTOR_MODULE) bnd else null
        } finally { reply.recycle(); data.recycle() }
    }

    private fun cmd(module: IBinder, moduleId: Int, code: Int, ints: IntArray) {
        require(FytMedia.radioCmdValid(moduleId, code, ints) || FytMedia.callAudioCmdValid(moduleId, code, ints))
        val data = Parcel.obtain(); val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(SyuIpcSpec.DESCRIPTOR_MODULE)
            data.writeInt(code)
            data.writeIntArray(ints)
            data.writeFloatArray(null)
            data.writeStringArray(null)
            module.transact(SyuIpcSpec.TX_CMD, data, reply, 0)
            reply.readException()
        } finally { reply.recycle(); data.recycle() }
    }
}
