package com.fytcan.dooralert.launcher

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color

/**
 * Icon nét mảnh (lưới 24, nét 2) vẽ từ chuỗi path SVG, giống bản nháp đã duyệt.
 * Không cần thư viện icon ngoài. Màu đặt bằng tint của Icon().
 */
object LIcons {
    private fun circle(cx: Float, cy: Float, r: Float) =
        "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

    private fun rect(x: Float, y: Float, w: Float, h: Float, r: Float) =
        "M${x + r} ${y}h${w - 2 * r}a$r $r 0 0 1 $r ${r}v${h - 2 * r}a$r $r 0 0 1 ${-r} ${r}h${-(w - 2 * r)}" +
            "a$r $r 0 0 1 ${-r} ${-r}v${-(h - 2 * r)}a$r $r 0 0 1 $r ${-r}z"

    private fun icon(name: String, vararg paths: String): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (d in paths) {
            b.addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return b.build()
    }

    val Snow = icon("snow", "M12 2v20M4.9 6.5l14.2 11M19.1 6.5 4.9 17.5", "M9 4l3 2 3-2M9 20l3-2 3 2")
    val Fan = icon("fan", circle(12f, 12f, 2f),
        "M12 10c0-4 1-7 4-7 2 0 3 2 1 4l-3 3M14 12c4 0 7 1 7 4 0 2-2 3-4 1l-3-3M12 14c0 4-1 7-4 7-2 0-3-2-1-4l3-3M10 12c-4 0-7-1-7-4 0-2 2-3 4-1l3 3")
    val Outside = icon("outside", "M7 13.5V4a2 2 0 0 1 4 0v9.5a3.5 3.5 0 1 1-4 0z", circle(18f, 8f, 2.5f),
        "M18 3v1M18 12v1M22 8h-1M15 8h-1")
    val Coolant = icon("coolant", "M12 3v10M12 4h4M12 7h3M12 10h4", circle(12f, 15f, 2.5f),
        "M3 21c1.5 0 1.5-1 3-1s1.5 1 3 1 1.5-1 3-1 1.5 1 3 1 1.5-1 3-1 1.5 1 3 1")
    val Fuel = icon("fuel", "M4 21V5a2 2 0 0 1 2-2h6a2 2 0 0 1 2 2v16M3 21h12M4 10h10",
        "M14 8l3 0 2 2v7a1.5 1.5 0 0 1-3 0v-3h-2")
    val Battery = icon("batt", rect(3f, 7f, 18f, 12f, 2f), "M7 7V5h3v2M14 7V5h3v2M7 13h3M15.5 11.5v3M14 13h3")
    val Play = icon("play", "M7 4l13 8-13 8z")
    val Pause = icon("pause", "M8 5v14M16 5v14")
    val Prev = icon("prev", "M19 20 9 12l10-8zM5 19V5")
    val Next = icon("next", "M5 4l10 8-10 8zM19 5v14")
    val Moon = icon("moon", "M21 12.8A9 9 0 1 1 11.2 3a7 7 0 0 0 9.8 9.8z")
    val Gear = icon("gear", circle(12f, 12f, 3f),
        "M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z")
    /** Trợ giúp: vòng tròn có dấu hỏi. */
    val Help = icon("help", circle(12f, 12f, 10f), "M9.5 9a2.5 2.5 0 1 1 3.5 2.3c-.6.3-1 .9-1 1.6v.6", "M12 17h.01")
    val Mic = icon("mic", rect(9f, 2f, 6f, 12f, 3f), "M5 10a7 7 0 0 0 14 0M12 17v4M8 21h8")
    val Nav = icon("nav", "M3 11 22 2l-9 19-2-8-8-2z")
    val Home = icon("home", "M3 10l9-7 9 7v10a1 1 0 0 1-1 1h-5v-7h-6v7H4a1 1 0 0 1-1-1z")
    /** Mũ tốt nghiệp: ô "Trường". */
    val School = icon("school", "M2 9l10-5 10 5-10 5z", "M6 11v5c3 2.5 9 2.5 12 0v-5", "M22 9v6")
    val Plus = icon("plus", "M12 5v14M5 12h14")
    val Grid = icon("grid", rect(3f, 3f, 7f, 7f, 1.5f), rect(14f, 3f, 7f, 7f, 1.5f), rect(3f, 14f, 7f, 7f, 1.5f), rect(14f, 14f, 7f, 7f, 1.5f))
    val Close = icon("close", "M6 6l12 12M18 6 6 18")
    val Warn = icon("warn", "M10.3 3.9 1.8 18a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0z", "M12 9v4M12 17h.01")
    val Music = icon("music", circle(12f, 12f, 9f), "M10 8.5v7l6-3.5z")
    val Speed = icon("speed", "M12 14l4-4", "M3.3 17a10 10 0 1 1 17.4 0")
    val Left = icon("left", "M15 18l-6-6 6-6")
    val Right = icon("right", "M9 18l6-6-6-6")
    val Up = icon("up", "M18 15l-6-6-6 6")
    val Down = icon("down", "M6 9l6 6 6-6")
    val Wider = icon("wider", "M3 12h18M7 8l-4 4 4 4M17 8l4 4-4 4")
    val Narrower = icon("narrower", "M3 12h6M15 12h6M6 9l3 3-3 3M18 9l-3 3 3 3")
    val Taller = icon("taller", "M12 3v18M8 7l4-4 4 4M8 17l4 4 4-4")
    val Shorter = icon("shorter", "M12 3v6M12 15v6M9 6l3 3 3-3M9 18l3-3 3 3")
    val Wifi = icon("wifi", "M2 8.8a15 15 0 0 1 20 0M5 12.5a10 10 0 0 1 14 0M8.5 16a5 5 0 0 1 7 0M12 19.5h.01")
    val Hotspot = icon("hotspot", circle(12f, 12f, 2f), "M16.2 7.8a6 6 0 0 1 0 8.4M7.8 16.2a6 6 0 0 1 0-8.4M19 5a10 10 0 0 1 0 14M5 19A10 10 0 0 1 5 5")
    val Message = icon("message", "M21 15a2 2 0 0 1-2 2H8l-5 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z", "M8 8h8M8 12h5")
    val Search = icon("search", circle(11f, 11f, 7f), "M21 21l-4.3-4.3")
}
