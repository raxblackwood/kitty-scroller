package com.antiscroller.kitty.ui

import android.animation.TimeAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.LinearInterpolator
import com.antiscroller.kitty.R

/**
 * Custom View that renders the adorable Kitty Curtain dropping down from the ceiling.
 * Supports multiple Kitty Breeds:
 * - Ginger (Orange Cat)
 * - Tabby (Black Cat)
 * - Saturn (Gangster Cat with 8-frame animated sprite)
 *
 * Features:
 * - Unified horizontal pole stretching continuously across the screen at the bottom of the curtain.
 * - Straight flush curtain hem connecting directly to the top edge of the stick (no separate curtain stick below).
 * - Rock-solid, non-wiggling stick anchored across the curtain.
 * - Stays persistently visible on screen as the user scrolls.
 */
class KittyCurtainView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    companion object {
        // Preview-mode geometry in dp, the same on every skin and for every breed
        private const val PREVIEW_POLE_DP = 28f
        private const val PREVIEW_POLE_THICKNESS_DP = 7f
        private const val PREVIEW_VISIBLE_CAT_H_DP = 68f
        private const val PREVIEW_CAT_MAX_H_DP = 75f
        private const val PREVIEW_CAT_MAX_W_DP = 48f
        private const val PREVIEW_BASE_PROGRESS = 0.42f
        private const val PREVIEW_BOUNCE_SPAN_DP = 250f

        /** Width and height in pixels of a preview cat: the largest size with this width / height [aspect] that fits the shared box. */
        fun previewCatSize(aspect: Float, density: Float): Pair<Float, Float> {
            val h = minOf(PREVIEW_CAT_MAX_H_DP * density, PREVIEW_CAT_MAX_W_DP * density / aspect)
            return Pair(h * aspect, h)
        }

        /** Normalized preview size so every breed shares the same visible pixel height regardless of transparent padding or aspect ratio. */
        fun previewNormalizedCatSize(imgAspect: Float, visibleHeightFraction: Float, density: Float): Pair<Float, Float> {
            val catH = (PREVIEW_VISIBLE_CAT_H_DP * density) / visibleHeightFraction.coerceIn(0.5f, 1.0f)
            return Pair(catH * imgAspect, catH)
        }

        // omega = 12 rad/s: ~88% of a jump covered in 300ms, critically damped (damping = 2 * omega)
        private const val SPRING_K = 144f
        private const val SPRING_DAMPING = 24f

