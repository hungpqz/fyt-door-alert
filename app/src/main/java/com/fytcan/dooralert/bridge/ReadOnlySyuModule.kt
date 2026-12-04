package com.fytcan.dooralert.bridge

import android.os.IBinder
import android.os.Parcel

/**
 * Bọc IRemoteModule của com.syu.ms, CHỈ cho phép nghe.
 * Không có hàm cmd và không được thêm. Đây là chỗ DUY NHẤT gọi transact vào module.
 *
 * Gọi transact tay (thay vì AIDL sinh code) để số transaction nằm hết trong SyuIpcSpec.
 * Nếu bạn muốn dùng AIDL thật từ jadx thì đặt file vào app/src/main/aidl/com/syu/ipc/
 * và vẫn giữ lớp bọc này làm cửa duy nhất.
 */
class ReadOnlySyuModule(val moduleId: Int, private val binder: IBinder) {

    fun register(callback: ModuleCallbackBinder, code: Int) {
        call(requireNotNull(SyuIpcSpec.TX_REGISTER)) {
            writeStrongBinder(callback)
            writeInt(code)
            writeInt(SyuIpcSpec.REGISTER_UPDATE_FLAG)
        }
    }

    fun unregister(callback: ModuleCallbackBinder, code: Int) {
        call(requireNotNull(SyuIpcSpec.TX_UNREGISTER)) {
            writeStrongBinder(callback)
            writeInt(code)
        }
    }

    // TODO(GĐ1): get(getCode, ...) trả về ModuleObject. Cần biết cấu trúc parcel
    // ModuleObject từ jadx trước khi viết. Chưa cần cho cảnh báo cửa.

    private inline fun call(tx: Int, write: Parcel.() -> Unit) {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(requireNotNull(SyuIpcSpec.DESCRIPTOR_MODULE))
            data.write()
            binder.transact(tx, data, reply, 0)
            reply.readException()
        } finally {
            reply.recycle()
            data.recycle()
        }
    }

    companion object {
        /** IRemoteToolkit.getRemoteModule(id). Trả về null nếu module không tồn tại. */
        fun fromToolkit(toolkit: IBinder, moduleId: Int): ReadOnlySyuModule? {
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken(requireNotNull(SyuIpcSpec.DESCRIPTOR_TOOLKIT))
                data.writeInt(moduleId)
                toolkit.transact(requireNotNull(SyuIpcSpec.TX_GET_REMOTE_MODULE), data, reply, 0)
                reply.readException()
                val b = reply.readStrongBinder() ?: return null
                return ReadOnlySyuModule(moduleId, b)
            } finally {
                reply.recycle()
                data.recycle()
            }
        }
    }
}
