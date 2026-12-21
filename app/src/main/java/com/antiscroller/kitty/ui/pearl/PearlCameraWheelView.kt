package com.antiscroller.kitty.ui.pearl

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.PathInterpolator
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.antiscroller.kitty.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure Kotlin curve and depth math for [PearlCameraWheelView] so behavior is JVM unit-testable.
 */
object PearlCameraWheelMath {
    fun arcOffsetY(dxNormalized: Float, maxDropPx: Float): Float =
        maxDropPx * (dxNormalized * dxNormalized).coerceIn(0f, 1.5f)

    fun depthScale(distanceFromCenter: Float): Float {
        val t = (distanceFromCenter / 2.5f).coerceIn(0f, 1f)
        return 1.0f - 0.52f * t
    }

    fun depthAlpha(distanceFromCenter: Float): Float {
        val t = (distanceFromCenter / 3.2f).coerceIn(0f, 1f)
        return 1.0f - t
    }
}

/**
 * iPhone Camera-inspired curved arc wheel selector with smooth rotational depth tapering
 * and haloed Clawse cyan focal stop, replacing both the tick ruler and page dots on Skins.
 */
class PearlCameraWheelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var itemCount: Int = 9
        set(value) {
            field = value.coerceAtLeast(1)
            currentPosition = currentPosition.coerceIn(0f, (field - 1).toFloat())
            invalidate()
        }

    var onIndexChangedListener: ((Int) -> Unit)? = null

    private var currentPosition: Float = 0f
    private var lastHapticIndex: Int = 0
    private var downX: Float = 0f
    private var lastTouchX: Float = 0f
    private var didDrag: Boolean = false
    private var settleAnimator: ValueAnimator? = null

    private val soothingEase = PathInterpolator(0.22f, 1f, 0.36f, 1f)

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val pipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val edgeFadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private val arcPath = Path()

    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    fun setSelectedIndex(index: Int, animate: Boolean = true) {
        settleAnimator?.cancel()
        val clamped = index.coerceIn(0, (itemCount - 1).coerceAtLeast(0))
        lastHapticIndex = clamped
        if (!animate || width == 0) {
            currentPosition = clamped.toFloat()
            invalidate()
            return
        }
        settleAnimator = ValueAnimator.ofFloat(currentPosition, clamped.toFloat()).apply {
            duration = 340L
            interpolator = soothingEase
            addUpdateListener {
                currentPosition = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val d = resources.displayMetrics.density
        setMeasuredDimension(resolveSize((280f * d).toInt(), widthMeasureSpec), resolveSize((68f * d).toInt(), heightMeasureSpec))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0) {
            edgeFadePaint.shader = LinearGradient(
                0f, 0f, w.toFloat(), 0f,
                intArrayOf(Color.TRANSPARENT, Color.BLACK, Color.BLACK, Color.TRANSPARENT),
                floatArrayOf(0f, 0.22f, 0.78f, 1f),
                Shader.TileMode.CLAMP
            )
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val d = resources.displayMetrics.density
        val stepPx = 56f * d
        val maxIdx = (itemCount - 1).coerceAtLeast(0).toFloat()

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                settleAnimator?.cancel()
                downX = event.x
                lastTouchX = event.x
                didDrag = false
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val totalDx = abs(event.x - downX)
                if (totalDx > 6f * d) didDrag = true
                val dx = event.x - lastTouchX
                lastTouchX = event.x
                currentPosition = (currentPosition - dx / stepPx).coerceIn(0f, maxIdx)
                val nearest = currentPosition.roundToInt().coerceIn(0, (itemCount - 1).coerceAtLeast(0))
                if (nearest != lastHapticIndex) {
                    lastHapticIndex = nearest
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onIndexChangedListener?.invoke(nearest)
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                val maxStop = (itemCount - 1).coerceAtLeast(0)
                if (!didDrag && event.actionMasked == MotionEvent.ACTION_UP) {
                    val deltaStops = ((event.x - width / 2f) / stepPx).roundToInt()
                    val target = (currentPosition.roundToInt() + deltaStops).coerceIn(0, maxStop)
                    setSelectedIndex(target, animate = true)
                    if (target != lastHapticIndex) {
                        lastHapticIndex = target
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    onIndexChangedListener?.invoke(target)
                } else {
                    val nearest = currentPosition.roundToInt().coerceIn(0, maxStop)
                    setSelectedIndex(nearest, animate = true)
                    onIndexChangedListener?.invoke(nearest)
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
        if (w <= 0f || h <= 0f) return

        val centerX = w / 2f
        val apexY = h * 0.44f
        val maxDropPx = 18f * d
        val stepPx = 56f * d
        val accent = ContextCompat.getColor(context, R.color.pearl_teal_border)
        val ink = ContextCompat.getColor(context, R.color.pearl_ink)
        val faint = ContextCompat.getColor(context, R.color.pearl_ink_faint)

        val saveCount = canvas.saveLayer(0f, 0f, w, h, null)

        // Gentle parabolic wheel track with no rigid ruler ticks
        arcPath.reset()
        val steps = 32
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val x = w * t
            val dxNorm = (x - centerX) / (w * 0.46f)
            val y = apexY + PearlCameraWheelMath.arcOffsetY(dxNorm, maxDropPx)
            if (i == 0) arcPath.moveTo(x, y) else arcPath.lineTo(x, y)
        }
        trackPaint.color = ColorUtils.setAlphaComponent(ink, 26)
        trackPaint.strokeWidth = 1.5f * d
        canvas.drawPath(arcPath, trackPaint)

        // Faint half-stop micro-dots between main stops for tactile motion feedback
        for (i in 0 until (itemCount - 1)) {
            val midPos = i + 0.5f
            val dist = abs(midPos - currentPosition)
            if (dist > 3.2f) continue
            val x = centerX + (midPos - currentPosition) * stepPx
            val dxNorm = (x - centerX) / (w * 0.46f)
            val y = apexY + PearlCameraWheelMath.arcOffsetY(dxNorm, maxDropPx)
            val alpha = (PearlCameraWheelMath.depthAlpha(dist) * 58f).toInt().coerceIn(0, 255)
            pipPaint.color = ColorUtils.setAlphaComponent(faint, alpha)
            canvas.drawCircle(x, y, 1.4f * d * PearlCameraWheelMath.depthScale(dist), pipPaint)
        }

        // Main stop pips along the curved lens arc
        for (i in 0 until itemCount) {
            val dist = abs(i.toFloat() - currentPosition)
            if (dist > 3.4f) continue
            val x = centerX + (i.toFloat() - currentPosition) * stepPx
            val dxNorm = (x - centerX) / (w * 0.46f)
            val y = apexY + PearlCameraWheelMath.arcOffsetY(dxNorm, maxDropPx)
            val focus = (1f - (dist / 0.65f)).coerceIn(0f, 1f)
            val baseR = 4.6f * d * PearlCameraWheelMath.depthScale(dist) + (1.6f * d * focus)
            val alpha = (PearlCameraWheelMath.depthAlpha(dist) * (120f + 135f * focus)).toInt().coerceIn(0, 255)
            val blendedColor = ColorUtils.blendARGB(faint, accent, focus)
            pipPaint.color = ColorUtils.setAlphaComponent(blendedColor, alpha)
            canvas.drawCircle(x, y, baseR, pipPaint)
        }

        if (edgeFadePaint.shader != null) {
            canvas.drawRect(0f, 0f, w, h, edgeFadePaint)
        }
        canvas.restoreToCount(saveCount)

        // Centered stationary lens ring + tiny top index dot over the arc apex
        val nearestDist = abs(currentPosition - currentPosition.roundToInt())
        val snapEmphasis = (1f - (nearestDist * 2.2f)).coerceIn(0f, 1f)
        haloPaint.color = ColorUtils.setAlphaComponent(accent, (120 + 135 * snapEmphasis).toInt())
        haloPaint.strokeWidth = 2.0f * d
        canvas.drawCircle(centerX, apexY, (11.5f + 1.5f * snapEmphasis) * d, haloPaint)

        pipPaint.color = ColorUtils.setAlphaComponent(accent, 235)
        canvas.drawCircle(centerX, apexY - 19f * d, 2.2f * d, pipPaint)
    }

    override fun onDetachedFromWindow() {
        settleAnimator?.cancel()
        settleAnimator = null
        super.onDetachedFromWindow()
    }
}
