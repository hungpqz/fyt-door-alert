package com.fytcan.core

import com.fytcan.core.AppStore.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppStoreTest {
    @Test
    fun catalogParseAndMerge() {
        val body = """{"apps":[
            {"package":"com.example.a","name":"A","version":"https://x/latest/version.json","icon":"🅰️","extra":1},
            {"package":"","name":"hỏng","version":"https://y"},
            {"package":"com.example.b","name":"B","version":"không phải link"}]}"""
        val list = AppStore.parseCatalog(body)!!
        assertEquals(listOf("com.example.a"), list.map { it.pkg })
        assertNull(AppStore.parseCatalog("<html>"))
        assertNull(AppStore.parseCatalog("""{"apps":[]}"""))
        val merged = AppStore.merge(list)
        assertEquals(listOf("com.example.a", "com.fytcan.radio"), merged.map { it.pkg })
        // Danh sách tải về có Radio Việt thì dùng bản tải về (không trùng).
        val radio = AppStore.DEFAULT.first().copy(summary = "mới")
        assertEquals(listOf("mới"), AppStore.merge(listOf(radio)).map { it.summary })
        assertEquals(AppStore.DEFAULT, AppStore.merge(null))
    }

    @Test
    fun versionAndApkUrl() {
        val v = AppStore.parseVersion("""{"versionCode": 1004, "versionName": "1.1.0-b4", "notes": "x", "apk": "RadioViet.apk"}""")!!
        assertEquals(1004L, v.versionCode)
        assertEquals(
            "https://github.com/hungpqz/fyt-radio/releases/download/latest/RadioViet.apk",
            AppStore.apkUrl(AppStore.DEFAULT.first().version, v.apk),
        )
        assertEquals("https://cdn/x.apk", AppStore.apkUrl("https://a/b/version.json", "https://cdn/x.apk"))
        assertNull(AppStore.parseVersion("""{"versionCode": 0, "apk": "a.apk"}"""))
        assertNull(AppStore.parseVersion("rác"))
    }

    @Test
    fun statusAndColor() {
        assertEquals(Status.NOT_INSTALLED, AppStore.status(null, 5))
        assertEquals(Status.UPDATE, AppStore.status(4, 5))
        assertEquals(Status.LATEST, AppStore.status(5, 5))
        assertEquals(Status.LATEST, AppStore.status(6, 5))
        assertEquals(Status.UNKNOWN, AppStore.status(5, null))
        assertEquals(Status.UNKNOWN, AppStore.status(null, null))
        assertEquals(0xFF6D28D9, AppStore.argb("#6D28D9"))
        assertEquals(0x806D28D9, AppStore.argb("806D28D9"))
        assertEquals(0xFF0E7490, AppStore.argb("xyz"))
    }
}
