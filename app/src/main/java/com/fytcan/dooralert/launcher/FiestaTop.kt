package com.fytcan.dooralert.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import com.fytcan.core.Door
import kotlin.math.cos
import kotlin.math.sin

/**
 * Xe hatchback 5 cửa nhìn từ trên (dáng Fiesta đời 2014, màu trắng), vẽ vector tự làm.
 * Đầu xe hướng lên. Cửa / capo / cốp đang mở tô đỏ và bung ra ngoài.
 * Hệ tọa độ thiết kế: thân xe rộng 100, dài 220; khung vẽ chừa lề hai bên cho cửa mở.
 */
@Composable
fun FiestaTop(open: Set<Door>, modifier: Modifier = Modifier) {
    val paths = remember { FiestaPaths() }
    Canvas(modifier) {
        // Khung thiết kế: x −35..135, y −20..235.
        val s = minOf(size.width / 170f, size.height / 255f)
        val dx = (size.width - 170f * s) / 2f + 35f * s
        val dy = (size.height - 255f * s) / 2f + 20f * s
        translate(dx, dy) {
            scale(s, s, pivot = Offset.Zero) { drawCar(paths, open) }
        }
    }
}

private class FiestaPaths {
    fun p(d: String): Path = PathParser().parsePathString(d).toPath()

    // Thân: mũi tròn, hông phình ở hai vòm bánh, đuôi ngắn vuông của hatchback.
    val body = p("M20 20C26 6 74 6 80 20L90 38C95 50 96 64 94 80L94 168C96 180 96 194 92 204C88 213 74 217 50 217C26 217 12 213 8 204C4 194 4 180 6 168L6 80C4 64 5 50 10 38Z")
    val hood = p("M24 22C30 12 70 12 76 22L84 66C64 60 36 60 16 66Z")
    val windshield = p("M15 72C36 64 64 64 85 72L80 98C62 94 38 94 20 98Z")
    val roof = p("M21 101C38 98 62 98 79 101L79 170C62 172 38 172 21 170Z")
    val rearGlass = p("M21 174C38 177 62 177 79 174L76 196C60 199 40 199 24 196Z")
    val sideLeft = p("M12 78L18 100L18 172L12 192C9 160 9 110 12 78Z")
    val sideRight = p("M88 78L82 100L82 172L88 192C91 160 91 110 88 78Z")
    val hatch = p("M14 200C30 207 70 207 86 200L88 206C80 214 20 214 12 206Z")
    val headL = p("M16 26C20 18 28 14 34 14L32 22C26 22 20 26 18 32Z")
    val headR = p("M84 26C80 18 72 14 66 14L68 22C74 22 80 26 82 32Z")
}

private val White = Color(0xFFF1F4F8)
private val Shade = Color(0xFFD5DCE4)
private val Glass = Color(0xFF1E2A38)
private val Line = Color(0xFF9AA6B4)
private val Red = Color(0xFFF43F5E)
private val Lamp = Color(0xFFBFE3FF)
private val Tail = Color(0xFFE11D48)

private fun DrawScope.drawCar(p: FiestaPaths, open: Set<Door>) {
    // Bóng đổ nhẹ dưới xe.
    drawOval(Color(0x33000000), Offset(2f, 6f), androidx.compose.ui.geometry.Size(96f, 216f))
    // Gương chiếu hậu.
    drawOval(White, Offset(-3f, 84f), androidx.compose.ui.geometry.Size(12f, 8f))
    drawOval(White, Offset(91f, 84f), androidx.compose.ui.geometry.Size(12f, 8f))
    drawPath(p.body, White)
    drawPath(p.body, Line, style = Stroke(1.2f))
    drawPath(p.hood, Shade)
    drawPath(p.roof, Color(0xFFE6EBF1))
    drawPath(p.windshield, Glass)
    drawPath(p.rearGlass, Glass)
    drawPath(p.sideLeft, Glass)
    drawPath(p.sideRight, Glass)
    drawPath(p.headL, Lamp)
    drawPath(p.headR, Lamp)
    drawRoundRect(Tail, Offset(8f, 198f), androidx.compose.ui.geometry.Size(8f, 10f), androidx.compose.ui.geometry.CornerRadius(3f))
    drawRoundRect(Tail, Offset(84f, 198f), androidx.compose.ui.geometry.Size(8f, 10f), androidx.compose.ui.geometry.CornerRadius(3f))

    // Đường ghép cửa (đóng) hoặc cánh cửa bung ra (mở).
    fun door(d: Door, top: Float, len: Float, left: Boolean) {
        val x = if (left) 6f else 94f
        if (d in open) {
            val a = Math.toRadians(42.0)
            val ex = x + (if (left) -1 else 1) * (len * sin(a)).toFloat()
            val ey = top + (len * cos(a)).toFloat()
            drawLine(Red, Offset(x, top), Offset(ex, ey), strokeWidth = 5f, cap = StrokeCap.Round)
            drawLine(Red.copy(alpha = 0.35f), Offset(x, top + len), Offset(ex, ey), strokeWidth = 2f)
        }
    }
    // Khe cửa: trước 96–136, sau 136–172.
    for ((y, left) in listOf(96f to true, 136f to true, 172f to true, 96f to false, 136f to false, 172f to false)) {
        drawLine(Line, Offset(if (left) 5f else 89f, y), Offset(if (left) 11f else 95f, y), strokeWidth = 1.5f)
    }
    door(Door.FRONT_LEFT, 96f, 40f, true)
    door(Door.REAR_LEFT, 136f, 36f, true)
    door(Door.FRONT_RIGHT, 96f, 40f, false)
    door(Door.REAR_RIGHT, 136f, 36f, false)
    if (Door.HOOD in open) {
        drawPath(p.hood, Red.copy(alpha = 0.35f))
        drawPath(p.hood, Red, style = Stroke(3f))
    }
    if (Door.TRUNK in open) {
        // Cửa hậu mở: tấm hậu kéo dài ra sau xe.
        drawRoundRect(Red.copy(alpha = 0.35f), Offset(14f, 206f), androidx.compose.ui.geometry.Size(72f, 22f), androidx.compose.ui.geometry.CornerRadius(6f))
        drawRoundRect(Red, Offset(14f, 206f), androidx.compose.ui.geometry.Size(72f, 22f), androidx.compose.ui.geometry.CornerRadius(6f), style = Stroke(3f))
    } else {
        drawPath(p.hatch, Shade)
    }
}
