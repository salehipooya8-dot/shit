package com.pouya.povia.services

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.view.animation.LinearInterpolator
import com.pouya.povia.R
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** Floating glass orb with the POVIA logo inside; soft glow, breathing, and sound ripples while listening. */
class BubbleView(context: Context) : View(context) {

    var listening: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private var phase = 0f
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glass = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * density
        color = 0x887CF5C8.toInt()
    }
    private val ripple = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()

    private val logo: Bitmap? = try {
        val o = BitmapFactory.Options().apply { inSampleSize = 2 }
        BitmapFactory.decodeResource(resources, R.drawable.povia_logo, o)
    } catch (e: Throwable) {
        null
    }

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2200
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) / 2f - 8f * density
        val breathe = 1f + 0.04f * sin(phase * 2 * PI).toFloat()

        val glowAlpha = if (listening) 0x99 else 0x4D
        glow.shader = RadialGradient(
            cx, cy, r * 1.5f,
            intArrayOf((glowAlpha shl 24) or 0x7CF5C8, 0x007CF5C8), null, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r * 1.5f * breathe, glow)

        if (listening) {
            for (k in 0..1) {
                val p = (phase + k * 0.5f) % 1f
                ripple.color = (((1f - p) * 150).toInt() shl 24) or 0x7CF5C8
                canvas.drawCircle(cx, cy, r * (1f + 0.45f * p), ripple)
            }
        }

        glass.shader = RadialGradient(
            cx - r * 0.3f, cy - r * 0.35f, r * 1.3f,
            intArrayOf(0xEE17503A.toInt(), 0xF2062016.toInt()), null, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r, glass)
        canvas.drawCircle(cx, cy, r, rim)

        logo?.let {
            val s = r * 0.98f * (if (listening) breathe else 1f)
            dst.set(cx - s, cy - s, cx + s, cy + s)
            canvas.drawBitmap(it, null, dst, bitmapPaint)
        }
    }
}
