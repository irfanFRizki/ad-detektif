package id.irfan.addetektif

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.SweepGradient
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Animasi radar: sapuan hijau berputar + titik merah untuk temuan. */
class RadarView(ctx: Context) : View(ctx) {
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f; color = 0x5539FF88 }
    private val axis = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = 0x3339FF88 }
    private val sweep = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4f; color = 0xFF39FF88.toInt() }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFF5C5C.toInt() }
    private var angle = 0f
    private var anim: ValueAnimator? = null
    private var blips: List<Pair<Float, Float>> = emptyList()

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        sweep.shader = SweepGradient(w / 2f, h / 2f, intArrayOf(0x0039FF88, 0x0039FF88, 0xAA39FF88.toInt()), floatArrayOf(0f, 0.7f, 1f))
    }

    fun start() {
        blips = emptyList()
        anim?.cancel()
        anim = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 1500; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
            addUpdateListener { angle = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    fun stop(found: Int) {
        anim?.cancel(); anim = null
        val r = java.util.Random()
        blips = List(min(found, 8)) { Pair(r.nextFloat() * 360f, 0.25f + r.nextFloat() * 0.65f) }
        invalidate()
    }

    override fun onDetachedFromWindow() { anim?.cancel(); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f; val cy = height / 2f
        val r = min(cx, cy) - 6f
        for (k in 1..3) c.drawCircle(cx, cy, r * k / 3f, ring)
        c.drawLine(cx - r, cy, cx + r, cy, axis)
        c.drawLine(cx, cy - r, cx, cy + r, axis)
        if (anim != null) {
            c.save(); c.rotate(angle, cx, cy)
            c.drawCircle(cx, cy, r, sweep)
            c.drawLine(cx, cy, cx + r, cy, edge)
            c.restore()
        }
        val pulse = (160 + 95 * sin(System.currentTimeMillis() / 200.0)).toInt()
        dot.alpha = pulse
        for ((a, f) in blips) {
            val rad = Math.toRadians(a.toDouble())
            c.drawCircle(cx + (r * f * cos(rad)).toFloat(), cy + (r * f * sin(rad)).toFloat(), 7f, dot)
        }
        if (blips.isNotEmpty()) postInvalidateDelayed(60)
    }
}
