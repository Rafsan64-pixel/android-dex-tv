package com.androiddextv

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

class IconView(context: Context, private val kind: Int, private val tint: Int = Color.WHITE) :
    View(context) {

    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 1.8f
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    override fun onDraw(c: Canvas) {
        val s = minOf(width, height) / 24f
        if (s <= 0f) return
        stroke.color = tint
        fill.color = tint
        c.save()
        c.translate((width - 24f * s) / 2f, (height - 24f * s) / 2f)
        c.scale(s, s)

        when (kind) {
            0 -> { // globe
                c.drawCircle(12f, 12f, 9f, stroke)
                c.drawLine(3f, 12f, 21f, 12f, stroke)
                val p1 = Path()
                p1.moveTo(12f, 3f)
                p1.cubicTo(15f, 6f, 15f, 18f, 12f, 21f)
                c.drawPath(p1, stroke)
                val p2 = Path()
                p2.moveTo(12f, 3f)
                p2.cubicTo(9f, 6f, 9f, 18f, 12f, 21f)
                c.drawPath(p2, stroke)
            }
            1 -> { // play
                c.drawRoundRect(RectF(3f, 6f, 21f, 18f), 4f, 4f, stroke)
                val tri = Path()
                tri.moveTo(10f, 9.5f)
                tri.lineTo(10f, 14.5f)
                tri.lineTo(14.5f, 12f)
                tri.close()
                c.drawPath(tri, fill)
            }
            2 -> { // folder
                c.drawRoundRect(RectF(3f, 6f, 21f, 19f), 2.5f, 2.5f, stroke)
                c.drawLine(3f, 10f, 21f, 10f, stroke)
            }
            3 -> { // sliders
                c.drawLine(4f, 7f, 14f, 7f, stroke)
                c.drawLine(18f, 7f, 20f, 7f, stroke)
                c.drawLine(4f, 17f, 6f, 17f, stroke)
                c.drawLine(10f, 17f, 20f, 17f, stroke)
                c.drawCircle(16f, 7f, 2f, stroke)
                c.drawCircle(8f, 17f, 2f, stroke)
            }
            4 -> { // start grid
                c.drawRoundRect(RectF(3f, 3f, 11f, 11f), 2f, 2f, fill)
                c.drawRoundRect(RectF(13f, 3f, 21f, 11f), 2f, 2f, fill)
                c.drawRoundRect(RectF(3f, 13f, 11f, 21f), 2f, 2f, fill)
                c.drawRoundRect(RectF(13f, 13f, 21f, 21f), 2f, 2f, fill)
            }
            else -> { // plus
                c.drawLine(12f, 5f, 12f, 19f, stroke)
                c.drawLine(5f, 12f, 19f, 12f, stroke)
            }
        }
        c.restore()
    }
    }
