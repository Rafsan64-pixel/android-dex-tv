package com.androiddextv

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View

class CursorView(context: Context, private val video: AspectSurfaceView) : View(context) {
    var cx = 0
    var cy = 0
    var vw = 0
    var vh = 0

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }

    override fun onDraw(canvas: Canvas) {
        if (vw <= 0 || vh <= 0 || video.width <= 0 || video.height <= 0) return
        val sx = video.left + cx.toFloat() * video.width / vw
        val sy = video.top + cy.toFloat() * video.height / vh
        val path = Path()
        path.moveTo(sx, sy)
        path.lineTo(sx, sy + 42f)
        path.lineTo(sx + 12f, sy + 32f)
        path.lineTo(sx + 30f, sy + 30f)
        path.close()
        canvas.drawPath(path, fill)
        canvas.drawPath(path, edge)
    }
}
