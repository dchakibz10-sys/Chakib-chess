package com.example.chesshelper

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class HintView(ctx: Context) : View(ctx) {
    private var frames: List<RectF> = ArrayList()
    private var fromRect: RectF? = null
    private var toRect: RectF? = null
    private val loc = IntArray(2)

    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        color = Color.parseColor("#00E676")
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#6600E676")
    }
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 22f
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#E600C853")
    }
    private val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#E600C853")
    }

    fun setData(f: List<RectF>, from: RectF?, to: RectF?) {
        frames = f
        fromRect = from
        toRect = to
        invalidate()
    }

    fun clear() {
        frames = ArrayList()
        fromRect = null
        toRect = null
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        getLocationOnScreen(loc)
        canvas.save()
        canvas.translate(-loc[0].toFloat(), -loc[1].toFloat())
        for (r in frames) canvas.drawRect(r, framePaint)
        val f = fromRect
        val t = toRect
        if (f != null && t != null) {
            canvas.drawRect(f, fillPaint)
            canvas.drawRect(t, fillPaint)
            drawArrow(canvas, f.centerX(), f.centerY(), t.centerX(), t.centerY())
        }
        canvas.restore()
    }

    private fun drawArrow(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float) {
        val ang = atan2(y2 - y1, x2 - x1)
        val head = 60f
        val bx = x2 - cos(ang) * head
        val by = y2 - sin(ang) * head
        val px = -sin(ang) * head * 0.55f
        val py = cos(ang) * head * 0.55f
        c.drawLine(x1, y1, bx, by, arrowPaint)
        val path = Path()
        path.moveTo(x2, y2)
        path.lineTo(bx + px, by + py)
        path.lineTo(bx - px, by - py)
        path.close()
        c.drawPath(path, headPaint)
    }
}
