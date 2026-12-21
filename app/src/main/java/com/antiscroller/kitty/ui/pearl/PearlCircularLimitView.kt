package com.antiscroller.kitty.ui.pearl

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.antiscroller.kitty.R
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure Kotlin math helpers for [PearlCircularLimitView] so behavior is JVM unit-testable.
 */
object PearlCircularLimitMath {
    const val MIN_LIMIT = 5
    const val MAX_LIMIT = 250

    fun valueToFraction(value: Int, min: Int = MIN_LIMIT, max: Int = MAX_LIMIT): Float {
        if (max <= min) return 0f
        return ((value - min).toFloat() / (max - min).toFloat()).coerceIn(0f, 1f)
    }

    fun valueToSweepDegrees(value: Int, min: Int = MIN_LIMIT, max: Int = MAX_LIMIT): Float =
        valueToFraction(value, min, max) * 360f

    fun fractionToValue(fraction: Float, min: Int = MIN_LIMIT, max: Int = MAX_LIMIT): Int {
        val f = fraction.coerceIn(0f, 1f)
        return (min + f * (max - min)).roundToInt().coerceIn(min, max)
    }

    fun angleToValue(angleDeg: Float, min: Int = MIN_LIMIT, max: Int = MAX_LIMIT): Int {
        val clamped = angleDeg.coerceIn(0f, 360f)
        return fractionToValue(clamped / 360f, min, max)
    }

    /**
     * Advances [currentFraction] smoothly from [prevAngleDeg] to [newAngleDeg] along the shortest
     * angular path, clamping strictly in [0f, 1f] so dragging past 12 o'clock stops at min/max
     * instead of wrapping around.
     */
    fun stepFraction(prevAngleDeg: Float, newAngleDeg: Float, currentFraction: Float): Float {
        val delta = ((newAngleDeg - prevAngleDeg + 540f) % 360f) - 180f
        return (currentFraction + delta / 360f).coerceIn(0f, 1f)
    }
}

/**
 * Interactive 360-degree circular slider bar in Clawse cyan (#2E9FA2) around the reel limit readout.
 */
