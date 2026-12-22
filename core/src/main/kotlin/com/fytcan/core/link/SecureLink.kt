package com.fytcan.core.link

import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Hằng số chung của đường truyền điện thoại → màn xe.
 * FILE NÀY CÓ HAI BẢN GIỐNG HỆT (chỉ khác dòng package): fyt-door-alert core/link và zalo-bt-call core/link.
 * Sửa một bên thì phải sửa bên kia; test "vectơ chuẩn" ở hai repo giữ cho hai bên khớp nhau.
 */
object LinkSpec {
    /** Dịch vụ Bluetooth (RFCOMM) mà app điện thoại mở. */
    const val BT_UUID = "7b1c5f0e-3d0a-4a57-9a55-6d1e5a0c4d31"
    const val BT_NAME = "DoorAlertMessages"
    const val TCP_PORT = 47631
    /** Màn xe hỏi "điện thoại ở đâu" qua UDP quảng bá, app điện thoại trả lời. */
    const val UDP_PORT = 47630
    const val UDP_ASK = "DAL1?"
    const val UDP_HERE = "DAL1!"
    const val CODE_DIGITS = 12
    /** Điện thoại gửi nhịp giữ kết nối; im quá [DEAD_MS] thì coi như mất kết nối. */
    const val PING_MS = 20_000L
    const val DEAD_MS = 65_000L
    const val HANDSHAKE_MS = 12_000L

    /** Bỏ dấu cách / gạch người dùng gõ thêm; null nếu không đủ 12 chữ số. */
    fun normalizeCode(s: String): String? = s.filter { it in '0'..'9' }.takeIf { it.length == CODE_DIGITS }

    fun formatCode(code: String): String = code.chunked(4).joinToString(" ")

    fun newCode(rnd: SecureRandom = SecureRandom()): String =
        buildString { repeat(CODE_DIGITS) { append(rnd.nextInt(10)) } }

    /** Mã ghép nối → khóa. Cố ý chậm để không dò mã được từ dữ liệu nghe lén. */
    fun deriveKey(code: String): ByteArray {
        val spec = PBEKeySpec(code.toCharArray(), "DoorAlert-link-v1".toByteArray(), 120_000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }
}

/** Sai mã ghép nối (khác với lỗi mất kết nối). */
class WrongCodeException : IOException("Mã ghép nối không khớp")

/**
 * Kênh mã hóa trên một cặp luồng bất kỳ (Bluetooth hoặc Wi-Fi).
 * Bắt tay: máy chủ (điện thoại) gửi số ngẫu nhiên → máy khách (xe) chứng minh biết mã trước → máy chủ chứng minh lại.
 * Sau đó mỗi khung là AES-256-GCM, khóa riêng từng chiều, số thứ tự tăng dần (chống phát lại, chống đảo khung).
 * [send] gọi từ nhiều luồng được; [receive] chỉ một luồng.
 */
class SecureLink private constructor(
    private val input: DataInputStream,
    private val output: DataOutputStream,
    private val sendKey: SecretKeySpec,
    private val recvKey: SecretKeySpec,
    private val closer: Closeable,
) : Closeable {
    private var sent = 0L
    private var received = 0L

    fun send(m: LinkMessage) = sendBytes(m.encode())

    fun receive(): LinkMessage = LinkMessage.decode(receiveBytes())

    @Synchronized
    internal fun sendBytes(plain: ByteArray) {
        val box = cipher(Cipher.ENCRYPT_MODE, sendKey, sent++).doFinal(plain)
        if (box.size > MAX_FRAME) throw IOException("Khung quá dài")
        output.writeInt(box.size)
        output.write(box)
        output.flush()
    }

    internal fun receiveBytes(): ByteArray {
        val n = input.readInt()
        if (n !in TAG_BYTES..MAX_FRAME) throw IOException("Khung sai độ dài")
        val box = ByteArray(n).also { input.readFully(it) }
        return try {
            cipher(Cipher.DECRYPT_MODE, recvKey, received++).doFinal(box)
        } catch (e: java.security.GeneralSecurityException) {
            throw IOException("Khung bị hỏng hoặc bị sửa", e)
        }
    }

    override fun close() = closer.close()

    companion object {
        private const val MAGIC = 0x44414C31   // "DAL1"
        private const val NONCE = 16
        private const val MAC = 32
        private const val TAG_BYTES = 16
        private const val MAX_FRAME = 64 * 1024

        /** Phía điện thoại. */
        fun server(i: InputStream, o: OutputStream, key: ByteArray, closer: Closeable, rnd: SecureRandom = SecureRandom()): SecureLink {
            val din = DataInputStream(i)
            val out = DataOutputStream(o)
            val ns = ByteArray(NONCE).also { rnd.nextBytes(it) }
            out.writeInt(MAGIC); out.write(ns); out.flush()
            if (din.readInt() != MAGIC) throw IOException("Không phải DoorAlert")
            val nc = ByteArray(NONCE).also { din.readFully(it) }
            val proof = ByteArray(MAC).also { din.readFully(it) }
            val ok = MessageDigest.isEqual(proof, mac(key, "client", ns, nc))
            out.writeByte(if (ok) 1 else 0)
            if (!ok) { out.flush(); throw WrongCodeException() }
            out.write(mac(key, "server", ns, nc)); out.flush()
            return SecureLink(din, out, aes(key, "s2c", ns, nc), aes(key, "c2s", ns, nc), closer)
        }

        /** Phía màn xe. */
        fun client(i: InputStream, o: OutputStream, key: ByteArray, closer: Closeable, rnd: SecureRandom = SecureRandom()): SecureLink {
            val din = DataInputStream(i)
            val out = DataOutputStream(o)
            if (din.readInt() != MAGIC) throw IOException("Không phải app điện thoại của DoorAlert")
            val ns = ByteArray(NONCE).also { din.readFully(it) }
            val nc = ByteArray(NONCE).also { rnd.nextBytes(it) }
            out.writeInt(MAGIC); out.write(nc); out.write(mac(key, "client", ns, nc)); out.flush()
            if (din.readByte().toInt() != 1) throw WrongCodeException()
            val proof = ByteArray(MAC).also { din.readFully(it) }
            if (!MessageDigest.isEqual(proof, mac(key, "server", ns, nc))) throw WrongCodeException()
            return SecureLink(din, out, aes(key, "c2s", ns, nc), aes(key, "s2c", ns, nc), closer)
        }

        private fun mac(key: ByteArray, label: String, ns: ByteArray, nc: ByteArray): ByteArray =
            Mac.getInstance("HmacSHA256").run {
                init(SecretKeySpec(key, "HmacSHA256"))
                update(label.toByteArray()); update(ns); update(nc)
                doFinal()
            }

        private fun aes(key: ByteArray, label: String, ns: ByteArray, nc: ByteArray) = SecretKeySpec(mac(key, label, ns, nc), "AES")

        private fun cipher(mode: Int, key: SecretKeySpec, counter: Long): Cipher =
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(mode, key, GCMParameterSpec(128, ByteBuffer.allocate(12).putInt(0).putLong(counter).array()))
            }
    }
}
