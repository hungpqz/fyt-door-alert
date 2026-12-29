package com.fytcan.core.assistant

/** Địa điểm đã lưu trong cài đặt, gọi bằng "chỉ đường về nhà / đến công ty / đến trường". */
enum class SavedPlace(val id: String, val labelVi: String, val mapsLabel: String?) {
    // Google Maps hiểu "Home"/"Work" trong google.navigation:q= là Nhà riêng/Cơ quan đã lưu trong tài khoản.
    HOME("home", "Nhà", "Home"),
    WORK("work", "Công ty", "Work"),
    // Maps không có nhãn chuẩn cho trường: tìm theo tên nhãn tự đặt "Trường" (có thể không ra).
    SCHOOL("school", "Trường", null),
    ;

    /**
     * Đích chỉ đường: địa chỉ nhập tay trong app (nếu có) thắng, không thì dùng nhãn đã lưu trong Google Maps.
     * null = không có cách nào.
     */
    fun navTarget(manual: String?): String? = manual?.trim()?.takeIf { it.isNotEmpty() } ?: mapsLabel

    companion object {
        fun parse(s: String?): SavedPlace? {
            val f = Vn.fold(s ?: return null)
            return entries.firstOrNull { it.id == f || Vn.fold(it.labelVi) == f }
                ?: when {
                    f.contains("nha") || f.contains("home") -> HOME
                    f.contains("cong ty") || f.contains("cty") || f.contains("work") || f.contains("office") || f.contains("van phong") || f.contains("co quan") -> WORK
                    f.contains("truong") || f.contains("school") -> SCHOOL
                    else -> null
                }
        }
    }
}

/**
 * Lệnh tùy chỉnh: người dùng nói [phrase] (vd "mở camera hành trình") thì mở app [packageName].
 * [appLabel] chỉ để hiển thị.
 */
data class CustomCommand(val phrase: String, val packageName: String, val appLabel: String)

/** App cài trên màn (tên hiển thị + gói), dùng để tìm app theo tên nói ra. */
data class InstalledApp(val label: String, val packageName: String)

/** Cấu hình trợ lý mà phần thực thi lệnh cần. */
data class AssistantConfig(
    val places: Map<SavedPlace, String> = emptyMap(),
    val custom: List<CustomCommand> = emptyList(),
    /** Tên các nút Phát nhanh trên màn chính (để AI gọi "bật Nhạc Trịnh"). */
    val quick: List<String> = emptyList(),
    /** Mức cao nhất của thanh âm lượng màn (FYT thường 40) để AI hiểu "âm lượng 20". */
    val volumeMax: Int = 40,
)