class PearlCircularLimitView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var minValue: Int = PearlCircularLimitMath.MIN_LIMIT
    var maxValue: Int = PearlCircularLimitMath.MAX_LIMIT
    var softClayMode: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private var currentFraction: Float =
        PearlCircularLimitMath.valueToFraction(25, PearlCircularLimitMath.MIN_LIMIT, PearlCircularLimitMath.MAX_LIMIT)
    private var lastHapticValue: Int = 25
    private var lastAngleDeg: Float = 0f
    private var isDragging = false

    var onValueChangedListener: ((Int) -> Unit)? = null

    private val arcRect = RectF()
    private val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val knobFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val knobRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    fun setLimitValue(value: Int) {
        val clamped = value.coerceIn(minValue, maxValue)
        currentFraction = PearlCircularLimitMath.valueToFraction(clamped, minValue, maxValue)
        lastHapticValue = clamped
        invalidate()
    }

    fun getLimitValue(): Int = PearlCircularLimitMath.fractionToValue(currentFraction, minValue, maxValue)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val d = resources.displayMetrics.density
        val size = (272f * d).toInt()
        setMeasuredDimension(resolveSize(size, widthMeasureSpec), resolveSize(size, heightMeasureSpec))
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val d = resources.displayMetrics.density
        val cx = width / 2f
        val cy = height / 2f
        val strokeW = 18f * d
        val ringRadius = (minOf(width, height) / 2f) - strokeW - 6f * d
        val dx = event.x - cx
        val dy = event.y - cy
        val angleDeg = ((Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 90.0 + 360.0) % 360.0).toFloat()

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val dist = hypot(dx, dy)
                // Let taps on the centered numeric readout pass through to the Edit/Prompt handler
                if (dist < ringRadius - 36f * d) {
                    return false
                }
                isDragging = true
                lastAngleDeg = angleDeg
                parent?.requestDisallowInterceptTouchEvent(true)
                val targetValue = PearlCircularLimitMath.angleToValue(angleDeg, minValue, maxValue)
                currentFraction = PearlCircularLimitMath.valueToFraction(targetValue, minValue, maxValue)
                if (targetValue != lastHapticValue) {
                    lastHapticValue = targetValue
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onValueChangedListener?.invoke(targetValue)
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isDragging) return false
                currentFraction = PearlCircularLimitMath.stepFraction(lastAngleDeg, angleDeg, currentFraction)
                lastAngleDeg = angleDeg
                val value = getLimitValue()
                if (value != lastHapticValue) {
                    lastHapticValue = value
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onValueChangedListener?.invoke(value)
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!isDragging) return false
                isDragging = false
                parent?.requestDisallowInterceptTouchEvent(false)
                val snapped = getLimitValue()
                currentFraction = PearlCircularLimitMath.valueToFraction(snapped, minValue, maxValue)
                onValueChangedListener?.invoke(snapped)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = resources.displayMetrics.density
        val cx = width / 2f
        val cy = height / 2f
        val strokeW = 18f * d
        val radius = (minOf(width, height) / 2f) - strokeW - 6f * d
        if (radius <= 0f) return

        val isNight = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val accentColor = ContextCompat.getColor(
            context,
            if (softClayMode) R.color.clay_cyan_accent else R.color.pearl_teal_border
        )

        if (softClayMode) {
            discPaint.color = ContextCompat.getColor(context, R.color.clay_card)
            discPaint.setShadowLayer(8f * d, 0f, 3f * d, Color.argb(26, 24, 39, 58))
            canvas.drawCircle(cx, cy, radius + strokeW / 2f + 10f * d, discPaint)
            discPaint.clearShadowLayer()
        }

        arcRect.set(cx - radius, cy - radius, cx + radius, cy + radius)

        // Subtle outer track + inner tick ring
        trackPaint.color = when {
            softClayMode -> ContextCompat.getColor(context, R.color.clay_recess)
            isNight -> Color.parseColor("#2E2D36")
            else -> ContextCompat.getColor(context, R.color.pearl_divider)
        }
        trackPaint.strokeWidth = strokeW
        canvas.drawCircle(cx, cy, radius, trackPaint)

        borderPaint.color = if (softClayMode) Color.parseColor("#CCFFFFFF") else ContextCompat.getColor(context, R.color.pearl_card_border)
        borderPaint.strokeWidth = 1f * d
        canvas.drawCircle(cx, cy, radius + strokeW / 2f, borderPaint)

        tickPaint.color = ContextCompat.getColor(
            context,
            if (softClayMode) R.color.clay_ink_faint else R.color.pearl_ink_faint
        )
        tickPaint.strokeWidth = 1.2f * d
        val innerR = radius - strokeW / 2f - 6f * d
        for (i in 0 until 48) {
            val isMajor = i % 8 == 0
            val rad = (i * (360.0 / 48.0) - 90.0) * PI / 180.0
            val len = if (isMajor) 7f * d else 4f * d
            tickPaint.alpha = if (isMajor) 140 else 70
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            canvas.drawLine(
                cx + (innerR - len) * cosA,
                cy + (innerR - len) * sinA,
                cx + innerR * cosA,
                cy + innerR * sinA,
                tickPaint
            )
        }

        // Active sweep arc in Clawse logo cyan
        val sweep = maxOf(2f, currentFraction * 360f)
        progressPaint.color = accentColor
        progressPaint.strokeWidth = strokeW
        canvas.drawArc(arcRect, -90f, sweep, false, progressPaint)

        // Draggable knob at arc end
        val endRad = ((currentFraction * 360.0 - 90.0) * PI / 180.0)
        val kx = cx + radius * cos(endRad).toFloat()
        val ky = cy + radius * sin(endRad).toFloat()
        val knobR = 13f * d
        knobFillPaint.color = Color.WHITE
        knobFillPaint.setShadowLayer(4f * d, 0f, 1.5f * d, Color.argb(60, 0, 0, 0))
        canvas.drawCircle(kx, ky, knobR, knobFillPaint)
        knobFillPaint.clearShadowLayer()

        knobRingPaint.color = accentColor
        knobRingPaint.strokeWidth = 3f * d
        canvas.drawCircle(kx, ky, knobR - 1.5f * d, knobRingPaint)
    }
}
