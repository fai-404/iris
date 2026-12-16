package com.example.irisapp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

enum class OrbState { IDLE, LISTENING, THINKING, SPEAKING }

class OrbView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var state: OrbState = OrbState.IDLE

    private var targetLevel = 0f
    private var level = 0f
    fun setLevel(value: Float) {
        targetLevel = value.coerceIn(0f, 1f)
    }

    // A colour blob that drifts around inside the orb
    private class Blob(
        val color: Int,
        val orbit: Float,
        val speed: Float,
        val phase: Float,
        val size: Float
    )

    private val blobs = listOf(
        Blob(0xFF2563EB.toInt(), 0.45f, 0.9f, 0.0f, 0.80f),   // blue
        Blob(0xFF22D3EE.toInt(), 0.50f, -1.2f, 2.1f, 0.60f),  // cyan
        Blob(0xFF8B5CF6.toInt(), 0.40f, 1.5f, 4.0f, 0.65f),   // violet
        Blob(0xFFEC4899.toInt(), 0.55f, -0.7f, 5.2f, 0.45f)   // pink
    )

    private val path = Path()
    private val layerRect = RectF()
    private val sweepMatrix = Matrix()

    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF050A1F.toInt() }
    private val blobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
    }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private var haloShader: RadialGradient? = null
    private var glossShader: RadialGradient? = null
    private var sweep: SweepGradient? = null
    private var blobShaders: List<RadialGradient> = emptyList()
    private var baseR = 0f

    private var lastTime = 0L
    private var time = 0f
    private var phase = 0f

    private fun withAlpha(color: Int, a: Int) = (color and 0x00FFFFFF) or (a shl 24)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        baseR = min(w, h) / 2f * 0.60f

        haloShader = RadialGradient(
            0f, 0f, baseR * 2.1f,
            intArrayOf(0x883B82F6.toInt(), 0x223B82F6.toInt(), 0x003B82F6.toInt()),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        glossShader = RadialGradient(
            0f, 0f, baseR * 0.55f,
            intArrayOf(0x55FFFFFF.toInt(), 0x00FFFFFF.toInt()),
            null, Shader.TileMode.CLAMP
        )
        blobShaders = blobs.map {
            RadialGradient(
                0f, 0f, baseR * it.size,
                intArrayOf(withAlpha(it.color, 235), withAlpha(it.color, 0)),
                null, Shader.TileMode.CLAMP
            )
        }
        sweep = SweepGradient(
            0f, 0f,
            intArrayOf(
                0x003B82F6.toInt(), 0xFFFFFFFF.toInt(), 0xFF22D3EE.toInt(),
                0xFF8B5CF6.toInt(), 0x003B82F6.toInt()
            ),
            floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        )
    }

    // Builds a wobbly circle. "amp" is how wobbly, "p" moves the wobble around.
    private fun buildPath(r: Float, amp: Float, p: Float) {
        path.reset()
        val n = 96
        for (i in 0..n) {
            val th = (2.0 * PI * i / n).toFloat()
            val k = 1f + amp * (
                    0.55f * sin(3 * th + p * 0.9f) +
                            0.30f * sin(5 * th - p * 1.3f) +
                            0.25f * sin(2 * th + p * 0.6f))
            val x = cos(th) * r * k
            val y = sin(th) * r * k
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }

    override fun onDraw(canvas: Canvas) {
        val halo = haloShader ?: return
        val gloss = glossShader ?: return
        val sw = sweep ?: return
        if (blobShaders.isEmpty()) return

        // --- time and smoothing ---
        val now = SystemClock.uptimeMillis()
        val dt = if (lastTime == 0L) 0.016f else ((now - lastTime) / 1000f).coerceAtMost(0.05f)
        lastTime = now
        targetLevel *= 0.96f                      // level fades when the voice stops
        level += (targetLevel - level) * 0.2f

        val speed = when (state) {
            OrbState.IDLE -> 1.0f
            OrbState.LISTENING -> 1.6f
            OrbState.THINKING -> 2.8f
            OrbState.SPEAKING -> 2.0f
        }
        phase += dt * speed
        time += dt

        val amp = when (state) {
            OrbState.IDLE -> 0.035f + 0.01f * sin(time * 1.1f)
            OrbState.LISTENING -> 0.05f + level * 0.16f
            OrbState.THINKING -> 0.07f
            OrbState.SPEAKING -> 0.07f + 0.05f * (0.5f + 0.5f * sin(time * 7f))
        }
        var scale = 1f + 0.025f * sin(time * 1.3f)
        if (state == OrbState.LISTENING) scale += level * 0.10f
        if (state == OrbState.SPEAKING) scale += 0.03f * sin(time * 7f)
        val r = baseR * scale

        val d = resources.displayMetrics.density
        buildPath(r, amp, phase)

        canvas.save()
        canvas.translate(width / 2f, height / 2f)

        // 1. Glow behind the orb
        canvas.save()
        val haloScale = 1f + level * 0.15f
        canvas.scale(haloScale, haloScale)
        haloPaint.shader = halo
        haloPaint.alpha = (150 + level * 105).toInt().coerceAtMost(255)
        canvas.drawCircle(0f, 0f, baseR * 2.1f, haloPaint)
        canvas.restore()

        // 2. Orb body: dark base, then colour blobs painted only inside it
        layerRect.set(-r * 1.4f, -r * 1.4f, r * 1.4f, r * 1.4f)
        val layer = canvas.saveLayer(layerRect, null)
        canvas.drawPath(path, basePaint)
        blobPaint.alpha = (190 + 65 * level).toInt().coerceAtMost(255)
        blobs.forEachIndexed { i, b ->
            val angle = phase * b.speed + b.phase
            val x = cos(angle) * r * b.orbit
            val y = sin(angle * 1.3f) * r * b.orbit
            canvas.save()
            canvas.translate(x, y)
            blobPaint.shader = blobShaders[i]
            canvas.drawCircle(0f, 0f, baseR * b.size, blobPaint)
            canvas.restore()
        }
        canvas.save()
        canvas.translate(-r * 0.30f, -r * 0.35f)
        blobPaint.shader = gloss
        blobPaint.alpha = 255
        canvas.drawCircle(0f, 0f, baseR * 0.55f, blobPaint)
        canvas.restore()
        canvas.restoreToCount(layer)

        // 3. Glowing glass rim: a few strokes, wide and faint to thin and bright
        sweepMatrix.setRotate(phase * 40f, 0f, 0f)
        sw.setLocalMatrix(sweepMatrix)
        rimPaint.shader = sw
        val widths = floatArrayOf(16f, 10f, 5f, 2f)
        val alphas = intArrayOf(18, 40, 90, 255)
        for (i in widths.indices) {
            rimPaint.strokeWidth = widths[i] * d
            rimPaint.alpha = alphas[i]
            canvas.drawPath(path, rimPaint)
        }

        canvas.restore()
        postInvalidateOnAnimation()   // ask for the next frame
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        lastTime = 0L
    }
}