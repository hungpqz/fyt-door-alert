package com.fytcan.core

/**
 * Logic thuần cho màn HOME (launcher): mức xăng + cảnh báo, ô dock, lưới widget, màn tối tự bật.
 * Không phụ thuộc Android để test được trên máy tính.
 */

/** Bậc màu thanh nhiên liệu, từ đầy tới cạn. */
enum class FuelBand { GREEN, YELLOW, ORANGE, RED }

object Fuel {
    const val WARN_PCT = 10.0
    const val WARN2_PCT = 5.0
    /** Chỉ coi là đã đổ xăng (cho cảnh báo lại) khi lên trên mức này: tránh nháy quanh 10 %. */
    const val RESET_PCT = 15.0

    fun band(pct: Double): FuelBand = when {
        pct >= 50 -> FuelBand.GREEN
        pct >= 25 -> FuelBand.YELLOW
        pct >= WARN_PCT -> FuelBand.ORANGE
        else -> FuelBand.RED
    }

    fun speech(pct: Double): String = "Sắp hết xăng, còn ${pct.toInt()} phần trăm"
}

/**
 * Làm mượt mức xăng: lấy trung vị các mẫu trong [windowMs] gần nhất, để xăng sóng sánh khi
 * phanh, vào cua không làm số nhảy và không bật nhầm cảnh báo.
 */
class FuelSmoother(private val windowMs: Long = 30_000) {
    private val samples = ArrayDeque<Pair<Long, Double>>()

    fun add(pct: Double, nowMs: Long): Double {
        samples.addLast(nowMs to pct)
        while (samples.isNotEmpty() && nowMs - samples.first().first > windowMs) samples.removeFirst()
        val sorted = samples.map { it.second }.sorted()
        val n = sorted.size
        return if (n % 2 == 1) sorted[n / 2] else (sorted[n / 2 - 1] + sorted[n / 2]) / 2
    }

    fun clear() = samples.clear()
}

/**
 * Cảnh báo xăng thấp: nói một lần khi xuống dưới 10 %, nói lại khi dưới 5 %.
 * Chỉ bắt đầu lại khi mức lên trên 15 % (đã đổ xăng).
 */
class FuelWarner {
    /** 0 chưa cảnh báo, 1 đã báo mức 10 %, 2 đã báo mức 5 %. */
    var stage = 0
        private set

    /** Trả về câu cần đọc (null = không đọc). [pct] nên là số đã làm mượt. */
    fun update(pct: Double): String? {
        if (pct > Fuel.RESET_PCT) { stage = 0; return null }
        if (pct < Fuel.WARN2_PCT && stage < 2) { stage = 2; return Fuel.speech(pct) }
        if (pct < Fuel.WARN_PCT && stage < 1) { stage = 1; return Fuel.speech(pct) }
        return null
    }

    /** Đang trong vùng cảnh báo (hiện băng đỏ). */
    fun active(pct: Double) = pct < Fuel.WARN_PCT
}

/**
 * Một ô dock. Lưu dạng chuỗi:
 * - "" ô trống
 * - "all" mở ngăn Tất cả app
 * - "pkg:a|b|c" app đầu tiên đã cài trong danh sách (để mặc định chạy được trên nhiều bản FYT)
 */
sealed class DockSlot {
    object Empty : DockSlot()
    object AllApps : DockSlot()
    data class App(val packages: List<String>) : DockSlot()

    fun encode(): String = when (this) {
        Empty -> ""
        AllApps -> "all"
        is App -> "pkg:" + packages.joinToString("|")
    }

    companion object {
        fun parse(s: String?): DockSlot = when {
            s.isNullOrBlank() -> Empty
            s == "all" -> AllApps
            s.startsWith("pkg:") -> s.removePrefix("pkg:").split('|').filter { it.isNotBlank() }
                .let { if (it.isEmpty()) Empty else App(it) }
            else -> Empty
        }
    }
}

object Dock {
    const val SIZE = 8 // 4 trái + 4 phải
    const val MAPS = "com.google.android.apps.maps"
    const val YT_MUSIC = "com.google.android.apps.youtube.music"
    const val YOUTUBE = "com.google.android.youtube"

