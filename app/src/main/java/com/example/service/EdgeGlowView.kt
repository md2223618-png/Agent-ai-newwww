package com.example.service

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.view.View
import android.view.animation.LinearInterpolator
import com.example.model.EdgeGlowMode

class EdgeGlowView(context: Context) : View(context) {

    private var mode: EdgeGlowMode = EdgeGlowMode.OFF
    private var rotationAngle = 0f
    private var pulsePhase = 0f

    private val matrix = Matrix()
    private val rectF = RectF()

    private val outerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        maskFilter = BlurMaskFilter(42f, BlurMaskFilter.Blur.NORMAL)
    }

    private val crispRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        maskFilter = BlurMaskFilter(8f, BlurMaskFilter.Blur.NORMAL)
    }

    private var gradient: SweepGradient? = null

    private val animator = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 3200L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            rotationAngle = it.animatedValue as Float
            pulsePhase = (Math.sin(Math.toRadians((rotationAngle * 2.0))).toFloat() + 1f) * 0.5f
            invalidate()
        }
    }

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        visibility = GONE
    }

    fun setMode(newMode: EdgeGlowMode) {
        mode = newMode
        if (newMode == EdgeGlowMode.OFF) {
            animator.cancel()
            visibility = GONE
        } else {
            visibility = VISIBLE
            gradient = buildGradientForMode(newMode)
            if (!animator.isRunning) {
                animator.start()
            }
            invalidate()
        }
    }

    private fun buildGradientForMode(mode: EdgeGlowMode): SweepGradient {
        val colors = when (mode) {
            EdgeGlowMode.WAKE, EdgeGlowMode.LISTENING -> intArrayOf(
                Color.parseColor("#38BDF8"),
                Color.parseColor("#818CF8"),
                Color.parseColor("#F472B6"),
                Color.parseColor("#2DD4BF"),
                Color.parseColor("#38BDF8")
            )
            EdgeGlowMode.THINKING -> intArrayOf(
                Color.parseColor("#A78BFA"),
                Color.parseColor("#6366F1"),
                Color.parseColor("#38BDF8"),
                Color.parseColor("#C084FC"),
                Color.parseColor("#A78BFA")
            )
            EdgeGlowMode.SPEAKING -> intArrayOf(
                Color.parseColor("#FB7185"),
                Color.parseColor("#F472B6"),
                Color.parseColor("#A78BFA"),
                Color.parseColor("#38BDF8"),
                Color.parseColor("#FB7185")
            )
            EdgeGlowMode.ACTION -> intArrayOf(
                Color.parseColor("#34D399"),
                Color.parseColor("#38BDF8"),
                Color.parseColor("#FBBF24"),
                Color.parseColor("#34D399")
            )
            EdgeGlowMode.OFF -> intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        return SweepGradient(width / 2f, height / 2f, colors, null)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && mode != EdgeGlowMode.OFF) {
            gradient = buildGradientForMode(mode)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (mode == EdgeGlowMode.OFF || width == 0 || height == 0) return

        val g = gradient ?: buildGradientForMode(mode).also { gradient = it }
        matrix.reset()
        matrix.setRotate(rotationAngle, width / 2f, height / 2f)
        g.setLocalMatrix(matrix)

        val density = resources.displayMetrics.density
        val cornerRadius = 34f * density
        val outerWidth = (18f + 10f * pulsePhase) * density
        val rimWidth = (4.5f + 2f * pulsePhase) * density

        outerGlowPaint.shader = g
        outerGlowPaint.strokeWidth = outerWidth
        outerGlowPaint.alpha = (185 + (60 * pulsePhase)).toInt().coerceIn(0, 255)

        crispRimPaint.shader = g
        crispRimPaint.strokeWidth = rimWidth
        crispRimPaint.alpha = 240

        val inset = rimWidth / 2f
        rectF.set(inset, inset, width - inset, height - inset)
        canvas.drawRoundRect(rectF, cornerRadius, cornerRadius, outerGlowPaint)
        canvas.drawRoundRect(rectF, cornerRadius, cornerRadius, crispRimPaint)
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }
}
