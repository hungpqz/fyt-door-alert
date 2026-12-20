package com.fytcan.core.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioNewsTest {
    @Test
    fun matchStations() {
        assertEquals("vov1", Radio.match("mở VOV1")?.id)
        assertEquals("vov1", Radio.match("nghe đài tiếng nói Việt Nam")?.id)
        assertEquals("voh956", Radio.match("bật VOH 95.6")?.id)
        assertEquals("voh999", Radio.match("mở đài VOH")?.id)
        assertEquals("vovgt_hcm", Radio.match("mở VOV giao thông")?.id)
        assertEquals("vovgt_hn", Radio.match("VOV giao thông Hà Nội")?.id)
        assertEquals("hanoi90", Radio.match("đài Hà Nội")?.id)
        assertNull(Radio.match("mở nhạc Trịnh"))
        assertEquals("vov5", Radio.match("mở VOV5")?.id)
        assertEquals("vovmekong", Radio.match("nghe Mekong FM")?.id)
        assertEquals("https://stream.vovmedia.vn/vov-1", Radio.STATIONS.first().urls.first())
        assertTrue(Radio.STATIONS.first().urls.last().endsWith("playlist.m3u8"))
    }

    @Test
    fun newsTopics() {
        assertEquals("tin-moi-nhat", News.topic(null))
        assertEquals("the-thao", News.topic("tin thể thao"))
        assertEquals("kinh-doanh", News.topic("giá vàng hôm nay"))
        assertEquals("so-hoa", News.topic("so-hoa"))
    }

    @Test
    fun parseRss() {
        val xml = """<rss><channel><title>x</title>
            <item><title><![CDATA[Giá xăng giảm từ chiều nay]]></title>
            <description><![CDATA[<a href="x"><img src="y"></a></br>Giá xăng RON95 giảm 500 đồng mỗi lít &amp; dầu tăng nhẹ.]]></description>
            <pubDate>Sun, 20 Dec 2026 15:00:00 +0700</pubDate></item>
            <item><title>Tin hai</title><description>Tóm tắt hai</description></item>
            </channel></rss>"""
        val items = News.parse(xml)
        assertEquals(2, items.size)
        assertEquals("Giá xăng giảm từ chiều nay", items[0].title)
        assertEquals("Giá xăng RON95 giảm 500 đồng mỗi lít & dầu tăng nhẹ.", items[0].summary)
        val text = News.forAssistant("mới nhất", items)
        assertTrue(text.contains("1. Giá xăng giảm") && text.contains("2. Tin hai — Tóm tắt hai"))
    }
}
