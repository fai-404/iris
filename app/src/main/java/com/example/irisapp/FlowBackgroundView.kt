package com.example.irisapp

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class FlowBackgroundView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    // false = pure black. Change to true to bring back the soft drifting glows.
    private val showGlow = false

    private class Orb(
        val color: Int,
        val cx: Float, val cy: Float,
        val ax: Float, val ay: Float,
        val kx: Int, val ky: Int,
        val px: Float, val py: Float,
        val r: Float
    )

    private val orbs = listOf(
        Orb(0xFF6366F1.toInt(), 0.25f, 0.30f, 0.20f, 0.15f, 1, 2, 0f, 1f, 0.65f),
        Orb(0xFF22D3EE.toInt(), 0.80f, 0.45f, 0.18f, 0.20f, 2, 1, 2f, 0.5f, 0.55f),
        Orb(0xFFA855F7.toInt(), 0.50f, 0.80f, 0.25f, 0.12f, 1, 1, 4f, 3f, 0.60f),
        Orb(0xFF10B981.toInt(), 0.15f, 0.85f, 0.15f, 0.15f, 3, 2, 1f, 5f, 0.40f)
    )

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var shaders: List<RadialGradient> = emptyList()
    private var base = 0f
    private var t = 0f

    private val animator = ValueAnimator.ofFloat(0f, (2 * PI).toFloat()).apply {
        duration = 40_000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            t = it.animatedValue as Float
            invalidate()
        }
    }

    private fun withAlpha(color: Int, a: Int) = (color and 0x00FFFFFF) or (a shl 24)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        base = maxOf(w, h).toFloat()
        shaders = orbs.map {
            RadialGradient(
                0f, 0f, base * it.r,
                intArrayOf(withAlpha(it.color, 120), withAlpha(it.color, 0)),
                null, Shader.TileMode.CLAMP
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(0xFF000000.toInt())          // pure black
        if (!showGlow || shaders.isEmpty()) return
        orbs.forEachIndexed { i, o ->
            val x = width * (o.cx + o.ax * sin(t * o.kx + o.px))
            val y = height * (o.cy + o.ay * cos(t * o.ky + o.py))
            canvas.save()
            canvas.translate(x, y)
            paint.shader = shaders[i]
            canvas.drawCircle(0f, 0f, base * o.r, paint)
            canvas.restore()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (showGlow) animator.start()                // no animation = saves battery
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }
}