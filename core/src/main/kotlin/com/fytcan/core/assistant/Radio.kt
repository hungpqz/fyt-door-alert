package com.fytcan.core.assistant

/**
 * Kênh radio trực tuyến miễn phí (VOV, VOH, Hà Nội). [url] = link phát chính thức đã biết;
 * null thì app tra link qua Radio Browser (thư mục radio cộng đồng) theo [search] rồi nhớ lại.
 * [aliases] = cách người dùng hay gọi (đã bỏ dấu, chữ thường) để Xiaozhi / phím tìm đúng kênh.
 */
data class RadioStation(
    val id: String,
    val name: String,
    val city: String,
    val search: String,
    val aliases: List<String>,
    val url: String? = null,
)

object Radio {
    val STATIONS = listOf(
        RadioStation("vov1", "VOV1 Thời sự", "Hà Nội", "VOV1",
            listOf("vov1", "vov 1", "vov mot", "thoi su", "tieng noi viet nam"),
            "https://str.vov.gov.vn/vovlive/vov1vov5Vietnamese.sdp_aac/playlist.m3u8"),
        RadioStation("vov2", "VOV2 Văn hóa", "Hà Nội", "VOV2", listOf("vov2", "vov 2", "vov hai")),
        RadioStation("vov3", "VOV3 Âm nhạc", "Hà Nội", "VOV3", listOf("vov3", "vov 3", "vov ba", "vov am nhac")),
        RadioStation("vovgt_hn", "VOV Giao thông Hà Nội", "Hà Nội", "VOV Giao thông Hà Nội",
            listOf("vov giao thong ha noi", "giao thong ha noi", "vovgt ha noi", "91 fm", "91")),
        RadioStation("vovgt_hcm", "VOV Giao thông TP.HCM", "TP.HCM", "VOVGT TP Hồ Chí Minh",
            listOf("vov giao thong", "vovgt", "giao thong sai gon", "giao thong ho chi minh", "giao thong tphcm", "91.0")),
        RadioStation("voh999", "VOH FM 99.9", "TP.HCM", "VOH FM 99.9",
            listOf("voh", "voh 99.9", "99.9", "99 9", "lan song xanh", "voh fm")),
        RadioStation("voh956", "VOH FM 95.6", "TP.HCM", "VOH FM 95.6", listOf("voh 95.6", "95.6", "95 6")),
        RadioStation("voh877", "VOH FM 87.7", "TP.HCM", "VOH FM 87.7", listOf("voh 87.7", "87.7", "87 7")),
        RadioStation("voh610", "VOH AM 610", "TP.HCM", "VOH AM 610", listOf("voh am", "am 610", "610")),
        RadioStation("hanoi90", "Hà Nội FM 90", "Hà Nội", "Hanoi FM 90",
            listOf("ha noi fm", "dai ha noi", "fm 90", "joy fm", "ha noi 90")),
    )

    /**
     * Tìm kênh theo câu nói. Ưu tiên khớp nguyên cụm dài nhất (để "voh 95.6" không rơi vào "voh").
     * "giao thông" không nói thành phố → kênh TP.HCM (người dùng ở Sài Gòn) trừ khi có "hà nội".
     */
    fun match(spoken: String): RadioStation? {
        val s = Vn.fold(spoken).replace(Regex("[^a-z0-9. ]"), " ").replace(Regex("\\s+"), " ").trim()
        if (s.isEmpty()) return null
        var best: RadioStation? = null
        var bestLen = 0
        for (st in STATIONS) for (a in st.aliases) {
            if (a.length > bestLen && Regex("(^| )" + Regex.escape(a) + "( |$)").containsMatchIn(s)) {
                best = st; bestLen = a.length
            }
        }
        return best
    }

    /** Tên các kênh để báo cho AI biết có những kênh nào. */
    fun names(): String = STATIONS.joinToString { it.name }
}
