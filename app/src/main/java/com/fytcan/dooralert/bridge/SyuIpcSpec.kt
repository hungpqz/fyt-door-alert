package com.fytcan.dooralert.bridge

import android.os.IBinder

/**
 * Mọi thông số giao tiếp Binder với com.syu.ms nằm ở ĐÂY và CHỈ ở đây.
 *
 * Giá trị dưới khớp giữa BA nguồn độc lập:
 *   - FYTCanbusMonitor (AxesOfEvil): dịch ngược com.syu.ms trên FYT UIS7862/SC9853i
 *   - FYT-Launcher-Mod (vasyl91): dịch ngược com.syu.canbus (client gốc) trên UIS7862
 *   - Dashwheel issue #181: getRemoteModule / register trên FYT UIS8581A
 *
 * An toàn khi chạy (SyuBridge kiểm trước khi đăng ký bất kỳ mã nào):
 *   1. Service com.syu.ms/app.ToolkitService phải tồn tại.
 *   2. DESCRIPTOR của toolkit và của từng module phải đúng như dưới (hỏi INTERFACE_TRANSACTION).
 *   3. Chỉ gọi getRemoteModule, register, unregister (đúng như app gốc com.syu.canbus).
 *      NGOẠI LỆ duy nhất người dùng đã duyệt (2026-12-05): phím điều hòa qua AirControl
 *      (TX_CMD, chỉ module 7, chỉ mã AirKeys.CMD_CODE với phím trong AirKeys.ALLOWED, sau công tắc mặc định TẮT).
 * Có thể tắt kết nối trong màn Cài đặt (chuyển sang phát lại log).
 * Kết quả đối chiếu trên máy thật ghi vào docs/device/README.md.
 */
object SyuIpcSpec {
    const val SERVICE_PACKAGE = "com.syu.ms"
    const val SERVICE_CLASS = "app.ToolkitService"
    const val BIND_ACTION = "com.syu.ms.toolkit"

    const val DESCRIPTOR_TOOLKIT = "com.syu.ipc.IRemoteToolkit"
    const val DESCRIPTOR_MODULE = "com.syu.ipc.IRemoteModule"
    const val DESCRIPTOR_CALLBACK = "com.syu.ipc.IModuleCallback"

    /** IRemoteToolkit.getRemoteModule(int) */
    const val TX_GET_REMOTE_MODULE = IBinder.FIRST_CALL_TRANSACTION + 0 // = 1

    // IRemoteModule: cmd = 1, get = 2, register = 3, unregister = 4.
    /** IRemoteModule.cmd: GHI LỆNH. Chỉ AirControl (phím điều hòa, module 7), VolumeControl (âm lượng, module 4), FytRadioControl (radio, module 0/1). */
    const val TX_CMD = IBinder.FIRST_CALL_TRANSACTION + 0 // = 1
    /** Module canbus: AirControl gửi phím điều hòa. */
    const val AIR_MODULE = 7
    /** Module âm thanh: VolumeControl gửi lệnh âm lượng (duyệt 2026-12-29, chỉ FytVolume.isValid). */
    const val SOUND_MODULE = 4
    /** Module main / radio: FytRadioControl bật-tắt radio, kênh kế/trước (duyệt 2026-12-29, chỉ FytMedia.mediaCmdValid). */
    const val MAIN_MODULE = 0
    const val RADIO_MODULE = 1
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
}