    /**
     * Mặc định (2026-12-29): 4 ô đầu (cũng là 4 app nhanh của bố cục Gọn) = Maps, YouTube, Bluetooth, Radio;
     * rồi YouTube Music, Camera, Cài đặt màn, Tất cả app. YouTube Music đã ở ô giữa nên không cần ô nhanh.
     */
    val DEFAULT: List<DockSlot> = listOf(
        DockSlot.App(listOf(MAPS)),
        DockSlot.App(listOf(YOUTUBE)),
        DockSlot.App(listOf("com.syu.bt", "com.syu.btphone", "com.android.dialer")),
        DockSlot.App(listOf("com.syu.radio")),
        DockSlot.App(listOf(YT_MUSIC)),
        DockSlot.App(listOf("com.syu.camera360", "com.syu.dvr", "com.syu.camera", "com.android.camera2")),
        DockSlot.App(listOf("com.syu.settings", "com.android.settings")),
        DockSlot.AllApps,
    )

    /** Mặc định cũ (trước 2026-12-29): ai chưa sửa dock thì đổi sang mặc định mới. */
    private val OLD_DEFAULT: List<DockSlot> = listOf(DEFAULT[0], DEFAULT[4], DEFAULT[2], DEFAULT[3], DEFAULT[1]) + DEFAULT.drop(5)

    fun encode(slots: List<DockSlot>): String = slots.joinToString(";") { it.encode() }

    fun decode(s: String?): List<DockSlot> {
        if (s == null || s == encode(OLD_DEFAULT)) return DEFAULT
        val parts = s.split(';').map { DockSlot.parse(it) }
        return List(SIZE) { parts.getOrElse(it) { DockSlot.Empty } }
    }

    /** Gói đầu tiên trong ô đã cài trên máy (null = chưa có app nào). */
    fun resolve(slot: DockSlot, installed: (String) -> Boolean): String? =
        (slot as? DockSlot.App)?.packages?.firstOrNull(installed)
}

/** Loại ô trong lưới widget. */
enum class CellKind { APP_WIDGET, NAV_SHORTCUTS, MUSIC_HINT, MAPS_HINT }

/** Một widget đặt trên lưới: [id] là appWidgetId với APP_WIDGET, số âm với ô có sẵn của DoorAlert. */
data class WidgetCell(val kind: CellKind, val id: Int, val x: Int, val y: Int, val w: Int, val h: Int) {
    fun overlaps(o: WidgetCell) = x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h
    fun cells() = (x until x + w).flatMap { cx -> (y until y + h).map { cy -> cx to cy } }

    fun encode() = "${kind.name},$id,$x,$y,$w,$h"

    companion object {
        fun parse(s: String): WidgetCell? = runCatching {
            val p = s.split(',')
            WidgetCell(CellKind.valueOf(p[0]), p[1].toInt(), p[2].toInt(), p[3].toInt(), p[4].toInt(), p[5].toInt())
        }.getOrNull()
    }
}

/** Lưới widget 4 cột × 3 hàng bên phải màn chính. */
class WidgetGrid(val cols: Int = COLS, val rows: Int = ROWS, cells: List<WidgetCell> = DEFAULT) {
    var cells: List<WidgetCell> = cells.filter { fits(it) }
        private set

    fun fits(c: WidgetCell) = c.w >= 1 && c.h >= 1 && c.x >= 0 && c.y >= 0 && c.x + c.w <= cols && c.y + c.h <= rows

    private fun free(c: WidgetCell, ignoreId: Int? = null) =
        fits(c) && cells.none { it.id != ignoreId && it.overlaps(c) }

    /** Chỗ trống đầu tiên (trên xuống, trái sang) cho ô cỡ w×h; thu nhỏ dần nếu không vừa. */
    fun findSpot(w: Int, h: Int): Pair<Int, Int>? {
        for (y in 0 until rows) for (x in 0 until cols) {
            if (free(WidgetCell(CellKind.APP_WIDGET, Int.MIN_VALUE, x, y, w, h))) return x to y
        }
        return null
    }