        /** One semi-implicit Euler step; snaps to the target once settled or crossed (no overshoot bounce). */
        fun springStep(progress: Float, velocity: Float, target: Float, dt: Float): Pair<Float, Float> {
            val errorBefore = target - progress
            val v = velocity + (SPRING_K * errorBefore - SPRING_DAMPING * velocity) * dt
            val p = progress + v * dt
            val errorAfter = target - p
            if (errorBefore * errorAfter <= 0f || (Math.abs(errorAfter) < 0.0005f && Math.abs(v) < 0.002f)) {
                return target to 0f
            }
            return p to v
        }
    }

    enum class CatBreed(
        val key: String,
        val displayName: String,
        val furColor: Int,
        val furDarkColor: Int,
        val innerEarColor: Int,
        val pawColor: Int,
        val pawPadColor: Int,
        val curtainBodyColor: Int,
        val curtainStripeColor: Int,
        val eyeColor: Int,
        val eyeHighlightColor: Int,
        val noseColor: Int,
        val strokeColor: Int,
        val speechBubbleBg: Int,
        val speechTextColor: Int,
        val poleWoodColor: Int,
        val poleOutlineColor: Int
    ) {
        GINGER(
            key = "ginger",
            displayName = "Ginger",
            furColor = Color.parseColor("#FFA726"),
            furDarkColor = Color.parseColor("#FB8C00"),
            innerEarColor = Color.parseColor("#FF8A80"),
            pawColor = Color.parseColor("#FFF3E0"),
            pawPadColor = Color.parseColor("#FF8A80"),
            curtainBodyColor = Color.parseColor("#FFE0B2"),
            curtainStripeColor = Color.parseColor("#33FFA726"),
            eyeColor = Color.parseColor("#212121"),
            eyeHighlightColor = Color.WHITE,
            noseColor = Color.parseColor("#FF5252"),
            strokeColor = Color.parseColor("#4E342E"),
            speechBubbleBg = Color.parseColor("#F5F5F5"),
            speechTextColor = Color.parseColor("#212121"),
            poleWoodColor = Color.parseColor("#936043"),
            poleOutlineColor = Color.parseColor("#120A05")
        ),
        TABBY(
            key = "tabby",
            displayName = "Tabby",
            furColor = Color.parseColor("#262626"),
            furDarkColor = Color.parseColor("#141414"),
            innerEarColor = Color.parseColor("#FF80AB"),
            pawColor = Color.parseColor("#1F1F1F"),
            pawPadColor = Color.parseColor("#FF80AB"),
            curtainBodyColor = Color.parseColor("#2A2D34"),
            curtainStripeColor = Color.parseColor("#33FFD600"),
            eyeColor = Color.parseColor("#FFD600"),
            eyeHighlightColor = Color.WHITE,
            noseColor = Color.parseColor("#FF4081"),
            strokeColor = Color.parseColor("#111111"),
            speechBubbleBg = Color.parseColor("#1E1E1E"),
            speechTextColor = Color.parseColor("#FFD600"),
            poleWoodColor = Color.parseColor("#724A39"),
            poleOutlineColor = Color.parseColor("#0E0704")
        ),
        SATURN(
            key = "saturn",
            displayName = "Saturn",
            furColor = Color.parseColor("#C8B8A6"),
            furDarkColor = Color.parseColor("#263238"),
            innerEarColor = Color.parseColor("#37474F"),
            pawColor = Color.parseColor("#37474F"),
            pawPadColor = Color.parseColor("#263238"),
            curtainBodyColor = Color.parseColor("#2B303A"),
            curtainStripeColor = Color.parseColor("#3378909C"),
            eyeColor = Color.parseColor("#FFFFFF"),
            eyeHighlightColor = Color.parseColor("#263238"),
            noseColor = Color.parseColor("#263238"),
            strokeColor = Color.parseColor("#12171A"),
            speechBubbleBg = Color.parseColor("#1E222A"),
            speechTextColor = Color.parseColor("#B0BEC5"),
            poleWoodColor = Color.parseColor("#4A382A"),
            poleOutlineColor = Color.parseColor("#14100D")
        ),
        ROLEX(
            key = "rolex",
            displayName = "Rolex",
            furColor = Color.parseColor("#E0D3C1"),
            furDarkColor = Color.parseColor("#4A2E1B"),
            innerEarColor = Color.parseColor("#8A5040"),
            pawColor = Color.parseColor("#3D2415"),
            pawPadColor = Color.parseColor("#2D1B10"),
            curtainBodyColor = Color.parseColor("#222026"),
            curtainStripeColor = Color.parseColor("#33FFD700"),
            eyeColor = Color.parseColor("#FFB300"),
            eyeHighlightColor = Color.WHITE,
            noseColor = Color.parseColor("#22150E"),
            strokeColor = Color.parseColor("#150E0A"),
            speechBubbleBg = Color.parseColor("#18161C"),
            speechTextColor = Color.parseColor("#FFD700"),
            poleWoodColor = Color.parseColor("#76513A"),
            poleOutlineColor = Color.parseColor("#140C08")
        ),
        SALMON(
            key = "salmon",
            displayName = "Salmon",
            furColor = Color.parseColor("#F5D0C5"),
            furDarkColor = Color.parseColor("#2C2A36"),
            innerEarColor = Color.parseColor("#FF8A80"),
            pawColor = Color.parseColor("#FFF0ED"),
            pawPadColor = Color.parseColor("#FF5252"),
            curtainBodyColor = Color.parseColor("#1B2232"),
            curtainStripeColor = Color.parseColor("#3364B5F6"),
            eyeColor = Color.parseColor("#42A5F5"),
            eyeHighlightColor = Color.WHITE,
            noseColor = Color.parseColor("#FF8A80"),
            strokeColor = Color.parseColor("#151821"),
            speechBubbleBg = Color.parseColor("#141A29"),
            speechTextColor = Color.parseColor("#90CAF9"),
            poleWoodColor = Color.parseColor("#5A453A"),
            poleOutlineColor = Color.parseColor("#14100D")
        ),
        KATRINA(
            key = "katrina",
            displayName = "Katrina",
            furColor = Color.parseColor("#FFF8F0"),
            furDarkColor = Color.parseColor("#211812"),
            innerEarColor = Color.parseColor("#FF80AB"),
            pawColor = Color.parseColor("#FFF8F0"),
            pawPadColor = Color.parseColor("#FF4081"),
            curtainBodyColor = Color.parseColor("#FFF3E0"),
            curtainStripeColor = Color.parseColor("#33E53935"),
            eyeColor = Color.parseColor("#1E88E5"),
            eyeHighlightColor = Color.WHITE,
            noseColor = Color.parseColor("#FF4081"),
            strokeColor = Color.parseColor("#211812"),
            speechBubbleBg = Color.parseColor("#FFF8F0"),
            speechTextColor = Color.parseColor("#C2185B"),
            poleWoodColor = Color.parseColor("#76513A"),
            poleOutlineColor = Color.parseColor("#140C08")
        ),
        CASPER(
            key = "casper",
            displayName = "Casper",
            furColor = Color.parseColor("#E6953B"),
            furDarkColor = Color.parseColor("#995420"),
            innerEarColor = Color.parseColor("#FFAB91"),
            pawColor = Color.parseColor("#FBE9E7"),
            pawPadColor = Color.parseColor("#FF8A80"),
            curtainBodyColor = Color.parseColor("#F2B723"),
            curtainStripeColor = Color.parseColor("#33DE9C18"),
            eyeColor = Color.parseColor("#26140A"),
            eyeHighlightColor = Color.WHITE,
            noseColor = Color.parseColor("#FF80AB"),
            strokeColor = Color.parseColor("#26140A"),
            speechBubbleBg = Color.parseColor("#FAF6F0"),
            speechTextColor = Color.parseColor("#1E1C2E"),
            poleWoodColor = Color.parseColor("#76513A"),
            poleOutlineColor = Color.parseColor("#1E1C2E")
        ),
        TONI(
            key = "toni",
            displayName = "Toni",
            furColor = Color.parseColor("#1C1A24"),
            furDarkColor = Color.parseColor("#121118"),
            innerEarColor = Color.parseColor("#76FF03"),
            pawColor = Color.parseColor("#1C1A24"),
            pawPadColor = Color.parseColor("#121118"),
            curtainBodyColor = Color.parseColor("#181622"),
            curtainStripeColor = Color.parseColor("#3376FF03"),
            eyeColor = Color.parseColor("#76FF03"),
            eyeHighlightColor = Color.WHITE,
            noseColor = Color.parseColor("#76FF03"),
            strokeColor = Color.parseColor("#0C0A10"),
            speechBubbleBg = Color.parseColor("#1C1A24"),
            speechTextColor = Color.parseColor("#76FF03"),
            poleWoodColor = Color.parseColor("#423229"),
            poleOutlineColor = Color.parseColor("#0C0A10")
        ),
        CYPHER(
            key = "cypher",
            displayName = "Cypher",
            furColor = Color.parseColor("#FCEBD2"),
            furDarkColor = Color.parseColor("#3E3330"),
            innerEarColor = Color.parseColor("#00E676"),
            pawColor = Color.parseColor("#FCEBD2"),
            pawPadColor = Color.parseColor("#3E3330"),
            curtainBodyColor = Color.parseColor("#212121"),
            curtainStripeColor = Color.parseColor("#3300E676"),
            eyeColor = Color.parseColor("#00E676"),
            eyeHighlightColor = Color.WHITE,
            noseColor = Color.parseColor("#00E676"),
            strokeColor = Color.parseColor("#1A1A1A"),
            speechBubbleBg = Color.parseColor("#212121"),
            speechTextColor = Color.parseColor("#00E676"),
            poleWoodColor = Color.parseColor("#5A453A"),
            poleOutlineColor = Color.parseColor("#14100D")
        )
    }

    private var currentBreed: CatBreed = CatBreed.GINGER
    private var dropPercentage: Float = 0f
    private var animatedProgress: Float = 0f
    private var progressVelocity: Float = 0f

    /**
     * Horizontal placement of the hanging cat along the stick (0.0 = left, 0.5 = center, 1.0 = right).
     * Defaults to 0.5 (center) for full-screen reel overlay. Set to ~0.80 for hero dashboard card.
     */
    var catHorizontalBias: Float = 0.5f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    /**
     * Optional corner radius for the top of the curtain fabric (matching rounded hero card borders).
     */
    var cornerRadius: Float = 0f
        set(value) {
            field = value.coerceAtLeast(0f)
            invalidate()
        }

    /**
     * Preview mode is for the home-screen hero and the cat drawer. It draws every cat in the same bounding box and the
     * pole at the same height, whatever the skin, the view's height or the breed, so switching skins or cats never
     * changes the curtain length or the cat's size. The live curtain keeps its progress-based geometry.
     */
    var previewMode: Boolean = false
        set(value) {
            field = value
            invalidate()
        }


    // Critically damped spring: retargets mid-flight without losing velocity, so bursty coalesced
    // scroll events (Instagram sends ~2500px jumps 100-500ms apart on a hard fling) read as one continuous drop
    private val springAnimator = TimeAnimator().apply {
        setTimeListener { anim, _, deltaMs ->
            val (p, v) = springStep(animatedProgress, progressVelocity, dropPercentage, deltaMs.coerceAtMost(34L) / 1000f)
            animatedProgress = p
            progressVelocity = v
            if (p == dropPercentage) anim.end()
            invalidate()
        }
    }

    // Natural pendulum swinging for all hanging breeds, matching companion cat in app menu
    private var swayAngle: Float = 0f
    private var swayAnimator: ValueAnimator? = null

    // Animated sprite animation loops for Saturn (pull-up cat)
    private var spriteFrameIndex: Int = 0
    private var spriteAnimator: ValueAnimator? = null
    private val saturnBitmaps = mutableListOf<Bitmap>()
    private var saturnFullBitmap: Bitmap? = null

    // Single clean illustrated bitmaps for Rolex, Salmon & Katrina (ambient body sway + tail wagging)
    private var rolexBitmap: Bitmap? = null
    private var salmonBitmap: Bitmap? = null
    private var katrinaBitmap: Bitmap? = null
    private var casperBitmap: Bitmap? = null
    private var toniBitmap: Bitmap? = null
    private var cypherBitmap: Bitmap? = null

    // Loaf bitmap for full curtain lock (custom per-breed pixel-art cat loaf)
    private var loafBitmap: Bitmap? = null

    // Pixel-art sprite bitmaps for Ginger & Tabby
    private var bodyBitmap: Bitmap? = null
    private var tailBitmap: Bitmap? = null
    private val catPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        isFilterBitmap = true
    }

    // Paint objects
    private val furPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val furDarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val innerEarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pawPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val eyeHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        strokeCap = Paint.Cap.ROUND
    }
    private val nosePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val speechBubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        setShadowLayer(8f, 0f, 4f, Color.parseColor("#40000000"))
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 34f
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    private val purrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; color = Color.WHITE }
    private val curtainBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 6f
        style = Paint.Style.STROKE
    }

    // Horizontal pole paints (matching pixel-art sprite bar)
    private val poleOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#120A05")
    }
    private val poleBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#8F5E40")
    }

    // Reusable geometry objects to prevent GC churn during fast scrolling
    private val curtainPath = Path()
    private val catRect = RectF()
    private val bubbleRect = RectF()
    private val pointerPath = Path()

    init {
        // Infinite animators start in onAttachedToWindow only: a never-attached instance would run them forever and leak
        applyTheme("ginger")
    }

    fun applyTheme(themeName: String) {
        val newBreed = when (themeName.lowercase()) {
            "tabby", "black" -> CatBreed.TABBY
            "saturn" -> CatBreed.SATURN
            "rolex" -> CatBreed.ROLEX
            "salmon" -> CatBreed.SALMON
            "katrina" -> CatBreed.KATRINA
            "casper" -> CatBreed.CASPER
            "toni" -> CatBreed.TONI
            "cypher" -> CatBreed.CYPHER
            else -> CatBreed.GINGER
        }

        val needsBitmapReload = (currentBreed != newBreed) ||
            loafBitmap == null ||
            (newBreed == CatBreed.SATURN && saturnBitmaps.isEmpty()) ||
            (newBreed == CatBreed.ROLEX && rolexBitmap == null) ||
            (newBreed == CatBreed.SALMON && salmonBitmap == null) ||
            (newBreed == CatBreed.KATRINA && katrinaBitmap == null) ||
            (newBreed == CatBreed.CASPER && casperBitmap == null) ||
            (newBreed == CatBreed.TONI && toniBitmap == null) ||
            (newBreed == CatBreed.CYPHER && cypherBitmap == null) ||
            (newBreed != CatBreed.SATURN && newBreed != CatBreed.ROLEX && newBreed != CatBreed.SALMON && newBreed != CatBreed.KATRINA && newBreed != CatBreed.CASPER && newBreed != CatBreed.TONI && newBreed != CatBreed.CYPHER && bodyBitmap == null)

        currentBreed = newBreed

        furPaint.color = currentBreed.furColor
        furDarkPaint.color = currentBreed.furDarkColor
        innerEarPaint.color = currentBreed.innerEarColor
        pawPaint.color = currentBreed.pawColor
        eyePaint.color = currentBreed.eyeColor
        eyeHighlightPaint.color = currentBreed.eyeHighlightColor
        strokePaint.color = currentBreed.strokeColor
        nosePaint.color = currentBreed.noseColor
        speechBubblePaint.color = currentBreed.speechBubbleBg
        textPaint.color = currentBreed.speechTextColor
        curtainBodyPaint.color = currentBreed.curtainBodyColor
        stripePaint.color = currentBreed.curtainStripeColor
        poleBodyPaint.color = currentBreed.poleWoodColor
        poleOutlinePaint.color = currentBreed.poleOutlineColor

        if (needsBitmapReload) {
            loadCatBitmaps()
            invalidate()
        }
    }

    private fun loadCatBitmaps() {
        val options = BitmapFactory.Options().apply {
            inScaled = false
        }
        if (currentBreed == CatBreed.SATURN) {
            saturnBitmaps.clear()
            val saturnResIds = intArrayOf(
                R.drawable.kitty_saturn_0,
                R.drawable.kitty_saturn_1,
                R.drawable.kitty_saturn_2,
                R.drawable.kitty_saturn_3,
                R.drawable.kitty_saturn_4,
                R.drawable.kitty_saturn_5,
                R.drawable.kitty_saturn_6,
                R.drawable.kitty_saturn_7
            )
            for (resId in saturnResIds) {
                val bmp = BitmapFactory.decodeResource(resources, resId, options)
                if (bmp != null) saturnBitmaps.add(bmp)
            }
            saturnFullBitmap = BitmapFactory.decodeResource(resources, R.drawable.kitty_saturn, options)
        } else if (currentBreed == CatBreed.ROLEX) {
            rolexBitmap = BitmapFactory.decodeResource(resources, R.drawable.kitty_rolex_0, options)
        } else if (currentBreed == CatBreed.SALMON) {
            salmonBitmap = BitmapFactory.decodeResource(resources, R.drawable.kitty_salmon_0, options)
        } else if (currentBreed == CatBreed.KATRINA) {
            katrinaBitmap = BitmapFactory.decodeResource(resources, R.drawable.kitty_katrina_0, options)
        } else if (currentBreed == CatBreed.CASPER) {
            casperBitmap = BitmapFactory.decodeResource(resources, R.drawable.kitty_casper_0, options)
        } else if (currentBreed == CatBreed.TONI) {
            toniBitmap = BitmapFactory.decodeResource(resources, R.drawable.kitty_toni_0, options)
        } else if (currentBreed == CatBreed.CYPHER) {
            cypherBitmap = BitmapFactory.decodeResource(resources, R.drawable.kitty_cypher_0, options)
        } else {
            val isTabby = currentBreed == CatBreed.TABBY
            val bodyRes = if (isTabby) R.drawable.kitty_black_body else R.drawable.kitty_orange_body
            val tailRes = if (isTabby) R.drawable.kitty_black_tail else R.drawable.kitty_orange_tail

            bodyBitmap = BitmapFactory.decodeResource(resources, bodyRes, options)
            tailBitmap = BitmapFactory.decodeResource(resources, tailRes, options)
        }

        // Load custom per-breed pixel-art loaf icon for full lock
        val loafRes = when (currentBreed) {
            CatBreed.GINGER -> R.drawable.kitty_ginger_loaf
            CatBreed.TABBY -> R.drawable.kitty_tabby_loaf
            CatBreed.SATURN -> R.drawable.kitty_saturn_loaf
            CatBreed.ROLEX -> R.drawable.kitty_rolex_loaf
            CatBreed.SALMON -> R.drawable.kitty_salmon_loaf
            CatBreed.KATRINA -> R.drawable.kitty_katrina_loaf
            CatBreed.CASPER -> R.drawable.kitty_casper_loaf
            CatBreed.TONI -> R.drawable.kitty_toni_loaf
            CatBreed.CYPHER -> R.drawable.kitty_cypher_loaf
        }
        loafBitmap = BitmapFactory.decodeResource(resources, loafRes, options)
    }

    private fun startAnimations() {
        // Natural pendulum swinging for all hanging breeds, matching the companion cat in the app menu
        swayAnimator?.cancel()
        swayAnimator = ValueAnimator.ofFloat(-3.2f, 3.2f).apply {
            duration = 1800
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                swayAngle = it.animatedValue as Float
                if (isSwinging()) invalidate()
            }
            start()
        }

        // Fluid pull-up cartoon animation loop for Saturn (~180ms per frame)
        spriteAnimator?.cancel()
        spriteAnimator = ValueAnimator.ofInt(0, 7).apply {
            duration = 1440
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
            interpolator = LinearInterpolator()
            addUpdateListener {
                val newIndex = it.animatedValue as Int
                if (newIndex != spriteFrameIndex) {
                    spriteFrameIndex = newIndex
                    if (currentBreed == CatBreed.SATURN && isSwinging()) {
                        invalidate()
                    }
                }
            }
            start()
        }
    }

    // The hanging cat is only drawn between hidden and full lock; skip full-screen redraws outside that range
    private fun isSwinging() = animatedProgress > 0.0001f && animatedProgress < 0.96f

    fun setDropPercentage(target: Float, animate: Boolean = true) {
        val clamped = target.coerceIn(0f, 1f)
        dropPercentage = clamped

        if (!animate || height == 0) {
            springAnimator.end()
            animatedProgress = clamped
            progressVelocity = 0f
            invalidate()
            return
        }

        if (!springAnimator.isStarted && clamped != animatedProgress) springAnimator.start()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startAnimations()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        swayAnimator?.cancel()
        spriteAnimator?.cancel()
        springAnimator.end()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val progress = animatedProgress
        if (progress <= 0.0001f && !previewMode) return

        val totalW = width.toFloat()
        val totalH = height.toFloat()
        if (totalW <= 0f || totalH <= 0f) return

        val centerX = totalW / 2f

        // 100% full screen lock: curtain covers entire screen, cat loaf in center
        if (!previewMode && progress >= 0.96f) {
            drawCurtainBody(canvas, totalW, totalH)
            drawFullSleepyCat(canvas, totalH, centerX, totalW)
            drawSpeechBubble(canvas, totalH * 0.45f - 40f, centerX, progress)
            return
        }

        // Cat display sizing
        val isSaturn = currentBreed == CatBreed.SATURN
        val isRolex = currentBreed == CatBreed.ROLEX
        val isSalmon = currentBreed == CatBreed.SALMON
        val isKatrina = currentBreed == CatBreed.KATRINA
        val isCasper = currentBreed == CatBreed.CASPER
        val isToni = currentBreed == CatBreed.TONI
        val isCypher = currentBreed == CatBreed.CYPHER
        val baseCatW = if (isSaturn) (totalW * 0.14f).coerceIn(120f, 160f) else (totalW * 0.11f).coerceIn(105f, 135f)
        // Aspect ratio:
        // Saturn is 588x587 (~1.0)
        // Rolex is 280x475 (~0.589)
        // Salmon & Katrina is 280x510 (~0.549, full-length tail)
        // Ginger/Tabby is 628x1162 (~0.540)
        // Toni is 850x1482 (~0.574)
        // Cypher is 393x1066 (~0.369)
        var catH = when {
            isSaturn -> baseCatW * (587f / 588f)
            isRolex -> (baseCatW / 0.589f)
            isSalmon || isKatrina -> (baseCatW / 0.549f)
            isCasper -> (baseCatW / 0.540f)
            isToni -> (baseCatW / 0.574f)
            isCypher -> (baseCatW / 0.540f)
            else -> (baseCatW / 0.540f)
        }
        var catW = when {
            isCypher -> catH * (393f / 1066f)
            else -> baseCatW
        }
        if (previewMode) {
            // Normalize visible cat height across all 9 breeds so transparent padding or aspect ratio never shrinks or enlarges any cat.
            val density = resources.displayMetrics.density
            val (imgAspect, visFrac) = when (currentBreed) {
                CatBreed.GINGER -> (628f / 1162f) to (987f / 1162f)
                CatBreed.TABBY -> (605f / 1162f) to (987f / 1162f)
                CatBreed.SATURN -> (588f / 587f) to 1.0f
                CatBreed.ROLEX -> (280f / 475f) to (441f / 475f)
                CatBreed.SALMON -> (280f / 510f) to (465f / 510f)
                CatBreed.KATRINA -> (280f / 510f) to (469f / 510f)
                CatBreed.CASPER -> (219f / 310f) to (273f / 310f)
                CatBreed.TONI -> (850f / 1482f) to (1481f / 1482f)
                CatBreed.CYPHER -> (393f / 1066f) to (1065f / 1066f)
            }
            val size = previewNormalizedCatSize(imgAspect, visFrac, density)
            catW = size.first
            catH = size.second
        }

        // Stick offsets within the sprite coordinate space:
        // Saturn (pull-up): stick y=18..58 in 587 height space
        // Rolex: stick y=30..47 in 475 height space
        // Salmon & Katrina: stick y=30..47 in 510 height space
        // Casper: stick y=18..38 in 310 height space
        // Ginger/Tabby: stick y=28..76 in 1162 height space
        // Toni: stick y=40..110 in 1482 height space
        // Cypher: stick y=28..75 in 1066 height space
        val stickTopRatio = when {
            isSaturn -> (18f / 587f)
            isRolex -> (30f / 475f)
            isSalmon || isKatrina -> (30f / 510f)
            isCasper -> (18f / 310f)
            isToni -> (40f / 1482f)
            isCypher -> (28f / 1066f)
            else -> (28f / 1162f)
        }
        val stickBotRatio = when {
            isSaturn -> (58f / 587f)
            isRolex -> (47f / 475f)
            isSalmon || isKatrina -> (47f / 510f)
            isCasper -> (38f / 310f)
            isToni -> (110f / 1482f)
            isCypher -> (75f / 1066f)
            else -> (76f / 1162f)
        }

        // The cat slides down smoothly from above the ceiling:
        // At progress = 0: cat is hidden above ceiling with its tail right at the top edge (catBottom = 0).
        // As scroll begins: tail emerges first, followed by legs, body, head, and paws.
        // Once stick reaches y=0, the screen-wide wooden pole and curtain unroll behind it.
        val startStickTop = -catH * (1f - stickTopRatio)
        val stickTop = if (previewMode) {
            // Fixed pole height; the small tap bounce (0.42 -> 0.48) still moves it a little.
            val density = resources.displayMetrics.density
            PREVIEW_POLE_DP * density + (progress - PREVIEW_BASE_PROGRESS) * PREVIEW_BOUNCE_SPAN_DP * density
        } else {
            startStickTop + progress * (totalH - startStickTop)
        }
        val stickBottom = if (previewMode) {
            stickTop + PREVIEW_POLE_THICKNESS_DP * resources.displayMetrics.density
        } else {
            stickTop + (catH * (stickBotRatio - stickTopRatio))
        }

        canvas.save()
        canvas.clipRect(0f, 0f, totalW, totalH)

        // 1. Draw solid curtain fabric from ceiling straight down to top edge of the stick
        if (stickTop > 0f) {
            drawCurtainBody(canvas, totalW, stickTop + 1.5f)
        }
        // 2. Extend the stick seamlessly across the entire width of the curtain
        if (stickBottom > 0f) {
            drawExtendedStick(canvas, totalW, stickTop, stickBottom)
        }

        // 3. Draw Hanging Cat sprite (stick stays rock-solid, cat sways like a pendulum)
        val catCenterX = totalW * catHorizontalBias
        val catTop = stickTop - (catH * stickTopRatio)
        drawHangingSpriteCat(canvas, catCenterX, catTop, catW, catH, stickTop, stickBottom)

        if (!previewMode) drawPurrCue(canvas, catCenterX, catTop + catH * 0.55f, catW, progress)

        canvas.restore()
    }

    // Minimal purr cue: faint pulsing vibration arcs beside the cat, matching the 50% purr and 75% growl audio stages
    private fun drawPurrCue(canvas: Canvas, cx: Float, cy: Float, catW: Float, progress: Float) {
        if (progress < 0.5f) return
        val angry = progress >= 0.75f
        val pulse = Math.abs(Math.sin(System.currentTimeMillis() / (if (angry) 90.0 else 220.0))).toFloat()
        purrPaint.strokeWidth = if (angry) 5f else 3.5f
        val arcs = if (angry) 3 else 2
        for (i in 1..arcs) {
            val r = catW * 0.08f * i + pulse * 6f
            purrPaint.alpha = (110 - i * 25 + pulse * 40).toInt()
            val lx = cx - catW * 0.55f
            val rx = cx + catW * 0.55f
            canvas.drawArc(lx - r, cy - r, lx + r, cy + r, 135f, 90f, false, purrPaint)
            canvas.drawArc(rx - r, cy - r, rx + r, cy + r, -45f, 90f, false, purrPaint)
        }
    }

    private fun drawCurtainBody(canvas: Canvas, w: Float, bottomY: Float) {
        if (bottomY <= 0f) return

        curtainPath.reset()
        if (cornerRadius > 0f) {
            val r = cornerRadius
            val radii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            curtainPath.addRoundRect(0f, 0f, w, bottomY, radii, Path.Direction.CW)
        } else {
            curtainPath.moveTo(0f, 0f)
            curtainPath.lineTo(w, 0f)
            curtainPath.lineTo(w, bottomY)
            curtainPath.lineTo(0f, bottomY)
            curtainPath.close()
        }
        // Almost transparent (~18%) while coming down so the feed remains clearly visible; solid at 100% lock.
        val isLocked = !previewMode && animatedProgress >= 0.96f
        curtainBodyPaint.alpha = if (isLocked) 255 else 46
        stripePaint.alpha = if (isLocked) 51 else 20

        canvas.drawPath(curtainPath, curtainBodyPaint)

        // Vertical decorative pleats / stripes
        val pleats = 5
        for (i in 1..pleats) {
            val px = w * (i.toFloat() / (pleats + 1))
            canvas.drawLine(px, 0f, px, bottomY, stripePaint)
        }
    }

    private fun drawExtendedStick(canvas: Canvas, w: Float, stickTop: Float, stickBottom: Float) {
        val stickH = stickBottom - stickTop
        if (stickH <= 0f) return
        val borderThick = (stickH * 0.13f).coerceAtLeast(2f)

        // 1. Pole top black border matching pixel art outline
        canvas.drawRect(0f, stickTop, w, stickTop + borderThick, poleOutlinePaint)
        // 2. Pole main wooden body matching sprite wood tone
        canvas.drawRect(0f, stickTop + borderThick, w, stickBottom - borderThick, poleBodyPaint)
        // 3. Pole bottom black border matching pixel art outline
        canvas.drawRect(0f, stickBottom - borderThick, w, stickBottom, poleOutlinePaint)
    }

    private fun drawHangingSpriteCat(
        canvas: Canvas,
        centerX: Float,
        catTop: Float,
        catW: Float,
        catH: Float,
        stickTop: Float,
        stickBottom: Float
    ) {
        val catLeft = centerX - (catW / 2f)
        catRect.set(catLeft, catTop, catLeft + catW, catTop + catH)

        // The paws grip the horizontal pole; the cat sways like a natural pendulum from that grip anchor point
        val pivotY = stickTop + (stickBottom - stickTop) * 0.5f

        canvas.save()
        canvas.rotate(swayAngle, centerX, pivotY)

        if (currentBreed == CatBreed.SATURN) {
            val frame = if (saturnBitmaps.isNotEmpty()) {
                val idx = spriteFrameIndex % saturnBitmaps.size
                saturnBitmaps[idx]
            } else null
            if (frame != null) {
                canvas.drawBitmap(frame, null, catRect, catPaint)
            }
            canvas.restore()
            return
        }

        // For Ginger & Tabby, draw the separate tail behind the body first
        if (currentBreed == CatBreed.GINGER || currentBreed == CatBreed.TABBY) {
            val tailBmp = tailBitmap
            if (tailBmp != null) {
                canvas.drawBitmap(tailBmp, null, catRect, catPaint)
            }
        }

        val bodyBmp = when (currentBreed) {
            CatBreed.ROLEX -> rolexBitmap
            CatBreed.SALMON -> salmonBitmap
            CatBreed.KATRINA -> katrinaBitmap
            CatBreed.CASPER -> casperBitmap
            CatBreed.TONI -> toniBitmap
            CatBreed.CYPHER -> cypherBitmap
            else -> bodyBitmap
        }

        if (bodyBmp != null) {
            canvas.drawBitmap(bodyBmp, null, catRect, catPaint)
        }

        canvas.restore()
    }

    private fun drawFullSleepyCat(canvas: Canvas, totalH: Float, centerX: Float, totalW: Float) {
        val bmp = loafBitmap ?: when (currentBreed) {
            CatBreed.ROLEX -> rolexBitmap
            CatBreed.SATURN -> saturnFullBitmap
            CatBreed.SALMON -> salmonBitmap
            CatBreed.KATRINA -> katrinaBitmap
            CatBreed.CASPER -> casperBitmap
            CatBreed.TONI -> toniBitmap
            CatBreed.CYPHER -> cypherBitmap
            else -> bodyBitmap
        }
        if (bmp != null) {
            val maxH = (totalH * 0.45f).coerceIn(240f, 440f)
            var bmpW = (totalW * 0.46f).coerceIn(240f, 360f)
            var bmpH = bmpW * (bmp.height.toFloat() / bmp.width.toFloat())
            if (bmpH > maxH) {
                bmpH = maxH
                bmpW = bmpH * (bmp.width.toFloat() / bmp.height.toFloat())
            }
            catRect.set(
                centerX - (bmpW / 2f),
                (totalH * 0.45f) - (bmpH / 2f),
                centerX + (bmpW / 2f),
                (totalH * 0.45f) + (bmpH / 2f)
            )
            canvas.drawBitmap(bmp, null, catRect, catPaint)
            return
        }
    }

    private fun drawSpeechBubble(canvas: Canvas, hemY: Float, centerX: Float, progress: Float) {
        if (progress < 0.96f || hemY < 75f) return

        val message = "It's time to Clawse."

        textPaint.textSize = 30f
        var textWidth = textPaint.measureText(message)
        val maxAvailableW = width.toFloat() - 60f
        if (textWidth + 60f > maxAvailableW) {
            textPaint.textSize = 26f
            textWidth = textPaint.measureText(message)
        }

        val bubbleW = (textWidth + 60f).coerceAtMost(maxAvailableW)
        val bubbleH = 54f

        val bubbleBottom = (hemY - 16f).coerceAtLeast(36f + bubbleH)
        val bubbleTop = bubbleBottom - bubbleH

        bubbleRect.set(
            centerX - (bubbleW / 2f),
            bubbleTop,
            centerX + (bubbleW / 2f),
            bubbleBottom
        )

        pointerPath.reset()
        pointerPath.moveTo(centerX - 10f, bubbleBottom)
        pointerPath.lineTo(centerX, (bubbleBottom + 9f).coerceAtMost(hemY))
        pointerPath.lineTo(centerX + 10f, bubbleBottom)
        pointerPath.close()

        canvas.drawRoundRect(bubbleRect, 18f, 18f, speechBubblePaint)
        canvas.drawPath(pointerPath, speechBubblePaint)

        val fontMetrics = textPaint.fontMetrics
        val textY = bubbleRect.centerY() - (fontMetrics.top + fontMetrics.bottom) / 2f
        canvas.drawText(message, centerX, textY, textPaint)
    }
}
