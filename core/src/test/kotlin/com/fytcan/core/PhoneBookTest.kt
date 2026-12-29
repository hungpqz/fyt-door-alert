package com.fytcan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneBookTest {
    private val a = "111122223333"
    private val b = "444455556666"

    @Test fun luuVaDocLai() {
        val l = listOf(PairedPhone("1", "Phạm", a, "AA:BB", "Xiaomi"), PairedPhone("2", "Vợ", b))
        assertEquals(l, PhoneBook.decode(PhoneBook.encode(l)))
    }

    @Test fun boMucHongVaTrungMa() {
        val s = """[{"id":"1","name":"A","code":"$a"},{"id":"2","code":"123"},{"id":"3","name":"C","code":"$a"},5]"""
        assertEquals(listOf(PairedPhone("1", "A", a)), PhoneBook.decode(s))
        assertEquals(emptyList<PairedPhone>(), PhoneBook.decode("không phải json"))
    }

    @Test fun chuyenTuBanMotMay() {
        assertEquals(listOf(PairedPhone(a, "Xiaomi", a, "AA", "Xiaomi")), PhoneBook.migrate(a, "AA", "Xiaomi"))
        assertEquals("Điện thoại 1", PhoneBook.migrate(a, null, null)[0].name)
        assertEquals(emptyList<PairedPhone>(), PhoneBook.migrate(null, "AA", "X"))
    }

    @Test fun themTrungMaThiDoiTen() {
        val l = PhoneBook.add(emptyList(), "", a, "x")!!
        assertEquals("Điện thoại 1", l[0].name)
        val l2 = PhoneBook.add(l, "Phạm", a, "y")!!
        assertEquals(1, l2.size); assertEquals("Phạm", l2[0].name)
        val l3 = PhoneBook.add(l2, "", b, "z")!!
        assertEquals("Điện thoại 2", l3[1].name)
    }

    @Test fun toiDaNamMay() {
        var l = emptyList<PairedPhone>()
        for (i in 0 until PhoneBook.MAX) l = PhoneBook.add(l, "", "00000000000$i", "$i")!!
        assertNull(PhoneBook.add(l, "", "999999999999", "x"))
    }
}
