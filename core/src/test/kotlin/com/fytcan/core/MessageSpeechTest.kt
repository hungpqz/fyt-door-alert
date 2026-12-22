package com.fytcan.core

import com.fytcan.core.link.LinkMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageSpeechTest {
    private fun note(text: String, sender: String = "Lan", group: String = "", id: String = "1") =
        LinkMessage.Note(id, "Zalo", "com.zing.zalo", sender, group, text, 0)

    @Test fun cauDoc() {
        assertEquals("Zalo. Lan nhắn: Tối nay về sớm nhé", MessageSpeech.phrase(note("Tối nay về sớm nhé 😀❤️"), ReadMode.FULL))
        assertEquals("Zalo. Lan trong nhóm Gia đình nhắn: ok", MessageSpeech.phrase(note("ok", group = "Gia đình"), ReadMode.FULL))
        assertEquals("Zalo. Có đơn mới", MessageSpeech.phrase(note("Có đơn mới", sender = ""), ReadMode.FULL))
    }

    @Test fun khongCoNoiDungThiKhongDoc() {
        assertNull(MessageSpeech.phrase(note("😀😀"), ReadMode.FULL))
        assertNull(MessageSpeech.phrase(note("  \n "), ReadMode.SENDER))
        assertNull(MessageSpeech.phrase(note("..."), ReadMode.FULL))
    }

    @Test fun nhanTiep() {
        val a = note("một"); val b = note("hai", id = "2")
        assertEquals("Nhắn tiếp: hai", MessageSpeech.phrase(b, ReadMode.FULL, a))
        assertNull(MessageSpeech.phrase(b, ReadMode.SENDER, a))
        assertEquals("Zalo. Nam nhắn: hai", MessageSpeech.phrase(b.copy(sender = "Nam"), ReadMode.FULL, a))
    }

    @Test fun riengTu() {
        val s = MessageSpeech.phrase(note("bí mật"), ReadMode.SENDER)!!
        assertEquals("Zalo. Lan nhắn tin", s)
    }

    @Test fun lamSach() {
        assertEquals("xem đường link nhé", MessageSpeech.clean("xem https://a.vn/x?y=1 nhé"))
        assertEquals("aloo 1000000", MessageSpeech.clean("aloooooo 1000000"))
        // Chữ Việt dạng tổ hợp (dấu rời) không bị mất dấu.
        assertEquals("tiê\u0301ng", MessageSpeech.clean("tiê\u0301ng"))
    }

    @Test fun tinDaiBiCat() {
        val s = MessageSpeech.phrase(note("xin chào ".repeat(100)), ReadMode.FULL)!!
        assertTrue(s.length < 400)
        assertTrue(s.endsWith("xem trên điện thoại"))
    }

    @Test fun hangDoi() {
        val q = ReadQueue(max = 2, staleMs = 1_000)
        assertTrue(q.add(note("a", id = "1"), 0))
        assertFalse(q.add(note("a", id = "1"), 0))
        q.add(note("b", id = "2"), 0); q.add(note("c", id = "3"), 500)
        assertEquals("b", q.next(600)!!.text)
        assertEquals("c", q.next(600)!!.text)
        assertNull(q.next(600))
        q.add(note("d", id = "4"), 0)
        assertNull(q.next(5_000))
    }
}
