package com.fytcan.core.assistant

/** Địa điểm đã lưu trong cài đặt, gọi bằng "chỉ đường về nhà / đến công ty / đến trường". */
enum class SavedPlace(val id: String, val labelVi: String) {
    HOME("home", "Nhà"),
    WORK("work", "Công ty"),
    SCHOOL("school", "Trường"),
    ;

    companion object {
        fun parse(s: String?): SavedPlace? {
            val f = Vn.fold(s ?: return null)
            return entries.firstOrNull { it.id == f || Vn.fold(it.labelVi) == f }
                ?: when {
                    f.contains("nha") || f.contains("home") -> HOME
                    f.contains("cong ty") || f.contains("cty") || f.contains("work") || f.contains("office") || f.contains("van phong") -> WORK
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
)
