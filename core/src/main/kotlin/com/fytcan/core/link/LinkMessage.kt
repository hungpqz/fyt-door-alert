package com.fytcan.core.link

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

/**
 * Các bản tin chạy trong [SecureLink]. FILE NÀY CÓ HAI BẢN GIỐNG HỆT (xem LinkSpec).
 * Mã hóa: 1 byte loại, 1 byte số trường, mỗi trường = độ dài (int) + UTF-8.
 * Bản sau chỉ được THÊM trường ở cuối: bên cũ bỏ qua trường lạ và loại lạ.
 */
sealed interface LinkMessage {
    /** Một tin nhắn cần đọc. [group] rỗng = chat riêng. */
    data class Note(
        val id: String, val app: String, val pkg: String,
        val sender: String, val group: String, val text: String, val timeMs: Long,
    ) : LinkMessage

    /**
     * Điện thoại → xe: trạng thái cuộc gọi Zalo (thêm 2026-12-29). [state]: "ringing" (đến, đang đổ chuông),
     * "dialing" (đang gọi đi), "active" (đang nói), "none" (hết). [name]: tên người gọi theo thông báo Zalo.
     */
    data class Call(val state: String, val name: String, val timeMs: Long) : LinkMessage

    /** Xe → điện thoại: người dùng bấm trên màn xe. [action]: "answer", "reject", "hangup". */
    data class CallAction(val action: String) : LinkMessage

    data object Ping : LinkMessage
    data object Pong : LinkMessage
    /** Loại của bản mới hơn: bỏ qua. */
    data object Unknown : LinkMessage

    fun encode(): ByteArray {
        val (type, fields) = when (this) {
            is Note -> 1 to listOf(id, app, pkg, sender, group, text.take(MAX_TEXT), timeMs.toString())
            Ping -> 2 to emptyList()
            Pong -> 3 to emptyList()
            is Call -> 4 to listOf(state, name.take(MAX_NAME), timeMs.toString())
            is CallAction -> 5 to listOf(action)
            Unknown -> 0 to emptyList()
        }
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).apply {
            writeByte(type); writeByte(fields.size)
            for (f in fields) { val b = f.toByteArray(); writeInt(b.size); write(b) }
        }
        return bytes.toByteArray()
    }

    companion object {
        const val MAX_TEXT = 2_000
        const val MAX_NAME = 80
        const val CALL_RINGING = "ringing"
        const val CALL_DIALING = "dialing"
        const val CALL_ACTIVE = "active"
        const val CALL_NONE = "none"
        const val ACT_ANSWER = "answer"
        const val ACT_REJECT = "reject"
        const val ACT_HANGUP = "hangup"

        fun decode(b: ByteArray): LinkMessage {
            val d = DataInputStream(ByteArrayInputStream(b))
            val type = d.readUnsignedByte()
            val f = List(d.readUnsignedByte()) {
                val n = d.readInt()
                if (n < 0 || n > d.available()) throw IOException("Trường sai độ dài")
                String(ByteArray(n).also { a -> d.readFully(a) })
            }
            return when (type) {
                1 -> if (f.size < 7) throw IOException("Thiếu trường")
                else Note(f[0], f[1], f[2], f[3], f[4], f[5], f[6].toLongOrNull() ?: 0)
                2 -> Ping
                3 -> Pong
                4 -> if (f.size < 3) throw IOException("Thiếu trường") else Call(f[0], f[1], f[2].toLongOrNull() ?: 0)
                5 -> if (f.isEmpty()) throw IOException("Thiếu trường") else CallAction(f[0])
                else -> Unknown
            }
        }
    }
}
