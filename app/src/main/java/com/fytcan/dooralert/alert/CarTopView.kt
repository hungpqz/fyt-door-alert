package com.fytcan.dooralert.alert

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import com.fytcan.core.Door

/** Hình xe nhìn từ trên (đầu xe hướng lên), cửa đang mở tô đỏ sáng. */
class CarTopView(context: Context) : View(context) {
    var openDoors: Set<Door> = emptySet()
        set(v) { field = v; invalidate() }

    private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(60, 60, 60) }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = Color.WHITE; strokeWidth = 3f
    }
    private val closed = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(110, 110, 110) }
    private val open = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 214, 0) }
    private val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(40, 70, 100) }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        // Thân xe chiếm giữa, chừa hai bên cho cánh cửa mở ra.
        val cw = minOf(w * 0.5f, h * 0.45f); val ch = h * 0.94f
        val l = (w - cw) / 2; val t = (h - ch) / 2; val r = l + cw; val b = t + ch
        val r0 = cw * 0.25f
        canvas.drawRoundRect(RectF(l, t, r, b), r0, r0, body)

        val hoodB = t + ch * 0.25f
        val midY = t + ch * 0.55f
        val doorsB = t + ch * 0.80f
        // Capo, cốp
        canvas.drawRoundRect(RectF(l + 4, t + 4, r - 4, hoodB), r0, r0, paint(Door.HOOD))
        canvas.drawRoundRect(RectF(l + 4, doorsB, r - 4, b - 4), r0 * 0.6f, r0 * 0.6f, paint(Door.TRUNK))
        // Kính
        canvas.drawRect(RectF(l + cw * 0.18f, hoodB + 6, r - cw * 0.18f, hoodB + ch * 0.08f), glass)
        // Cửa: đóng = sát thân, mở = xoay ra ngoài
        door(canvas, Door.FRONT_LEFT, l, hoodB, midY, left = true)
        door(canvas, Door.REAR_LEFT, l, midY, doorsB, left = true)
        door(canvas, Door.FRONT_RIGHT, r, hoodB, midY, left = false)
        door(canvas, Door.REAR_RIGHT, r, midY, doorsB, left = false)
        canvas.drawRoundRect(RectF(l, t, r, b), r0, r0, outline)
    }

    private fun paint(d: Door) = if (d in openDoors) open else closed

    private fun door(c: Canvas, d: Door, x: Float, top: Float, bottom: Float, left: Boolean) {
        val thick = width * 0.035f
        val len = bottom - top - 6
        if (d in openDoors) {
            c.save()
            c.rotate(if (left) 40f else -40f, x, top + 3)
            val rx = if (left) RectF(x - thick, top + 3, x, top + 3 + len) else RectF(x, top + 3, x + thick, top + 3 + len)
            c.drawRect(rx, open)
            c.restore()
        } else {
            val rx = if (left) RectF(x, top + 3, x + thick, bottom - 3) else RectF(x - thick, top + 3, x, bottom - 3)
            c.drawRect(rx, closed)
        }
    }
}
