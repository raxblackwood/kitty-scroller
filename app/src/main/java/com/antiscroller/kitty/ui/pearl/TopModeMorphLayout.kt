package com.antiscroller.kitty.ui.pearl

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import androidx.core.content.res.ResourcesCompat
import com.antiscroller.kitty.R
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min

/**
 * Pure geometry math for the top-edge flat capsule -> liquid metaball droplet -> portal bloom morph.
 * At progress == 0 the capsule is strictly flat with zero droop or protrusion.
 */
object TopModeMorphMath {

    data class RectMetrics(
        val x: Float,
        val y: Float,
        val w: Float,
        val h: Float,
        val r: Float
    )

    data class FrameMetrics(
        val pill: RectMetrics,
        val drop: RectMetrics,
        val blurStd: Float,
        val shellAlpha: Float,
        val previewAlpha: Float,
        val previewScale: Float,
        val incomingAlpha: Float,
        val incomingScale: Float,
        val outgoingPushY: Float,
        val outgoingScale: Float,
        val outgoingAlpha: Float,
        val scrimAlpha: Float,
        val capsuleContentAlpha: Float,
        val capsuleContentScale: Float,
        val useGooFilter: Boolean
    )

    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    fun smoothstep(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun easeLiquid(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return if (c < 0.5f) {
            4f * c * c * c
        } else {
            val k = -2f * c + 2f
            1f - (k * k * k) / 2f
        }
    }

    fun compute(width: Float, height: Float, density: Float, progress: Float): FrameMetrics {
        val cx = width / 2f
        val e = progress.coerceIn(0f, 1f)

        val restPillW = 148f * density
        val restPillH = 38f * density
        val restPillY = 14f * density
        val restPillR = restPillH / 2f

        if (e <= 0.001f) {
            val pill = RectMetrics(cx - restPillW / 2f, restPillY, restPillW, restPillH, restPillR)
            val drop = RectMetrics(cx - restPillR, restPillY, restPillH, restPillH, restPillR)
            return FrameMetrics(
                pill = pill,
                drop = drop,
                blurStd = 0f,
                shellAlpha = 1f,
                previewAlpha = 0f,
                previewScale = 0.78f,
                incomingAlpha = 0f,
                incomingScale = 0.90f,
                outgoingPushY = 0f,
                outgoingScale = 1f,
                outgoingAlpha = 1f,
                scrimAlpha = 0f,
                capsuleContentAlpha = 1f,
                capsuleContentScale = 1f,
                useGooFilter = false
            )
        }

        val pillContract = smoothstep(0f, 0.35f, e)
        val pillExpandOut = smoothstep(0.62f, 0.90f, e)
        val pillW = lerp(lerp(restPillW, 118f * density, pillContract), width + 24f * density, pillExpandOut)
        val pillH = lerp(lerp(restPillH, 32f * density, pillContract), 68f * density, pillExpandOut)
        val pillY = lerp(lerp(restPillY, 10f * density, pillContract), -12f * density, pillExpandOut)
        val pillR = lerp(pillH / 2f, 0f, smoothstep(0.72f, 0.90f, e))

        val pullOut = smoothstep(0f, 0.38f, e)
        val swell = smoothstep(0.32f, 0.78f, e)
        val fill = smoothstep(0.72f, 1.0f, e)

        var dropW = lerp(restPillH, 126f * density, pullOut)
        dropW = lerp(dropW, width - 24f * density, swell)
        dropW = lerp(dropW, width + 20f * density, fill)

        var dropH = lerp(restPillH, 126f * density, pullOut)
        dropH = lerp(dropH, height * 0.74f, swell)
        dropH = lerp(dropH, height + 24f * density, fill)

        var dropY = lerp(restPillY, 68f * density, pullOut)
        dropY = lerp(dropY, 62f * density, swell)
        dropY = lerp(dropY, -12f * density, fill)

        var dropR = lerp(restPillR, 63f * density, pullOut)
        dropR = lerp(dropR, 76f * density, swell)
        dropR = lerp(dropR, 32f * density, fill)
        dropR = min(dropR, min(dropW / 2f, dropH / 2f))

        val useGoo = e < 0.88f
        val blurStd = if (useGoo) {
            (lerp(8f, 13f, smoothstep(0f, 0.25f, e)) * (1f - smoothstep(0.76f, 0.88f, e)) * density).coerceAtLeast(0.5f)
        } else 0f

        val previewIn = smoothstep(0.16f, 0.32f, e)
        val previewOut = 1f - smoothstep(0.46f, 0.62f, e)

        val inReveal = smoothstep(0.42f, 0.78f, e)

        return FrameMetrics(
            pill = RectMetrics(cx - pillW / 2f, pillY, pillW, pillH, pillR),
            drop = RectMetrics(cx - dropW / 2f, dropY, dropW, dropH, dropR),
            blurStd = blurStd,
            shellAlpha = 1f - smoothstep(0.84f, 0.98f, e),
            previewAlpha = previewIn * previewOut,
            previewScale = lerp(0.78f, 1f, previewIn),
            incomingAlpha = inReveal,
            incomingScale = lerp(0.90f, 1f, inReveal),
            outgoingPushY = smoothstep(0f, 1f, e) * 86f * density,
            outgoingScale = 1f - smoothstep(0f, 1f, e) * 0.055f,
            outgoingAlpha = 1f - smoothstep(0.62f, 0.95f, e),
            scrimAlpha = smoothstep(0f, 0.7f, e) * 0.20f,
            capsuleContentAlpha = 1f - smoothstep(0f, 0.14f, e),
            capsuleContentScale = lerp(1f, 0.88f, smoothstep(0f, 0.16f, e)),
            useGooFilter = useGoo
        )
    }
}

/**
 * Container holding Child 0 (`layerHome` = Reels mode) and Child 1 (`layerGamesHome` = Games mode).
 *
 * At rest, renders a razor-sharp flat `#0B0D12` top capsule (zero droop). Tapping the capsule or
 * pulling down activates a GPU metaball liquid droplet fuse (`RenderEffect` blur + alpha threshold
 * on API 31+, smooth cubic neck bridge fallback on API 26-30) that blooms into the other mode.
 */
class TopModeMorphLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    var showingGamesMode: Boolean = false
        private set