    /** Thêm widget; trả về ô đã đặt hoặc null nếu hết chỗ (cả khi đã thu về 1×1). */
    fun add(kind: CellKind, id: Int, w: Int, h: Int): WidgetCell? {
        // Giữ bề ngang trước (widget nhạc một dòng cần đủ rộng), bớt chiều cao trước khi bớt bề ngang.
        for (ch in h.coerceIn(1, rows) downTo 1) for (cw in w.coerceIn(1, cols) downTo 1) {
            findSpot(cw, ch)?.let { (x, y) ->
                val c = WidgetCell(kind, id, x, y, cw, ch)
                cells = cells + c
                return c
            }
        }
        return null
    }

    fun remove(id: Int) { cells = cells.filter { it.id != id } }

    /** Đặt một ô có sẵn vào đúng chỗ của nó nếu còn trống (dùng khi thêm ô mặc định mới cho người đã có lưới). */
    fun addIfFree(c: WidgetCell): Boolean {
        if (cells.any { it.id == c.id } || !free(c)) return false
        cells = cells + c
        return true
    }

    /** Dời / đổi cỡ: chỉ nhận khi vẫn trong lưới và không đè ô khác. */
    fun change(id: Int, dx: Int = 0, dy: Int = 0, dw: Int = 0, dh: Int = 0): Boolean {
        val c = cells.firstOrNull { it.id == id } ?: return false
        val n = c.copy(x = c.x + dx, y = c.y + dy, w = c.w + dw, h = c.h + dh)
        if (!free(n, ignoreId = id)) return false
        cells = cells.map { if (it.id == id) n else it }
        return true
    }

    fun encode() = cells.joinToString(";") { it.encode() }

    companion object {
        const val COLS = 4
        const val ROWS = 3
        const val NAV_ID = -1
        const val MUSIC_HINT_ID = -2
        const val MAPS_HINT_ID = -3
        val MAPS_HINT = WidgetCell(CellKind.MAPS_HINT, MAPS_HINT_ID, 2, 1, 2, 2)

        /** Bản nháp: nhạc một dòng trên cùng, lối tắt dẫn đường 2×2, bên phải là chỗ widget Google Maps 2×2. */
        val DEFAULT = listOf(
            WidgetCell(CellKind.MUSIC_HINT, MUSIC_HINT_ID, 0, 0, 4, 1),
            WidgetCell(CellKind.NAV_SHORTCUTS, NAV_ID, 0, 1, 2, 2),
            MAPS_HINT,
        )

        fun decode(s: String?): WidgetGrid =
            if (s == null) WidgetGrid() else WidgetGrid(cells = s.split(';').mapNotNull { WidgetCell.parse(it) })

        /** Số ô cần cho widget có cỡ tối thiểu minDp trên ô cỡ cellDp (công thức gần đúng của Android). */
        fun span(minDp: Int, cellDp: Int, max: Int): Int =
            if (cellDp <= 0) 1 else ((minDp + cellDp - 1) / cellDp).coerceIn(1, max)
    }
}

/** Màn tối tự bật sau [timeoutMin] phút không chạm (0 = tắt tính năng). */
object NightAuto {
    fun shouldEnter(timeoutMin: Int, lastTouchMs: Long, nowMs: Long): Boolean =
        timeoutMin > 0 && nowMs - lastTouchMs >= timeoutMin * 60_000L
}

/** Widget có vừa vùng trên màn chính không (mọi số theo dp hệ thống). */
object WidgetFit {
    enum class Result(val labelVi: String) { FITS("vừa"), TOO_WIDE("quá rộng"), TOO_TALL("quá cao"), TOO_BIG("quá to") }

    fun check(minW: Int, minH: Int, zoneW: Int, zoneH: Int): Result {
        val w = minW > zoneW
        val h = minH > zoneH
        return when {
            w && h -> Result.TOO_BIG
            w -> Result.TOO_WIDE
            h -> Result.TOO_TALL
            else -> Result.FITS
        }
    }
}
