package com.fytcan.dooralert.bridge

import android.os.IBinder

/**
 * Mọi thông số giao tiếp Binder với com.syu.ms nằm ở ĐÂY và CHỈ ở đây.
 *
 * Giá trị dưới đây là bản ĐÃ CÓ NGUỒN: trùng khớp giữa hai nguồn độc lập
 *   - FYTCanbusMonitor (AxesOfEvil, 2022): giao diện dịch ngược từ com.syu.ms trên FYT UIS7862/SC9853i
 *     https://github.com/AxesOfEvil/FYTCanbusMonitor
 *   - Dashwheel issue #181: getRemoteModule / register trên FYT UIS8581A
 * nhưng CHƯA kiểm trên firmware của máy bạn. Vì vậy SyuBridge chỉ kết nối khi
 * VERIFIED_ON_DEVICE = true. Cách kiểm (5 phút, xem docs/device/README.md):
 *   adb shell dumpsys package com.syu.ms | grep -B2 -A6 ToolkitService
 *   jadx com.syu.ms.apk rồi grep "TRANSACTION_\|DESCRIPTOR" trong com/syu/ipc
 * Nếu khớp hết, đổi VERIFIED_ON_DEVICE thành true. Nếu khác, sửa số rồi mới đổi.
 *
 * Thêm một lớp an toàn lúc chạy: SyuBridge hỏi INTERFACE_TRANSACTION của từng binder
 * và từ chối nếu DESCRIPTOR không khớp.
 */
object SyuIpcSpec {
    /** Đổi thành true SAU KHI đã đối chiếu các giá trị dưới với máy của bạn. */
    const val VERIFIED_ON_DEVICE = false

    const val SERVICE_PACKAGE = "com.syu.ms"
    const val SERVICE_CLASS = "app.ToolkitService"
    const val BIND_ACTION = "com.syu.ms.toolkit"

    const val DESCRIPTOR_TOOLKIT = "com.syu.ipc.IRemoteToolkit"
    const val DESCRIPTOR_MODULE = "com.syu.ipc.IRemoteModule"
    const val DESCRIPTOR_CALLBACK = "com.syu.ipc.IModuleCallback"

    /** IRemoteToolkit.getRemoteModule(int) */
    const val TX_GET_REMOTE_MODULE = IBinder.FIRST_CALL_TRANSACTION + 0 // = 1

    // IRemoteModule: cmd = 1 (GHI LỆNH, KHÔNG BAO GIỜ GỌI, cố ý không khai báo ở đây),
    // get = 2, register = 3, unregister = 4.
    const val TX_GET = IBinder.FIRST_CALL_TRANSACTION + 1 // = 2
    const val TX_REGISTER = IBinder.FIRST_CALL_TRANSACTION + 2 // = 3
    const val TX_UNREGISTER = IBinder.FIRST_CALL_TRANSACTION + 3 // = 4

    /** IModuleCallback.update (com.syu.ms gọi vào app, oneway) */
    const val TX_CALLBACK_UPDATE = IBinder.FIRST_CALL_TRANSACTION + 0 // = 1

    /** Tham số update trong register(cb, code, update). App gốc dùng 1 (gửi ngay giá trị hiện tại). */
    const val REGISTER_UPDATE_FLAG = 1

    /**
     * Khoảng quét của màn Debug. Danh sách module của com.syu.ms (theo FYTCanbusMonitor):
     * 0 main, 1 radio, 2 BT, 3 DVD, 4 sound, 5 iPod, 6 TV, 7 canbus, 8 TPMS, 9 DVR,
     * 10 steer, 11 customer, 12 OBD, 13 test, 14 can_up, 15 amp, 16 emitter, 17 gsensor.
     */
    val SCAN_MODULES = 0..17
    val SCAN_CODES = 0..2047

    fun problems(): List<String> = buildList {
        if (!VERIFIED_ON_DEVICE) add("SyuIpcSpec.VERIFIED_ON_DEVICE = false (chưa đối chiếu với máy, xem docs/device/README.md)")
    }
}
