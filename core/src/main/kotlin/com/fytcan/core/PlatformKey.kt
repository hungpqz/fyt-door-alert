package com.fytcan.core

import java.security.MessageDigest

/**
 * Kiểm firmware ký bằng khóa nào. Nếu khóa platform của firmware là khóa thử nghiệm CÔNG KHAI
 * của AOSP (build/target/product/security/platform.x509.pem) thì một app ký bằng khóa đó được
 * chạy với danh tính hệ thống (android.uid.system), như FYT-Launcher-Mod. Chỉ đọc, không đổi gì.
 */
object PlatformKey {
    /** SHA-256 chứng chỉ platform thử nghiệm của AOSP (CN=Android, android@android.com). */
    const val AOSP_TESTKEY_SHA256 =
        "C8:A2:E9:BC:CF:59:7C:2F:B6:DC:66:BE:E2:93:FC:13:F2:FC:47:EC:77:BC:6B:2B:0D:52:C1:1F:51:19:2A:B8"

    /** SHA-256 của chứng chỉ (DER), dạng "AA:BB:…" chữ hoa. */
    fun sha256(certDer: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(certDer).joinToString(":") { "%02X".format(it) }

    fun isAospTestKey(sha256: String): Boolean = normalize(sha256) == normalize(AOSP_TESTKEY_SHA256)

    private fun normalize(s: String) = s.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }

    /** Rút gọn để hiện: 4 byte đầu … 4 byte cuối. */
    fun short(sha256: String): String {
        val p = sha256.split(':')
        return if (p.size <= 8) sha256 else p.take(4).joinToString(":") + "…" + p.takeLast(4).joinToString(":")
    }
}
