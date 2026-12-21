package com.antiscroller.kitty.ui.pearl

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.PathInterpolator
import androidx.core.content.ContextCompat
import com.antiscroller.kitty.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Draggable horizontal tick ruler used in two Pearl modes:
 * - MODE_LIMIT: white/surface card with vertical ticks and #E8B100 yellow needle (range 5..250+).
 * - MODE_SKIN: edge-faded transparent ticks with #E8B100 yellow needle for browsing cat skins.
 */
class PearlRulerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class Mode { LIMIT, SKIN }

    var mode: Mode = Mode.LIMIT
        set(value) {
            field = value
            invalidate()
        }

    var minValue: Int = 5
    var maxValue: Int = 250
    var skinCount: Int = 9

    private var currentValue: Float = 25f
    private var lastHapticStep: Int = 25
    private var lastTouchX: Float = 0f
    private var snapAnimator: ValueAnimator? = null

    var onValueChangedListener: ((Int) -> Unit)? = null
    var onSkinIndexChangedListener: ((Int) -> Unit)? = null

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val edgeFadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }

    private val ease = PathInterpolator(0.32f, 0.72f, 0f, 1f)

    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    fun setLimitValue(value: Int) {
        snapAnimator?.cancel()
        val max = maxOf(maxValue, value)
        maxValue = max
        val clamped = value.coerceIn(minValue, max)
        currentValue = clamped.toFloat()
        lastHapticStep = clamped
        invalidate()
    }

    fun getLimitValue(): Int = currentValue.roundToInt().coerceIn(minValue, maxValue)

    fun setSkinIndex(index: Int, animate: Boolean = false) {
        snapAnimator?.cancel()
        val clamped = index.coerceIn(0, (skinCount - 1).coerceAtLeast(0))
        lastHapticStep = clamped
        if (!animate) {
            currentValue = clamped.toFloat()
            invalidate()
            return
        }
        snapAnimator = ValueAnimator.ofFloat(currentValue, clamped.toFloat()).apply {
            duration = 200L
            interpolator = ease
            addUpdateListener {
                currentValue = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val d = resources.displayMetrics.density
        val defaultH = if (mode == Mode.LIMIT) (64f * d).toInt() else (46f * d).toInt()
        setMeasuredDimension(resolveSize((280f * d).toInt(), widthMeasureSpec), resolveSize(defaultH, heightMeasureSpec))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0) {
            edgeFadePaint.shader = LinearGradient(
                0f, 0f, w.toFloat(), 0f,
                intArrayOf(Color.TRANSPARENT, Color.BLACK, Color.BLACK, Color.TRANSPARENT),
                floatArrayOf(0f, 0.25f, 0.75f, 1f),
                Shader.TileMode.CLAMP
            )
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val d = resources.displayMetrics.density
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                snapAnimator?.cancel()
                lastTouchX = event.x
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - lastTouchX
                lastTouchX = event.x
                if (mode == Mode.LIMIT) {
                    val stepPx = 10f * d
                    currentValue = (currentValue - dx / stepPx).coerceIn(minValue.toFloat(), maxValue.toFloat())
                    val rounded = currentValue.roundToInt().coerceIn(minValue, maxValue)
                    if (rounded != lastHapticStep) {
                        lastHapticStep = rounded
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onValueChangedListener?.invoke(rounded)
                    }
                } else {
                    val stepPx = 44f * d
                    val maxIdx = (skinCount - 1).coerceAtLeast(0).toFloat()
                    currentValue = (currentValue - dx / stepPx).coerceIn(0f, maxIdx)
                    val nearest = currentValue.roundToInt().coerceIn(0, (skinCount - 1).coerceAtLeast(0))
                    if (nearest != lastHapticStep) {
                        lastHapticStep = nearest
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onSkinIndexChangedListener?.invoke(nearest)
                    }
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                if (mode == Mode.LIMIT) {
                    val snapped = currentValue.roundToInt().coerceIn(minValue, maxValue)
                    currentValue = snapped.toFloat()
                    onValueChangedListener?.invoke(snapped)
                    invalidate()
                } else {
                    val nearest = currentValue.roundToInt().coerceIn(0, (skinCount - 1).coerceAtLeast(0))
                    setSkinIndex(nearest, animate = true)
                    onSkinIndexChangedListener?.invoke(nearest)
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = resources.displayMetrics.density
        val w = width.toFloat()
        val h = height.toFloat()
        val centerX = w / 2f

        if (mode == Mode.LIMIT) {
            val radius = 14f * d
            bgPaint.color = ContextCompat.getColor(context, R.color.pearl_surface)
            canvas.drawRoundRect(0f, 0f, w, h, radius, radius, bgPaint)
            borderPaint.color = ContextCompat.getColor(context, R.color.pearl_card_border)
            borderPaint.strokeWidth = 1f * d
            canvas.drawRoundRect(0.5f * d, 0.5f * d, w - 0.5f * d, h - 0.5f * d, radius, radius, borderPaint)

            val stepPx = 10f * d
            val tickTop = h * 0.36f
            val tickBottom = h * 0.80f
            val majorBottom = h * 0.86f
            tickPaint.color = ContextCompat.getColor(context, R.color.pearl_ink_faint)
            tickPaint.strokeWidth = 1.2f * d

            val offset = currentValue * stepPx
            val minTick = ((offset - centerX) / stepPx).toInt() - 2
            val maxTick = ((offset + centerX) / stepPx).toInt() + 2
            for (i in minTick..maxTick) {
                val x = centerX + (i * stepPx - offset)
                if (x < 6f * d || x > w - 6f * d) continue
                val isMajor = i % 5 == 0
                tickPaint.alpha = if (isMajor) 220 else 135
                canvas.drawLine(x, tickTop, x, if (isMajor) majorBottom else tickBottom, tickPaint)
            }
        } else {
            val saveCount = canvas.saveLayer(0f, 0f, w, h, null)
            val tickSpacing = 8.5f * d
            val pxPerSkin = 44f * d
            val offset = currentValue * pxPerSkin
            val tickTop = h * 0.34f
            val tickBottom = h * 0.88f

            tickPaint.color = ContextCompat.getColor(context, R.color.pearl_ink)
            tickPaint.alpha = 115
            tickPaint.strokeWidth = 1.1f * d

            val firstIdx = ((offset - centerX) / tickSpacing).toInt() - 2
            val lastIdx = ((offset + centerX) / tickSpacing).toInt() + 2
            for (i in firstIdx..lastIdx) {
                val x = centerX + (i * tickSpacing - offset)
                if (x < 0f || x > w) continue
                canvas.drawLine(x, tickTop, x, tickBottom, tickPaint)
            }
            if (edgeFadePaint.shader != null) {
                canvas.drawRect(0f, 0f, w, h, edgeFadePaint)
            }
            canvas.restoreToCount(saveCount)
        }

        // Center yellow needle (#E8B100)
        needlePaint.color = ContextCompat.getColor(context, R.color.pearl_needle)
        needlePaint.strokeWidth = 3f * d
        val vPad = if (mode == Mode.LIMIT) 10f * d else 4f * d
        if (abs(h - 2f * vPad) > 0f) {
            canvas.drawLine(centerX, vPad, centerX, h - vPad, needlePaint)
        }
    }

    override fun onDetachedFromWindow() {
        snapAnimator?.cancel()
        snapAnimator = null
        super.onDetachedFromWindow()
    }
}
