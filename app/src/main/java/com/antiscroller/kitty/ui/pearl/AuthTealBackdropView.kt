package com.antiscroller.kitty.ui.pearl

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/**
 * Atmospheric dark-teal auth backdrop with a soft right-edge radial bloom
 * and a crisp cyan-white light arc sweeping along the right side.
 */
class AuthTealBackdropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arcHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val arcOuterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val arcCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val arcPath = Path()
    private var arcAlphaScale: Float = 1f

    fun setArcIntensity(intensity: Float) {
        arcAlphaScale = intensity.coerceIn(0f, 1f)
        arcHaloPaint.alpha = (26f * arcAlphaScale).toInt()
        arcOuterPaint.alpha = (60f * arcAlphaScale).toInt()
        arcCorePaint.alpha = (255f * arcAlphaScale).toInt()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return

        val wf = w.toFloat()
        val hf = h.toFloat()
        val d = resources.displayMetrics.density

        bgPaint.shader = LinearGradient(
            0f, 0f, wf * 0.18f, hf,
            intArrayOf(0xFF061B1D.toInt(), 0xFF0D3438.toInt(), 0xFF144B4F.toInt()),
            floatArrayOf(0f, 0.56f, 1f),
            Shader.TileMode.CLAMP
        )

        glowPaint.shader = RadialGradient(
            wf * 1.02f, hf * 0.44f, wf * 0.92f,
            intArrayOf(0x992A8E92.toInt(), 0x441B696E.toInt(), Color.TRANSPARENT),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )

        arcPath.reset()
        arcPath.moveTo(wf * 0.72f, hf * 0.08f)
        arcPath.cubicTo(
            wf * 1.01f, hf * 0.30f,
            wf * 1.02f, hf * 0.56f,
            wf * 0.74f, hf * 0.79f
        )

        val arcShader = LinearGradient(
            wf * 0.74f, hf * 0.08f, wf * 0.74f, hf * 0.79f,
            intArrayOf(0x00B8F6F7, 0xFFB8F6F7.toInt(), 0xFFE6FFFF.toInt(), 0x99B8F6F7.toInt(), 0x00B8F6F7),
            floatArrayOf(0f, 0.25f, 0.5f, 0.80f, 1f),
            Shader.TileMode.CLAMP
        )
        arcHaloPaint.shader = arcShader
        arcHaloPaint.strokeWidth = 22f * d
        arcHaloPaint.alpha = (26f * arcAlphaScale).toInt()

        arcOuterPaint.shader = arcShader
        arcOuterPaint.strokeWidth = 8f * d
        arcOuterPaint.alpha = (60f * arcAlphaScale).toInt()

        arcCorePaint.shader = LinearGradient(
            wf * 0.74f, hf * 0.08f, wf * 0.74f, hf * 0.79f,
            intArrayOf(0x00D4FCFC, 0xFFD4FCFC.toInt(), 0xFFFFFFFF.toInt(), 0xCCD4FCFC.toInt(), 0x00D4FCFC),
            floatArrayOf(0f, 0.22f, 0.5f, 0.82f, 1f),
            Shader.TileMode.CLAMP
        )
        arcCorePaint.strokeWidth = 1.6f * d
        arcCorePaint.alpha = (255f * arcAlphaScale).toInt()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), glowPaint)
        canvas.drawPath(arcPath, arcHaloPaint)
        canvas.drawPath(arcPath, arcOuterPaint)
        canvas.drawPath(arcPath, arcCorePaint)
    }
}
