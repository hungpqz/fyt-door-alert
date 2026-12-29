package com.fytcan.core.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class SecureLinkTest {
    private val none = Closeable { }
    private val note = LinkMessage.Note("1", "Zalo", "com.zing.zalo", "Lan", "", "Tối nay ăn gì? 😀", 1_700_000_000_000)

    private fun sockets(): Pair<Socket, Socket> = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use {
        val c = Socket(it.inetAddress, it.localPort)
        it.accept() to c
    }

    private fun pair(serverKey: ByteArray, clientKey: ByteArray): Pair<SecureLink, SecureLink> {
        val ex = Executors.newSingleThreadExecutor()
        try {
            val (x, y) = sockets()
            val s = ex.submit(Callable { SecureLink.server(x.getInputStream(), x.getOutputStream(), serverKey, x) })
            val c = SecureLink.client(y.getInputStream(), y.getOutputStream(), clientKey, y)
            return s.get(5, TimeUnit.SECONDS) to c
        } finally { ex.shutdown() }
    }

    @Test fun haiChieu() {
        val k = LinkSpec.deriveKey("123456789012")
        val (phone, car) = pair(k, k)
        phone.send(note); phone.send(LinkMessage.Ping); car.send(LinkMessage.Pong)
        assertEquals(note, car.receive())
        assertEquals(LinkMessage.Ping, car.receive())
        assertEquals(LinkMessage.Pong, phone.receive())
    }

    @Test(expected = WrongCodeException::class) fun saiMa() {
        pair(ByteArray(32) { 1 }, ByteArray(32) { 2 })
    }

    @Test fun suaKhungThiBiTuChoi() {
        val key = ByteArray(32) { 5 }
        // Ghi lại phía điện thoại gửi, sửa một bit trong khung cuối.
        val a = PipedInputStream(65536); val aOut = PipedOutputStream(a)
        val b = PipedInputStream(65536); val bOut = PipedOutputStream(b)
        val ex = Executors.newSingleThreadExecutor()
        val tamper = object : OutputStream() {
            var on = false
            override fun write(x: Int) = bOut.write(x)
            override fun write(buf: ByteArray, off: Int, len: Int) {
                val c = buf.copyOfRange(off, off + len)
                if (on && len > 8) c[3] = (c[3].toInt() xor 1).toByte()
                bOut.write(c)
            }
        }
        val s = ex.submit(Callable { SecureLink.server(a, tamper, key, none) })
        val car = SecureLink.client(b, aOut, key, none)
        val phone = s.get(5, TimeUnit.SECONDS)
        tamper.on = true
        phone.send(note)
        try { car.receive(); fail("phải từ chối") } catch (e: IOException) { }
        ex.shutdown()
    }

    /** Vectơ chuẩn: PHẢI giống hệt ở repo zalo-bt-call và fyt-door-alert. Đổi là hai app hết nói chuyện được. */
    @Test fun vectoChuan() {
        assertEquals(VECTOR_KEY, hex(LinkSpec.deriveKey("123456789012")))
        // Kịch bản phía xe cố định: chạy máy chủ với số ngẫu nhiên cố định, máy khách tính sẵn.
        val key = LinkSpec.deriveKey("123456789012")
        val a = PipedInputStream(65536); val aOut = PipedOutputStream(a)
        val b = PipedInputStream(65536); val bOut = PipedOutputStream(b)
        val rec = ByteArrayOutputStream()
        val tee = object : OutputStream() { override fun write(x: Int) { rec.write(x); bOut.write(x) } }
        val ex = Executors.newSingleThreadExecutor()
        val s = ex.submit(Callable { SecureLink.server(a, tee, key, none, Fixed(7)) })
        SecureLink.client(b, aOut, key, none, Fixed(9))
        s.get(5, TimeUnit.SECONDS).send(note)
        ex.shutdown()
        val sha = java.security.MessageDigest.getInstance("SHA-256").digest(rec.toByteArray())
        assertEquals(VECTOR_STREAM, hex(sha))
    }

    @Test fun maHoaBanTin() {
        assertEquals(note, LinkMessage.decode(note.encode()))
        assertEquals(LinkMessage.Unknown, LinkMessage.decode(byteArrayOf(99, 0)))
        val long = note.copy(text = "a".repeat(9_000))
        assertEquals(LinkMessage.MAX_TEXT, (LinkMessage.decode(long.encode()) as LinkMessage.Note).text.length)
        try { LinkMessage.decode(byteArrayOf(1, 1, 127, 0, 0, 0)); fail() } catch (e: IOException) { }
    }

    @Test fun banTinCuocGoi() {
        val c = LinkMessage.Call(LinkMessage.CALL_RINGING, "Mẹ", 42)
        assertEquals(c, LinkMessage.decode(c.encode()))
        val a = LinkMessage.CallAction(LinkMessage.ACT_ANSWER)
        assertEquals(a, LinkMessage.decode(a.encode()))
    }

    @Test fun maGhepNoi() {
        assertEquals("123456789012", LinkSpec.normalizeCode("1234 5678-9012"))
        assertNull(LinkSpec.normalizeCode("1234"))
        assertEquals("1234 5678 9012", LinkSpec.formatCode("123456789012"))
        assertTrue(LinkSpec.newCode().matches(Regex("\\d{12}")))
    }

    private class Fixed(private val v: Byte) : SecureRandom() {
        override fun nextBytes(b: ByteArray) = b.fill(v)
    }

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    private companion object {
        const val VECTOR_KEY = "1d4db7be1ab3baa555f99433c442031e085051a81ae915b06576d5ec1396d7ef"
        const val VECTOR_STREAM = "d74434701b88dab6c923d4ff66d481a4b2389eb49caccf9aa447f1b69608b598"
    }
}