    var peekLabel: String = "Games"
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var peekSubtitle: String = "Off"
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var peekDotColor: Int = Color.parseColor("#F5DC86")
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var onModeChanged: ((showingGames: Boolean) -> Unit)? = null

    private val d = resources.displayMetrics.density
    private val capsulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0B0D12")
        style = Paint.Style.FILL
    }
    private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0B0D12")
        style = Paint.Style.FILL
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 12.5f * d
        typeface = ResourcesCompat.getFont(context, R.font.figtree_semibold) ?: Typeface.DEFAULT_BOLD
    }
    private val previewArrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 20f * d
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val previewTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 13.5f * d
        textAlign = Paint.Align.CENTER
        typeface = ResourcesCompat.getFont(context, R.font.figtree_semibold) ?: Typeface.DEFAULT_BOLD
    }
    private val previewSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(170, 255, 255, 255)
        textSize = 11f * d
        textAlign = Paint.Align.CENTER
        typeface = ResourcesCompat.getFont(context, R.font.figtree_medium) ?: Typeface.DEFAULT
    }

    private val tmpRect = RectF()
    private val bridgePath = Path()
    private val clipPath = Path()

    // Dedicated pure-monochrome layer so API 31+ RenderEffect fuses pill + droplet seamlessly on GPU.
    private val gooSurfaceView: View = object : View(context) {
        override fun onDraw(canvas: Canvas) {
            if (width <= 0 || height <= 0) return
            val m = TopModeMorphMath.compute(width.toFloat(), height.toFloat(), d, morphProgress)
            capsulePaint.alpha = 255

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && m.useGooFilter) {
                drawFallbackBridge(canvas, width.toFloat(), m)
            }
            tmpRect.set(m.pill.x, m.pill.y, m.pill.x + m.pill.w, m.pill.y + m.pill.h)
            canvas.drawRoundRect(tmpRect, m.pill.r, m.pill.r, capsulePaint)

            if (morphProgress > 0.001f) {
                tmpRect.set(m.drop.x, m.drop.y, m.drop.x + m.drop.w, m.drop.y + m.drop.h)
                canvas.drawRoundRect(tmpRect, m.drop.r, m.drop.r, capsulePaint)
            }
        }
    }.apply {
        isClickable = false
        isFocusable = false
        visibility = View.GONE
    }

    private val gooColorFilter = ColorMatrixColorFilter(
        ColorMatrix(
            floatArrayOf(
                1f, 0f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f, 0f,
                0f, 0f, 1f, 0f, 0f,
                0f, 0f, 0f, 28f, -14f * 255f
            )
        )
    )

    private var morphProgress = 0f
    private var settleScale = 1f
    private var morphAnimator: ValueAnimator? = null
    private var settleAnimator: ValueAnimator? = null
    private var lastBlurQuantized = -1f
    private var tracking = false
    private var candidatePull = false
    private var downOnCapsule = false
    private var dragged = false
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private var startP = 0f

    init {
        setWillNotDraw(false)
        addView(gooSurfaceView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun isHandlingTopGesture(): Boolean = tracking || morphProgress > 0.001f

    fun setTopInsetPadding(topPx: Int) {
        topInsetPx = topPx
        invalidate()
    }

    private var topInsetPx = 0

    override fun onFinishInflate() {
        super.onFinishInflate()
        // Keep gooSurfaceView strictly above content layers during morph draws.
        if (indexOfChild(gooSurfaceView) != childCount - 1) {
            removeView(gooSurfaceView)
            addView(gooSurfaceView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
        syncChildVisibility()
    }

    private fun reelsChild(): View? {
        for (i in 0 until childCount) {
            val c = getChildAt(i)
            if (c !== gooSurfaceView) return c
        }
        return null
    }

    private fun gamesChild(): View? {
        var found = 0
        for (i in 0 until childCount) {
            val c = getChildAt(i)
            if (c !== gooSurfaceView) {
                if (found == 1) return c
                found++
            }
        }
        return null
    }

    fun showGames(games: Boolean, animate: Boolean = false) {
        if (showingGamesMode == games && morphProgress == 0f) return
        if (!animate) {
            morphAnimator?.cancel()
            settleAnimator?.cancel()
            morphProgress = 0f
            settleScale = 1f
            showingGamesMode = games
            clearGooFilter()
            syncChildVisibility()
            invalidate()
        } else {
            animateMorphTo(1f)
        }
    }

    fun resetIdleIfNeeded() {
        if (morphAnimator?.isRunning == true || tracking) return
        settleAnimator?.cancel()
        morphProgress = 0f
        settleScale = 1f
        candidatePull = false
        downOnCapsule = false
        dragged = false
        clearGooFilter()
        syncChildVisibility()
        invalidate()
    }

    private fun syncChildVisibility() {
        val reels = reelsChild()
        val games = gamesChild()
        if (morphProgress <= 0.001f) {
            reels?.alpha = 1f; reels?.scaleX = 1f; reels?.scaleY = 1f; reels?.translationY = 0f
            games?.alpha = 1f; games?.scaleX = 1f; games?.scaleY = 1f; games?.translationY = 0f
            if (showingGamesMode) {
                games?.visibility = View.VISIBLE
                reels?.visibility = View.INVISIBLE
            } else {
                reels?.visibility = View.VISIBLE
                games?.visibility = View.INVISIBLE
            }
            gooSurfaceView.visibility = View.GONE
        } else {
            reels?.visibility = View.VISIBLE
            games?.visibility = View.VISIBLE
            gooSurfaceView.visibility = View.VISIBLE
        }
    }

    private fun isHitOnCapsule(x: Float, y: Float): Boolean {
        val cx = width / 2f
        val halfW = 92f * d
        val top = topInsetPx.toFloat()
        val bot = top + 64f * d
        return x in (cx - halfW)..(cx + halfW) && y in top..bot
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (width <= 0 || height <= 0) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                settleAnimator?.cancel()
                settleScale = 1f
                if (morphProgress >= 0.80f) {
                    morphAnimator?.cancel()
                    morphProgress = 0f
                    clearGooFilter()
                    showingGamesMode = !showingGamesMode
                    onModeChanged?.invoke(showingGamesMode)
                    syncChildVisibility()
                    invalidate()
                }
                downX = ev.x
                downY = ev.y
                downTime = ev.eventTime
                startP = morphProgress
                if (isHitOnCapsule(ev.x, ev.y)) {
                    morphAnimator?.cancel()
                    tracking = true
                    downOnCapsule = true
                    candidatePull = false
                    dragged = false
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
                tracking = false
                downOnCapsule = false
                candidatePull = ev.y < height * 0.45f
            }
            MotionEvent.ACTION_MOVE -> {
                if (candidatePull) {
                    val dx = ev.x - downX
                    val dy = ev.y - downY
                    if (dy > 20f * d && abs(dy) > abs(dx) * 1.4f) {
                        morphAnimator?.cancel()
                        tracking = true
                        downOnCapsule = false
                        dragged = true
                        candidatePull = false
                        downY = ev.y
                        downTime = ev.eventTime
                        parent?.requestDisallowInterceptTouchEvent(true)
                        return true
                    } else if (dy < -16f * d || abs(dx) > 22f * d) {
                        candidatePull = false
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                candidatePull = false
                downOnCapsule = false
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!tracking && !candidatePull) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - downX
                val dy = event.y - downY
                if (!tracking && candidatePull) {
                    if (dy > 20f * d && abs(dy) > abs(dx) * 1.4f) {
                        morphAnimator?.cancel()
                        tracking = true
                        downOnCapsule = false
                        dragged = true
                        candidatePull = false
                        downY = event.y
                        downTime = event.eventTime
                        parent?.requestDisallowInterceptTouchEvent(true)
                    } else {
                        return true
                    }
                }
                if (!tracking) return false
                if (abs(dy) > 6f * d) dragged = true
                val span = (height * 0.42f).coerceAtLeast(220f * d)
                morphProgress = (startP + dy / span).coerceIn(0f, 0.96f)
                updateGooFilter()
                syncChildVisibility()
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP -> {
                val wasTracking = tracking
                val wasDownOnCapsule = downOnCapsule
                tracking = false
                candidatePull = false
                downOnCapsule = false
                parent?.requestDisallowInterceptTouchEvent(false)
                if (!wasTracking) return true
                val dy = event.y - downY
                val quickFlick = dy > 28f * d && (event.eventTime - downTime) < 280L
                if ((wasDownOnCapsule && !dragged) || morphProgress >= 0.24f || quickFlick) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    animateMorphTo(1f)
                } else {
                    animateMorphTo(0f)
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                val wasTracking = tracking
                tracking = false
                candidatePull = false
                downOnCapsule = false
                parent?.requestDisallowInterceptTouchEvent(false)
                if (wasTracking) animateMorphTo(0f)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun animateMorphTo(target: Float) {
        morphAnimator?.cancel()
        settleAnimator?.cancel()
        settleScale = 1f
        val start = morphProgress
        val dist = abs(target - start).coerceAtLeast(0.35f)
        val dur = ((if (target >= 0.99f) 360f else 210f) * dist).toLong().coerceAtLeast(130L)
        var cancelled = false
        morphAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = dur
            interpolator = PathInterpolator(0.25f, 0.1f, 0.25f, 1f)
            addUpdateListener { anim ->
                val raw = anim.animatedValue as Float
                val k = if (target >= 0.99f) TopModeMorphMath.easeLiquid(raw) else (1f - (1f - raw) * (1f - raw) * (1f - raw))
                morphProgress = TopModeMorphMath.lerp(start, target, k)
                updateGooFilter()
                syncChildVisibility()
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (cancelled) return
                    val switched = target >= 0.99f
                    morphProgress = 0f
                    morphAnimator = null
                    clearGooFilter()
                    if (switched) {
                        showingGamesMode = !showingGamesMode
                        onModeChanged?.invoke(showingGamesMode)
                        syncChildVisibility()
                        playSettlePop()
                    } else {
                        syncChildVisibility()
                        invalidate()
                    }
                }
            })
            start()
        }
    }

    private fun playSettlePop() {
        settleAnimator?.cancel()
        settleAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 160L
            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                settleScale = (1f - exp(-10f * t) * cos(10f * t) * 0.12f).toFloat()
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    settleScale = 1f
                    settleAnimator = null
                    invalidate()
                }
            })
            start()
        }
    }

    private fun updateGooFilter() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val m = TopModeMorphMath.compute(width.toFloat(), height.toFloat(), d, morphProgress)
        if (!m.useGooFilter) {
            clearGooFilter()
            return
        }
        val q = ((m.blurStd / 1.5f).toInt() * 1.5f).coerceAtLeast(1.5f)
        if (q == lastBlurQuantized) return
        lastBlurQuantized = q
        val blur = RenderEffect.createBlurEffect(q, q, Shader.TileMode.CLAMP)
        val matrix = RenderEffect.createColorFilterEffect(gooColorFilter)
        gooSurfaceView.setRenderEffect(RenderEffect.createChainEffect(matrix, blur))
    }

    private fun clearGooFilter() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            gooSurfaceView.setRenderEffect(null)
        }
        lastBlurQuantized = -1f
    }

    override fun onDetachedFromWindow() {
        morphAnimator?.cancel()
        morphAnimator = null
        settleAnimator?.cancel()
        settleAnimator = null
        clearGooFilter()
        super.onDetachedFromWindow()
    }

    private fun drawFallbackBridge(canvas: Canvas, w: Float, m: TopModeMorphMath.FrameMetrics) {
        val cx = w / 2f
        val topY = m.pill.y + m.pill.h * 0.65f
        val botY = m.drop.y + m.drop.r * 0.5f
        if (botY <= topY) return
        val topHalf = (m.pill.w * 0.36f).coerceAtLeast(24f * d)
        val waistHalf = topHalf * 0.52f
        val botHalf = (m.drop.w * 0.42f).coerceAtMost(topHalf + 18f * d)
        bridgePath.reset()
        bridgePath.moveTo(cx - topHalf, topY)
        bridgePath.lineTo(cx + topHalf, topY)
        bridgePath.cubicTo(
            cx + waistHalf, TopModeMorphMath.lerp(topY, botY, 0.42f),
            cx + waistHalf, TopModeMorphMath.lerp(topY, botY, 0.68f),
            cx + botHalf, botY
        )
        bridgePath.lineTo(cx - botHalf, botY)
        bridgePath.cubicTo(
            cx - waistHalf, TopModeMorphMath.lerp(topY, botY, 0.68f),
            cx - waistHalf, TopModeMorphMath.lerp(topY, botY, 0.42f),
            cx - topHalf, topY
        )
        bridgePath.close()
        canvas.drawPath(bridgePath, capsulePaint)
    }

    override fun dispatchDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) {
            super.dispatchDraw(canvas)
            return
        }

        val m = TopModeMorphMath.compute(w, h, d, morphProgress)
        val pillY = m.pill.y + topInsetPx
        val dropY = m.drop.y + topInsetPx

        if (morphProgress <= 0.001f) {
            super.dispatchDraw(canvas)
            // Razor-sharp flat capsule at rest (zero droop, zero filter)
            val save = canvas.save()
            val cx = w / 2f
            val cy = pillY + m.pill.h / 2f
            canvas.scale(settleScale, settleScale, cx, cy)
            tmpRect.set(m.pill.x, pillY, m.pill.x + m.pill.w, pillY + m.pill.h)
            capsulePaint.alpha = 255
            canvas.drawRoundRect(tmpRect, m.pill.r, m.pill.r, capsulePaint)
            drawRestingCapsuleContent(canvas, cx, cy, 255)
            canvas.restoreToCount(save)
            return
        }

        val outgoing = if (showingGamesMode) gamesChild() else reelsChild()
        val incoming = if (showingGamesMode) reelsChild() else gamesChild()
        val dt = drawingTime

        // 1. Outgoing screen gently slides downward and recedes
        if (outgoing != null && m.outgoingAlpha > 0.01f) {
            val saveOut = canvas.save()
            outgoing.alpha = m.outgoingAlpha
            canvas.translate(0f, m.outgoingPushY)
            canvas.scale(m.outgoingScale, m.outgoingScale, w / 2f, h / 2f)
            drawChild(canvas, outgoing, dt)
            canvas.restoreToCount(saveOut)
        }

        // 2. Subtle dark scrim
        if (m.scrimAlpha > 0.005f) {
            scrimPaint.alpha = (m.scrimAlpha * 255f).toInt().coerceIn(0, 255)
            canvas.drawRect(0f, 0f, w, h, scrimPaint)
        }

        // 3. Liquid metaball shell (GPU-fused via RenderEffect on API 31+)
        if (m.shellAlpha > 0.01f) {
            val saveGoo = canvas.save()
            canvas.translate(0f, topInsetPx.toFloat())
            gooSurfaceView.alpha = m.shellAlpha
            gooSurfaceView.invalidate()
            drawChild(canvas, gooSurfaceView, dt)
            canvas.restoreToCount(saveGoo)
        }

        // 4. Crisp white preview inside the liquid droplet while it stretches
        if (m.previewAlpha > 0.01f) {
            val saveP = canvas.save()
            val px = w / 2f
            val py = dropY + m.drop.h / 2f
            canvas.scale(m.previewScale, m.previewScale, px, py)
            val a = (m.previewAlpha * 255f).toInt().coerceIn(0, 255)
            previewArrowPaint.color = peekDotColor
            previewArrowPaint.alpha = a
            canvas.drawText("\u2193", px, py - 10f * d, previewArrowPaint)
            previewTitlePaint.alpha = a
            canvas.drawText(peekLabel, px, py + 11f * d, previewTitlePaint)
            previewSubPaint.alpha = ((a * 170) / 255).coerceIn(0, 255)
            canvas.drawText(peekSubtitle, px, py + 26f * d, previewSubPaint)
            canvas.restoreToCount(saveP)
        }

        // 5. Incoming screen blooming cleanly inside the rounded droplet portal
        if (incoming != null && m.incomingAlpha > 0.01f) {
            val saveIn = canvas.save()
            clipPath.reset()
            tmpRect.set(m.drop.x, dropY, m.drop.x + m.drop.w, dropY + m.drop.h)
            clipPath.addRoundRect(tmpRect, m.drop.r, m.drop.r, Path.Direction.CW)
            canvas.clipPath(clipPath)
            incoming.alpha = m.incomingAlpha
            canvas.scale(m.incomingScale, m.incomingScale, w / 2f, dropY + m.drop.h * 0.35f)
            drawChild(canvas, incoming, dt)
            canvas.restoreToCount(saveIn)
        }

        // 6. Fade resting capsule text out on pull start
        if (m.capsuleContentAlpha > 0.02f) {
            val saveC = canvas.save()
            val cx = w / 2f
            val cy = pillY + m.pill.h / 2f
            canvas.scale(m.capsuleContentScale, m.capsuleContentScale, cx, cy)
            drawRestingCapsuleContent(canvas, cx, cy, (m.capsuleContentAlpha * 255f).toInt().coerceIn(0, 255))
            canvas.restoreToCount(saveC)
        }
    }

    private fun drawRestingCapsuleContent(canvas: Canvas, cx: Float, cy: Float, alpha: Int) {
        val label = "$peekLabel \u00B7 $peekSubtitle"
        val dotR = 3.5f * d
        val gap = 7f * d
        val textW = pillTextPaint.measureText(label)
        val totalW = dotR * 2f + gap + textW
        val startX = cx - totalW / 2f

        dotPaint.color = peekDotColor
        dotPaint.alpha = alpha
        canvas.drawCircle(startX + dotR, cy, dotR, dotPaint)

        pillTextPaint.alpha = alpha
        val fm = pillTextPaint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(label, startX + dotR * 2f + gap, baseline, pillTextPaint)
    }
}
