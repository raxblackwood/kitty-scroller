package com.antiscroller.kitty.ui.pearl

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.antiscroller.kitty.R
import kotlin.math.abs

/**
 * Right-edge concave-filleted jet-black tray shown over Google Pay so the user can turn off
 * Clawse Accessibility in one tap if UPI payments are blocked, or tap Keep On / swipe right to dismiss.
 */
class GPayEdgeTrayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var onTurnOffClick: (() -> Unit)? = null
    var onKeepOnClick: (() -> Unit)? = null

    private val d = resources.displayMetrics.density
    private val bumpWidth = 54f * d
    private val filletR = 26f * d
    private val bodyHeight = 132f * d
    private val labelGap = 14f * d
    private val totalWidth = 144f * d
    private val totalHeight = bodyHeight + 2f * filletR

    private val blackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.FILL
    }
    private val labelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(215, 255, 255, 255)
        style = Paint.Style.FILL
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1C1B1F")
        textSize = 11.5f * d
        letterSpacing = 0.08f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
    }

    private val bumpPath = Path()
    private val iconOff: Drawable? = ContextCompat.getDrawable(context, R.drawable.ic_pearl_accessibility_off)?.mutate()
    private val iconKeep: Drawable? = ContextCompat.getDrawable(context, R.drawable.ic_pearl_accessibility)?.mutate()?.apply {
        setTint(Color.parseColor("#8A8A8E"))
    }

    private var downX = 0f
    private var downY = 0f
    private var tracking = false

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(totalWidth.toInt(), totalHeight.toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildBumpPath(w.toFloat(), h.toFloat())
    }

    private fun rebuildBumpPath(w: Float, h: Float) {
        bumpPath.reset()
        val left = w - bumpWidth
        val bodyTop = filletR
        val bodyBottom = h - filletR
        val cornerR = 28f * d

        // Start at top-right outer fillet tip
        bumpPath.moveTo(w, 0f)
        // Top concave fillet curving smoothly down onto the bump left shoulder
        bumpPath.quadTo(w, bodyTop, left + cornerR, bodyTop)
        // Top-left convex shoulder
        bumpPath.quadTo(left, bodyTop, left, bodyTop + cornerR)
        // Left vertical edge
        bumpPath.lineTo(left, bodyBottom - cornerR)
        // Bottom-left convex shoulder
        bumpPath.quadTo(left, bodyBottom, left + cornerR, bodyBottom)
        // Bottom concave fillet curving smoothly back to screen right edge
        bumpPath.quadTo(w, bodyBottom, w, h)
        bumpPath.close()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()

        canvas.drawPath(bumpPath, blackPaint)

        val iconSize = (26f * d).toInt()
        val bumpCenterX = w - bumpWidth / 2f
        val topIconCy = filletR + bodyHeight * 0.30f
        val bottomIconCy = filletR + bodyHeight * 0.70f

        iconOff?.let {
            val half = iconSize / 2
            it.setBounds(
                (bumpCenterX - half).toInt(),
                (topIconCy - half).toInt(),
                (bumpCenterX + half).toInt(),
                (topIconCy + half).toInt()
            )
            it.draw(canvas)
        }

        iconKeep?.let {
            val half = iconSize / 2
            it.setBounds(
                (bumpCenterX - half).toInt(),
                (bottomIconCy - half).toInt(),
                (bumpCenterX + half).toInt(),
                (bottomIconCy + half).toInt()
            )
            it.draw(canvas)
        }

        // Crisp "TURN OFF" pill label aligned with the top red crossed-out icon
        val labelText = "TURN OFF"
        val textW = labelPaint.measureText(labelText)
        val labelRight = w - bumpWidth - labelGap
        val padH = 8f * d
        val padV = 4f * d
        val fm = labelPaint.fontMetrics
        val textBaseline = topIconCy - (fm.ascent + fm.descent) / 2f
        canvas.drawRoundRect(
            labelRight - textW - padH * 2f,
            textBaseline + fm.ascent - padV,
            labelRight,
            textBaseline + fm.descent + padV,
            10f * d,
            10f * d,
            labelBgPaint
        )
        canvas.drawText(labelText, labelRight - padH, textBaseline, labelPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val w = width.toFloat()
        val bumpLeft = w - bumpWidth
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // Only capture touches on the black notch or the TURN OFF label
                val hitLabel = event.y in (filletR - 6f * d)..(filletR + bodyHeight * 0.55f)
                if (event.x >= bumpLeft - 12f * d || hitLabel) {
                    downX = event.x
                    downY = event.y
                    tracking = true
                    return true
                }
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!tracking) return false
                val dx = (event.x - downX).coerceAtLeast(0f)
                translationX = dx
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!tracking) return false
                tracking = false
                val dx = event.x - downX
                val dy = event.y - downY
                if (dx > 28f * d) {
                    animate().translationX(totalWidth).setDuration(180L).withEndAction {
                        onKeepOnClick?.invoke()
                    }.start()
                    return true
                }
                animate().translationX(0f).setDuration(150L).start()
                if (abs(dx) < 12f * d && abs(dy) < 12f * d) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    val splitY = height / 2f
                    if (event.y <= splitY) {
                        onTurnOffClick?.invoke()
                    } else {
                        onKeepOnClick?.invoke()
                    }
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                tracking = false
                animate().translationX(0f).setDuration(150L).start()
                return false
            }
        }
        return super.onTouchEvent(event)
    }
}
