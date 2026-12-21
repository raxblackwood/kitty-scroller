package com.antiscroller.kitty.ui.pearl

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.animation.PathInterpolator
import androidx.core.content.ContextCompat
import com.antiscroller.kitty.R

/**
 * Pill toggle matching Pearl's 56x30dp frosted switch (track + animated circular thumb).
 */
class PearlToggleView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var isChecked: Boolean = false
        private set

    var onLimeSurface: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    var onClaySurface: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    var onCheckedChangeListener: ((Boolean) -> Unit)? = null

    private var thumbFraction: Float = 0f
    private var animator: ValueAnimator? = null

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val ease = PathInterpolator(0.32f, 0.72f, 0f, 1f)

    init {
        isClickable = true
        isFocusable = true
        setOnClickListener {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            val next = !isChecked
            setChecked(next, animate = true)
            onCheckedChangeListener?.invoke(next)
        }
    }

    fun setChecked(checked: Boolean, animate: Boolean = false) {
        if (isChecked == checked && animator == null) {
            thumbFraction = if (checked) 1f else 0f
            invalidate()
            return
        }
        isChecked = checked
        animator?.cancel()
        val target = if (checked) 1f else 0f
        if (!animate) {
            thumbFraction = target
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(thumbFraction, target).apply {
            duration = 220L
            interpolator = ease
            addUpdateListener {
                thumbFraction = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val d = resources.displayMetrics.density
        val w = resolveSize((56f * d).toInt(), widthMeasureSpec)
        val h = resolveSize((30f * d).toInt(), heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = resources.displayMetrics.density
        val w = width.toFloat()
        val h = height.toFloat()
        val radius = h / 2f

        if (onClaySurface) {
            trackPaint.color = blendColor(0xFFDCE4EE.toInt(), 0xFF2E9FA2.toInt(), thumbFraction)
            canvas.drawRoundRect(0f, 0f, w, h, radius, radius, trackPaint)

            val strokeW = 1f * d
            val halfStroke = strokeW / 2f
            borderPaint.strokeWidth = strokeW
            borderPaint.color = blendColor(0xFFC9D4E2.toInt(), 0xFF25878A.toInt(), thumbFraction)
            canvas.drawRoundRect(halfStroke, halfStroke, w - halfStroke, h - halfStroke, radius - halfStroke, radius - halfStroke, borderPaint)

            thumbPaint.color = Color.WHITE
            thumbPaint.setShadowLayer(2.5f * d, 0f, 1f * d, 0x2E18273A)
            val inset = h * (4f / 30f)
            val thumbRadius = (h - 2f * inset) / 2f
            val startCx = inset + thumbRadius
            val endCx = w - inset - thumbRadius
            val cx = startCx + (endCx - startCx) * thumbFraction
            canvas.drawCircle(cx, h / 2f, thumbRadius, thumbPaint)
            thumbPaint.clearShadowLayer()
            return
        }

        trackPaint.color = if (onLimeSurface) {
            Color.WHITE
        } else {
            ContextCompat.getColor(context, R.color.pearl_toggle_track)
        }
        canvas.drawRoundRect(0f, 0f, w, h, radius, radius, trackPaint)

        val offColor = if (onLimeSurface) Color.parseColor("#B9B7B1") else ContextCompat.getColor(context, R.color.pearl_toggle_thumb_off)
        val onColor = if (onLimeSurface) Color.parseColor("#26242A") else ContextCompat.getColor(context, R.color.pearl_toggle_thumb_on)
        thumbPaint.color = blendColor(offColor, onColor, thumbFraction)

        val inset = h * (4f / 30f)
        val thumbRadius = (h - 2f * inset) / 2f
        val startCx = inset + thumbRadius
        val endCx = w - inset - thumbRadius
        val cx = startCx + (endCx - startCx) * thumbFraction
        canvas.drawCircle(cx, h / 2f, thumbRadius, thumbPaint)
    }

    private fun blendColor(from: Int, to: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val a = (Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * f).toInt()
        val r = (Color.red(from) + (Color.red(to) - Color.red(from)) * f).toInt()
        val g = (Color.green(from) + (Color.green(to) - Color.green(from)) * f).toInt()
        val b = (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * f).toInt()
        return Color.argb(a, r, g, b)
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }
}
