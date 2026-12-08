package com.bassouda.etude

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View

/** Trace des courbes sans internet : glisser pour déplacer, pincer pour zoomer. */
class GraphView(ctx: Context, private val funs: List<E>, private val names: List<String>) : View(ctx) {
    private var cx = 0.0
    private var cy = 0.0
    private var sc = 40.0
    private val axis = Paint(Paint.ANTI_ALIAS_FLAG)
    private val grid = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG)
    private val curve = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val colors = intArrayOf(Theme.accent2, 0xFFFFB74D.toInt(), 0xFF66BB6A.toInt(), 0xFFEF5350.toInt())
    private var lx = 0f
    private var ly = 0f
    private var drag = false
    private val det = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            sc = (sc * d.scaleFactor).coerceIn(3.0, 3000.0)
            invalidate()
            return true
        }
    })

    init {
        setBackgroundColor(Theme.graphBg)
        axis.color = Theme.hint
        axis.strokeWidth = 3f
        grid.color = Theme.grid
        grid.strokeWidth = 1f
        txt.color = Theme.hint
        txt.textSize = 26f
        curve.style = Paint.Style.STROKE
        curve.strokeWidth = 5f
        curve.strokeJoin = Paint.Join.ROUND
        dot.style = Paint.Style.FILL
    }

    fun zoom(f: Double) { sc = (sc * f).coerceIn(3.0, 3000.0); invalidate() }
    fun reset() { cx = 0.0; cy = 0.0; sc = 40.0; invalidate() }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        det.onTouchEvent(ev)
        if (!det.isInProgress) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { lx = ev.x; ly = ev.y; drag = true }
                MotionEvent.ACTION_MOVE -> if (drag && ev.pointerCount == 1) {
                    cx -= (ev.x - lx) / sc
                    cy += (ev.y - ly) / sc
                    lx = ev.x
                    ly = ev.y
                    invalidate()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> drag = false
                else -> {}
            }
        }
        return true
    }

    private fun nice(target: Double): Double {
        val mag = Math.pow(10.0, Math.floor(Math.log10(target)))
        val r = target / mag
        return if (r < 1.5) mag else if (r < 3.5) 2 * mag else if (r < 7.5) 5 * mag else 10 * mag
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val w = width.toFloat()
        val h = height.toFloat()
        fun sx(x: Double): Float = (w / 2 + (x - cx) * sc).toFloat()
        fun sy(y: Double): Float = (h / 2 - (y - cy) * sc).toFloat()
        val x0 = cx - w / 2 / sc
        val x1 = cx + w / 2 / sc
        val y0 = cy - h / 2 / sc
        val y1 = cy + h / 2 / sc
        val step = nice(70.0 / sc)
        val labelY = sy(0.0).coerceIn(34f, h - 10f)
        val labelX = sx(0.0).coerceIn(6f, w - 90f)
        var k = Math.ceil(x0 / step).toLong()
        while (k * step <= x1) {
            val gx = k * step
            c.drawLine(sx(gx), 0f, sx(gx), h, grid)
            if (k != 0L) c.drawText(Calc.fmt(gx), sx(gx) + 4f, labelY, txt)
            k++
        }
        k = Math.ceil(y0 / step).toLong()
        while (k * step <= y1) {
            val gy = k * step
            c.drawLine(0f, sy(gy), w, sy(gy), grid)
            if (k != 0L) c.drawText(Calc.fmt(gy), labelX + 6f, sy(gy) - 4f, txt)
            k++
        }
        if (x0 <= 0 && 0 <= x1) c.drawLine(sx(0.0), 0f, sx(0.0), h, axis)
        if (y0 <= 0 && 0 <= y1) c.drawLine(0f, sy(0.0), w, sy(0.0), axis)
        val env = HashMap<String, Double>()
        for (fi in funs.indices) {
            val col = colors[fi % colors.size]
            curve.color = col
            val path = Path()
            var pen = false
            var prev = Double.NaN
            var px = 0f
            while (px <= w) {
                env["x"] = cx + (px - w / 2) / sc
                val yv = try { Cas.ev(funs[fi], env) } catch (e: Exception) { Double.NaN }
                if (yv.isNaN() || yv.isInfinite() || Math.abs(yv - cy) > 50 * h / sc) {
                    pen = false
                    prev = Double.NaN
                } else {
                    if (pen && !prev.isNaN() && Math.abs(yv - prev) > 3.0 * h / sc) pen = false
                    if (pen) path.lineTo(px, sy(yv)) else path.moveTo(px, sy(yv))
                    pen = true
                    prev = yv
                }
                px += 2f
            }
            c.drawPath(path, curve)
            txt.color = col
            c.drawText(names[fi], 14f, 34f + 34f * fi, txt)
            txt.color = Theme.hint
            try {
                val e = funs[fi]
                val rs = Cas.roots({ t -> Cas.evx(e, t) }, x0, x1, 500)
                dot.color = col
                for (r in rs.take(8)) {
                    c.drawCircle(sx(r), sy(0.0), 9f, dot)
                    c.drawText(Calc.fmt(r), sx(r) + 10f, sy(0.0) - 12f, txt)
                }
            } catch (ex: Exception) {
            }
        }
    }
}
