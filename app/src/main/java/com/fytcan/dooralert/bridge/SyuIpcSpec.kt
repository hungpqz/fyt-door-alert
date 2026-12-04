package com.fytcan.dooralert.bridge

import android.os.IBinder

/**
 * Mọi thông số giao tiếp Binder với com.syu.ms nằm ở ĐÂY và CHỈ ở đây.
 *
 * BẮT BUỘC điền từ chính máy của bạn (SPEC.md, "Bước 0"):
 *   adb shell pm path com.syu.ms
 *   adb pull <đường-dẫn>/base.apk docs/device/com.syu.ms.apk
 *   jadx -d docs/device/syu_ms_src docs/device/com.syu.ms.apk
 *   grep -rn "DESCRIPTOR\|TRANSACTION_" docs/device/syu_ms_src | grep -i ipc
 *   adb shell dumpsys package com.syu.ms | grep -A3 -i "service\|Action"
 * rồi chép kết quả vào docs/device/README.md và điền các hằng số dưới đây.
 *
 * Khi còn giá trị null, SyuBridge từ chối kết nối (ConnectionState.Unavailable),
 * để tránh gọi nhầm số transaction (có thể trúng hàm cmd = GHI lệnh).
 *
 * Giá trị trong chú thích "cộng đồng" là bản hay gặp, CHƯA kiểm trên máy bạn.
 */
object SyuIpcSpec {
    /** Package service. Cộng đồng: "com.syu.ms". */
    const val SERVICE_PACKAGE = "com.syu.ms"

    /** Action để bind. Cộng đồng: "com.syu.ms.toolkit". Kiểm bằng dumpsys. */
    val BIND_ACTION: String? = null

    /** Cộng đồng: "com.syu.ipc.IRemoteToolkit" */
    val DESCRIPTOR_TOOLKIT: String? = null
    /** Cộng đồng: "com.syu.ipc.IRemoteModule" */
    val DESCRIPTOR_MODULE: String? = null
    /** Cộng đồng: "com.syu.ipc.IModuleCallback" */
    val DESCRIPTOR_CALLBACK: String? = null

    /** IRemoteToolkit.getRemoteModule. Cộng đồng: FIRST_CALL_TRANSACTION + 0 */
    val TX_GET_REMOTE_MODULE: Int? = null
    /** IRemoteModule.register. Cộng đồng: FIRST_CALL_TRANSACTION + 2 (cmd là +0: KHÔNG BAO GIỜ gọi) */
    val TX_REGISTER: Int? = null
    /** IRemoteModule.unregister. Cộng đồng: FIRST_CALL_TRANSACTION + 3 */
    val TX_UNREGISTER: Int? = null
    /** IModuleCallback.update (com.syu.ms gọi vào app). Cộng đồng: FIRST_CALL_TRANSACTION + 0 */
    val TX_CALLBACK_UPDATE: Int? = null

    /** Tham số update trong register(cb, code, update). 1 = gửi ngay giá trị hiện tại (giả định). */
    const val REGISTER_UPDATE_FLAG = 1

    /** Khoảng quét của màn Debug (SPEC: module 0–9, mã 0–2047). */
    val SCAN_MODULES = 0..9
    val SCAN_CODES = 0..2047

    @Suppress("unused")
    private const val FIRST = IBinder.FIRST_CALL_TRANSACTION

    fun missingFields(): List<String> = buildList {
        if (BIND_ACTION == null) add("BIND_ACTION")
        if (DESCRIPTOR_TOOLKIT == null) add("DESCRIPTOR_TOOLKIT")
        if (DESCRIPTOR_MODULE == null) add("DESCRIPTOR_MODULE")
        if (DESCRIPTOR_CALLBACK == null) add("DESCRIPTOR_CALLBACK")
        if (TX_GET_REMOTE_MODULE == null) add("TX_GET_REMOTE_MODULE")
        if (TX_REGISTER == null) add("TX_REGISTER")
        if (TX_UNREGISTER == null) add("TX_UNREGISTER")
        if (TX_CALLBACK_UPDATE == null) add("TX_CALLBACK_UPDATE")
    }
}
