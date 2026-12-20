package com.fytcan.core.assistant

/**
 * Bảng hướng dẫn lệnh nói cho Xiaozhi (hiện khi gán phím Xiaozhi, giữ nút micro, hoặc trong Cài đặt).
 * Mỗi nhóm ứng với một công cụ trong [CarTools]; câu ví dụ là cách nói tự nhiên, không cần đúng từng chữ.
 */
object XiaozhiGuide {
    data class Group(val title: String, val tool: String, val examples: List<String>)

    val GROUPS = listOf(
        Group("Nhạc", CarTools.PLAY_SONG, listOf("Mở bài Diễm xưa", "Phát nhạc Sơn Tùng", "Mở playlist nhạc Trịnh", "Bài gì đây?")),
        Group("Radio", CarTools.RADIO, listOf("Mở VOV1", "Nghe VOV giao thông", "Mở VOH 99.9", "Mở đài Hà Nội")),
        Group("Tin tức", CarTools.NEWS, listOf("Đọc tin mới nhất", "Có tin gì hôm nay?", "Tin thể thao", "Tin kinh doanh")),
        Group("Điều khiển nhạc", CarTools.MEDIA, listOf("Dừng nhạc", "Phát tiếp", "Bài tiếp", "Bài trước")),
        Group("Âm lượng", CarTools.CHANGE_VOLUME, listOf("To lên", "Nhỏ lại", "Âm lượng 30 phần trăm", "Tắt tiếng / bật tiếng")),
        Group("Dẫn đường", CarTools.NAVIGATE, listOf("Chỉ đường đến Vivo City", "Về nhà", "Đến công ty", "Cây xăng gần đây")),
        Group("Lưu địa chỉ", CarTools.SAVE_PLACE, listOf("Lưu địa chỉ nhà là …", "Lưu địa chỉ công ty là …")),
        Group("Màn hình", CarTools.SCREEN, listOf(
            "Chuyển sang bản đồ", "Chuyển sang nhạc", "Chuyển sang đồng hồ", "Chuyển màn hình",
            "Tắt màn hình (màn tối)", "Về màn chính", "Mở tất cả ứng dụng",
        )),
        Group("Wi-Fi và phát Wi-Fi", CarTools.NETWORK, listOf("Bật wifi", "Tắt wifi", "Phát wifi", "Tắt phát sóng")),
        Group("Điều hòa", CarTools.CLIMATE, listOf("Giảm 2 độ", "Bật điều hòa", "Nóng quá", "Quạt mạnh lên")),
        Group("Xe", CarTools.CAR_STATUS, listOf("Cửa đóng hết chưa?", "Điện áp ắc quy bao nhiêu?", "Nhiệt độ máy?")),
        Group("Ứng dụng", CarTools.OPEN_APP, listOf("Mở YouTube", "Xem video nấu ăn", "Mở camera", "Mở radio")),
    )

    /** Mọi nhóm phải trỏ đúng một công cụ có thật (kiểm trong test). */
    val tools: Set<String> get() = GROUPS.map { it.tool }.toSet()
}
