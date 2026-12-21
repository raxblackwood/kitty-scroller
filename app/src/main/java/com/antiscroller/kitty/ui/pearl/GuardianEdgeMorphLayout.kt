package com.antiscroller.kitty.ui.pearl

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import com.antiscroller.kitty.R
import kotlin.math.abs
import kotlin.math.min

/**
 * Pure math for the side-edge concave-filleted liquid balloon morph so it can be unit-tested
 * without Android graphics stubs.
 */
object GuardianEdgeMorphMath {

    data class MorphMetrics(
        val bumpW: Float,
        val halfH: Float,
        val cornerR: Float,
        val filletR: Float
    )

    fun compute(width: Float, height: Float, density: Float, progress: Float): MorphMetrics {
        val p = progress.coerceIn(0f, 1f)
        val ease = if (p < 0.5f) {
            2f * p * p
        } else {
            val k = -2f * p + 2f
            1f - (k * k) / 2f
        }

        val restW = 52f * density
        val restH = 66f * density
        val restCr = 26f * density
        val restFillet = 26f * density

        val midW = maxOf(restW + 180f * density, width * 0.90f)
        val midH = maxOf(restH + 110f * density, height * 0.34f)
        val midCr = minOf(midH, midW) * 0.78f
        val midFillet = 44f * density

        return if (ease <= 0.55f) {
            val t = ease / 0.55f
            MorphMetrics(
                bumpW = restW + t * (midW - restW),
                halfH = restH + t * (midH - restH),
                cornerR = restCr + t * (midCr - restCr),
                filletR = restFillet + t * (midFillet - restFillet)
            )
        } else {
            val t = (ease - 0.55f) / 0.45f
            MorphMetrics(
                bumpW = midW + t * (width * 1.15f - midW),
                halfH = midH + t * (height * 0.62f - midH),
                cornerR = midCr + t * (4f * density - midCr),
                filletR = midFillet * (1f - t)
            )
        }
    }

    /**
     * Smoothly slides the destination opposite-edge tray into view during the tail of a forward
     * morph (p in 0.62..1.0) so switching back is immediately visible with zero post-morph lag.
     */
    fun incomingTrayScale(progress: Float, morphingForward: Boolean): Float {
        if (!morphingForward || progress <= 0.62f) return 0f
        val t = ((progress - 0.62f) / 0.38f).coerceIn(0f, 1f)
        return 1f - (1f - t) * (1f - t)
    }
}

/**
 * Container holding Child 0 (`layerHome` = personal Me) and Child 1 (`layerGuardianHome` = Guardian Home).
 *
 * When [guardianModeEnabled] is true, whichever screen is active renders a GPay-style concave
 * black edge tray on the opposite edge (right edge on Guardian Home peeking Me; left edge on Me
 * peeking Child). Dragging inward or tapping expands the concave tray into a liquid balloon portal
 * that reveals the other session smoothly.
 */
class GuardianEdgeMorphLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    data class HostPagePreview(
        val code: String,
        val shortTag: String,
        val countText: String,
        val loafDrawable: Drawable?,
        val holidayActive: Boolean
    )

    var guardianModeEnabled: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            if (!value) {
                morphAnimator?.cancel()
                clearOutgoingSnapshot()
                morphProgress = 0f
                morphTarget = 0f
                tracking = false
                candidateSwipe = false
                downOnTray = false
                showingGuardianHome = false
                currentPageIndex = 0
            } else {
                showingGuardianHome = currentPageIndex < hostPages.size
            }
            syncChildVisibility()
            updateSystemGestureExclusion()
            invalidate()
        }

    var showingGuardianHome: Boolean = true
        private set

    var currentPageIndex: Int = 0
        private set

    var hostPages: List<HostPagePreview> = emptyList()
        private set

    var onModeSwitched: ((showingGuardian: Boolean) -> Unit)? = null
    var onPrepareHostPage: ((hostIndex: Int) -> Unit)? = null
    var onPageSwitched: ((pageIndex: Int, hostCode: String?) -> Unit)? = null

    fun setHostPages(pages: List<HostPagePreview>, preferredCode: String? = null) {
        val prevCode = preferredCode ?: hostPages.getOrNull(currentPageIndex)?.code
        val wasInMe = guardianModeEnabled && currentPageIndex >= hostPages.size
        hostPages = pages.map { p ->
            p.copy(loafDrawable = p.loafDrawable?.mutate()?.also { (it as? BitmapDrawable)?.isFilterBitmap = false })
        }
        if (pages.isEmpty()) {
            guardianModeEnabled = false
            return
        }
        currentPageIndex = when {
            wasInMe -> pages.size
            prevCode != null -> pages.indexOfFirst { it.code == prevCode }.takeIf { it >= 0 } ?: 0
            else -> currentPageIndex.coerceIn(0, pages.size)
        }
        showingGuardianHome = currentPageIndex < pages.size
        guardianModeEnabled = true
        syncChildVisibility()
        updateSystemGestureExclusion()
        invalidate()
    }

    var meLoafDrawable: Drawable? = null
        set(value) {
            field = value?.mutate()?.also { (it as? BitmapDrawable)?.isFilterBitmap = false }
            invalidate()
        }
    var meCountText: String = "0/25"
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    var childLoafDrawable: Drawable? = null
        set(value) {
            field = value?.mutate()?.also { (it as? BitmapDrawable)?.isFilterBitmap = false }
            invalidate()
        }
    var childCountText: String = "0/25"
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    var childHolidayActive: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val d = resources.displayMetrics.density
    private val morphEase = PathInterpolator(0.25f, 0.1f, 0.25f, 1f)
    private val liquidPath = Path()

    private val trayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0B0D12")
        style = Paint.Style.FILL
    }
    private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.FILL
    }
    private val scorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 10.5f * d
        textAlign = Paint.Align.CENTER
        typeface = ResourcesCompat.getFont(context, R.font.figtree_semibold) ?: Typeface.DEFAULT_BOLD
    }
    private val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(175, 255, 255, 255)
        textSize = 9f * d
        letterSpacing = 0.06f
        textAlign = Paint.Align.CENTER
        typeface = ResourcesCompat.getFont(context, R.font.figtree_semibold) ?: Typeface.DEFAULT_BOLD
    }
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4CD4D7")
        textSize = 13f * d
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private var morphProgress = 0f
    private var morphTarget = 0f
    private var morphFromRight = true
    private var morphAnimator: ValueAnimator? = null
    private var outgoingHostSnapshot: Bitmap? = null
    private var pendingTargetIndex = 0
    private var tracking = false
    private var candidateSwipe = false
    private var downOnTray = false
    private var dragged = false
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private var startP = 0f
    private var lastAppliedBlurRadius = 0f

    private fun hasNextRight(): Boolean = guardianModeEnabled && currentPageIndex < hostPages.size
    private fun hasPrevLeft(): Boolean = guardianModeEnabled && currentPageIndex > 0

    private fun clearOutgoingSnapshot() {
        outgoingHostSnapshot?.recycle()
        outgoingHostSnapshot = null
    }

    private fun prepareMorph(fromRight: Boolean) {
        morphFromRight = fromRight
        val targetIdx = (currentPageIndex + if (fromRight) 1 else -1).coerceIn(0, hostPages.size)
        pendingTargetIndex = targetIdx
        val outgoingIsHost = currentPageIndex < hostPages.size
        val incomingIsHost = targetIdx < hostPages.size
        clearOutgoingSnapshot()
        if (outgoingIsHost && incomingIsHost) {
            val gView = guardianChild()
            if (gView != null && gView.width > 0 && gView.height > 0) {
                val bmp = Bitmap.createBitmap(gView.width, gView.height, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                gView.draw(c)
                outgoingHostSnapshot = bmp
            }
            onPrepareHostPage?.invoke(targetIdx)
        }
    }

    fun isHandlingEdgeGesture(): Boolean = tracking || morphProgress > 0.001f

    fun resetIdleIfNeeded() {
        if (morphAnimator?.isRunning == true || tracking) return
        morphProgress = 0f
        morphTarget = 0f
        candidateSwipe = false
        downOnTray = false
        dragged = false
        syncChildVisibility()
        updateSystemGestureExclusion()
        invalidate()
    }

    override fun onDetachedFromWindow() {
        morphAnimator?.cancel()
        morphAnimator = null
        clearOutgoingSnapshot()
        morphProgress = 0f
        morphTarget = 0f
        tracking = false
        candidateSwipe = false
        downOnTray = false
        dragged = false
        clearBlur(meChild())
        clearBlur(guardianChild())
        super.onDetachedFromWindow()
    }

    fun showGuardian(guardian: Boolean, animate: Boolean = false) {
        if (!guardianModeEnabled) return
        val targetIdx = if (guardian) 0 else hostPages.size
        if (currentPageIndex == targetIdx && morphProgress == 0f) return
        if (!animate) {
            morphAnimator?.cancel()
            clearOutgoingSnapshot()
            morphProgress = 0f
            morphTarget = 0f
            currentPageIndex = targetIdx
            showingGuardianHome = currentPageIndex < hostPages.size
            if (showingGuardianHome) onPrepareHostPage?.invoke(currentPageIndex)
            syncChildVisibility()
            updateSystemGestureExclusion()
            invalidate()
        } else {
            val fromRight = targetIdx > currentPageIndex
            prepareMorph(fromRight)
            pendingTargetIndex = targetIdx
            animateMorphTo(1f)
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        updateSystemGestureExclusion()
    }

    private fun updateSystemGestureExclusion() {
        if (!guardianModeEnabled || width <= 0 || height <= 0) {
            ViewCompat.setSystemGestureExclusionRects(this, emptyList())
            return
        }
        val cy = trayCenterY()
        // Android allows up to 200dp vertical gesture exclusion per edge; keep at 188dp.
        val halfH = (94f * d).toInt()
        val rectTop = (cy.toInt() - halfH).coerceAtLeast(0)
        val rectBottom = (cy.toInt() + halfH).coerceAtMost(height)
        val exclW = (72f * d).toInt().coerceAtMost(width)
        val rects = mutableListOf<Rect>()
        if (hasNextRight()) rects += Rect(width - exclW, rectTop, width, rectBottom)
        if (hasPrevLeft()) rects += Rect(0, rectTop, exclW, rectBottom)
        ViewCompat.setSystemGestureExclusionRects(this, rects)
    }

    override fun onFinishInflate() {
        super.onFinishInflate()
        syncChildVisibility()
    }

    private fun meChild(): View? = if (childCount > 0) getChildAt(0) else null
    private fun guardianChild(): View? = if (childCount > 1) getChildAt(1) else null

    private fun syncChildVisibility() {
        val me = meChild()
        val guardian = guardianChild()
        if (!guardianModeEnabled) {
            me?.visibility = View.VISIBLE
            me?.alpha = 1f
            me?.scaleX = 1f
            me?.scaleY = 1f
            clearBlur(me)
            guardian?.visibility = View.GONE
            clearBlur(guardian)
            return
        }
        if (morphProgress <= 0.001f) {
            me?.alpha = 1f
            me?.scaleX = 1f
            me?.scaleY = 1f
            guardian?.alpha = 1f
            guardian?.scaleX = 1f
            guardian?.scaleY = 1f
            clearBlur(me)
            clearBlur(guardian)
            if (showingGuardianHome) {
                guardian?.visibility = View.VISIBLE
                me?.visibility = View.INVISIBLE
            } else {
                me?.visibility = View.VISIBLE
                guardian?.visibility = View.INVISIBLE
            }
        } else {
            me?.visibility = View.VISIBLE
            guardian?.visibility = View.VISIBLE
        }
    }

    private fun trayCenterY(): Float = height * 0.46f

    /** Returns true if (x,y) hits a visible edge tray, and sets [morphFromRight] accordingly if [commitDirection]. */
    private fun hitTraySide(x: Float, y: Float): Boolean? {
        if (!guardianModeEnabled || width <= 0 || height <= 0) return null
        val cy = trayCenterY()
        val hitHalfH = 104f * d
        if (y < cy - hitHalfH || y > cy + hitHalfH) return null
        val hitW = 72f * d
        if (hasNextRight() && x >= width - hitW) return true
        if (hasPrevLeft() && x <= hitW) return false
        return null
    }

    private fun commitPendingSwitchNow() {
        morphAnimator?.cancel()
        morphAnimator = null
        clearOutgoingSnapshot()
        currentPageIndex = pendingTargetIndex.coerceIn(0, hostPages.size)
        showingGuardianHome = currentPageIndex < hostPages.size
        morphProgress = 0f
        morphTarget = 0f
        tracking = false
        candidateSwipe = false
        downOnTray = false
        dragged = false
        onPageSwitched?.invoke(currentPageIndex, hostPages.getOrNull(currentPageIndex)?.code)
        onModeSwitched?.invoke(showingGuardianHome)
        syncChildVisibility()
        updateSystemGestureExclusion()
        invalidate()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (!guardianModeEnabled) return false
        if (ev.actionMasked == MotionEvent.ACTION_DOWN && morphProgress >= 0.82f && morphTarget >= 0.99f) {
            commitPendingSwitchNow()
        }
        if (morphProgress > 0.001f) return true
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                downTime = ev.eventTime
                startP = morphProgress
                val hitRight = hitTraySide(ev.x, ev.y)
                if (hitRight != null) {
                    morphAnimator?.cancel()
                    morphTarget = 0f
                    prepareMorph(hitRight)
                    tracking = true
                    downOnTray = true
                    candidateSwipe = false
                    dragged = false
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                } else {
                    tracking = false
                    downOnTray = false
                    candidateSwipe = true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (candidateSwipe) {
                    val dx = ev.x - downX
                    val dy = ev.y - downY
                    val swipeRightEdge = dx < -18f * d && hasNextRight()
                    val swipeLeftEdge = dx > 18f * d && hasPrevLeft()
                    if ((swipeRightEdge || swipeLeftEdge) && abs(dx) > abs(dy) * 1.4f) {
                        morphAnimator?.cancel()
                        morphTarget = 0f
                        prepareMorph(swipeRightEdge)
                        tracking = true
                        downOnTray = false
                        dragged = true
                        candidateSwipe = false
                        downX = ev.x
                        downTime = ev.eventTime
                        parent?.requestDisallowInterceptTouchEvent(true)
                        return true
                    } else if (abs(dy) > 22f * d && abs(dy) > abs(dx)) {
                        candidateSwipe = false
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                candidateSwipe = false
                downOnTray = false
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!guardianModeEnabled) return super.onTouchEvent(event)
        if (!tracking && !candidateSwipe) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - downX
                val dy = event.y - downY
                val dir = if (morphFromRight) -dx else dx
                if (downOnTray && !dragged && abs(dy) > 22f * d && abs(dy) > abs(dx) * 1.4f) {
                    // Vertical swipe started near the tray: release so the vertical pager handles it.
                    downOnTray = false
                    tracking = false
                    candidateSwipe = false
                    clearOutgoingSnapshot()
                    if (currentPageIndex < hostPages.size && pendingTargetIndex < hostPages.size) {
                        onPrepareHostPage?.invoke(currentPageIndex)
                    }
                    parent?.requestDisallowInterceptTouchEvent(false)
                    return false
                }
                if (!tracking && candidateSwipe) {
                    val swipeRightEdge = dx < -18f * d && hasNextRight()
                    val swipeLeftEdge = dx > 18f * d && hasPrevLeft()
                    if ((swipeRightEdge || swipeLeftEdge) && abs(dx) > abs(dy) * 1.4f) {
                        morphAnimator?.cancel()
                        morphTarget = 0f
                        prepareMorph(swipeRightEdge)
                        tracking = true
                        downOnTray = false
                        dragged = true
                        candidateSwipe = false
                        downX = event.x
                        downTime = event.eventTime
                        parent?.requestDisallowInterceptTouchEvent(true)
                    } else if (abs(dy) > 22f * d && abs(dy) > abs(dx)) {
                        candidateSwipe = false
                        return false
                    } else {
                        return true
                    }
                }
                if (!tracking) return false
                val dragDx = event.x - downX
                if (abs(dragDx) > 6f * d) dragged = true
                val dragDir = if (morphFromRight) -dragDx else dragDx
                val span = (width * 0.58f).coerceAtLeast(150f * d)
                morphProgress = (startP + dragDir / span).coerceIn(0f, 0.96f)
                syncChildVisibility()
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP -> {
                val wasTracking = tracking
                val wasDownOnTray = downOnTray
                tracking = false
                candidateSwipe = false
                downOnTray = false
                parent?.requestDisallowInterceptTouchEvent(false)
                if (!wasTracking) return true
                val dx = event.x - downX
                val dy = event.y - downY
                val dir = if (morphFromRight) -dx else dx
                val quickFlick = dir > 24f * d && (event.eventTime - downTime) < 280L
                val isVerticalSwipe = abs(dy) > 22f * d && abs(dy) > abs(dx) * 1.4f
                if ((wasDownOnTray && !dragged && !isVerticalSwipe) || morphProgress >= 0.16f || quickFlick) {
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
                candidateSwipe = false
                downOnTray = false
                parent?.requestDisallowInterceptTouchEvent(false)
                if (wasTracking) animateMorphTo(0f)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun animateMorphTo(target: Float) {
        morphAnimator?.cancel()
        morphTarget = target
        val start = morphProgress
        var cancelled = false
        morphAnimator = ValueAnimator.ofFloat(start, target).apply {
            duration = if (target >= 0.99f) 540L else 260L
            interpolator = morphEase
            addUpdateListener { anim ->
                morphProgress = anim.animatedValue as Float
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
                    val wasHostToHost = outgoingHostSnapshot != null
                    clearOutgoingSnapshot()
                    if (switched) {
                        currentPageIndex = pendingTargetIndex.coerceIn(0, hostPages.size)
                        showingGuardianHome = currentPageIndex < hostPages.size
                        onPageSwitched?.invoke(currentPageIndex, hostPages.getOrNull(currentPageIndex)?.code)
                        onModeSwitched?.invoke(showingGuardianHome)
                    } else if (wasHostToHost) {
                        onPrepareHostPage?.invoke(currentPageIndex)
                    }
                    morphProgress = 0f
                    morphTarget = 0f
                    syncChildVisibility()
                    updateSystemGestureExclusion()
                    invalidate()
                }
            })
            start()
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (!guardianModeEnabled) {
            super.dispatchDraw(canvas)
            return
        }

        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) {
            super.dispatchDraw(canvas)
            return
        }

        val fromRight = morphFromRight
        val p = morphProgress

        if (p <= 0.001f) {
            super.dispatchDraw(canvas)
            val rest = GuardianEdgeMorphMath.compute(w, h, d, 0f)
            if (hasNextRight()) {
                buildLiquidPath(w, h, fromRight = true, rest)
                trayPaint.alpha = 255
                canvas.drawPath(liquidPath, trayPaint)
                drawTrayContent(canvas, w, h, fromRight = true, rest, 255, currentPageIndex + 1)
            }
            if (hasPrevLeft()) {
                buildLiquidPath(w, h, fromRight = false, rest)
                trayPaint.alpha = 255
                canvas.drawPath(liquidPath, trayPaint)
                drawTrayContent(canvas, w, h, fromRight = false, rest, 255, currentPageIndex - 1)
            }
            return
        }

        val targetIdx = pendingTargetIndex.coerceIn(0, hostPages.size)
        val outgoingSnap = outgoingHostSnapshot
        val outgoing = if (outgoingSnap != null) null else if (currentPageIndex < hostPages.size) guardianChild() else meChild()
        val incoming = if (targetIdx < hostPages.size) guardianChild() else meChild()
        val drawTime = drawingTime

        // 1. Draw outgoing background screen receding & blurred
        if (outgoingSnap != null) {
            val outScale = 1f - 0.085f * p
            val saveOut = canvas.save()
            canvas.scale(outScale, outScale, w / 2f, h / 2f)
            canvas.drawBitmap(outgoingSnap, 0f, 0f, null)
            canvas.restoreToCount(saveOut)

            scrimPaint.alpha = (p * 145f).toInt().coerceIn(0, 160)
            canvas.drawRect(0f, 0f, w, h, scrimPaint)
        } else if (outgoing != null) {
            val outScale = 1f - 0.085f * p
            applyQuantizedBlur(outgoing, p * 28f)
            val saveOut = canvas.save()
            canvas.scale(outScale, outScale, w / 2f, h / 2f)
            drawChild(canvas, outgoing, drawTime)
            canvas.restoreToCount(saveOut)

            scrimPaint.alpha = (p * 145f).toInt().coerceIn(0, 160)
            canvas.drawRect(0f, 0f, w, h, scrimPaint)
        }

        // 2. Clip and draw liquid balloon + incoming screen inside it
        val metrics = GuardianEdgeMorphMath.compute(w, h, d, p)
        buildLiquidPath(w, h, fromRight, metrics)

        val savePortal = canvas.save()
        canvas.clipPath(liquidPath)

        val shellAlpha = if (p < 0.30f) {
            255
        } else {
            ((1f - ((p - 0.30f) / 0.34f).coerceIn(0f, 1f)) * 255f).toInt()
        }
        if (shellAlpha > 0) {
            trayPaint.alpha = shellAlpha
            canvas.drawRect(0f, 0f, w, h, trayPaint)
            trayPaint.alpha = 255
        }

        if (incoming != null) {
            val revealAlpha = ((p - 0.24f) / 0.52f).coerceIn(0f, 1f)
            if (revealAlpha > 0.01f) {
                incoming.alpha = revealAlpha
                val inScale = 0.88f + 0.12f * revealAlpha
                val saveIn = canvas.save()
                canvas.scale(inScale, inScale, w / 2f, h / 2f)
                drawChild(canvas, incoming, drawTime)
                canvas.restoreToCount(saveIn)
            }
        }
        canvas.restoreToCount(savePortal)

        // 3. Fade out resting peeking content as the balloon opens
        val contentAlpha = ((1f - (p / 0.20f)).coerceIn(0f, 1f) * 255f).toInt()
        if (contentAlpha > 4) {
            val restMetrics = GuardianEdgeMorphMath.compute(w, h, d, 0f)
            drawTrayContent(canvas, w, h, fromRight, restMetrics, contentAlpha, targetIdx)
        }

        // 4. Slide the opposite-side tray in smoothly during the final 38% of a forward morph
        val nextScale = GuardianEdgeMorphMath.incomingTrayScale(p, morphTarget >= 0.99f)
        val hasBackTrayOnTarget = if (fromRight) targetIdx > 0 else targetIdx < hostPages.size
        if (nextScale > 0.01f && hasBackTrayOnTarget) {
            val rest = GuardianEdgeMorphMath.compute(w, h, d, 0f)
            val nextMetrics = rest.copy(bumpW = rest.bumpW * nextScale)
            buildLiquidPath(w, h, !fromRight, nextMetrics)
            trayPaint.alpha = 255
            canvas.drawPath(liquidPath, trayPaint)
            val backPeekIndex = if (fromRight) targetIdx - 1 else targetIdx + 1
            drawTrayContent(
                canvas,
                w,
                h,
                !fromRight,
                nextMetrics,
                (nextScale * 255f).toInt().coerceIn(0, 255),
                backPeekIndex
            )
        }
    }

    private fun buildLiquidPath(w: Float, h: Float, fromRight: Boolean, m: GuardianEdgeMorphMath.MorphMetrics) {
        val cy = trayCenterY()
        val cr = m.cornerR.coerceIn(0f, min(m.halfH - 2f, m.bumpW - 2f).coerceAtLeast(0f))
        val topY = cy - m.halfH
        val botY = cy + m.halfH
        val outerTop = topY - m.filletR
        val outerBot = botY + m.filletR
        val left = w - m.bumpW

        fun px(x: Float): Float = if (fromRight) x else (w - x)

        liquidPath.reset()
        liquidPath.moveTo(px(w), outerTop)
        liquidPath.quadTo(px(w), topY, px(left + cr), topY)
        liquidPath.quadTo(px(left), topY, px(left), topY + cr)
        liquidPath.lineTo(px(left), botY - cr)
        liquidPath.quadTo(px(left), botY, px(left + cr), botY)
        liquidPath.quadTo(px(w), botY, px(w), outerBot)
        liquidPath.close()
    }

    private fun drawTrayContent(
        canvas: Canvas,
        w: Float,
        h: Float,
        fromRight: Boolean,
        m: GuardianEdgeMorphMath.MorphMetrics,
        alpha: Int,
        peekPageIndex: Int
    ) {
        val cy = trayCenterY()
        val centerX = if (fromRight) (w - m.bumpW / 2f + 2f * d) else (m.bumpW / 2f - 2f * d)
        val peekHost = hostPages.getOrNull(peekPageIndex)
        val loaf = if (peekHost != null) peekHost.loafDrawable ?: childLoafDrawable else meLoafDrawable
        val count = peekHost?.countText ?: meCountText
        val isHoliday = peekHost?.holidayActive == true
        val tag = when {
            peekHost == null -> "ME"
            isHoliday -> "OPEN"
            else -> peekHost.shortTag
        }
        val arrow = if (fromRight) "\u2039" else "\u203A"

        loaf?.let {
            val lw = (26f * d).toInt()
            val lh = (22f * d).toInt()
            it.alpha = alpha
            it.setBounds(
                (centerX - lw / 2f).toInt(),
                (cy - 34f * d).toInt(),
                (centerX + lw / 2f).toInt(),
                (cy - 34f * d + lh).toInt()
            )
            it.draw(canvas)
            it.alpha = 255
        }

        scorePaint.alpha = alpha
        canvas.drawText(count, centerX, cy + 4f * d, scorePaint)

        tagPaint.alpha = ((alpha * 175) / 255).coerceIn(0, 255)
        canvas.drawText(tag, centerX, cy + 19f * d, tagPaint)

        arrowPaint.color = if (peekHost != null && isHoliday) Color.parseColor("#F5DC86") else Color.parseColor("#4CD4D7")
        arrowPaint.alpha = alpha
        canvas.drawText(arrow, centerX, cy + 36f * d, arrowPaint)
    }

    private fun applyQuantizedBlur(view: View, radius: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val q = (radius.toInt() / 2) * 2f
        if (q == lastAppliedBlurRadius) return
        lastAppliedBlurRadius = q
        if (q <= 0.5f) {
            view.setRenderEffect(null)
        } else {
            view.setRenderEffect(RenderEffect.createBlurEffect(q, q, Shader.TileMode.CLAMP))
        }
    }

    private fun clearBlur(view: View?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && view != null) {
            view.setRenderEffect(null)
        }
        lastAppliedBlurRadius = 0f
    }
}
