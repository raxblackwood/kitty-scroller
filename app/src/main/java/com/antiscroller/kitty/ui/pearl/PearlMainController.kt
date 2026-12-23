package com.antiscroller.kitty.ui.pearl

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.TimePickerDialog
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewAnimationUtils
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import android.widget.EditText
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.antiscroller.kitty.BuildConfig
import com.antiscroller.kitty.R
import com.antiscroller.kitty.auth.GoogleAuthManager
import com.antiscroller.kitty.billing.BillingManager
import com.antiscroller.kitty.data.Downtime
import com.antiscroller.kitty.data.ScrollDataManager
import com.antiscroller.kitty.databinding.ActivityMainPearlBinding
import com.antiscroller.kitty.guardian.GuardianLinkManager
import com.antiscroller.kitty.ui.themedDialog
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

interface PearlHostCallbacks {
    val dataManager: ScrollDataManager
    fun isOverlayGranted(): Boolean
    fun isAccessibilityGranted(): Boolean
    fun isDeviceAdminActive(): Boolean
    fun requestOverlayPermission()
    fun openAccessibilitySettings()
    fun isBatteryOptimizationIgnored(): Boolean
    fun requestBatteryAndAutostart()
    fun disableAccessibilityFromUi()
    fun requestDeviceAdmin(onGranted: (() -> Unit)? = null)
    fun attemptChangeDailyLimit(newLimit: Int)
    fun showPromptNumberDialog(current: Int, onPicked: (Int) -> Unit)
    fun toggleStrictModeFromUi(turnOn: Boolean)
    fun toggleHideShortFormButtons(turnOn: Boolean, onDone: () -> Unit)
    fun toggleAppMonitored(pkg: String, appName: String, turnOn: Boolean, onDone: () -> Unit)
    fun toggleYouTubeAllVideos(turnOn: Boolean, onDone: () -> Unit)
    fun toggleWholeFeed(pkg: String, turnOn: Boolean, onDone: () -> Unit)
    fun checkGuardianLocked(): Boolean
    fun showSetPinDialog()
    fun showUnlockPinDialog()
    fun showGuardianRoleChooserDialog()
    fun showPairChildPhoneDialog()
    fun cancelPendingGuardianInvite(onDone: () -> Unit)
    fun showConfigureGuardianEndpointDialog(onSaved: (() -> Unit)? = null)
    fun sendTestGuardianAlert()
    fun showUnlinkFromGuardianDialog()
    fun confirmUnlinkChildPhone(paired: GuardianLinkManager.LinkStatus)
    fun showChangeLimitDialog(onSave: ((Int) -> Unit)? = null)
    fun confirmResetChildToday(paired: GuardianLinkManager.LinkStatus)
    fun showChildDowntimeDialog(paired: GuardianLinkManager.LinkStatus)
    fun resetTodayCount()
    fun showPaywallDialog(targetProduct: String? = null)
    fun showStreakDialog()
    fun requestPinWidget()
    fun playNormalPurr()
    fun applyThemeChange(rawChoice: String)
    fun getLastGuardianLinks(): List<GuardianLinkManager.LinkStatus>
    fun showUpgradeUnlimitedHostPhonesDialog()
    fun onAuthGateCleared()
}

class PearlMainController(
    private val activity: AppCompatActivity,
    private val binding: ActivityMainPearlBinding,
    private val host: PearlHostCallbacks
) {
    private enum class SubPage { REEL_LIMIT, APPS_WATCHED, APP_DETAIL, THEME, HISTORY, HOW_IT_WORKS, ACCOUNT }
    private enum class SheetType { STRICT, GUARDIAN, DOWNTIME, PERMISSIONS }

    private val dm: ScrollDataManager get() = host.dataManager
    private val isSoftClay: Boolean get() = ScrollDataManager.isSoftClay(dm.getUiTheme())
    private val inflater: LayoutInflater get() = activity.layoutInflater
    private val ease = PathInterpolator(0.32f, 0.72f, 0f, 1f)
    private val soothingEase = PathInterpolator(0.22f, 1f, 0.36f, 1f)
    private val permissionsOpenEase = PathInterpolator(0.20f, 0.90f, 0.25f, 1f)
    private val permissionsCloseEase = PathInterpolator(0.42f, 0f, 0.85f, 0.25f)

    private var isModesOpen = false
    private var isPopoverOpen = false
    private var isSkinsOpen = false
    private var isSkinsDrawerOpen = false
    private var currentSubPage: SubPage? = null
    private var parentSubPage: SubPage? = null
    private var currentAppPkg: String? = null
    private var activeSheetType: SheetType? = null
    private var activeSheetView: View? = null

    private var selectedSkinIndex = 0
    private var currentGlowColor: Int = PearlSkinsCatalog.ALL_SKINS.first().glowColor
    private var currentClayColor: Int = PearlSkinsCatalog.ALL_SKINS.first().clayStageColor
    private var glowAnimator: ValueAnimator? = null
    private var skinBounceRunnable: Runnable? = null
    private var editingLimitValue = 25
    private var swipeRippleAnimator: ValueAnimator? = null
    private var authFormRegisterMode = false

    // Unified swipe tracking in Activity.dispatchTouchEvent so child views never swallow swipes
    private var swipeStartX = 0f
    private var swipeStartY = 0f
    private var swipeTracking = false
    private var skinDragging = false
    private val wheelBoundsRect = Rect()

    // Downtime sheet draft state
    private var draftFromMinute = 22 * 60
    private var draftToMinute = 7 * 60
    private var draftDayMask = Downtime.WEEKDAYS

    // Guardian Home morph + holiday optimistic toggle state
    private var debugGuardianPreview = false
    private var debugHolidayPreview = false
    private var pendingHolidayOverride: Boolean? = null
    private var guardianToggleInFlight = false
    private var appsWatchedForChild = false
    private var pendingChildRulesOverride: MutableMap<String, ScrollDataManager.AppRule>? = null
    private var selectedHostCode: String? = null
    private val isViewingKidContext: Boolean
        get() = binding.homeMorphContainer.guardianModeEnabled && binding.homeMorphContainer.showingGuardianHome

    private fun pairedHosts(): List<GuardianLinkManager.LinkStatus> =
        host.getLastGuardianLinks().filter { it.isPaired }

    private fun activePairedHost(): GuardianLinkManager.LinkStatus? {
        val hosts = pairedHosts()
        return hosts.firstOrNull { it.code == selectedHostCode } ?: hosts.firstOrNull()
    }

    // Permissions shield-circle genie / maximize-minimize animation state
    private var permissionsAnchorX = 0
    private var permissionsAnchorY = 0
    private var permissionsStartRadius = 0f
    private val activePermissionAnimators = mutableListOf<Animator>()
    private var permissionsBlurAnimator: ValueAnimator? = null

    fun init() {
        setupHomeInteractions()
        setupModesLayer()
        setupSkinsLayer()
        setupSubPageChrome()
        setupSheetScrim()
        if (isSoftClay) {
            PearlSoftClayStyler.styleRootChrome(activity, binding)
        }
        setupAuthGate()
        syncAuthGate()
        refreshAll()
    }

    fun refreshAll() {
        refreshHome()
        refreshPermissionsUi()
        refreshModesTiles()
        binding.tvMenuAccountValue.text =
            if (GoogleAuthManager.isSignedInWithGoogle()) "Signed in" else "Sign in"
        if (isSkinsOpen) refreshSkinsView()
        refreshActiveSheet()
        refreshActiveSubPage()
    }

    fun onBackPressed(): Boolean {
        if (isAuthGateVisible()) {
            if (binding.authGateForm.visibility == View.VISIBLE) {
                showAuthLanding()
                return true
            }
            return false
        }
        if (activeSheetType != null) {
            closeSheet()
            return true
        }
        if (currentSubPage != null) {
            navigateBackFromSubPage()
            return true
        }
        if (isSkinsDrawerOpen) {
            setSkinsDrawerOpen(false)
            return true
        }
        if (isSkinsOpen) {
            setSkinsOpen(false)
            return true
        }
        if (isPopoverOpen) {
            setPopoverOpen(false)
            return true
        }
        if (isModesOpen) {
            setModesOpen(false)
            return true
        }
        return false
    }

    fun openPermissionsPopup() {
        openSheet(SheetType.PERMISSIONS)
    }

    fun openHowItWorks() {
        openSubPage(SubPage.HOW_IT_WORKS)
    }

    fun isPermissionsPopupShowing(): Boolean = activeSheetType == SheetType.PERMISSIONS

    fun setSwipeCueActive(active: Boolean) {
        swipeRippleAnimator?.cancel()
        swipeRippleAnimator = null
        resetAllSwipeCues()
        if (!active) return
        val d = activity.resources.displayMetrics.density
        swipeRippleAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2100L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                if (currentSubPage != null || activeSheetType != null || isSkinsOpen || isPopoverOpen) return@addUpdateListener
                val t = anim.animatedValue as Float
                val wave = (0.5f - 0.5f * cos(t * 2.0 * Math.PI)).toFloat()
                val alphaBreath = 0.54f + 0.46f * wave
                if (!isModesOpen) {
                    val ty = -wave * 5.5f * d
                    binding.btnSwipeUpModesHint.translationY = ty
                    binding.btnSwipeUpModesHint.alpha = alphaBreath
                    binding.btnGuardianSwipeUpModesHint.translationY = ty
                    binding.btnGuardianSwipeUpModesHint.alpha = alphaBreath
                    resetSwipeCueView(binding.btnSwipeDownHomeHint)
                } else {
                    val ty = wave * 5.5f * d
                    binding.btnSwipeDownHomeHint.translationY = ty
                    binding.btnSwipeDownHomeHint.alpha = alphaBreath
                    resetSwipeCueView(binding.btnSwipeUpModesHint)
                    resetSwipeCueView(binding.btnGuardianSwipeUpModesHint)
                }
            }
            start()
        }
    }

    private fun resetAllSwipeCues() {
        resetSwipeCueView(binding.btnSwipeUpModesHint)
        resetSwipeCueView(binding.btnGuardianSwipeUpModesHint)
        resetSwipeCueView(binding.btnSwipeDownHomeHint)
        resetSwipeCueView(binding.ivSwipeUpChevronTop)
        resetSwipeCueView(binding.ivSwipeUpChevronBottom)
        resetSwipeCueView(binding.ivGuardianSwipeUpChevronTop)
        resetSwipeCueView(binding.ivGuardianSwipeUpChevronBottom)
        resetSwipeCueView(binding.ivSwipeDownChevronTop)
        resetSwipeCueView(binding.ivSwipeDownChevronBottom)
    }

    private fun resetSwipeCueView(view: View) {
        view.alpha = 1f
        view.translationY = 0f
    }

    /**
     * Tracks full-screen vertical swipes (Home <-> Modes <-> Skins), Modes horizontal Settings swipes
     * (left or right), and Skins horizontal swipes before child views consume touches. Returns true when
     * a swipe fires so the child under the finger doesn't also click.
     */
    fun onDispatchTouchEvent(ev: MotionEvent): Boolean {
        if (isAuthGateVisible()) {
            swipeTracking = false
            return false
        }
        if (!isModesOpen && !isSkinsOpen && currentSubPage == null && activeSheetType == null &&
            (binding.homeMorphContainer.isHandlingEdgeGesture() || binding.homeTopModeMorph.isHandlingTopGesture())
        ) {
            swipeTracking = false
            return false
        }
        val density = activity.resources.displayMetrics.density
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                swipeStartX = ev.rawX
                swipeStartY = ev.rawY
                swipeTracking = true
                skinDragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!swipeTracking) return false
                if (isSkinsOpen && !isSkinsDrawerOpen && currentSubPage == null && activeSheetType == null) {
                    binding.skinCameraWheel.getGlobalVisibleRect(wheelBoundsRect)
                    if (!wheelBoundsRect.contains(swipeStartX.toInt(), swipeStartY.toInt())) {
                        val dx = ev.rawX - swipeStartX
                        val dy = ev.rawY - swipeStartY
                        if (abs(dx) > 12f * density && abs(dx) > abs(dy) * 1.3f) {
                            skinDragging = true
                            binding.skinPreviewTouchArea.translationX = dx * 0.22f
                            binding.skinPreviewTouchArea.alpha = (1f - abs(dx) / (900f * density)).coerceIn(0.62f, 1f)
                        }
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                if (!swipeTracking) return false
                swipeTracking = false
                val dx = ev.rawX - swipeStartX
                val dy = ev.rawY - swipeStartY
                val threshold = 48f * density

                if (skinDragging) {
                    skinDragging = false
                    if (abs(dx) > threshold && abs(dx) > abs(dy) * 1.3f && isSkinsOpen && !isSkinsDrawerOpen) {
                        val dir = if (dx < 0) 1 else -1
                        val next = (selectedSkinIndex + dir).coerceIn(0, PearlSkinsCatalog.ALL_SKINS.size - 1)
                        if (next != selectedSkinIndex) {
                            transitionToSkin(next, dir, updateWheel = true)
                        } else {
                            binding.skinPreviewTouchArea.animate()
                                .translationX(0f).alpha(1f).setDuration(260L).setInterpolator(soothingEase).start()
                        }
                    } else {
                        binding.skinPreviewTouchArea.animate()
                            .translationX(0f).alpha(1f).setDuration(260L).setInterpolator(soothingEase).start()
                    }
                    return true
                }

                if (!isModesOpen && !isSkinsOpen && currentSubPage == null && activeSheetType == null) {
                    if (dy < -threshold && abs(dy) > abs(dx) * 1.3f) {
                        setModesOpen(true)
                        return true
                    }
                } else if (isModesOpen && !isPopoverOpen && !isSkinsOpen && currentSubPage == null && activeSheetType == null) {
                    if (dy > threshold && abs(dy) > abs(dx) * 1.3f) {
                        setModesOpen(false)
                        return true
                    }
                    if (!isViewingKidContext) {
                        if (dy < -threshold && abs(dy) > abs(dx) * 1.3f) {
                            setSkinsOpen(true)
                            return true
                        }
                        if (abs(dx) > threshold && abs(dx) > abs(dy) * 1.3f) {
                            setPopoverOpen(true)
                            return true
                        }
                    }
                } else if (isModesOpen && isPopoverOpen && !isSkinsOpen && currentSubPage == null && activeSheetType == null) {
                    if (abs(dx) > threshold && abs(dx) > abs(dy) * 1.3f) {
                        setPopoverOpen(false)
                        return true
                    }
                } else if (isSkinsOpen && isSkinsDrawerOpen && currentSubPage == null && activeSheetType == null) {
                    if (dy > threshold && abs(dy) > abs(dx) * 1.3f) {
                        setSkinsDrawerOpen(false)
                        return true
                    }
                } else if (isSkinsOpen && !isSkinsDrawerOpen && currentSubPage == null && activeSheetType == null) {
                    binding.skinCameraWheel.getGlobalVisibleRect(wheelBoundsRect)
                    if (!wheelBoundsRect.contains(swipeStartX.toInt(), swipeStartY.toInt())) {
                        if (dy > threshold && abs(dy) > abs(dx) * 1.3f) {
                            setSkinsOpen(false)
                            return true
                        }
                        if (abs(dx) > threshold && abs(dx) > abs(dy) * 1.3f) {
                            val dir = if (dx < 0) 1 else -1
                            val next = (selectedSkinIndex + dir).coerceIn(0, PearlSkinsCatalog.ALL_SKINS.size - 1)
                            if (next != selectedSkinIndex) {
                                transitionToSkin(next, dir, updateWheel = true)
                            }
                            return true
                        }
                    }
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                swipeTracking = false
                if (skinDragging) {
                    skinDragging = false
                    binding.skinPreviewTouchArea.animate()
                        .translationX(0f).alpha(1f).setDuration(240L).setInterpolator(soothingEase).start()
                }
            }
        }
        return false
    }

    // -------------------------------------------------------------------------
    // LAYER 0: HOME
    // -------------------------------------------------------------------------

    private fun setupHomeInteractions() {
        binding.badgeHeaderStatus.setOnClickListener { openPermissionsPopup() }
        binding.pillHomeCatCompanion.setOnClickListener {
            setModesOpen(true)
            setSkinsOpen(true)
        }
        binding.pillGuardianLive.setOnClickListener {
            setModesOpen(true)
            openSheet(SheetType.GUARDIAN)
        }
        binding.homeBarsContainer.setOnClickListener { openSubPage(SubPage.HISTORY) }
        binding.bannerAccessibilityFix.setOnClickListener { host.openAccessibilitySettings() }
        binding.btnAccessibilityFixNow.setOnClickListener { host.openAccessibilitySettings() }
        binding.btnSwipeUpModesHint.setOnClickListener { setModesOpen(true) }
        binding.btnGamesSwipeUpModesHint.setOnClickListener { setModesOpen(true) }
        binding.badgeGamesHeaderStatus.setOnClickListener { openSheet(SheetType.PERMISSIONS) }
        binding.btnGamesSetCap.setOnClickListener { showGamesCapPickerDialog() }
        binding.btnGamesToggleBlock.setOnClickListener { toggleGamesQuickBlock() }
        binding.btnGamesGrace10m.setOnClickListener {
            if (dm.useGameGrace10Min()) {
                Toast.makeText(activity, "+10m grace added (deducted from tomorrow).", Toast.LENGTH_SHORT).show()
                refreshGamesHome()
            } else {
                Toast.makeText(activity, "Today's 10m grace was already used.", Toast.LENGTH_SHORT).show()
            }
        }
        binding.homeTopModeMorph.onModeChanged = {
            refreshGamesHome()
        }

        binding.btnGuardianSwipeUpModesHint.setOnClickListener { setModesOpen(true) }
        binding.pillGuardianChildName.setOnClickListener {
            setModesOpen(true)
            openSheet(SheetType.GUARDIAN)
        }
        binding.guardianBarsContainer.setOnClickListener {
            setModesOpen(true)
            openSheet(SheetType.GUARDIAN)
        }
        binding.badgeGuardianHeaderStatus.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            val currentGuarding = !(pendingHolidayOverride ?: activePairedHost()?.isReelsAllowed ?: debugHolidayPreview)
            setChildGuardingEnabled(!currentGuarding)
        }
        binding.pillGuardianGuardToggle.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            val currentGuarding = !(pendingHolidayOverride ?: activePairedHost()?.isReelsAllowed ?: debugHolidayPreview)
            setChildGuardingEnabled(!currentGuarding)
        }
        binding.toggleGuardianGuard.onCheckedChangeListener = { checked ->
            binding.toggleGuardianGuard.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            setChildGuardingEnabled(checked)
        }
        binding.homeMorphContainer.onPrepareHostPage = { hostIndex ->
            val hosts = pairedHosts()
            val targetHost = hosts.getOrNull(hostIndex)
            if (targetHost != null) {
                selectedHostCode = targetHost.code
                bindGuardianHostView(targetHost)
            }
        }
        binding.homeMorphContainer.onPageSwitched = { _, hostCode ->
            if (hostCode != null) {
                selectedHostCode = hostCode
            }
            refreshModesTiles()
        }
    }

    private fun requireGuardianPro(closeSheetFirst: Boolean = false): Boolean {
        if (dm.isParentalSubscribed) return true
        if (closeSheetFirst) closeSheet()
        host.showPaywallDialog(BillingManager.PRODUCT_PARENTAL_MONTHLY)
        return false
    }

    private fun showStrictModeInfoDialog() {
        activity.themedDialog()
            .setTitle("Strict mode")
            .setMessage("When Strict mode is on, Clawse stays locked so protection can't be paused or removed on impulse.\n\nRemoval only opens during the morning window from 5:50 to 6:00 AM.")
            .setPositiveButton("Got it", null)
            .show()
    }

    private fun showGuardianInfoDialog() {
        activity.themedDialog()
            .setTitle("Guardian")
            .setMessage("Lock settings with a 4-digit PIN and link a Host phone to monitor reels, pause or resume protection, and receive tamper alerts.\n\nOnly the Guardian needs premium. One plan covers 1 host phone; upgrade to Unlimited for more.")
            .setPositiveButton("Got it", null)
            .show()
    }

    private fun showSkinsInfoDialog() {
        activity.themedDialog()
            .setTitle("Skins")
            .setMessage("Customize the cat that guards your feed.\n\nStay under ${ScrollDataManager.STREAK_MAX_REELS} reels and ${ScrollDataManager.STREAK_MAX_GAME_MINUTES} min of games for ${ScrollDataManager.STREAK_DAYS_FOR_SKIN} days in a row to permanently unlock a skin, or unlock all skins at once.")
            .setPositiveButton("Got it", null)
            .show()
    }

    private fun showDowntimeInfoDialog() {
        activity.themedDialog()
            .setTitle("Downtime")
            .setMessage("Schedule daily quiet windows like bedtime or study hours. During Downtime, Clawse locks all monitored apps and games automatically without breaking your streak.")
            .setPositiveButton("Got it", null)
            .show()
    }

    private fun setChildGuardingEnabled(guardingEnabled: Boolean) {
        if (!requireGuardianPro()) return
        val nextAllowed = !guardingEnabled
        val paired = activePairedHost()
        if (paired == null) {
            if (BuildConfig.DEBUG && debugGuardianPreview) {
                debugHolidayPreview = nextAllowed
                refreshHome()
            }
            return
        }
        val currentAllowed = pendingHolidayOverride ?: paired.isReelsAllowed
        if (currentAllowed == nextAllowed) return
        if (guardianToggleInFlight) return
        pendingHolidayOverride = nextAllowed
        guardianToggleInFlight = true
        refreshHome()
        GuardianLinkManager.setChildReelsAllowed(
            activity,
            paired.code,
            paired.appLimits,
            nextAllowed,
            onSuccess = {
                guardianToggleInFlight = false
                pendingHolidayOverride = null
                refreshHome()
                val name = paired.childDeviceName.ifEmpty { "child phone" }
                Toast.makeText(
                    activity,
                    if (nextAllowed) "Guarding paused on $name" else "Guarding resumed on $name",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onError = { msg ->
                guardianToggleInFlight = false
                pendingHolidayOverride = null
                refreshHome()
                Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()
            }
        )
    }

    fun refreshHome() {
        val count = dm.dailyScrollCount
        val cap = dm.effectiveDailyLimit
        val pending = dm.pendingMaxDailyScrolls
        binding.tvScrollCount.text = count.toString()
        binding.tvScrollSubtitle.text = if (pending > 0) {
            "reels today, limit $cap (tomorrow $pending)"
        } else {
            "reels today, limit $cap"
        }

        val activeSkin = PearlSkinsCatalog.byTheme(dm.kittyTheme)
        val loafDrawable = ContextCompat.getDrawable(activity, activeSkin.loafRes)?.mutate()
        (loafDrawable as? BitmapDrawable)?.isFilterBitmap = false
        binding.ivHomeCatLoaf.setImageDrawable(loafDrawable)
        binding.tvHomeCatStatus.text = "${activeSkin.displayName} on duty"

        val streak = dm.currentStreak
        binding.tvHomeStreakMini.text = if (streak == 1) "1d streak" else "${streak}d streak"

        val history = dm.getDailyHistory(7)
        binding.homeWeekBars.setSlots(PearlChartHelper.buildWeekSlots(history, cap))

        refreshGamesHome()

        // Guardian side-edge liquid morph: Guardian Home is primary when paired (or in debug preview)
        val hosts = pairedHosts()
        val showGuardianExperience = (dm.guardianModeLinkCodes.isNotEmpty() && hosts.isNotEmpty()) ||
            (BuildConfig.DEBUG && debugGuardianPreview)

        binding.pillGuardianLive.visibility = View.GONE
        if (showGuardianExperience) {
            val defaultLoaf = ContextCompat.getDrawable(activity, R.drawable.kitty_tabby_loaf)
            val hostPreviews = if (hosts.isNotEmpty()) {
                hosts.map { h ->
                    val hCap = if (h.dailyLimit > 0) h.dailyLimit else 25
                    val hShort = h.childDeviceName.ifEmpty { "Kid" }.split(" ").firstOrNull()?.ifEmpty { "Kid" } ?: "Kid"
                    GuardianEdgeMorphLayout.HostPagePreview(
                        code = h.code,
                        shortTag = hShort.uppercase().take(6),
                        countText = "${h.todayScrollCount}/$hCap",
                        loafDrawable = defaultLoaf,
                        holidayActive = if (h.code == selectedHostCode) (pendingHolidayOverride ?: h.isReelsAllowed) else h.isReelsAllowed
                    )
                }
            } else {
                listOf(
                    GuardianEdgeMorphLayout.HostPagePreview(
                        code = "PREVIEW",
                        shortTag = "KID",
                        countText = "18/25",
                        loafDrawable = defaultLoaf,
                        holidayActive = debugHolidayPreview
                    )
                )
            }

            binding.homeMorphContainer.meLoafDrawable = ContextCompat.getDrawable(activity, activeSkin.loafRes)
            binding.homeMorphContainer.meCountText = "$count/$cap"
            binding.homeMorphContainer.setHostPages(hostPreviews, selectedHostCode)

            val activeHost = hosts.getOrNull(binding.homeMorphContainer.currentPageIndex) ?: activePairedHost()
            if (activeHost != null) selectedHostCode = activeHost.code
            bindGuardianHostView(activeHost)
        } else {
            binding.homeMorphContainer.setHostPages(emptyList())
        }
        binding.homeMorphContainer.resetIdleIfNeeded()
    }

    private fun refreshGamesHome() {
        val rule = dm.getAppRule(ScrollDataManager.PKG_GAMES)
        val enabled = rule.isEnabled
        val limitMin = rule.timeLimitMinutes
        val effectiveLimitSec = dm.effectiveGameLimitSecondsToday()
        val usedSec = dm.getAppUsageSeconds(ScrollDataManager.PKG_GAMES)
        val remainingSec = if (limitMin > 0) (effectiveLimitSec - usedSec).coerceAtLeast(0L) else 0L
        val remainingMin = ((remainingSec + 59L) / 60L).toInt()
        val showGraceBtn = enabled && limitMin > 0 && remainingSec <= ScrollDataManager.GAME_GRACE_MINUTES * 60L && dm.canUseGameGraceToday()
        binding.btnGamesGrace10m.visibility = if (showGraceBtn) View.VISIBLE else View.GONE

        val showingGames = binding.homeTopModeMorph.showingGamesMode
        if (showingGames) {
            binding.homeTopModeMorph.peekLabel = "Reels"
            binding.homeTopModeMorph.peekSubtitle = "${dm.dailyScrollCount}/${dm.effectiveDailyLimit}"
            binding.homeTopModeMorph.peekDotColor = 0xFF4CD4D7.toInt()
        } else {
            binding.homeTopModeMorph.peekLabel = "Games"
            binding.homeTopModeMorph.peekSubtitle = when {
                !enabled -> "Off"
                limitMin <= 0 -> "Blocked"
                remainingSec <= 0L -> "0m left"
                else -> "${remainingMin}m"
            }
            binding.homeTopModeMorph.peekDotColor = 0xFFF5DC86.toInt()
        }

        when {
            !enabled -> {
                binding.tvGamesStatusPill.text = "Games timer · Off"
                binding.tvGamesHeroValue.text = "Off"
                binding.tvGamesHeroSubtitle.text = "tap below to set a daily cap"
                binding.btnGamesToggleBlock.text = "Block now"
            }
            limitMin <= 0 -> {
                binding.tvGamesStatusPill.text = "Games · Blocked"
                binding.tvGamesHeroValue.text = "0m"
                binding.tvGamesHeroSubtitle.text = "all games locked today"
                binding.btnGamesToggleBlock.text = "Unblock"
            }
            remainingSec <= 0L -> {
                binding.tvGamesStatusPill.text = "Games · Time's up"
                binding.tvGamesHeroValue.text = "0m"
                binding.tvGamesHeroSubtitle.text = "used ${limitMin}m daily cap"
                binding.btnGamesToggleBlock.text = "Unblock"
            }
            else -> {
                binding.tvGamesStatusPill.text = "Games timer · Active"
                binding.tvGamesHeroValue.text = "${remainingMin}m"
                binding.tvGamesHeroSubtitle.text = "left today, ${limitMin}m daily cap"
                binding.btnGamesToggleBlock.text = "Turn off"
            }
        }
        binding.btnGamesSetCap.text = if (limitMin > 0) "Cap: ${limitMin}m" else "Set cap"
        binding.homeTopModeMorph.invalidate()
    }

    private fun showGamesCapPickerDialog() {
        val options = arrayOf("15 min / day", "30 min / day", "45 min / day", "60 min / day", "90 min / day", "120 min / day", "0 min (Block all games)")
        val values = intArrayOf(15, 30, 45, 60, 90, 120, 0)
        activity.themedDialog()
            .setTitle("Daily games cap")
            .setItems(options) { _, which ->
                if (host.checkGuardianLocked()) return@setItems
                val chosen = values[which]
                val current = dm.getAppRule(ScrollDataManager.PKG_GAMES)
                dm.saveAppRule(
                    current.copy(
                        isEnabled = true,
                        mode = ScrollDataManager.AppRule.MODE_TIME,
                        timeLimitMinutes = chosen
                    )
                )
                refreshGamesHome()
                val label = if (chosen == 0) "All games blocked." else "Games cap set to ${chosen}m/day."
                Toast.makeText(activity, label, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun toggleGamesQuickBlock() {
        if (host.checkGuardianLocked()) return
        val current = dm.getAppRule(ScrollDataManager.PKG_GAMES)
        if (current.isEnabled) {
            dm.setAppMonitoredImmediate(ScrollDataManager.PKG_GAMES, false)
            Toast.makeText(activity, "Games timer turned off.", Toast.LENGTH_SHORT).show()
        } else {
            dm.saveAppRule(
                current.copy(
                    isEnabled = true,
                    mode = ScrollDataManager.AppRule.MODE_TIME,
                    timeLimitMinutes = 0
                )
            )
            Toast.makeText(activity, "All games blocked.", Toast.LENGTH_SHORT).show()
        }
        refreshGamesHome()
    }

    private fun bindGuardianHostView(paired: GuardianLinkManager.LinkStatus?) {
        val childCount = paired?.todayScrollCount ?: 18
        val childCap = if ((paired?.dailyLimit ?: 0) > 0) paired!!.dailyLimit else 25
        val childName = paired?.childDeviceName?.ifEmpty { "Child" } ?: "Child (Preview)"
        val shortName = childName.split(" ").firstOrNull()?.ifEmpty { "Child" } ?: "Child"
        val childHoliday = pendingHolidayOverride ?: paired?.isReelsAllowed ?: debugHolidayPreview
        val childOffline = paired?.isOffline == true

        val childLoaf = ContextCompat.getDrawable(activity, R.drawable.kitty_tabby_loaf)?.mutate()
        (childLoaf as? BitmapDrawable)?.isFilterBitmap = false
        binding.ivGuardianChildLoaf.setImageDrawable(childLoaf)

        binding.tvGuardianChildCount.text = childCount.toString()
        val guardingOn = !childHoliday
        binding.tvGuardianChildSub.text = if (guardingOn) {
            "reels today, limit $childCap"
        } else {
            "reels today · guarding off (limit $childCap)"
        }
        binding.toggleGuardianGuard.setChecked(guardingOn, animate = false)
        binding.tvGuardianGuardToggleLabel.text = if (guardingOn) "Guarding" else "Guarding paused"
        if (isSoftClay) {
            binding.pillGuardianGuardToggle.setBackgroundResource(
                if (guardingOn) R.drawable.bg_clay_card else R.drawable.bg_clay_pill_warn
            )
            binding.tvGuardianGuardToggleLabel.setTextColor(
                ContextCompat.getColor(activity, if (guardingOn) R.color.clay_ink else R.color.clay_butter_ink)
            )
        } else {
            binding.pillGuardianGuardToggle.setBackgroundResource(
                if (guardingOn) R.drawable.bg_pearl_tile else R.drawable.bg_pearl_pill_warn
            )
            binding.tvGuardianGuardToggleLabel.setTextColor(
                ContextCompat.getColor(activity, if (guardingOn) R.color.pearl_ink else R.color.pearl_warn_ink)
            )
        }
        binding.tvGuardianChildPill.text = if (childHoliday) "$shortName - Reels Open" else "$shortName - Shielded"
        if (isSoftClay) {
            binding.pillGuardianChildName.setBackgroundResource(
                if (childHoliday) R.drawable.bg_clay_pill_warn else R.drawable.bg_clay_pill_mint
            )
            binding.tvGuardianChildPill.setTextColor(
                ContextCompat.getColor(activity, if (childHoliday) R.color.clay_butter_ink else R.color.clay_mint_ink)
            )
        } else {
            binding.pillGuardianChildName.setBackgroundResource(
                if (childHoliday) R.drawable.bg_pearl_pill_warn else R.drawable.bg_pearl_tile_teal
            )
            binding.tvGuardianChildPill.setTextColor(
                ContextCompat.getColor(activity, if (childHoliday) R.color.pearl_warn_ink else R.color.pearl_teal_ink)
            )
        }

        val shieldDown = childHoliday || childOffline
        val guardianBadgeBg = if (shieldDown) {
            if (isSoftClay) R.drawable.bg_clay_pill_bad else R.drawable.bg_calm_status_bad
        } else {
            if (isSoftClay) R.drawable.bg_clay_pill_mint else R.drawable.bg_pearl_pill_ok
        }
        val guardianShieldIcon = if (shieldDown) R.drawable.ic_pearl_shield_alert else R.drawable.ic_pearl_shield
        val guardianShieldTint = if (shieldDown) {
            R.color.calm_bad_dot
        } else {
            if (isSoftClay) R.color.clay_mint_ink else R.color.pearl_ok_ink
        }
        binding.badgeGuardianHeaderStatus.setBackgroundResource(guardianBadgeBg)
        binding.ivGuardianHeaderStatusShield.setImageResource(guardianShieldIcon)
        binding.ivGuardianHeaderStatusShield.imageTintList = ContextCompat.getColorStateList(activity, guardianShieldTint)
        binding.badgeGuardianHeaderStatus.contentDescription = when {
            childOffline -> "Child phone offline. Tap to toggle shield."
            childHoliday -> "Reels allowed. Tap shield to lock."
            else -> "Shield active. Tap to allow reels."
        }
        binding.tvGuardianLastSeen.text = if (childOffline) "Offline" else "Active"

        val todayDateStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        val childTodayItem = ScrollDataManager.DailyHistoryItem(
            dateString = todayDateStr,
            displayDate = "Today",
            dayOfWeek = "Today",
            count = childCount,
            limit = childCap,
            isToday = true
        )
        binding.guardianWeekBars.setSlots(PearlChartHelper.buildWeekSlots(listOf(childTodayItem), childCap))
    }

    fun refreshPermissionsUi() {
        val accGranted = host.isAccessibilityGranted()
        val ok = host.isOverlayGranted() && accGranted
        binding.bannerAccessibilityFix.visibility = if (accGranted) View.GONE else View.VISIBLE
        if (ok) {
            binding.badgeHeaderStatus.setBackgroundResource(
                if (isSoftClay) R.drawable.bg_clay_pill_mint else R.drawable.bg_pearl_pill_ok
            )
            binding.ivHeaderStatusShield.setImageResource(R.drawable.ic_pearl_shield)
            binding.ivHeaderStatusShield.imageTintList = ContextCompat.getColorStateList(
                activity,
                if (isSoftClay) R.color.clay_mint_ink else R.color.pearl_ok_ink
            )
            binding.badgeHeaderStatus.contentDescription = "Protection active. Tap to view permissions."
        } else {
            binding.badgeHeaderStatus.setBackgroundResource(
                if (isSoftClay) R.drawable.bg_clay_pill_bad else R.drawable.bg_calm_status_bad
            )
            binding.ivHeaderStatusShield.setImageResource(R.drawable.ic_pearl_shield_alert)
            binding.ivHeaderStatusShield.imageTintList = ContextCompat.getColorStateList(activity, R.color.calm_bad_dot)
            binding.badgeHeaderStatus.contentDescription = "Permissions needed. Tap to fix."
        }
        if (activeSheetType == SheetType.PERMISSIONS) refreshPermissionsPopupContent()
    }

    // -------------------------------------------------------------------------
    // LAYER 2: MODES & SETTINGS POPOVER
    // -------------------------------------------------------------------------

    private fun setupModesLayer() {
        binding.btnSwipeDownHomeHint.setOnClickListener { setModesOpen(false) }

        binding.btnModesSettingsGear.setOnClickListener { setPopoverOpen(!isPopoverOpen) }
        binding.popoverScrim.setOnClickListener { setPopoverOpen(false) }

        binding.menuOptAccount.setOnClickListener {
            setPopoverOpen(false)
            openSubPage(SubPage.ACCOUNT)
        }

        binding.menuOptReelLimit.setOnClickListener {
            setPopoverOpen(false)
            openSubPage(SubPage.REEL_LIMIT)
        }

        binding.menuOptAppsWatched.setOnClickListener {
            setPopoverOpen(false)
            appsWatchedForChild = false
            openSubPage(SubPage.APPS_WATCHED)
        }
        binding.menuOptHistory.setOnClickListener {
            setPopoverOpen(false)
            openSubPage(SubPage.HISTORY)
        }
        binding.menuOptTheme.setOnClickListener {
            setPopoverOpen(false)
            openSubPage(SubPage.THEME)
        }
        binding.menuOptPermissions.setOnClickListener {
            setPopoverOpen(false)
            openPermissionsPopup()
        }
        binding.menuOptPurrSounds.setOnClickListener {
            dm.isPurrSoundEnabled = !dm.isPurrSoundEnabled
            binding.tvMenuPurrValue.text = if (dm.isPurrSoundEnabled) "On" else "Off"
            if (dm.isPurrSoundEnabled) host.playNormalPurr()
        }
        binding.menuOptAddWidget.setOnClickListener {
            setPopoverOpen(false)
            host.requestPinWidget()
        }
        binding.menuOptHowItWorks.setOnClickListener {
            setPopoverOpen(false)
            openSubPage(SubPage.HOW_IT_WORKS)
        }

        // 4 Tiles
        val guardianActive = dm.guardianModeLinkCodes.isNotEmpty() || dm.guardianLinkCode.isNotEmpty() || dm.isGuardianLockEnabled
        binding.tileStrictMode.setOnClickListener { openSheet(SheetType.STRICT) }
        binding.btnTileStrictInfo.setOnClickListener { showStrictModeInfoDialog() }
        binding.toggleTileStrict.onCheckedChangeListener = { checked ->
            host.toggleStrictModeFromUi(checked)
            refreshModesTiles()
        }

        val openGuardianOrPaywall = {
            openSheet(SheetType.GUARDIAN)
        }
        binding.tileGuardian.setOnClickListener { openGuardianOrPaywall() }
        binding.toggleTileGuardian.onCheckedChangeListener = { checked ->
            binding.toggleTileGuardian.setChecked(!checked, animate = false)
            openGuardianOrPaywall()
        }

        binding.tileSkins.setOnClickListener { setSkinsOpen(true) }

        binding.tileDowntime.setOnClickListener { openSheet(SheetType.DOWNTIME) }
        binding.toggleTileDowntime.onCheckedChangeListener = { checked ->
            if (checked) {
                binding.toggleTileDowntime.setChecked(false, animate = false)
                openSheet(SheetType.DOWNTIME)
            } else {
                val first = dm.downtimes.firstOrNull()
                if (first == null) {
                    refreshModesTiles()
                } else {
                    binding.toggleTileDowntime.setChecked(true, animate = false)
                    confirmRemoveDowntime(first)
                }
            }
        }
    }

    private fun setModesOpen(open: Boolean) {
        isModesOpen = open
        val h = binding.pearlRoot.height.toFloat().takeIf { it > 0 } ?: 2200f
        if (open) {
            refreshModesTiles()
            binding.layerModes.visibility = View.VISIBLE
            binding.layerModes.translationY = h
            binding.layerModes.animate()
                .translationY(0f)
                .setDuration(420L)
                .setInterpolator(ease)
                .start()
        } else {
            setPopoverOpen(false)
            binding.homeMorphContainer.resetIdleIfNeeded()
            binding.layerModes.animate()
                .translationY(h)
                .setDuration(380L)
                .setInterpolator(ease)
                .withEndAction {
                    if (!isModesOpen) {
                        binding.layerModes.visibility = View.GONE
                        binding.homeMorphContainer.resetIdleIfNeeded()
                    }
                }.start()
        }
    }

    private fun setPopoverOpen(open: Boolean) {
        isPopoverOpen = open
        binding.tvMenuAccountValue.text =
            if (GoogleAuthManager.isSignedInWithGoogle()) "Signed in" else "Sign in"
        binding.tvMenuReelLimitValue.text = dm.effectiveDailyLimit.toString()
        binding.tvMenuThemeValue.text = when (dm.getStoredUiThemeRaw()) {
            null, ScrollDataManager.UI_THEME_SOFT_CLAY -> "Soft Clay"
            ScrollDataManager.UI_THEME_CALM_LIGHT, ScrollDataManager.UI_THEME_LIGHT -> "Pearl Light"
            ScrollDataManager.UI_THEME_CALM_DARK, ScrollDataManager.UI_THEME_DARK, ScrollDataManager.UI_THEME_PIXEL -> "Pearl Dark"
            else -> "Auto"
        }
        binding.tvMenuPurrValue.text = if (dm.isPurrSoundEnabled) "On" else "Off"
        if (open) {
            binding.popoverScrim.visibility = View.VISIBLE
            binding.cardSettingsPopover.visibility = View.VISIBLE
            binding.cardSettingsPopover.pivotX = binding.cardSettingsPopover.width.toFloat().coerceAtLeast(180f)
            binding.cardSettingsPopover.pivotY = 0f
            binding.cardSettingsPopover.alpha = 0f
            binding.cardSettingsPopover.scaleX = 0.9f
            binding.cardSettingsPopover.scaleY = 0.9f
            binding.cardSettingsPopover.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200L).setInterpolator(ease).start()
        } else {
            binding.popoverScrim.visibility = View.GONE
            binding.cardSettingsPopover.animate().alpha(0f).scaleX(0.9f).scaleY(0.9f).setDuration(150L)
                .withEndAction {
                    if (!isPopoverOpen) binding.cardSettingsPopover.visibility = View.GONE
                }.start()
        }
    }

    fun refreshModesTiles() {
        val paired = activePairedHost()
        if (isViewingKidContext) {
            refreshKidControlTiles(paired)
            return
        }
        binding.tvModesTitle.text = "Modes"
        binding.btnModesSettingsGear.visibility = View.VISIBLE
        val d = activity.resources.displayMetrics.density
        val normPad = (9f * d).toInt()
        val iconTint = ContextCompat.getColorStateList(activity, if (isSoftClay) R.color.clay_ink else R.color.pearl_icon_tint)

        binding.ivTileStrictIcon.setImageResource(R.drawable.ic_pearl_lock)
        binding.ivTileStrictIcon.imageTintList = iconTint
        binding.toggleTileStrict.visibility = View.VISIBLE

        binding.ivTileGuardianIcon.setImageResource(R.drawable.ic_pearl_shield)
        binding.ivTileGuardianIcon.imageTintList = iconTint

        binding.ivTileDowntimeIcon.setImageResource(R.drawable.ic_pearl_moon)
        binding.ivTileDowntimeIcon.imageTintList = iconTint
        binding.toggleTileDowntime.visibility = View.VISIBLE

        binding.tvTileStrictTitle.text = "Strict mode"
        binding.btnTileStrictInfo.visibility = View.VISIBLE
        binding.btnTileStrictInfo.setOnClickListener { showStrictModeInfoDialog() }
        binding.tvTileGuardianTitle.text = "Guardian"
        binding.btnTileGuardianInfo.visibility = View.VISIBLE
        binding.btnTileGuardianInfo.setOnClickListener { showGuardianInfoDialog() }
        binding.tvTileSkinsTitle.text = "Skins"
        binding.btnTileSkinsInfo.visibility = View.VISIBLE
        binding.btnTileSkinsInfo.setOnClickListener { showSkinsInfoDialog() }
        binding.tvTileDowntimeTitle.text = "Downtime"
        binding.btnTileDowntimeInfo.visibility = View.VISIBLE
        binding.btnTileDowntimeInfo.setOnClickListener { showDowntimeInfoDialog() }

        val guardianActive = dm.guardianModeLinkCodes.isNotEmpty() || dm.guardianLinkCode.isNotEmpty() || dm.isGuardianLockEnabled
        binding.tileStrictMode.setOnClickListener { openSheet(SheetType.STRICT) }
        binding.tileGuardian.setOnClickListener {
            openSheet(SheetType.GUARDIAN)
        }
        binding.tileSkins.setOnClickListener { setSkinsOpen(true) }
        binding.tileDowntime.setOnClickListener { openSheet(SheetType.DOWNTIME) }

        val strictOn = dm.isStrictModeEnabled
        val guardianOwned = dm.isParentalSubscribed
        val skin = PearlSkinsCatalog.byTheme(dm.kittyTheme)
        val downtimes = dm.downtimes
        val hasDowntime = downtimes.isNotEmpty()

        val strictSubText = when {
            strictOn && dm.isGuardianLockEnabled -> "PIN priority"
            strictOn -> "On"
            else -> "Off"
        }
        val guardianSubText = when {
            !guardianOwned -> "PIN & family alerts"
            paired != null -> "${paired.childDeviceName.ifEmpty { "Child" }} linked"
            dm.guardianModeLinkCodes.isNotEmpty() -> "Invite ready"
            dm.guardianLinkCode.isNotEmpty() -> "Guarded phone"
            dm.isGuardianLockEnabled -> "PIN active"
            else -> "Unlocked · tap to link"
        }
        val downtimeSubText = when (downtimes.size) {
            0 -> "Off · tap to set"
            1 -> "${format24h(downtimes[0].startMinute)} - ${format24h(downtimes[0].endMinute)}"
            else -> "${downtimes.size} windows active"
        }

        if (isSoftClay) {
            val mintInk = ContextCompat.getColor(activity, R.color.clay_mint_ink)
            val cyanInk = ContextCompat.getColor(activity, R.color.clay_cyan_ink)
            val peachInk = ContextCompat.getColor(activity, R.color.clay_peach_ink)
            val butterInk = ContextCompat.getColor(activity, R.color.clay_butter_ink)

            // 1. Strict mode (Mint clay cushion)
            binding.tileStrictMode.setBackgroundResource(R.drawable.bg_clay_tile_mint)
            PearlSoftClayStyler.applySoftShadow(binding.tileStrictMode, 6f)
            PearlSoftClayStyler.styleModesIconBubble(activity, binding.ivTileStrictIcon)
            binding.toggleTileStrict.onClaySurface = true
            binding.toggleTileStrict.setChecked(strictOn, animate = false)
            binding.tvTileStrictTitle.setTextColor(mintInk)
            binding.btnTileStrictInfo.imageTintList = android.content.res.ColorStateList.valueOf(mintInk)
            binding.btnTileStrictInfo.alpha = 0.7f
            binding.tvTileStrictSub.setTextColor(mintInk)
            binding.tvTileStrictSub.alpha = 0.74f
            binding.tvTileStrictSub.text = strictSubText

            // 2. Guardian (Clawse Cyan clay cushion)
            binding.tileGuardian.setBackgroundResource(R.drawable.bg_clay_tile_cyan)
            PearlSoftClayStyler.applySoftShadow(binding.tileGuardian, 6f)
            PearlSoftClayStyler.styleModesIconBubble(activity, binding.ivTileGuardianIcon)
            binding.toggleTileGuardian.onClaySurface = true
            if (guardianOwned) {
                binding.ivTileGuardianLock.visibility = View.GONE
                binding.toggleTileGuardian.visibility = View.VISIBLE
                binding.toggleTileGuardian.setChecked(guardianActive, animate = false)
            } else {
                binding.ivTileGuardianLock.visibility = View.VISIBLE
                binding.ivTileGuardianLock.setBackgroundResource(R.drawable.bg_clay_icon_bubble)
                binding.toggleTileGuardian.visibility = View.GONE
            }
            binding.tvTileGuardianTitle.setTextColor(cyanInk)
            binding.btnTileGuardianInfo.imageTintList = android.content.res.ColorStateList.valueOf(cyanInk)
            binding.btnTileGuardianInfo.alpha = 0.7f
            binding.tvTileGuardianSub.setTextColor(cyanInk)
            binding.tvTileGuardianSub.alpha = 0.76f
            binding.tvTileGuardianSub.text = guardianSubText

            // 3. Skins (Peach clay cushion + active cat loaf sprite inside icon bubble)
            binding.tileSkins.setBackgroundResource(R.drawable.bg_clay_tile_peach)
            PearlSoftClayStyler.applySoftShadow(binding.tileSkins, 6f)
            PearlSoftClayStyler.styleModesIconBubble(activity, binding.ivTileSkinsIcon)
            val catPad = (6f * d).toInt()
            binding.ivTileSkinsIcon.setPadding(catPad, catPad, catPad, catPad)
            binding.ivTileSkinsIcon.imageTintList = null
            val skinLoaf = ContextCompat.getDrawable(activity, skin.loafRes)?.mutate()
            (skinLoaf as? BitmapDrawable)?.isFilterBitmap = false
            binding.ivTileSkinsIcon.setImageDrawable(skinLoaf)
            binding.tvTileSkinsTitle.setTextColor(peachInk)
            binding.btnTileSkinsInfo.imageTintList = android.content.res.ColorStateList.valueOf(peachInk)
            binding.btnTileSkinsInfo.alpha = 0.7f
            binding.tvTileSkinsSub.setTextColor(peachInk)
            binding.tvTileSkinsSub.alpha = 0.74f
            binding.tvTileSkinsSub.text = skin.displayName

            // 4. Downtime (Butter clay cushion)
            binding.tileDowntime.setBackgroundResource(R.drawable.bg_clay_tile_butter)
            PearlSoftClayStyler.applySoftShadow(binding.tileDowntime, 6f)
            PearlSoftClayStyler.styleModesIconBubble(activity, binding.ivTileDowntimeIcon)
            binding.toggleTileDowntime.onClaySurface = true
            binding.toggleTileDowntime.setChecked(hasDowntime, animate = false)
            binding.tvTileDowntimeTitle.setTextColor(butterInk)
            binding.btnTileDowntimeInfo.imageTintList = android.content.res.ColorStateList.valueOf(butterInk)
            binding.btnTileDowntimeInfo.alpha = 0.7f
            binding.tvTileDowntimeSub.setTextColor(butterInk)
            binding.tvTileDowntimeSub.alpha = 0.74f
            binding.tvTileDowntimeSub.text = downtimeSubText
            return
        }

        val ink = ContextCompat.getColor(activity, R.color.pearl_ink)
        val faint = ContextCompat.getColor(activity, R.color.pearl_ink_faint)
        val limeInk = ContextCompat.getColor(activity, R.color.pearl_lime_ink)
        val tealInk = ContextCompat.getColor(activity, R.color.pearl_teal_ink)

        // 1. Strict mode
        binding.tileStrictMode.setBackgroundResource(if (strictOn) R.drawable.bg_pearl_tile_lime else R.drawable.bg_pearl_tile)
        binding.toggleTileStrict.onLimeSurface = strictOn
        binding.toggleTileStrict.setChecked(strictOn, animate = false)
        binding.tvTileStrictTitle.setTextColor(if (strictOn) limeInk else ink)
        binding.btnTileStrictInfo.imageTintList = android.content.res.ColorStateList.valueOf(if (strictOn) limeInk else faint)
        binding.btnTileStrictInfo.alpha = 0.78f
        binding.tvTileStrictSub.setTextColor(if (strictOn) limeInk else faint)
        binding.tvTileStrictSub.alpha = if (strictOn) 0.72f else 1f
        binding.tvTileStrictSub.text = strictSubText

        // 2. Guardian (teal border when bought OR linked/PIN active; lock badge before buying)
        if (guardianOwned) {
            binding.tileGuardian.setBackgroundResource(R.drawable.bg_pearl_tile_teal)
            binding.ivTileGuardianLock.visibility = View.GONE
            binding.toggleTileGuardian.visibility = View.VISIBLE
            binding.toggleTileGuardian.setChecked(guardianActive, animate = false)
            binding.tvTileGuardianTitle.setTextColor(tealInk)
            binding.btnTileGuardianInfo.imageTintList = android.content.res.ColorStateList.valueOf(tealInk)
            binding.btnTileGuardianInfo.alpha = 0.78f
            binding.tvTileGuardianSub.setTextColor(tealInk)
            binding.tvTileGuardianSub.alpha = 0.78f
            binding.tvTileGuardianSub.text = guardianSubText
        } else {
            binding.tileGuardian.setBackgroundResource(R.drawable.bg_pearl_tile)
            binding.ivTileGuardianLock.visibility = View.VISIBLE
            binding.toggleTileGuardian.visibility = View.GONE
            binding.tvTileGuardianTitle.setTextColor(ink)
            binding.btnTileGuardianInfo.imageTintList = android.content.res.ColorStateList.valueOf(faint)
            binding.btnTileGuardianInfo.alpha = 0.78f
            binding.tvTileGuardianSub.setTextColor(faint)
            binding.tvTileGuardianSub.alpha = 1f
            binding.tvTileGuardianSub.text = guardianSubText
        }

        // 3. Skins
        binding.ivTileSkinsIcon.setPadding(normPad, normPad, normPad, normPad)
        binding.ivTileSkinsIcon.setImageResource(R.drawable.ic_pearl_paw)
        binding.ivTileSkinsIcon.imageTintList = iconTint
        binding.btnTileSkinsInfo.imageTintList = android.content.res.ColorStateList.valueOf(faint)
        binding.btnTileSkinsInfo.alpha = 0.78f
        binding.tvTileSkinsSub.text = skin.displayName

        // 4. Downtime
        binding.tileDowntime.setBackgroundResource(if (hasDowntime) R.drawable.bg_pearl_tile_lime else R.drawable.bg_pearl_tile)
        binding.toggleTileDowntime.onLimeSurface = hasDowntime
        binding.toggleTileDowntime.setChecked(hasDowntime, animate = false)
        binding.tvTileDowntimeTitle.setTextColor(if (hasDowntime) limeInk else ink)
        binding.btnTileDowntimeInfo.imageTintList = android.content.res.ColorStateList.valueOf(if (hasDowntime) limeInk else faint)
        binding.btnTileDowntimeInfo.alpha = 0.78f
        binding.tvTileDowntimeSub.setTextColor(if (hasDowntime) limeInk else faint)
        binding.tvTileDowntimeSub.alpha = if (hasDowntime) 0.72f else 1f
        binding.tvTileDowntimeSub.text = downtimeSubText
    }

    private fun refreshKidControlTiles(paired: GuardianLinkManager.LinkStatus?) {
        val childCap = if ((paired?.dailyLimit ?: 0) > 0) paired!!.dailyLimit else 25
        val childName = paired?.childDeviceName?.ifEmpty { "Child" } ?: "Child"
        val shortName = childName.split(" ").firstOrNull()?.ifEmpty { "Child" } ?: "Child"
        val childRules = pendingChildRulesOverride ?: dm.parseAppRules(paired?.appLimits ?: "")
        val watchedCount = ScrollDataManager.MONITORED_APPS.count { childRules[it]?.isEnabled != false }
        val childDowntimes = dm.parseDowntimes(paired?.downtimes ?: "[]")
        val downtimeSubText = when (childDowntimes.size) {
            0 -> "Off · tap to set"
            1 -> "${format24h(childDowntimes[0].startMinute)} - ${format24h(childDowntimes[0].endMinute)}"
            else -> "${childDowntimes.size} windows active"
        }

        setPopoverOpen(false)
        binding.tvModesTitle.text = "$shortName controls"
        binding.btnModesSettingsGear.visibility = View.GONE

        val d = activity.resources.displayMetrics.density
        val iconPad = (9f * d).toInt()
        val iconTint = ContextCompat.getColorStateList(activity, if (isSoftClay) R.color.clay_ink else R.color.pearl_icon_tint)

        // 1. Daily limit
        binding.ivTileStrictIcon.setImageResource(R.drawable.ic_pearl_shield)
        binding.ivTileStrictIcon.imageTintList = iconTint
        binding.toggleTileStrict.visibility = View.GONE
        binding.btnTileStrictInfo.visibility = View.GONE
        binding.btnTileGuardianInfo.visibility = View.GONE
        binding.btnTileSkinsInfo.visibility = View.GONE
        binding.btnTileDowntimeInfo.visibility = View.GONE
        binding.tvTileStrictTitle.text = "Daily limit"
        binding.tvTileStrictSub.text = "$childCap reels / day"
        binding.tileStrictMode.setOnClickListener {
            if (!requireGuardianPro()) return@setOnClickListener
            if (paired == null) {
                Toast.makeText(activity, "Pair a child phone first to set their limit.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            host.showChangeLimitDialog { newLimit ->
                GuardianLinkManager.pushChildAppLimits(
                    paired.code, dailyLimit = newLimit,
                    onSuccess = { Toast.makeText(activity, "Limit set to $newLimit reels.", Toast.LENGTH_SHORT).show() },
                    onError = { msg -> Toast.makeText(activity, msg, Toast.LENGTH_LONG).show() }
                )
            }
        }

        // 2. Apps watched
        binding.ivTileGuardianIcon.setImageResource(R.drawable.ic_pearl_layers)
        binding.ivTileGuardianIcon.imageTintList = iconTint
        binding.ivTileGuardianLock.visibility = View.GONE
        binding.toggleTileGuardian.visibility = View.GONE
        binding.tvTileGuardianTitle.text = "Apps watched"
        binding.tvTileGuardianSub.text = "$watchedCount of ${ScrollDataManager.MONITORED_APPS.size} apps"
        binding.tileGuardian.setOnClickListener {
            if (!requireGuardianPro()) return@setOnClickListener
            appsWatchedForChild = true
            openSubPage(SubPage.APPS_WATCHED)
        }

        // 3. Downtime
        binding.ivTileSkinsIcon.setPadding(iconPad, iconPad, iconPad, iconPad)
        binding.ivTileSkinsIcon.setImageResource(R.drawable.ic_pearl_moon)
        binding.ivTileSkinsIcon.imageTintList = iconTint
        binding.tvTileSkinsTitle.text = "Downtime"
        binding.tvTileSkinsSub.text = downtimeSubText
        binding.tileSkins.setOnClickListener {
            if (!requireGuardianPro()) return@setOnClickListener
            if (paired == null) {
                Toast.makeText(activity, "Pair a child phone first to manage downtime.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            host.showChildDowntimeDialog(paired)
        }

        // 4. Child phone (PIN / Reset / Remove)
        binding.ivTileDowntimeIcon.setImageResource(R.drawable.ic_pearl_lock)
        binding.ivTileDowntimeIcon.imageTintList = iconTint
        binding.toggleTileDowntime.visibility = View.GONE
        binding.tvTileDowntimeTitle.text = "Child phone"
        binding.tvTileDowntimeSub.text = if (dm.isGuardianLockEnabled) "PIN active · Reset · Remove" else "Set PIN · Reset · Remove"
        binding.tileDowntime.setOnClickListener { openSheet(SheetType.GUARDIAN) }

        if (isSoftClay) {
            val mintInk = ContextCompat.getColor(activity, R.color.clay_mint_ink)
            val cyanInk = ContextCompat.getColor(activity, R.color.clay_cyan_ink)
            val peachInk = ContextCompat.getColor(activity, R.color.clay_peach_ink)
            val butterInk = ContextCompat.getColor(activity, R.color.clay_butter_ink)

            binding.tileStrictMode.setBackgroundResource(R.drawable.bg_clay_tile_mint)
            PearlSoftClayStyler.applySoftShadow(binding.tileStrictMode, 6f)
            PearlSoftClayStyler.styleModesIconBubble(activity, binding.ivTileStrictIcon)
            binding.tvTileStrictTitle.setTextColor(mintInk)
            binding.btnTileStrictInfo.imageTintList = android.content.res.ColorStateList.valueOf(mintInk)
            binding.btnTileStrictInfo.alpha = 0.7f
            binding.tvTileStrictSub.setTextColor(mintInk)
            binding.tvTileStrictSub.alpha = 0.74f

            binding.tileGuardian.setBackgroundResource(R.drawable.bg_clay_tile_cyan)
            PearlSoftClayStyler.applySoftShadow(binding.tileGuardian, 6f)
            PearlSoftClayStyler.styleModesIconBubble(activity, binding.ivTileGuardianIcon)
            binding.tvTileGuardianTitle.setTextColor(cyanInk)
            binding.tvTileGuardianSub.setTextColor(cyanInk)
            binding.tvTileGuardianSub.alpha = 0.76f

            binding.tileSkins.setBackgroundResource(R.drawable.bg_clay_tile_peach)
            PearlSoftClayStyler.applySoftShadow(binding.tileSkins, 6f)
            PearlSoftClayStyler.styleModesIconBubble(activity, binding.ivTileSkinsIcon)
            binding.tvTileSkinsTitle.setTextColor(peachInk)
            binding.tvTileSkinsSub.setTextColor(peachInk)
            binding.tvTileSkinsSub.alpha = 0.74f

            binding.tileDowntime.setBackgroundResource(R.drawable.bg_clay_tile_butter)
            PearlSoftClayStyler.applySoftShadow(binding.tileDowntime, 6f)
            PearlSoftClayStyler.styleModesIconBubble(activity, binding.ivTileDowntimeIcon)
            binding.tvTileDowntimeTitle.setTextColor(butterInk)
            binding.tvTileDowntimeSub.setTextColor(butterInk)
            binding.tvTileDowntimeSub.alpha = 0.74f
        } else {
            val ink = ContextCompat.getColor(activity, R.color.pearl_ink)
            val faint = ContextCompat.getColor(activity, R.color.pearl_ink_faint)
            val tealInk = ContextCompat.getColor(activity, R.color.pearl_teal_ink)

            binding.tileStrictMode.setBackgroundResource(R.drawable.bg_pearl_tile_teal)
            binding.tvTileStrictTitle.setTextColor(tealInk)
            binding.tvTileStrictSub.setTextColor(tealInk)
            binding.tvTileStrictSub.alpha = 0.78f

            binding.tileGuardian.setBackgroundResource(R.drawable.bg_pearl_tile)
            binding.tvTileGuardianTitle.setTextColor(ink)
            binding.tvTileGuardianSub.setTextColor(faint)
            binding.tvTileGuardianSub.alpha = 1f

            binding.tileSkins.setBackgroundResource(R.drawable.bg_pearl_tile)
            binding.tvTileSkinsTitle.setTextColor(ink)
            binding.tvTileSkinsSub.setTextColor(faint)
            binding.tvTileSkinsSub.alpha = 1f

            binding.tileDowntime.setBackgroundResource(R.drawable.bg_pearl_tile)
            binding.tvTileDowntimeTitle.setTextColor(ink)
            binding.tvTileDowntimeSub.setTextColor(faint)
            binding.tvTileDowntimeSub.alpha = 1f
        }
    }

    // -------------------------------------------------------------------------
    // LAYER 3: SKINS + ALL SKINS DRAWER
    // -------------------------------------------------------------------------

    private fun setupSkinsLayer() {
        binding.skinCurtainPreview.previewMode = true
        binding.skinCurtainPreview.catHorizontalBias = 0.50f
        binding.skinCurtainPreview.cornerRadius = activity.resources.displayMetrics.density * 20f
        binding.skinCurtainPreview.setOnClickListener {
            skinBounceRunnable?.let { binding.skinCurtainPreview.removeCallbacks(it) }
            binding.skinCurtainPreview.setDropPercentage(0.49f, animate = true)
            val r = Runnable { binding.skinCurtainPreview.setDropPercentage(0.42f, animate = true) }
            skinBounceRunnable = r
            binding.skinCurtainPreview.postDelayed(r, 280L)
        }

        binding.skinCameraWheel.itemCount = PearlSkinsCatalog.ALL_SKINS.size
        binding.skinCameraWheel.onIndexChangedListener = { idx ->
            if (idx != selectedSkinIndex) {
                val dir = if (idx > selectedSkinIndex) 1 else -1
                transitionToSkin(idx, dir, updateWheel = false)
            }
        }

        binding.btnSkinsBack.setOnClickListener { setSkinsOpen(false) }
        binding.btnSkinsDrawerPlus.setOnClickListener { setSkinsDrawerOpen(!isSkinsDrawerOpen) }
        binding.skinsDrawerScrim.setOnClickListener { setSkinsDrawerOpen(false) }

        binding.btnSkinEquip.setOnClickListener {
            val skin = PearlSkinsCatalog.ALL_SKINS[selectedSkinIndex]
            val unlocked = dm.isThemeUnlocked(skin.themeKey)
            val equipped = skin.themeKey.equals(dm.kittyTheme, ignoreCase = true)
            when {
                equipped -> Toast.makeText(activity, "${skin.displayName} is already on duty.", Toast.LENGTH_SHORT).show()
                unlocked -> {
                    dm.kittyTheme = skin.themeKey
                    Toast.makeText(activity, "${skin.displayName} equipped!", Toast.LENGTH_SHORT).show()
                    refreshSkinsView(updateWheel = false)
                    refreshModesTiles()
                }
                else -> host.showPaywallDialog(BillingManager.PRODUCT_COSMETIC_PACK)
            }
        }

        binding.btnUnlockAllSkinsChip.setOnClickListener {
            setSkinsDrawerOpen(false)
            host.showPaywallDialog(BillingManager.PRODUCT_COSMETIC_PACK)
        }
    }

    private fun setSkinsOpen(open: Boolean) {
        isSkinsOpen = open
        val h = binding.pearlRoot.height.toFloat().takeIf { it > 0 } ?: 2200f
        if (open) {
            selectedSkinIndex = PearlSkinsCatalog.indexOf(dm.kittyTheme)
            binding.skinPreviewTouchArea.animate().cancel()
            binding.skinPreviewTouchArea.translationX = 0f
            binding.skinPreviewTouchArea.alpha = 1f
            binding.skinCurtainPreview.animate().cancel()
            binding.skinCurtainPreview.translationX = 0f
            binding.skinCurtainPreview.scaleX = 1f
            binding.skinCurtainPreview.scaleY = 1f
            binding.skinCurtainPreview.alpha = 1f
            binding.tvSkinNameMonospace.animate().cancel()
            binding.tvSkinNameMonospace.translationX = 0f
            binding.tvSkinNameMonospace.alpha = 1f
            binding.tvSkinTagline.animate().cancel()
            binding.tvSkinTagline.translationX = 0f
            binding.tvSkinTagline.alpha = 1f
            refreshSkinsView(updateWheel = true)
            binding.layerSkins.visibility = View.VISIBLE
            binding.layerSkins.translationY = h
            binding.layerSkins.animate().translationY(0f).setDuration(420L).setInterpolator(ease).start()
        } else {
            setSkinsDrawerOpen(false)
            binding.layerSkins.animate().translationY(h).setDuration(360L).setInterpolator(ease)
                .withEndAction {
                    if (!isSkinsOpen) binding.layerSkins.visibility = View.GONE
                }.start()
        }
    }

    private fun setSkinsDrawerOpen(open: Boolean) {
        isSkinsDrawerOpen = open
        if (open) {
            rebuildAllSkinsGrid()
            binding.btnUnlockAllSkinsChip.visibility = if (dm.isCosmeticPackUnlocked) View.GONE else View.VISIBLE
            binding.skinsDrawerScrim.visibility = View.VISIBLE
            binding.sheetAllSkins.visibility = View.VISIBLE
            binding.sheetAllSkins.translationY = 900f
            binding.sheetAllSkins.animate().translationY(0f).setDuration(340L).setInterpolator(ease).start()
        } else {
            binding.skinsDrawerScrim.visibility = View.GONE
            binding.sheetAllSkins.animate().translationY(900f).setDuration(260L).setInterpolator(ease)
                .withEndAction {
                    if (!isSkinsDrawerOpen) binding.sheetAllSkins.visibility = View.GONE
                }.start()
        }
    }

    private fun transitionToSkin(newIndex: Int, direction: Int, updateWheel: Boolean) {
        val clamped = newIndex.coerceIn(0, PearlSkinsCatalog.ALL_SKINS.size - 1)
        if (clamped == selectedSkinIndex) return

        skinBounceRunnable?.let { binding.skinCurtainPreview.removeCallbacks(it) }
        val fromColor = if (isSoftClay) currentClayColor else currentGlowColor
        val targetSkin = PearlSkinsCatalog.ALL_SKINS[clamped]
        val toColor = if (isSoftClay) targetSkin.clayStageColor else targetSkin.glowColor
        selectedSkinIndex = clamped

        // Smoothly cross-fade card aura or pastel clay stage
        glowAnimator?.cancel()
        glowAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 380L
            interpolator = soothingEase
            addUpdateListener { anim ->
                val blended = ColorUtils.blendARGB(fromColor, toColor, anim.animatedValue as Float)
                if (isSoftClay) {
                    currentClayColor = blended
                    binding.skinGlowCard.background = PearlSkinsCatalog.createClayStageDrawable(activity, blended)
                } else {
                    currentGlowColor = blended
                    binding.skinGlowCard.background = PearlSkinsCatalog.createGlowCardDrawable(activity, blended)
                }
            }
            start()
        }

        // Reset drag container and update metadata immediately for responsive controls
        binding.skinPreviewTouchArea.animate().cancel()
        binding.skinPreviewTouchArea.translationX = 0f
        binding.skinPreviewTouchArea.alpha = 1f
        refreshSkinsMetaOnly(updateWheel = updateWheel)

        // Soothing directional glide-fade on preview + typography
        val d = activity.resources.displayMetrics.density
        val outShift = -direction * 22f * d
        val inShift = direction * 28f * d
        val dirSign = if (direction >= 0) 1f else -1f

        binding.skinCurtainPreview.animate().cancel()
        binding.tvSkinNameMonospace.animate().cancel()
        binding.tvSkinTagline.animate().cancel()

        binding.skinCurtainPreview.animate()
            .translationX(outShift)
            .alpha(0f)
            .scaleX(0.95f)
            .scaleY(0.95f)
            .setDuration(110L)
            .withEndAction {
                if (selectedSkinIndex != clamped) return@withEndAction
                binding.skinCurtainPreview.applyTheme(targetSkin.themeKey)
                binding.skinCurtainPreview.setDropPercentage(0.42f, animate = false)
                binding.skinCurtainPreview.translationX = inShift
                binding.skinCurtainPreview.scaleX = 0.94f
                binding.skinCurtainPreview.scaleY = 0.94f
                binding.skinCurtainPreview.animate()
                    .translationX(0f)
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(340L)
                    .setInterpolator(soothingEase)
                    .start()
            }.start()

        binding.tvSkinNameMonospace.animate()
            .translationX(outShift * 0.7f)
            .alpha(0f)
            .setDuration(100L)
            .withEndAction {
                if (selectedSkinIndex != clamped) return@withEndAction
                binding.tvSkinNameMonospace.text = if (isSoftClay) targetSkin.displayName else targetSkin.displayName.uppercase()
                binding.tvSkinNameMonospace.translationX = dirSign * 18f * d
                binding.tvSkinNameMonospace.animate()
                    .translationX(0f)
                    .alpha(1f)
                    .setStartDelay(25L)
                    .setDuration(320L)
                    .setInterpolator(soothingEase)
                    .start()
            }.start()

        binding.tvSkinTagline.animate()
            .translationX(outShift * 0.6f)
            .alpha(0f)
            .setDuration(100L)
            .withEndAction {
                if (selectedSkinIndex != clamped) return@withEndAction
                binding.tvSkinTagline.text = targetSkin.tagline
                binding.tvSkinTagline.translationX = dirSign * 16f * d
                binding.tvSkinTagline.animate()
                    .translationX(0f)
                    .alpha(1f)
                    .setStartDelay(45L)
                    .setDuration(320L)
                    .setInterpolator(soothingEase)
                    .start()
            }.start()
    }

    private fun refreshSkinsMetaOnly(updateWheel: Boolean) {
        val skin = PearlSkinsCatalog.ALL_SKINS[selectedSkinIndex]
        val equipped = skin.themeKey.equals(dm.kittyTheme, ignoreCase = true)
        val unlocked = dm.isThemeUnlocked(skin.themeKey)
        val onLoan = dm.loanedTheme?.equals(skin.themeKey, ignoreCase = true) == true

        binding.tvSkinCounter.text = "${selectedSkinIndex + 1} / ${PearlSkinsCatalog.ALL_SKINS.size}"

        when {
            equipped -> {
                binding.tvSkinBadge.text = "Equipped"
                if (isSoftClay) {
                    binding.tvSkinBadge.setBackgroundResource(R.drawable.bg_clay_pill_mint)
                    binding.tvSkinBadge.setTextColor(ContextCompat.getColor(activity, R.color.clay_mint_ink))
                } else {
                    binding.tvSkinBadge.setBackgroundResource(R.drawable.bg_pearl_pill_ok)
                    binding.tvSkinBadge.setTextColor(ContextCompat.getColor(activity, R.color.pearl_ok_ink))
                }
            }
            onLoan -> {
                binding.tvSkinBadge.text = "Streak loan"
                if (isSoftClay) {
                    binding.tvSkinBadge.setBackgroundResource(R.drawable.bg_clay_pill_mint)
                    binding.tvSkinBadge.setTextColor(ContextCompat.getColor(activity, R.color.clay_mint_ink))
                } else {
                    binding.tvSkinBadge.setBackgroundResource(R.drawable.bg_pearl_pill_ok)
                    binding.tvSkinBadge.setTextColor(ContextCompat.getColor(activity, R.color.pearl_ok_ink))
                }
            }
            unlocked -> {
                binding.tvSkinBadge.text = "Free"
                if (isSoftClay) {
                    binding.tvSkinBadge.setBackgroundResource(R.drawable.bg_clay_pill_mint)
                    binding.tvSkinBadge.setTextColor(ContextCompat.getColor(activity, R.color.clay_mint_ink))
                } else {
                    binding.tvSkinBadge.setBackgroundResource(R.drawable.bg_pearl_pill_ok)
                    binding.tvSkinBadge.setTextColor(ContextCompat.getColor(activity, R.color.pearl_ok_ink))
                }
            }
            else -> {
                binding.tvSkinBadge.text = "Locked"
                if (isSoftClay) {
                    binding.tvSkinBadge.setBackgroundResource(R.drawable.bg_clay_pill_warn)
                    binding.tvSkinBadge.setTextColor(ContextCompat.getColor(activity, R.color.clay_butter_ink))
                } else {
                    binding.tvSkinBadge.setBackgroundResource(R.drawable.bg_pearl_pill_warn)
                    binding.tvSkinBadge.setTextColor(ContextCompat.getColor(activity, R.color.pearl_warn_ink))
                }
            }
        }

        binding.btnSkinEquip.text = when {
            equipped -> "Equipped"
            unlocked -> "Equip ${skin.displayName}"
            else -> "Unlock ${skin.displayName}"
        }

        if (updateWheel) {
            binding.skinCameraWheel.setSelectedIndex(selectedSkinIndex, animate = true)
        }
        if (isSkinsDrawerOpen) rebuildAllSkinsGrid()
    }

    fun refreshSkinsView(updateWheel: Boolean = true) {
        val skin = PearlSkinsCatalog.ALL_SKINS[selectedSkinIndex]
        glowAnimator?.cancel()
        if (isSoftClay) {
            currentClayColor = skin.clayStageColor
            binding.skinGlowCard.background = PearlSkinsCatalog.createClayStageDrawable(activity, skin.clayStageColor)
            PearlSoftClayStyler.applySoftShadow(binding.skinGlowCard, 6f)
        } else {
            currentGlowColor = skin.glowColor
            binding.skinGlowCard.background = PearlSkinsCatalog.createGlowCardDrawable(activity, skin.glowColor)
        }
        binding.skinCurtainPreview.applyTheme(skin.themeKey)
        binding.skinCurtainPreview.setDropPercentage(0.42f, animate = false)
        binding.tvSkinNameMonospace.text = if (isSoftClay) skin.displayName else skin.displayName.uppercase()
        binding.tvSkinTagline.text = skin.tagline
        refreshSkinsMetaOnly(updateWheel = updateWheel)
    }

    private fun rebuildAllSkinsGrid() {
        val d = activity.resources.displayMetrics.density
        val grid = binding.gridAllSkins
        grid.removeAllViews()
        val equippedTheme = dm.kittyTheme
        val ink = ContextCompat.getColor(activity, if (isSoftClay) R.color.clay_ink else R.color.pearl_ink)
        val faint = ContextCompat.getColor(activity, if (isSoftClay) R.color.clay_ink_soft else R.color.pearl_ink_faint)

        PearlSkinsCatalog.ALL_SKINS.forEachIndexed { idx, skin ->
            val isSelected = idx == selectedSkinIndex
            val isEquipped = skin.themeKey.equals(equippedTheme, ignoreCase = true)
            val isUnlocked = dm.isThemeUnlocked(skin.themeKey)

            val tile = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                if (isSoftClay) {
                    background = PearlSkinsCatalog.createClaySkinTileDrawable(activity, skin.clayTileColor, isSelected)
                    PearlSoftClayStyler.applySoftShadow(this, 2f)
                } else {
                    setBackgroundResource(if (isSelected) R.drawable.bg_pearl_skin_tile_sel else R.drawable.bg_pearl_skin_tile)
                }
                val pad = (10f * d).toInt()
                setPadding(pad, pad, pad, pad)
                alpha = if (isUnlocked) 1f else 0.72f
                val lp = GridLayout.LayoutParams().apply {
                    width = 0
                    height = GridLayout.LayoutParams.WRAP_CONTENT
                    columnSpec = GridLayout.spec(idx % 3, 1f)
                    rowSpec = GridLayout.spec(idx / 3)
                    setMargins((4f * d).toInt(), (4f * d).toInt(), (4f * d).toInt(), (4f * d).toInt())
                }
                layoutParams = lp
                setOnClickListener {
                    val dir = if (idx >= selectedSkinIndex) 1 else -1
                    if (idx != selectedSkinIndex) {
                        transitionToSkin(idx, dir, updateWheel = true)
                    }
                    setSkinsDrawerOpen(false)
                }
            }

            // Sprite + badge overlay
            val frame = android.widget.FrameLayout(activity).apply {
                layoutParams = LinearLayout.LayoutParams((44f * d).toInt(), (44f * d).toInt())
            }
            val iv = ImageView(activity).apply {
                layoutParams = android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                )
                scaleType = ImageView.ScaleType.FIT_CENTER
                val loaf = ContextCompat.getDrawable(activity, skin.loafRes)?.mutate()
                (loaf as? BitmapDrawable)?.isFilterBitmap = false
                setImageDrawable(loaf)
            }
            frame.addView(iv)

            if (isEquipped || !isUnlocked) {
                val badge = ImageView(activity).apply {
                    val bSize = (16f * d).toInt()
                    layoutParams = android.widget.FrameLayout.LayoutParams(bSize, bSize, android.view.Gravity.TOP or android.view.Gravity.END)
                    setBackgroundResource(if (isSoftClay) R.drawable.bg_clay_circle_btn else R.drawable.bg_pearl_icon_circle)
                    val p = (3f * d).toInt()
                    setPadding(p, p, p, p)
                    setImageResource(if (isEquipped) R.drawable.ic_pearl_check else R.drawable.ic_pearl_lock)
                    imageTintList = ContextCompat.getColorStateList(activity, if (isSoftClay) R.color.clay_ink else R.color.pearl_ink)
                }
                frame.addView(badge)
            }

            val nameTv = TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (6f * d).toInt() }
                text = skin.displayName
                textSize = 12f
                setTextColor(ink)
                typeface = ResourcesCompat.getFont(activity, if (isSoftClay) R.font.figtree_semibold else R.font.nunito)
                if (!isSoftClay) setTypeface(typeface, android.graphics.Typeface.BOLD)
                maxLines = 1
            }

            val subTv = TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                )
                text = when {
                    isEquipped -> "On duty"
                    isUnlocked -> "Unlocked"
                    else -> "Locked"
                }
                textSize = 10.5f
                setTextColor(faint)
                typeface = ResourcesCompat.getFont(activity, if (isSoftClay) R.font.figtree_regular else R.font.nunito)
            }

            tile.addView(frame)
            tile.addView(nameTv)
            tile.addView(subTv)
            grid.addView(tile)
        }
    }

    // -------------------------------------------------------------------------
    // LAYER 4: DEDICATED SETTINGS SUB-PAGES
    // -------------------------------------------------------------------------

    private fun setupSubPageChrome() {
        binding.btnSubPageBack.setOnClickListener { navigateBackFromSubPage() }
    }

    private fun openSubPage(page: SubPage, appPkg: String? = null) {
        if (page == SubPage.APP_DETAIL && currentSubPage == SubPage.APPS_WATCHED) {
            parentSubPage = SubPage.APPS_WATCHED
        } else if (page != SubPage.APP_DETAIL) {
            parentSubPage = null
        }
        currentSubPage = page
        currentAppPkg = appPkg

        binding.subPageContent.removeAllViews()
        val layoutRes = when (page) {
            SubPage.REEL_LIMIT -> R.layout.pearl_page_reel_limit
            SubPage.APPS_WATCHED -> R.layout.pearl_page_apps_watched
            SubPage.APP_DETAIL -> R.layout.pearl_page_app_detail
            SubPage.THEME -> R.layout.pearl_page_theme
            SubPage.HISTORY -> R.layout.pearl_page_history
            SubPage.HOW_IT_WORKS -> R.layout.pearl_page_how_it_works
            SubPage.ACCOUNT -> R.layout.pearl_page_account
        }
        val content = inflater.inflate(layoutRes, binding.subPageContent, false)
        binding.subPageContent.addView(content)

        val childShort = activePairedHost()
            ?.childDeviceName?.split(" ")?.firstOrNull()?.ifEmpty { "Child" } ?: "Child"
        binding.tvSubPageTitle.text = when (page) {
            SubPage.REEL_LIMIT -> "Reel limit"
            SubPage.APPS_WATCHED -> if (appsWatchedForChild) "$childShort apps" else "Apps watched"
            SubPage.APP_DETAIL -> ScrollDataManager.APP_NAMES[appPkg] ?: "App settings"
            SubPage.THEME -> "Themes"
            SubPage.HISTORY -> "History"
            SubPage.HOW_IT_WORKS -> "How it works"
            SubPage.ACCOUNT -> "Account"
        }

        when (page) {
            SubPage.REEL_LIMIT -> bindReelLimitPage(content)
            SubPage.APPS_WATCHED -> bindAppsWatchedPage(content)
            SubPage.APP_DETAIL -> bindAppDetailPage(content, appPkg ?: ScrollDataManager.PKG_INSTAGRAM)
            SubPage.THEME -> bindThemePage(content)
            SubPage.HISTORY -> bindHistoryPage(content)
            SubPage.HOW_IT_WORKS -> bindHowItWorksPage(content)
            SubPage.ACCOUNT -> bindAccountPage(content)
        }
        if (isSoftClay) {
            if (page == SubPage.APPS_WATCHED) {
                binding.layerSubPage.setBackgroundColor(0xFFE8EEF4.toInt())
            } else {
                binding.layerSubPage.setBackgroundResource(R.drawable.bg_clay_page)
            }
            PearlSoftClayStyler.styleInflatedSubPage(activity, content)
        }

        if (binding.layerSubPage.visibility != View.VISIBLE) {
            val w = binding.pearlRoot.width.toFloat().takeIf { it > 0 } ?: 1080f
            binding.layerSubPage.visibility = View.VISIBLE
            binding.layerSubPage.translationX = w
            binding.layerSubPage.animate().translationX(0f).setDuration(340L).setInterpolator(ease).start()
        }
    }

    private fun navigateBackFromSubPage() {
        val backTo = parentSubPage
        if (backTo != null) {
            parentSubPage = null
            openSubPage(backTo)
            return
        }
        currentSubPage = null
        currentAppPkg = null
        appsWatchedForChild = false
        pendingChildRulesOverride = null
        val w = binding.pearlRoot.width.toFloat().takeIf { it > 0 } ?: 1080f
        binding.layerSubPage.animate().translationX(w).setDuration(300L).setInterpolator(ease)
            .withEndAction {
                if (currentSubPage == null) {
                    binding.layerSubPage.visibility = View.GONE
                    binding.subPageContent.removeAllViews()
                }
            }.start()
    }

    private fun refreshActiveSubPage() {
        val page = currentSubPage ?: return
        val content = binding.subPageContent.getChildAt(0) ?: return
        when (page) {
            SubPage.APPS_WATCHED -> bindAppsWatchedPage(content)
            SubPage.THEME -> bindThemePage(content)
            SubPage.HISTORY -> bindHistoryPage(content)
            SubPage.ACCOUNT -> bindAccountPage(content)
            else -> Unit
        }
    }

    private fun bindReelLimitPage(root: View) {
        val dial = root.findViewById<PearlCircularLimitView>(R.id.circularLimitDial)
        val tvNumber = root.findViewById<TextView>(R.id.tvReelLimitNumber)
        val tvHint = root.findViewById<TextView>(R.id.tvReelLimitHint)
        val tapNumber = root.findViewById<View>(R.id.btnReelLimitNumberTap)
        val btnMinus = root.findViewById<View>(R.id.btnLimitMinus)
        val btnPlus = root.findViewById<View>(R.id.btnLimitPlus)
        val btnSave = root.findViewById<View>(R.id.btnReelLimitSave)

        editingLimitValue = dm.maxDailyScrolls.coerceIn(PearlCircularLimitMath.MIN_LIMIT, PearlCircularLimitMath.MAX_LIMIT)
        tvNumber.text = editingLimitValue.toString()
        dial.minValue = PearlCircularLimitMath.MIN_LIMIT
        dial.maxValue = PearlCircularLimitMath.MAX_LIMIT
        dial.setLimitValue(editingLimitValue)

        val pending = dm.pendingMaxDailyScrolls
        tvHint.text = if (pending > 0) {
            "Tomorrow's limit: $pending reels · Today: ${dm.maxDailyScrolls}"
        } else {
            "Drag the ring or tap the number"
        }

        fun updateDraft(newValue: Int, syncDial: Boolean) {
            editingLimitValue = newValue.coerceIn(PearlCircularLimitMath.MIN_LIMIT, PearlCircularLimitMath.MAX_LIMIT)
            tvNumber.text = editingLimitValue.toString()
            if (syncDial) dial.setLimitValue(editingLimitValue)
        }

        dial.onValueChangedListener = { value -> updateDraft(value, syncDial = false) }
        tapNumber.setOnClickListener {
            host.showPromptNumberDialog(editingLimitValue) { typed ->
                updateDraft(typed, syncDial = true)
            }
        }
        btnMinus.setOnClickListener { updateDraft(editingLimitValue - 1, syncDial = true) }
        btnMinus.setOnLongClickListener { updateDraft(editingLimitValue - 5, syncDial = true); true }
        btnPlus.setOnClickListener { updateDraft(editingLimitValue + 1, syncDial = true) }
        btnPlus.setOnLongClickListener { updateDraft(editingLimitValue + 5, syncDial = true); true }

        btnSave.setOnClickListener {
            if (host.checkGuardianLocked()) return@setOnClickListener
            navigateBackFromSubPage()
            host.attemptChangeDailyLimit(editingLimitValue)
            refreshHome()
        }
    }

    private fun bindAppsWatchedPage(root: View) {
        val list = root.findViewById<LinearLayout>(R.id.listAppsWatched)
        list.removeAllViews()

        val badges = mapOf(
            ScrollDataManager.PKG_INSTAGRAM to "IG",
            ScrollDataManager.PKG_YOUTUBE to "YT",
            ScrollDataManager.PKG_SNAPCHAT to "SC",
            ScrollDataManager.PKG_FACEBOOK to "FB",
            ScrollDataManager.PKG_TIKTOK to "TT",
            ScrollDataManager.PKG_REDDIT to "RD",
            ScrollDataManager.PKG_X to "X",
            ScrollDataManager.PKG_BROWSERS to "WEB",
            ScrollDataManager.PKG_GAMES to "GAME"
        )
        val subtitles = mapOf(
            ScrollDataManager.PKG_INSTAGRAM to "Reels tab",
            ScrollDataManager.PKG_YOUTUBE to "Shorts shelf",
            ScrollDataManager.PKG_SNAPCHAT to "Spotlight",
            ScrollDataManager.PKG_FACEBOOK to "Reels",
            ScrollDataManager.PKG_TIKTOK to "Video feed",
            ScrollDataManager.PKG_REDDIT to "Video player",
            ScrollDataManager.PKG_X to "Video player",
            ScrollDataManager.PKG_BROWSERS to "Short-video URLs",
            ScrollDataManager.PKG_GAMES to "All installed games"
        )

        val paired = if (appsWatchedForChild) activePairedHost() else null
        val childRules = if (appsWatchedForChild) {
            pendingChildRulesOverride ?: dm.parseAppRules(paired?.appLimits ?: "")
        } else null

        fun isRowMonitored(pkg: String): Boolean =
            if (childRules != null) childRules[pkg]?.isEnabled != false else dm.isPackageMonitored(pkg)

        fun toggleChildApp(pkg: String, appName: String, turnOn: Boolean) {
            if (!requireGuardianPro()) return
            val rules = (childRules ?: dm.parseAppRules("")).toMutableMap()
            val current = rules[pkg] ?: dm.getDefaultAppRule(pkg)
            // Keep child enforcement strictly under the single shared daily reel limit (except Games, which block directly).
            rules[pkg] = if (pkg == ScrollDataManager.PKG_GAMES) {
                current.copy(isEnabled = turnOn, mode = ScrollDataManager.AppRule.MODE_TIME, timeLimitMinutes = 0)
            } else {
                current.copy(isEnabled = turnOn, mode = ScrollDataManager.AppRule.MODE_REELS)
            }
            pendingChildRulesOverride = rules
            bindAppsWatchedPage(root)
            refreshModesTiles()
            if (paired == null) {
                Toast.makeText(activity, "$appName ${if (turnOn) "watched" else "paused"} (preview).", Toast.LENGTH_SHORT).show()
                return
            }
            val merged = ScrollDataManager.mergeGuardianMeta(
                baseRulesJson = dm.serializeAppRules(rules),
                existingRemoteJson = paired.appLimits,
                holidayPass = pendingHolidayOverride ?: paired.isReelsAllowed,
                pinHash = dm.guardianPinHash.ifEmpty { null },
                pinSalt = dm.guardianPinSalt.ifEmpty { null }
            )
            GuardianLinkManager.pushChildAppLimits(
                code = paired.code,
                appLimitsJson = merged,
                onSuccess = {
                    pendingChildRulesOverride = null
                    Toast.makeText(
                        activity,
                        "$appName ${if (turnOn) "watched" else "off"} on ${paired.childDeviceName.ifEmpty { "child phone" }}.",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onError = { msg ->
                    pendingChildRulesOverride = null
                    bindAppsWatchedPage(root)
                    refreshModesTiles()
                    Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()
                }
            )
        }

        fun bindRow(row: View, pkg: String) {
            val appName = ScrollDataManager.APP_NAMES.getValue(pkg)
            val monitored = isRowMonitored(pkg)
            row.findViewById<TextView>(R.id.tvAppBadge).text = badges[pkg] ?: appName.take(2).uppercase()
            row.findViewById<TextView>(R.id.tvAppRowTitle).text = appName

            if (appsWatchedForChild) {
                row.findViewById<TextView>(R.id.tvAppRowSub).text = if (monitored) "Counts toward daily limit" else "Not watched"
                val toggle = row.findViewById<PearlToggleView>(R.id.toggleAppRow)
                toggle.setChecked(monitored, animate = false)
                toggle.onCheckedChangeListener = { checked -> toggleChildApp(pkg, appName, checked) }
                row.setOnClickListener { toggleChildApp(pkg, appName, !monitored) }
                return
            }

            val rule = dm.getAppRule(pkg)
            val modeText = if (rule.mode == ScrollDataManager.AppRule.MODE_TIME) {
                if (rule.timeLimitMinutes <= 0) "Blocked" else "${rule.timeLimitMinutes} min/day"
            } else {
                subtitles[pkg] ?: "Counts toward limit"
            }
            val schedText = if (rule.scheduleEnabled) {
                " · ${format24h(rule.startHour * 60 + rule.startMinute)}-${format24h(rule.endHour * 60 + rule.endMinute)}"
            } else ""
            val pendingText = if (dm.isAppPendingDisable(pkg)) " · Off at midnight" else ""
            row.findViewById<TextView>(R.id.tvAppRowSub).text = "$modeText$schedText$pendingText"

            val toggle = row.findViewById<PearlToggleView>(R.id.toggleAppRow)
            toggle.setChecked(monitored, animate = false)
            toggle.onCheckedChangeListener = { checked ->
                host.toggleAppMonitored(pkg, appName, checked) {
                    bindAppsWatchedPage(root)
                }
            }
            row.setOnClickListener {
                openSubPage(SubPage.APP_DETAIL, pkg)
            }
        }

        if (isSoftClay) {
            val d = activity.resources.displayMetrics.density
            val (watching, paused) = ScrollDataManager.MONITORED_APPS.partition { isRowMonitored(it) }
            val rippleRes = TypedValue().also {
                activity.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true)
            }.resourceId

            val groups = listOf(
                "WATCHING (${watching.size})" to watching,
                "PAUSED (${paused.size})" to paused
            ).filter { it.second.isNotEmpty() }

            groups.forEachIndexed { groupIdx, (headerText, pkgs) ->
                val header = TextView(activity).apply {
                    text = headerText
                    textSize = 11f
                    letterSpacing = 0.06f
                    setTextColor(0xFF8490A1.toInt())
                    typeface = ResourcesCompat.getFont(activity, R.font.figtree_semibold)
                    setPadding((6f * d).toInt(), if (groupIdx == 0) 0 else (14f * d).toInt(), 0, (6f * d).toInt())
                }
                list.addView(header)

                val cardGroup = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundResource(R.drawable.bg_clay_white_group)
                    clipToOutline = true
                    PearlSoftClayStyler.applySoftShadow(this, 3f)
                }

                pkgs.forEachIndexed { rowIdx, pkg ->
                    val row = inflater.inflate(R.layout.pearl_item_app_row, cardGroup, false)
                    (row.layoutParams as? LinearLayout.LayoutParams)?.bottomMargin = 0
                    if (rippleRes != 0) row.setBackgroundResource(rippleRes) else row.background = null
                    bindRow(row, pkg)

                    val watched = groupIdx == 0 && watching.isNotEmpty() && pkg in watching
                    row.findViewById<TextView>(R.id.tvAppBadge).apply {
                        setBackgroundResource(if (watched) R.drawable.bg_clay_app_badge_on else R.drawable.bg_clay_app_badge_off)
                        setTextColor(if (watched) 0xFF1D222B.toInt() else 0xFF8490A1.toInt())
                    }
                    row.findViewById<TextView>(R.id.tvAppRowTitle)
                        .setTextColor(if (watched) 0xFF1D222B.toInt() else 0xFF5A6676.toInt())
                    row.findViewById<TextView>(R.id.tvAppRowSub).setTextColor(0xFF7C8899.toInt())
                    PearlSoftClayStyler.applyTypography(activity, row)
                    cardGroup.addView(row)

                    if (rowIdx < pkgs.size - 1) {
                        val divider = View(activity).apply {
                            setBackgroundColor(0xFFEDF1F6.toInt())
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                (1f * d).toInt().coerceAtLeast(1)
                            ).apply { marginStart = (62f * d).toInt() }
                        }
                        cardGroup.addView(divider)
                    }
                }
                list.addView(cardGroup)
            }
            return
        }

        for (pkg in ScrollDataManager.MONITORED_APPS) {
            val row = inflater.inflate(R.layout.pearl_item_app_row, list, false)
            bindRow(row, pkg)
            list.addView(row)
        }
    }

    private fun bindAppDetailPage(root: View, pkg: String) {
        val rule = dm.getAppRule(pkg)
        val appName = ScrollDataManager.APP_NAMES[pkg] ?: pkg

        val toggleEnabled = root.findViewById<PearlToggleView>(R.id.toggleAppDetailEnabled)
        val tvStatus = root.findViewById<TextView>(R.id.tvAppDetailStatus)
        val btnReels = root.findViewById<TextView>(R.id.btnAppModeReels)
        val btnTime = root.findViewById<TextView>(R.id.btnAppModeTime)
        val tvModeNote = root.findViewById<TextView>(R.id.tvAppModeNote)
        val boxTime = root.findViewById<View>(R.id.boxAppTimeMinutes)
        val etMinutes = root.findViewById<EditText>(R.id.etAppTimeMinutes)
        val toggleSchedule = root.findViewById<PearlToggleView>(R.id.toggleAppSchedule)
        val rowTimes = root.findViewById<View>(R.id.rowAppScheduleTimes)
        val btnStart = root.findViewById<View>(R.id.btnAppStartTime)
        val btnEnd = root.findViewById<View>(R.id.btnAppEndTime)
        val tvStart = root.findViewById<TextView>(R.id.tvAppStartTime)
        val tvEnd = root.findViewById<TextView>(R.id.tvAppEndTime)
        val rowHideTab = root.findViewById<View>(R.id.rowAppHideTab)
        val tvHideTitle = root.findViewById<TextView>(R.id.tvAppHideTabTitle)
        val tvHideDesc = root.findViewById<TextView>(R.id.tvAppHideTabDesc)
        val toggleHideTab = root.findViewById<PearlToggleView>(R.id.toggleAppHideTab)
        val rowExtra = root.findViewById<View>(R.id.rowAppExtraToggle)
        val tvExtraTitle = root.findViewById<TextView>(R.id.tvAppExtraTitle)
        val tvExtraDesc = root.findViewById<TextView>(R.id.tvAppExtraDesc)
        val toggleExtra = root.findViewById<PearlToggleView>(R.id.toggleAppExtra)
        val btnSave = root.findViewById<View>(R.id.btnAppDetailSave)

        var draftEnabled = rule.isEnabled
        var draftMode = rule.mode
        var draftStartH = rule.startHour
        var draftStartM = rule.startMinute
        var draftEndH = rule.endHour
        var draftEndM = rule.endMinute
        var draftSchedule = rule.scheduleEnabled
        var draftHideTab = rule.hideReelsButton || dm.isHideReelsButtonEnabled

        toggleEnabled.setChecked(draftEnabled, animate = false)
        tvStatus.text = if (dm.isAppPendingDisable(pkg)) "Turning off tonight at midnight" else if (draftEnabled) "Curtain watches this app" else "Monitoring off"
        toggleEnabled.onCheckedChangeListener = { checked ->
            draftEnabled = checked
            tvStatus.text = if (checked) "Curtain watches this app" else "Tap Save to apply"
        }

        fun renderMode() {
            val isReels = draftMode == ScrollDataManager.AppRule.MODE_REELS
            val activeText = ContextCompat.getColor(activity, R.color.pearl_btn_text)
            val idleText = ContextCompat.getColor(activity, R.color.pearl_ink)
            if (isReels) {
                btnReels.setBackgroundResource(R.drawable.bg_pearl_seg_active)
                btnReels.setTextColor(activeText)
                btnTime.background = null
                btnTime.setTextColor(idleText)
                tvModeNote.text = "Counts toward your daily limit (${dm.maxDailyScrolls} reels)"
                boxTime.visibility = View.GONE
            } else {
                btnTime.setBackgroundResource(R.drawable.bg_pearl_seg_active)
                btnTime.setTextColor(activeText)
                btnReels.background = null
                btnReels.setTextColor(idleText)
                tvModeNote.text = "Measures active minutes inside $appName"
                boxTime.visibility = View.VISIBLE
            }
        }
        etMinutes.setText(rule.timeLimitMinutes.toString())
        renderMode()
        btnReels.setOnClickListener { draftMode = ScrollDataManager.AppRule.MODE_REELS; renderMode() }
        btnTime.setOnClickListener { draftMode = ScrollDataManager.AppRule.MODE_TIME; renderMode() }

        toggleSchedule.setChecked(draftSchedule, animate = false)
        rowTimes.visibility = if (draftSchedule) View.VISIBLE else View.GONE
        tvStart.text = format24h(draftStartH * 60 + draftStartM)
        tvEnd.text = format24h(draftEndH * 60 + draftEndM)
        toggleSchedule.onCheckedChangeListener = { checked ->
            draftSchedule = checked
            rowTimes.visibility = if (checked) View.VISIBLE else View.GONE
        }
        btnStart.setOnClickListener {
            TimePickerDialog(activity, { _, h, m ->
                draftStartH = h; draftStartM = m
                tvStart.text = format24h(h * 60 + m)
            }, draftStartH, draftStartM, DateFormat.is24HourFormat(activity)).show()
        }
        btnEnd.setOnClickListener {
            TimePickerDialog(activity, { _, h, m ->
                draftEndH = h; draftEndM = m
                tvEnd.text = format24h(h * 60 + m)
            }, draftEndH, draftEndM, DateFormat.is24HourFormat(activity)).show()
        }

        val supportsTabHide = pkg in ScrollDataManager.MONITORED_APPS.take(4)
        if (supportsTabHide) {
            rowHideTab.visibility = View.VISIBLE
            tvHideTitle.text = when (pkg) {
                ScrollDataManager.PKG_INSTAGRAM -> "Hide Reels tab"
                ScrollDataManager.PKG_YOUTUBE -> "Hide Shorts tab"
                ScrollDataManager.PKG_SNAPCHAT -> "Hide Spotlight button"
                else -> "Hide Video tab"
            }
            tvHideDesc.text = "Masks and blocks the short-video tab"
            toggleHideTab.setChecked(draftHideTab, animate = false)
            toggleHideTab.onCheckedChangeListener = { checked -> draftHideTab = checked }
        }

        when (pkg) {
            ScrollDataManager.PKG_YOUTUBE -> {
                rowExtra.visibility = View.VISIBLE
                tvExtraTitle.text = "Watch entire YouTube app"
                tvExtraDesc.text = "Count regular feeds and videos, not just Shorts"
                toggleExtra.setChecked(dm.isYouTubeAllVideosEnabled, animate = false)
                toggleExtra.onCheckedChangeListener = { checked ->
                    host.toggleYouTubeAllVideos(checked) {
                        toggleExtra.setChecked(dm.isYouTubeAllVideosEnabled, animate = false)
                    }
                }
            }
            ScrollDataManager.PKG_REDDIT, ScrollDataManager.PKG_X -> {
                rowExtra.visibility = View.VISIBLE
                tvExtraTitle.text = "Count whole feed"
                tvExtraDesc.text = "Include scrolling in text feeds, not just video"
                toggleExtra.setChecked(dm.isWholeFeedEnabled(pkg), animate = false)
                toggleExtra.onCheckedChangeListener = { checked ->
                    host.toggleWholeFeed(pkg, checked) {
                        toggleExtra.setChecked(dm.isWholeFeedEnabled(pkg), animate = false)
                    }
                }
            }
        }

        btnSave.setOnClickListener {
            if (host.checkGuardianLocked()) return@setOnClickListener
            val minMinutes = if (pkg == ScrollDataManager.PKG_GAMES) 0 else 1
            val mins = etMinutes.text?.toString()?.trim()?.toIntOrNull()?.coerceIn(minMinutes, 600) ?: rule.timeLimitMinutes
            val effectiveHide = if (!draftHideTab && (rule.hideReelsButton || dm.isHideReelsButtonEnabled) && !dm.isMaintenanceModeActive()) {
                Toast.makeText(activity, "Button hider uses 24h cooling-off under Strict/Guardian rules.", Toast.LENGTH_SHORT).show()
                true
            } else {
                draftHideTab
            }

            val updatedRule = ScrollDataManager.AppRule(
                packageName = pkg,
                isEnabled = draftEnabled,
                mode = draftMode,
                timeLimitMinutes = mins,
                scheduleEnabled = draftSchedule,
                startHour = draftStartH,
                startMinute = draftStartM,
                endHour = draftEndH,
                endMinute = draftEndM,
                hideReelsButton = effectiveHide
            )

            val wasEnabled = dm.isPackageMonitored(pkg)
            if (wasEnabled && !draftEnabled) {
                dm.saveAppRule(updatedRule.copy(isEnabled = true))
                host.toggleAppMonitored(pkg, appName, false) {
                    navigateBackFromSubPage()
                }
            } else {
                if (!wasEnabled && draftEnabled) dm.setAppMonitoredImmediate(pkg, true)
                dm.saveAppRule(updatedRule)
                Toast.makeText(activity, "$appName settings saved.", Toast.LENGTH_SHORT).show()
                navigateBackFromSubPage()
            }
        }
    }

    private fun bindThemePage(root: View) {
        val raw = dm.getStoredUiThemeRaw()
        val selected = when (raw) {
            null, ScrollDataManager.UI_THEME_SOFT_CLAY -> "soft_clay"
            ScrollDataManager.UI_THEME_CALM_LIGHT, ScrollDataManager.UI_THEME_LIGHT -> "light"
            ScrollDataManager.UI_THEME_CALM_DARK, ScrollDataManager.UI_THEME_DARK, ScrollDataManager.UI_THEME_PIXEL -> "dark"
            else -> "system"
        }

        val optSoftClay = root.findViewById<View>(R.id.themeOptSoftClay)
        val optLight = root.findViewById<View>(R.id.themeOptLight)
        val optDark = root.findViewById<View>(R.id.themeOptDark)
        val optSys = root.findViewById<View>(R.id.themeOptSystem)
        val chkSoftClay = root.findViewById<ImageView>(R.id.ivThemeCheckSoftClay)
        val chkLight = root.findViewById<ImageView>(R.id.ivThemeCheckLight)
        val chkDark = root.findViewById<ImageView>(R.id.ivThemeCheckDark)
        val chkSys = root.findViewById<ImageView>(R.id.ivThemeCheckSystem)

        if (isSoftClay) {
            val cyanInk = ContextCompat.getColor(activity, R.color.clay_cyan_ink)
            val ink = ContextCompat.getColor(activity, R.color.clay_ink)
            val faint = ContextCompat.getColor(activity, R.color.clay_ink_faint)
            val lavInk = ContextCompat.getColor(activity, R.color.clay_lav_ink)
            val d = activity.resources.displayMetrics.density

            // 1. Soft Clay (Cyan preview pillow)
            optSoftClay.setBackgroundResource(R.drawable.bg_clay_tile_cyan)
            PearlSoftClayStyler.applySoftShadow(optSoftClay, 5f)
            PearlSoftClayStyler.styleModesIconBubble(activity, root.findViewById(R.id.ivThemeIconSoftClay))
            root.findViewById<TextView>(R.id.tvThemeSoftClayTitle).setTextColor(cyanInk)
            root.findViewById<TextView>(R.id.tvThemeSoftClaySub).apply { setTextColor(cyanInk); alpha = 0.76f }
            chkSoftClay.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ContextCompat.getColor(activity, R.color.clay_cyan_accent))
            }
            chkSoftClay.visibility = if (selected == "soft_clay") View.VISIBLE else View.GONE

            // 2. Pearl Light (Porcelain preview)
            optLight.setBackgroundResource(R.drawable.bg_clay_card)
            PearlSoftClayStyler.applySoftShadow(optLight, 4f)
            PearlSoftClayStyler.styleModesIconBubble(activity, root.findViewById(R.id.ivThemeIconLight))
            root.findViewById<TextView>(R.id.tvThemeLightTitle).setTextColor(ink)
            root.findViewById<TextView>(R.id.tvThemeLightSub).setTextColor(faint)
            chkLight.visibility = if (selected == "light") View.VISIBLE else View.GONE

            // 3. Pearl Dark (Dark charcoal preview)
            optDark.background = GradientDrawable().apply {
                setColor(Color.parseColor("#26252C"))
                cornerRadius = 24f * d
            }
            PearlSoftClayStyler.applySoftShadow(optDark, 4f)
            root.findViewById<ImageView>(R.id.ivThemeIconDark).apply {
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#35343D"))
                    cornerRadius = 12f * d
                }
                imageTintList = ContextCompat.getColorStateList(activity, android.R.color.white)
            }
            root.findViewById<TextView>(R.id.tvThemeDarkTitle).setTextColor(Color.parseColor("#F5F4F0"))
            root.findViewById<TextView>(R.id.tvThemeDarkSub).setTextColor(Color.parseColor("#ABA9B6"))
            chkDark.visibility = if (selected == "dark") View.VISIBLE else View.GONE

            // 4. Match phone (Lavender clay pillow)
            optSys.setBackgroundResource(R.drawable.bg_clay_tile_lav)
            PearlSoftClayStyler.applySoftShadow(optSys, 4f)
            PearlSoftClayStyler.styleModesIconBubble(activity, root.findViewById(R.id.ivThemeIconSystem))
            root.findViewById<TextView>(R.id.tvThemeSystemTitle).setTextColor(lavInk)
            root.findViewById<TextView>(R.id.tvThemeSystemSub).apply { setTextColor(lavInk); alpha = 0.74f }
            chkSys.visibility = if (selected == "system") View.VISIBLE else View.GONE
        } else {
            val ink = ContextCompat.getColor(activity, R.color.pearl_ink)
            val faint = ContextCompat.getColor(activity, R.color.pearl_ink_faint)
            val limeInk = ContextCompat.getColor(activity, R.color.pearl_lime_ink)

            fun styleRow(row: View, check: View, titleId: Int, subId: Int, active: Boolean) {
                row.setBackgroundResource(if (active) R.drawable.bg_pearl_tile_lime else R.drawable.bg_pearl_tile)
                check.visibility = if (active) View.VISIBLE else View.GONE
                row.findViewById<TextView>(titleId).setTextColor(if (active) limeInk else ink)
                val sub = row.findViewById<TextView>(subId)
                sub.setTextColor(if (active) limeInk else faint)
                sub.alpha = if (active) 0.72f else 1f
            }

            styleRow(optSoftClay, chkSoftClay, R.id.tvThemeSoftClayTitle, R.id.tvThemeSoftClaySub, selected == "soft_clay")
            styleRow(optLight, chkLight, R.id.tvThemeLightTitle, R.id.tvThemeLightSub, selected == "light")
            styleRow(optDark, chkDark, R.id.tvThemeDarkTitle, R.id.tvThemeDarkSub, selected == "dark")
            styleRow(optSys, chkSys, R.id.tvThemeSystemTitle, R.id.tvThemeSystemSub, selected == "system")
        }

        optSoftClay.setOnClickListener { host.applyThemeChange(ScrollDataManager.UI_THEME_SOFT_CLAY) }
        optLight.setOnClickListener { host.applyThemeChange(ScrollDataManager.UI_THEME_CALM_LIGHT) }
        optDark.setOnClickListener { host.applyThemeChange(ScrollDataManager.UI_THEME_CALM_DARK) }
        optSys.setOnClickListener { host.applyThemeChange(ScrollDataManager.UI_THEME_CALM) }
    }

    private fun bindAccountPage(root: View) {
        val signedOutGroup = root.findViewById<View>(R.id.layoutAccountSignedOut)
        val signedInGroup = root.findViewById<View>(R.id.layoutAccountSignedIn)
        val cardProfile = root.findViewById<View>(R.id.cardAccountProfile)
        val btnSignIn = root.findViewById<TextView>(R.id.btnGoogleSignIn)
        val pbAuth = root.findViewById<View>(R.id.pbGoogleAuth)
        val tvName = root.findViewById<TextView>(R.id.tvAccountName)
        val tvEmail = root.findViewById<TextView>(R.id.tvAccountEmail)
        val tvProvider = root.findViewById<TextView>(R.id.tvAccountProvider)
        val btnEditName = root.findViewById<View>(R.id.btnEditAccountName)
        val rowEditName = root.findViewById<View>(R.id.rowEditAccountName)
        val tvEditHint = root.findViewById<TextView>(R.id.tvEditNameHint)
        val btnSignOut = root.findViewById<View>(R.id.btnGoogleSignOut)
        val btnDelete = root.findViewById<View>(R.id.btnGoogleDeleteAccount)

        if (isSoftClay) {
            btnSignIn.setBackgroundResource(R.drawable.bg_clay_btn_primary)
            btnSignIn.setTextColor(Color.WHITE)
        }

        fun resolveDisplayName(): String {
            val user = GoogleAuthManager.currentSignedInUser()
            val local = dm.accountDisplayName.trim()
            val remote = user?.displayName?.trim().orEmpty()
            return local.ifEmpty { remote }
        }

        fun renderState() {
            val user = GoogleAuthManager.currentSignedInUser()
            if (user == null) {
                signedOutGroup.visibility = View.VISIBLE
                signedInGroup.visibility = View.GONE
            } else {
                signedOutGroup.visibility = View.GONE
                signedInGroup.visibility = View.VISIBLE
                val displayName = resolveDisplayName()
                tvName.text = displayName.ifEmpty { "Set your name" }
                tvEditHint?.text = if (displayName.isEmpty()) "Add" else "Change"
                tvEmail.text = user.email.orEmpty()
                tvProvider?.text = if (GoogleAuthManager.isGoogleProvider(user)) {
                    "Signed in with Google"
                } else {
                    "Signed in with email"
                }
            }
            binding.tvMenuAccountValue.text = if (user != null) {
                resolveDisplayName().ifEmpty { "Signed in" }
            } else {
                "Sign in"
            }
        }

        fun setBusy(busy: Boolean) {
            btnSignIn.isEnabled = !busy
            btnSignOut.isEnabled = !busy
            btnDelete.isEnabled = !busy
            btnEditName?.isEnabled = !busy
            rowEditName?.isEnabled = !busy
            pbAuth.visibility = if (busy) View.VISIBLE else View.GONE
        }

        fun openEditNameDialog() {
            val current = resolveDisplayName()
            val density = activity.resources.displayMetrics.density
            val input = EditText(activity).apply {
                hint = "Your name"
                setText(current)
                setSelection(text.length)
                maxLines = 1
                inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
                val padH = (20 * density).toInt()
                val padV = (14 * density).toInt()
                setPadding(padH, padV, padH, padV)
            }
            activity.themedDialog()
                .setTitle("Display name")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save") { _, _ ->
                    val newName = input.text.toString().trim()
                    if (newName.isEmpty()) {
                        Toast.makeText(activity, "Enter a name first.", Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }
                    dm.accountDisplayName = newName
                    renderState()
                    GoogleAuthManager.updateDisplayName(newName) { _, _ ->
                        renderState()
                    }
                    Toast.makeText(activity, "Name saved", Toast.LENGTH_SHORT).show()
                }
                .show()
        }

        renderState()

        cardProfile?.setOnClickListener { openEditNameDialog() }
        btnEditName?.setOnClickListener { openEditNameDialog() }
        rowEditName?.setOnClickListener { openEditNameDialog() }

        btnSignIn.setOnClickListener {
            setBusy(true)
            GoogleAuthManager.signInWithGoogle(activity) { success, msg ->
                if (success) {
                    GoogleAuthManager.loadEntitlementsFromAccount(activity) {
                        setBusy(false)
                        renderState()
                        refreshAll()
                        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
                    }
                } else {
                    setBusy(false)
                    renderState()
                    Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }

        btnSignOut.setOnClickListener {
            activity.themedDialog()
                .setTitle("Sign out?")
                .setMessage("You'll need to sign in again to use Clawse. Your limits and settings stay on this phone.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Sign out") { _, _ ->
                    setBusy(true)
                    GoogleAuthManager.signOut(activity) {
                        setBusy(false)
                        renderState()
                        syncAuthGate()
                        Toast.makeText(activity, "Signed out", Toast.LENGTH_SHORT).show()
                    }
                }
                .show()
        }

        btnDelete.setOnClickListener {
            activity.themedDialog()
                .setTitle("Delete account?")
                .setMessage("This permanently deletes your Clawse sign-in, name and email, and unlinks any phones you guard. Google Play subscriptions are not cancelled. We keep only an account ID with the dates it was created and deleted. Your limits and settings stay on this phone.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete") { _, _ ->
                    setBusy(true)
                    GoogleAuthManager.deleteAccount(activity) { success, msg ->
                        setBusy(false)
                        renderState()
                        if (success) syncAuthGate()
                        Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()
                    }
                }
                .show()
        }
    }

    fun isAuthGateVisible(): Boolean = binding.layerAuthGate.visibility == View.VISIBLE

    /** Shows the full-screen dark-teal auth gate whenever the user is not signed in. */
    fun syncAuthGate(): Boolean {
        val blocked = !GoogleAuthManager.isSignedIn()
        if (blocked) {
            val wasHidden = binding.layerAuthGate.visibility != View.VISIBLE
            if (isPopoverOpen) setPopoverOpen(false)
            if (activeSheetType != null) closeSheet()
            if (currentSubPage != null) {
                currentSubPage = null
                parentSubPage = null
                binding.layerSubPage.visibility = View.GONE
            }
            binding.layerAuthGate.visibility = View.VISIBLE
            if (wasHidden) showAuthLanding()
            binding.pearlRoot.setBackgroundResource(R.drawable.bg_auth_root_teal)
            activity.window.statusBarColor = 0xFF061B1D.toInt()
            activity.window.navigationBarColor = 0xFF144B4F.toInt()
            WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        } else {
            binding.layerAuthGate.visibility = View.GONE
            binding.pearlRoot.setBackgroundResource(
                if (isSoftClay) R.drawable.bg_clay_page else R.drawable.bg_pearl_page
            )
            val isNight = (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            activity.window.statusBarColor = ContextCompat.getColor(
                activity,
                if (isSoftClay) R.color.clay_bg else R.color.pearl_bg_top
            )
            activity.window.navigationBarColor = ContextCompat.getColor(
                activity,
                if (isSoftClay) R.color.clay_bg else R.color.pearl_bg_bottom
            )
            val lightBars = isSoftClay || !isNight
            WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
                isAppearanceLightStatusBars = lightBars
                isAppearanceLightNavigationBars = lightBars
            }
        }
        return blocked
    }

    private fun showAuthLanding() {
        binding.authGateForm.animate().cancel()
        binding.authGateLanding.animate().cancel()
        binding.authTealBackdrop.setArcIntensity(1f)
        binding.authGateForm.visibility = View.GONE
        binding.authGateLanding.alpha = 1f
        binding.authGateLanding.visibility = View.VISIBLE
    }

    private fun showAuthForm(registerMode: Boolean) {
        authFormRegisterMode = registerMode
        binding.authTealBackdrop.setArcIntensity(0.22f)
        binding.tvAuthFormTitle.text = if (registerMode) "Register" else "Sign In"
        binding.tvAuthFormSubtitle.text = if (registerMode) {
            "Create your Clawse account with Google or email."
        } else {
            "Sign in with Google or your email."
        }
        binding.etAuthPassword.hint = if (registerMode) "Password (min 6 characters)" else "Password"
        binding.etAuthConfirmPassword.visibility = if (registerMode) View.VISIBLE else View.GONE
        binding.btnAuthForgotPassword.visibility = if (registerMode) View.GONE else View.VISIBLE
        binding.tvAuthFormSubmitLabel.text = if (registerMode) "Create Account" else "Sign In"
        binding.tvAuthSwitchMode.text = if (registerMode) {
            "Already have an account? Sign In"
        } else {
            "New here? Register"
        }
        binding.authGateLanding.visibility = View.GONE
        binding.authGateForm.alpha = 0f
        binding.authGateForm.visibility = View.VISIBLE
        binding.authGateForm.animate().alpha(1f).setDuration(180L).setInterpolator(ease).start()
    }

    private fun setAuthGateBusy(busy: Boolean, google: Boolean) {
        binding.btnGateGoogleSignIn.isEnabled = !busy
        binding.btnAuthFormSubmit.isEnabled = !busy
        binding.btnAuthForgotPassword.isEnabled = !busy
        binding.btnAuthFormBack.isEnabled = !busy
        binding.tvAuthSwitchMode.isEnabled = !busy
        binding.pbGateGoogleAuth.visibility = if (busy && google) View.VISIBLE else View.GONE
        binding.pbAuthEmailAuth.visibility = if (busy && !google) View.VISIBLE else View.GONE
    }

    private fun setupAuthGate() {
        val regular = ResourcesCompat.getFont(activity, R.font.figtree_regular)
        val medium = ResourcesCompat.getFont(activity, R.font.figtree_medium)
        val semibold = ResourcesCompat.getFont(activity, R.font.figtree_semibold)
        if (semibold != null) {
            binding.tvGateBrand.typeface = semibold
            binding.tvGateTitle.typeface = semibold
            binding.btnGateOpenSignIn.typeface = semibold
            binding.btnGateOpenRegister.typeface = semibold
            binding.tvAuthFormTitle.typeface = semibold
            binding.tvGateGoogleLabel.typeface = semibold
            binding.tvAuthFormSubmitLabel.typeface = semibold
        }
        if (medium != null) {
            binding.tvGatePill.typeface = medium
            binding.btnAuthForgotPassword.typeface = medium
            binding.tvAuthSwitchMode.typeface = medium
        }
        if (regular != null) {
            binding.tvGateSubtitle.typeface = regular
            binding.tvGatePrivacyLink.typeface = regular
            binding.tvAuthFormSubtitle.typeface = regular
            binding.etAuthEmail.typeface = regular
            binding.etAuthPassword.typeface = regular
            binding.etAuthConfirmPassword.typeface = regular
        }

        binding.btnGateOpenSignIn.setOnClickListener { showAuthForm(registerMode = false) }
        binding.btnGateOpenRegister.setOnClickListener { showAuthForm(registerMode = true) }
        binding.btnAuthFormBack.setOnClickListener { showAuthLanding() }
        binding.tvAuthSwitchMode.setOnClickListener { showAuthForm(!authFormRegisterMode) }

        binding.tvGatePrivacyLink.setOnClickListener {
            runCatching {
                activity.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://raxblackwood.github.io/kitty-scroller/privacy.html"))
                )
            }
        }

        val onAuthComplete: (Boolean, String) -> Unit = { success, msg ->
            setAuthGateBusy(busy = false, google = false)
            Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
            if (success) {
                binding.etAuthPassword.setText("")
                binding.etAuthConfirmPassword.setText("")
                syncAuthGate()
                refreshAll()
                host.onAuthGateCleared()
            }
        }

        binding.btnGateGoogleSignIn.setOnClickListener {
            setAuthGateBusy(busy = true, google = true)
            GoogleAuthManager.signInWithGoogle(activity, onAuthComplete)
        }

        binding.btnAuthFormSubmit.setOnClickListener {
            val email = binding.etAuthEmail.text?.toString().orEmpty()
            val password = binding.etAuthPassword.text?.toString().orEmpty()
            if (authFormRegisterMode) {
                val confirm = binding.etAuthConfirmPassword.text?.toString().orEmpty()
                if (password != confirm) {
                    Toast.makeText(activity, "Passwords do not match.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                setAuthGateBusy(busy = true, google = false)
                GoogleAuthManager.registerWithEmail(email, password, onAuthComplete)
            } else {
                setAuthGateBusy(busy = true, google = false)
                GoogleAuthManager.signInWithEmail(email, password, onAuthComplete)
            }
        }

        binding.btnAuthForgotPassword.setOnClickListener {
            val email = binding.etAuthEmail.text?.toString().orEmpty()
            setAuthGateBusy(busy = true, google = false)
            GoogleAuthManager.sendPasswordReset(email) { _, msg ->
                setAuthGateBusy(busy = false, google = false)
                Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun bindHistoryPage(root: View) {
        val tabWeek = root.findViewById<TextView>(R.id.tabHistoryWeek)
        val tabMonth = root.findViewById<TextView>(R.id.tabHistoryMonth)
        val chart = root.findViewById<PearlWeekBarView>(R.id.historyBarsChart)
        val tvSelected = root.findViewById<TextView>(R.id.tvHistorySelectedDay)
        val tvStreak = root.findViewById<TextView>(R.id.tvHistoryStreak)
        val tvBest = root.findViewById<TextView>(R.id.tvHistoryBestDay)
        val cardStreak = root.findViewById<View>(R.id.cardHistoryStreak)
        val btnStreakInfo = root.findViewById<View>(R.id.btnHistoryStreakInfo)

        val days = dm.currentStreak
        tvStreak.text = if (days == 1) "1 day" else "$days days"
        if (isSoftClay) {
            tvStreak.setTextColor(ContextCompat.getColor(activity, R.color.clay_mint_ink))
            (btnStreakInfo as? android.widget.ImageButton)?.imageTintList =
                ContextCompat.getColorStateList(activity, R.color.clay_mint_ink)
        } else {
            (btnStreakInfo as? android.widget.ImageButton)?.imageTintList =
                ContextCompat.getColorStateList(activity, R.color.pearl_lime_ink)
        }
        btnStreakInfo.alpha = 0.78f
        btnStreakInfo.setOnClickListener { host.showStreakDialog() }
        cardStreak.setOnClickListener { host.showStreakDialog() }

        val allHistory = dm.getDailyHistory(30)
        val bestDay = allHistory.filter { it.count > 0 }.minByOrNull { it.count }
            ?: allHistory.firstOrNull()
        tvBest.text = if (bestDay != null) "${bestDay.count} reels" else "0 reels"

        chart.interactiveSelection = true
        chart.onBarSelectedListener = { slot ->
            val item = slot.historyItem
            tvSelected.text = if (item != null) {
                "${item.displayDate} · ${item.count} of ${item.limit} reels"
            } else {
                "${slot.label} · 0 reels"
            }
        }

        fun showRange(month: Boolean) {
            val activeBg = if (isSoftClay) R.drawable.bg_clay_btn_primary else R.drawable.bg_pearl_seg_active
            val activeText = if (isSoftClay) Color.WHITE else ContextCompat.getColor(activity, R.color.pearl_btn_text)
            val idleText = ContextCompat.getColor(activity, if (isSoftClay) R.color.clay_ink else R.color.pearl_ink)
            if (!month) {
                tabWeek.setBackgroundResource(activeBg)
                tabWeek.setTextColor(activeText)
                tabMonth.background = null
                tabMonth.setTextColor(idleText)
                val week = PearlChartHelper.buildWeekSlots(dm.getDailyHistory(7), dm.effectiveDailyLimit)
                chart.setSlots(week, selectToday = true)
            } else {
                tabMonth.setBackgroundResource(activeBg)
                tabMonth.setTextColor(activeText)
                tabWeek.background = null
                tabWeek.setTextColor(idleText)
                val monthSlots = PearlChartHelper.buildMonthSlots(allHistory)
                chart.setSlots(monthSlots, selectToday = true)
            }
            val today = allHistory.firstOrNull { it.isToday }
            tvSelected.text = "Today · ${today?.count ?: dm.dailyScrollCount} of ${today?.limit ?: dm.effectiveDailyLimit} reels"
        }

        showRange(month = false)
        tabWeek.setOnClickListener { showRange(month = false) }
        tabMonth.setOnClickListener { showRange(month = true) }
    }

    private fun bindHowItWorksPage(root: View) {
        val steps = listOf(
            Triple("01", "A cat keeps watch", "Hit your limit and it drops a curtain over Reels and Shorts."),
            Triple("02", "Set your daily cap", "Open Settings to dial your daily cap up to 250, or cool off until midnight."),
            Triple("03", "Lock it when needed", "Add Strict Mode, Downtime, or a Guardian PIN so impulses wait.")
        )

        val glowCard = root.findViewById<View>(R.id.howGlowCard)
        val tvCounter = root.findViewById<TextView>(R.id.tvHowCounter)
        val pager = root.findViewById<ViewPager2>(R.id.pagerHowItWorks)
        val dotsRow = root.findViewById<LinearLayout>(R.id.howDotsRow)
        val dots = listOf(
            root.findViewById<View>(R.id.howDot0),
            root.findViewById<View>(R.id.howDot1),
            root.findViewById<View>(R.id.howDot2)
        )
        val btnGotIt = root.findViewById<View>(R.id.btnHowGotIt)

        glowCard.background = PearlSkinsCatalog.createGlowCardDrawable(activity, 0xFFF6C98B.toInt())

        fun applyDots(pos: Int) {
            val d = activity.resources.displayMetrics.density
            tvCounter.text = "${pos + 1} / ${steps.size}"
            dots.forEachIndexed { idx, dot ->
                val active = idx == pos
                dot.setBackgroundResource(if (active) R.drawable.bg_pearl_dot_on else R.drawable.bg_pearl_dot_off)
                val lp = dot.layoutParams
                lp.width = if (active) (16f * d).toInt() else (6f * d).toInt()
                dot.layoutParams = lp
            }
        }

        fun renderDots(pos: Int) {
            tvCounter.text = "${pos + 1} / ${steps.size}"
            dotsRow.post { applyDots(pos) }
        }

        pager.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                val v = inflater.inflate(R.layout.pearl_item_how_step, parent, false)
                return object : RecyclerView.ViewHolder(v) {}
            }

            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                val (num, title, body) = steps[position]
                holder.itemView.findViewById<TextView>(R.id.tvHowStepNum).text = num
                holder.itemView.findViewById<TextView>(R.id.tvHowStepTitle).text = title
                holder.itemView.findViewById<TextView>(R.id.tvHowStepBody).text = body
            }

            override fun getItemCount(): Int = steps.size
        }
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                renderDots(position)
            }
        })
        renderDots(0)

        btnGotIt.setOnClickListener { navigateBackFromSubPage() }
    }

    // -------------------------------------------------------------------------
    // LAYER 5: RISING SHEETS & PERMISSIONS POP-UP
    // -------------------------------------------------------------------------

    private fun setupSheetScrim() {
        binding.layerSheetScrim.setOnClickListener { closeSheet() }
    }

    private fun cancelPermissionsAnimators() {
        permissionsBlurAnimator?.cancel()
        permissionsBlurAnimator = null
        activePermissionAnimators.toList().forEach { it.cancel() }
        activePermissionAnimators.clear()
    }

    private fun computePermissionsShieldAnchor(): Triple<Int, Int, Float> {
        val d = activity.resources.displayMetrics.density
        val container = binding.layerSheetContainer
        val cw = container.width.takeIf { it > 0 } ?: binding.pearlRoot.width.takeIf { it > 0 } ?: 1080
        val shield = binding.badgeHeaderStatus
        val shieldVisible = !isModesOpen &&
            binding.homeMorphContainer.let { !it.guardianModeEnabled || !it.showingGuardianHome } &&
            shield.width > 0 && shield.height > 0 && container.width > 0
        if (shieldVisible) {
            val containerLoc = IntArray(2)
            val shieldLoc = IntArray(2)
            container.getLocationInWindow(containerLoc)
            shield.getLocationInWindow(shieldLoc)
            val cx = (shieldLoc[0] - containerLoc[0] + shield.width / 2).coerceIn(0, cw)
            val ch = container.height.takeIf { it > 0 } ?: cw
            val cy = (shieldLoc[1] - containerLoc[1] + shield.height / 2).coerceIn(0, ch)
            return Triple(cx, cy, shield.width * 0.5f)
        }
        val fallbackX = (cw - 39f * d).toInt().coerceAtLeast(0)
        val fallbackY = (31f * d).toInt()
        return Triple(fallbackX, fallbackY, 17f * d)
    }

    private fun animateBackdropBlur(fromRadius: Float, toRadius: Float, durationMs: Long, clearAtEnd: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        permissionsBlurAnimator?.cancel()
        var lastQuantized = -1f
        permissionsBlurAnimator = ValueAnimator.ofFloat(fromRadius, toRadius).apply {
            duration = durationMs
            interpolator = if (toRadius > fromRadius) permissionsOpenEase else permissionsCloseEase
            addUpdateListener { anim ->
                val radius = anim.animatedValue as Float
                val q = (radius.toInt() / 2) * 2f
                if (q != lastQuantized) {
                    lastQuantized = q
                    if (q <= 0.5f) {
                        binding.pearlContentBackdrop.setRenderEffect(null)
                    } else {
                        binding.pearlContentBackdrop.setRenderEffect(
                            RenderEffect.createBlurEffect(q, q, Shader.TileMode.CLAMP)
                        )
                    }
                }
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (clearAtEnd && activeSheetType == null) {
                        binding.pearlContentBackdrop.setRenderEffect(null)
                    }
                }
            })
            start()
        }
    }

    private fun openSheet(type: SheetType) {
        cancelPermissionsAnimators()
        binding.layerSheetScrim.animate().cancel()
        activeSheetView?.animate()?.cancel()

        activeSheetType = type
        binding.layerSheetContainer.removeAllViews()
        val layoutRes = when (type) {
            SheetType.STRICT -> R.layout.pearl_sheet_strict
            SheetType.GUARDIAN -> R.layout.pearl_sheet_guardian
            SheetType.DOWNTIME -> R.layout.pearl_sheet_downtime
            SheetType.PERMISSIONS -> R.layout.pearl_popup_permissions
        }
        val view = inflater.inflate(layoutRes, binding.layerSheetContainer, false)
        activeSheetView = view
        binding.layerSheetContainer.addView(view)
        view.setOnClickListener { closeSheet() }

        when (type) {
            SheetType.STRICT -> bindStrictSheet(view)
            SheetType.GUARDIAN -> bindGuardianSheet(view)
            SheetType.DOWNTIME -> bindDowntimeSheet(view)
            SheetType.PERMISSIONS -> bindPermissionsPopup(view)
        }
        if (isSoftClay) {
            PearlSoftClayStyler.styleInflatedSheet(activity, view)
        }

        if (type == SheetType.PERMISSIONS) {
            binding.layerSheetScrim.setBackgroundColor(Color.parseColor("#4D000000"))
            binding.layerSheetScrim.visibility = View.VISIBLE
            binding.layerSheetScrim.alpha = 1f
            binding.layerSheetContainer.visibility = View.VISIBLE
            view.alpha = 0f

            view.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (view.viewTreeObserver.isAlive) {
                        view.viewTreeObserver.removeOnPreDrawListener(this)
                    }
                    if (activeSheetType != SheetType.PERMISSIONS || activeSheetView !== view) {
                        return true
                    }
                    val cw = binding.layerSheetContainer.width.coerceAtLeast(1)
                    val ch = binding.layerSheetContainer.height.coerceAtLeast(1)
                    val (ax, ay, startR) = computePermissionsShieldAnchor()
                    permissionsAnchorX = ax
                    permissionsAnchorY = ay
                    permissionsStartRadius = startR

                    val maxR = hypot(
                        maxOf(ax, cw - ax).toDouble(),
                        maxOf(ay, ch - ay).toDouble()
                    ).toFloat().coerceAtLeast(startR + 1f)

                    if (binding.layerSheetScrim.isAttachedToWindow &&
                        binding.layerSheetScrim.width > 0 && binding.layerSheetScrim.height > 0
                    ) {
                        val scrimReveal = ViewAnimationUtils.createCircularReveal(
                            binding.layerSheetScrim, ax, ay, startR, maxR
                        ).apply {
                            duration = 420L
                            interpolator = permissionsOpenEase
                        }
                        activePermissionAnimators.add(scrimReveal)
                        scrimReveal.start()
                    }

                    view.pivotX = ax.toFloat()
                    view.pivotY = ay.toFloat()
                    view.scaleX = 0.06f
                    view.scaleY = 0.10f
                    view.alpha = 0f
                    view.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .alpha(1f)
                        .setDuration(440L)
                        .setInterpolator(permissionsOpenEase)
                        .start()

                    animateBackdropBlur(0f, 28f, 360L, clearAtEnd = false)
                    return true
                }
            })
            return
        }

        binding.layerSheetScrim.setBackgroundColor(Color.parseColor("#6B000000"))
        binding.layerSheetScrim.visibility = View.VISIBLE
        binding.layerSheetScrim.alpha = 0f
        binding.layerSheetScrim.animate().alpha(1f).setDuration(240L).start()

        if (type == SheetType.GUARDIAN && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            binding.pearlContentBackdrop.setRenderEffect(
                RenderEffect.createBlurEffect(22f, 22f, Shader.TileMode.CLAMP)
            )
        }

        binding.layerSheetContainer.visibility = View.VISIBLE
        view.translationY = 1200f
        view.animate().translationY(0f).setDuration(340L).setInterpolator(ease).start()
    }

    private fun closeSheet() {
        val type = activeSheetType ?: return
        val view = activeSheetView
        activeSheetType = null
        activeSheetView = null
        cancelPermissionsAnimators()
        binding.layerSheetScrim.animate().cancel()
        view?.animate()?.cancel()

        if (type == SheetType.PERMISSIONS) {
            animateBackdropBlur(28f, 0f, 260L, clearAtEnd = true)
            if (view != null) {
                val cw = binding.layerSheetContainer.width.coerceAtLeast(1)
                val ch = binding.layerSheetContainer.height.coerceAtLeast(1)
                val ax = permissionsAnchorX.coerceIn(0, cw)
                val ay = permissionsAnchorY.coerceIn(0, ch)
                val startR = permissionsStartRadius.coerceAtLeast(1f)
                val maxR = hypot(
                    maxOf(ax, cw - ax).toDouble(),
                    maxOf(ay, ch - ay).toDouble()
                ).toFloat().coerceAtLeast(startR + 1f)

                if (binding.layerSheetScrim.isAttachedToWindow &&
                    binding.layerSheetScrim.width > 0 && binding.layerSheetScrim.height > 0
                ) {
                    val scrimCollapse = ViewAnimationUtils.createCircularReveal(
                        binding.layerSheetScrim, ax, ay, maxR, startR
                    ).apply {
                        duration = 300L
                        interpolator = permissionsCloseEase
                    }
                    activePermissionAnimators.add(scrimCollapse)
                    scrimCollapse.start()
                }

                view.pivotX = ax.toFloat()
                view.pivotY = ay.toFloat()
                view.animate()
                    .scaleX(0.06f)
                    .scaleY(0.10f)
                    .alpha(0f)
                    .setDuration(300L)
                    .setInterpolator(permissionsCloseEase)
                    .withEndAction {
                        if (activeSheetType == null) {
                            binding.layerSheetScrim.visibility = View.GONE
                            binding.layerSheetContainer.visibility = View.GONE
                            binding.layerSheetContainer.removeAllViews()
                        }
                    }.start()
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    binding.pearlContentBackdrop.setRenderEffect(null)
                }
                binding.layerSheetScrim.visibility = View.GONE
                binding.layerSheetContainer.visibility = View.GONE
                binding.layerSheetContainer.removeAllViews()
            }
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            binding.pearlContentBackdrop.setRenderEffect(null)
        }
        binding.layerSheetScrim.animate().alpha(0f).setDuration(200L).withEndAction {
            if (activeSheetType == null) binding.layerSheetScrim.visibility = View.GONE
        }.start()
        if (view != null) {
            view.animate().translationY(1200f).setDuration(240L).setInterpolator(ease)
                .withEndAction {
                    if (activeSheetType == null) {
                        binding.layerSheetContainer.visibility = View.GONE
                        binding.layerSheetContainer.removeAllViews()
                    }
                }.start()
        } else {
            binding.layerSheetContainer.visibility = View.GONE
            binding.layerSheetContainer.removeAllViews()
        }
    }

    private fun refreshActiveSheet() {
        val type = activeSheetType ?: return
        val view = activeSheetView ?: return
        when (type) {
            SheetType.STRICT -> bindStrictSheet(view)
            SheetType.GUARDIAN -> bindGuardianSheet(view)
            SheetType.DOWNTIME -> bindDowntimeSheet(view)
            SheetType.PERMISSIONS -> refreshPermissionsPopupContent()
        }
    }

    private fun bindStrictSheet(root: View) {
        val btnInfo = root.findViewById<View>(R.id.btnSheetStrictInfo)
        val toggleStrict = root.findViewById<PearlToggleView>(R.id.toggleSheetStrict)
        val tvStrictStatus = root.findViewById<TextView>(R.id.tvSheetStrictStatus)
        val rowAdmin = root.findViewById<View>(R.id.rowSheetDeviceAdmin)
        val tvAdminStatus = root.findViewById<TextView>(R.id.tvSheetDeviceAdminStatus)
        val tvAdminPill = root.findViewById<TextView>(R.id.tvSheetDeviceAdminPill)
        val toggleHide = root.findViewById<PearlToggleView>(R.id.toggleSheetHideShorts)

        if (btnInfo is ImageView) {
            val infoColor = ContextCompat.getColor(activity, if (isSoftClay) R.color.clay_ink_faint else R.color.pearl_ink_faint)
            btnInfo.imageTintList = android.content.res.ColorStateList.valueOf(infoColor)
            btnInfo.setOnClickListener { showStrictModeInfoDialog() }
        }

        val strictOn = dm.isStrictModeEnabled
        toggleStrict.setChecked(strictOn, animate = false)
        tvStrictStatus.text = when {
            strictOn && dm.isGuardianLockEnabled -> "On · PIN priority"
            strictOn -> "On"
            else -> "Off"
        }
        toggleStrict.onCheckedChangeListener = { checked ->
            host.toggleStrictModeFromUi(checked)
            bindStrictSheet(root)
            refreshModesTiles()
        }

        val adminOn = host.isDeviceAdminActive()
        tvAdminStatus.text = if (adminOn) "Active · Home-screen uninstall blocked" else "Stops home-screen uninstall"
        tvAdminPill.text = if (adminOn) "Active" else "Enable"
        tvAdminPill.setBackgroundResource(if (adminOn) R.drawable.bg_pearl_pill_ok else R.drawable.bg_pearl_pill_warn)
        tvAdminPill.setTextColor(ContextCompat.getColor(activity, if (adminOn) R.color.pearl_ok_ink else R.color.pearl_warn_ink))
        rowAdmin.setOnClickListener {
            if (!adminOn) {
                host.requestDeviceAdmin {
                    bindStrictSheet(root)
                    refreshModesTiles()
                }
            } else {
                Toast.makeText(activity, "Device Admin is active.", Toast.LENGTH_SHORT).show()
            }
        }

        toggleHide.setChecked(dm.isHideReelsButtonEnabled, animate = false)
        toggleHide.onCheckedChangeListener = { checked ->
            host.toggleHideShortFormButtons(checked) {
                toggleHide.setChecked(dm.isHideReelsButtonEnabled, animate = false)
            }
        }
    }

    private fun bindGuardianSheet(root: View) {
        val btnUpgrade = root.findViewById<View>(R.id.btnGuardianUpgradeChip)
        val cardChild = root.findViewById<View>(R.id.cardSheetGuardianChild)
        val tvChildName = root.findViewById<TextView>(R.id.tvSheetChildName)
        val btnChildUnlink = root.findViewById<View>(R.id.btnSheetChildUnlink)
        val tvChildSummary = root.findViewById<TextView>(R.id.tvSheetChildSummary)
        val btnChildLimit = root.findViewById<View>(R.id.btnSheetChildLimit)
        val btnChildManage = root.findViewById<View>(R.id.btnSheetChildManage)
        val btnChildReset = root.findViewById<View>(R.id.btnSheetChildReset)

        val rowPin = root.findViewById<View>(R.id.rowSheetGuardianPin)
        val tvPinSub = root.findViewById<TextView>(R.id.tvSheetGuardianPinSub)
        val btnPinAction = root.findViewById<TextView>(R.id.btnSheetGuardianPinAction)

        val rowLink = root.findViewById<View>(R.id.rowSheetGuardianLink)
        val tvLinkTitle = root.findViewById<TextView>(R.id.tvSheetGuardianLinkTitle)
        val tvLinkSub = root.findViewById<TextView>(R.id.tvSheetGuardianLinkSub)

        val rowChildActions = root.findViewById<View>(R.id.rowSheetChildActions)
        val btnTestAlert = root.findViewById<View>(R.id.btnSheetTestAlert)
        val btnUnlinkChild = root.findViewById<TextView>(R.id.btnSheetUnlinkChild)
        val btnResetToday = root.findViewById<View>(R.id.btnSheetResetToday)
        val btnDebugPreview = root.findViewById<TextView>(R.id.btnSheetDebugGuardianPreview)

        val btnPrimary = root.findViewById<View>(R.id.btnSheetGuardianPrimary)
        val tvPrimary = root.findViewById<TextView>(R.id.tvSheetGuardianPrimary)

        btnUpgrade.visibility = if (dm.isParentalSubscribed) View.GONE else View.VISIBLE
        btnUpgrade.setOnClickListener {
            closeSheet()
            host.showPaywallDialog(BillingManager.PRODUCT_PARENTAL_MONTHLY)
        }

        // PIN section
        val pinSet = dm.isGuardianLockEnabled
        val unlocked = dm.isMaintenanceModeActive()
        if (!pinSet) {
            tvPinSub.text = "Lock settings behind a 4-digit PIN"
            btnPinAction.text = "Set PIN"
            btnPinAction.setBackgroundResource(R.drawable.bg_pearl_pill_warn)
            btnPinAction.setTextColor(ContextCompat.getColor(activity, R.color.pearl_warn_ink))
        } else if (unlocked) {
            val mins = (dm.getRemainingMaintenanceSeconds() / 60) + 1
            tvPinSub.text = "Unlocked for ${mins}m"
            btnPinAction.text = "Lock now"
            btnPinAction.setBackgroundResource(R.drawable.bg_pearl_pill_ok)
            btnPinAction.setTextColor(ContextCompat.getColor(activity, R.color.pearl_ok_ink))
        } else {
            tvPinSub.text = "Settings locked by PIN"
            btnPinAction.text = "Unlock (5m)"
            btnPinAction.setBackgroundResource(R.drawable.bg_pearl_pill_ok)
            btnPinAction.setTextColor(ContextCompat.getColor(activity, R.color.pearl_ok_ink))
        }
        rowPin.setOnClickListener {
            if (!pinSet) {
                if (!requireGuardianPro(closeSheetFirst = true)) return@setOnClickListener
                host.showSetPinDialog()
            } else if (unlocked) {
                dm.lockMaintenanceNow()
                bindGuardianSheet(root)
                refreshModesTiles()
                Toast.makeText(activity, "Settings locked now.", Toast.LENGTH_SHORT).show()
            } else {
                host.showUnlockPinDialog()
            }
        }

        btnResetToday.visibility = if (unlocked) View.VISIBLE else View.GONE
        btnResetToday.setOnClickListener {
            host.resetTodayCount()
            refreshHome()
        }

        // A linked child phone takes its PIN from the guardian, so only the guardian (or a solo phone) can change it.
        val btnChangePin = root.findViewById<View>(R.id.btnSheetChangePin)
        btnChangePin.visibility = if (pinSet && unlocked && dm.guardianLinkCode.isEmpty()) View.VISIBLE else View.GONE
        btnChangePin.setOnClickListener {
            closeSheet()
            host.showSetPinDialog()
        }

        val isGuardian = dm.guardianModeLinkCodes.isNotEmpty()
        val isChild = dm.guardianLinkCode.isNotEmpty()
        val paired = activePairedHost()

        cardChild.visibility = View.GONE
        rowChildActions.visibility = View.GONE
        btnTestAlert.visibility = View.VISIBLE
        btnUnlinkChild.text = "Unlink"
        btnDebugPreview.visibility = if (BuildConfig.DEBUG && !(isGuardian && paired != null)) View.VISIBLE else View.GONE
        if (BuildConfig.DEBUG) {
            btnDebugPreview.text = if (debugGuardianPreview) "Exit Guardian Home preview" else "Preview Guardian Home (Debug)"
            btnDebugPreview.setOnClickListener {
                debugGuardianPreview = !debugGuardianPreview
                closeSheet()
                if (debugGuardianPreview) {
                    setModesOpen(false)
                }
                refreshHome()
                if (debugGuardianPreview) {
                    binding.homeMorphContainer.showGuardian(true, animate = false)
                }
            }
        }

        when {
            isGuardian && paired != null -> {
                cardChild.visibility = View.VISIBLE
                val childCap = if (paired.dailyLimit > 0) paired.dailyLimit else 100
                tvChildName.text = paired.childDeviceName.ifEmpty { "Child phone" }
                btnChildUnlink.setOnClickListener { host.confirmUnlinkChildPhone(paired) }
                tvChildSummary.text = "${paired.todayScrollCount} of $childCap reels today · ${if (paired.isOffline) "Offline" else "Active"}"
                btnChildLimit.setOnClickListener {
                    if (!requireGuardianPro(closeSheetFirst = true)) return@setOnClickListener
                    host.showChangeLimitDialog { newLimit ->
                        GuardianLinkManager.pushChildAppLimits(
                            paired.code, dailyLimit = newLimit,
                            onSuccess = { Toast.makeText(activity, "Limit set to $newLimit reels.", Toast.LENGTH_SHORT).show() },
                            onError = { msg -> Toast.makeText(activity, msg, Toast.LENGTH_LONG).show() }
                        )
                    }
                }
                btnChildManage.setOnClickListener {
                    if (!requireGuardianPro(closeSheetFirst = true)) return@setOnClickListener
                    closeSheet()
                    appsWatchedForChild = true
                    openSubPage(SubPage.APPS_WATCHED)
                }
                btnChildReset.setOnClickListener {
                    if (!requireGuardianPro(closeSheetFirst = true)) return@setOnClickListener
                    host.confirmResetChildToday(paired)
                }

                tvLinkTitle.text = "Connect another phone"
                tvLinkSub.text = if (dm.isParentalUnlimited) "Generate a new pairing code" else "1 phone included · upgrade for unlimited"
                rowLink.setOnClickListener {
                    if (!requireGuardianPro(closeSheetFirst = true)) return@setOnClickListener
                    if (!dm.isParentalUnlimited) {
                        closeSheet()
                        host.showUpgradeUnlimitedHostPhonesDialog()
                    } else {
                        host.showPairChildPhoneDialog()
                    }
                }
                tvPrimary.text = "Manage child apps"
                btnPrimary.setOnClickListener {
                    if (!requireGuardianPro(closeSheetFirst = true)) return@setOnClickListener
                    closeSheet()
                    appsWatchedForChild = true
                    openSubPage(SubPage.APPS_WATCHED)
                }
            }
            isGuardian -> {
                val code = dm.guardianModeLinkCodes.firstOrNull().orEmpty()
                rowChildActions.visibility = View.VISIBLE
                btnTestAlert.visibility = View.GONE
                btnUnlinkChild.text = "Cancel & switch role"
                btnUnlinkChild.setOnClickListener {
                    host.cancelPendingGuardianInvite {
                        closeSheet()
                        host.showGuardianRoleChooserDialog()
                    }
                }
                tvLinkTitle.text = "Waiting for phone"
                tvLinkSub.text = if (code.isNotEmpty()) "Code ${GuardianLinkManager.formatCode(code)}" else "Tap to show pairing code"
                rowLink.setOnClickListener {
                    if (!requireGuardianPro(closeSheetFirst = true)) return@setOnClickListener
                    host.showPairChildPhoneDialog()
                }
                tvPrimary.text = "Show pairing code"
                btnPrimary.setOnClickListener {
                    if (!requireGuardianPro(closeSheetFirst = true)) return@setOnClickListener
                    host.showPairChildPhoneDialog()
                }
            }
            isChild -> {
                rowChildActions.visibility = View.VISIBLE
                tvLinkTitle.text = "Protected phone"
                tvLinkSub.text = "Linked to ${GuardianLinkManager.formatCode(dm.guardianLinkCode)}"
                rowLink.setOnClickListener {
                    closeSheet()
                    host.showConfigureGuardianEndpointDialog { refreshActiveSheet() }
                }
                btnTestAlert.setOnClickListener {
                    closeSheet()
                    host.sendTestGuardianAlert()
                }
                btnUnlinkChild.setOnClickListener { host.showUnlinkFromGuardianDialog() }
                tvPrimary.text = "Change guardian code"
                btnPrimary.setOnClickListener {
                    closeSheet()
                    host.showConfigureGuardianEndpointDialog { refreshActiveSheet() }
                }
            }
            else -> {
                tvLinkTitle.text = "Link a phone"
                tvLinkSub.text = "Choose Guardian phone or Phone to protect"
                rowLink.setOnClickListener {
                    closeSheet()
                    host.showGuardianRoleChooserDialog()
                }
                tvPrimary.text = "Link a phone"
                btnPrimary.setOnClickListener {
                    closeSheet()
                    host.showGuardianRoleChooserDialog()
                }
            }
        }
    }

    private fun bindDowntimeSheet(root: View) {
        val listActive = root.findViewById<LinearLayout>(R.id.listActiveDowntimes)
        val btnFrom = root.findViewById<View>(R.id.btnDowntimeFrom)
        val btnTo = root.findViewById<View>(R.id.btnDowntimeTo)
        val tvFrom = root.findViewById<TextView>(R.id.tvDowntimeFrom)
        val tvTo = root.findViewById<TextView>(R.id.tvDowntimeTo)
        val rowDays = root.findViewById<LinearLayout>(R.id.rowDowntimeDays)
        val btnSave = root.findViewById<View>(R.id.btnDowntimeSave)

        // Existing windows list (tap to remove with cooling-off)
        val windows = dm.downtimes
        listActive.removeAllViews()
        if (windows.isNotEmpty()) {
            listActive.visibility = View.VISIBLE
            val d = activity.resources.displayMetrics.density
            windows.forEach { win ->
                val item = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    setBackgroundResource(R.drawable.bg_pearl_tile_lime)
                    val p = (12f * d).toInt()
                    setPadding(p, p, p, p)
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = (8f * d).toInt() }
                    setOnClickListener { confirmRemoveDowntime(win) }
                }
                val txt = TextView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    text = "${format24h(win.startMinute)} - ${format24h(win.endMinute)}${if (win.removeAtMidnight) " (ends midnight)" else ""}"
                    textSize = 13.5f
                    setTextColor(ContextCompat.getColor(activity, R.color.pearl_lime_ink))
                    typeface = ResourcesCompat.getFont(activity, R.font.nunito)
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                }
                val rm = TextView(activity).apply {
                    text = if (win.removeAtMidnight) "Pending" else "Remove"
                    textSize = 12f
                    setTextColor(ContextCompat.getColor(activity, R.color.pearl_lime_ink))
                    alpha = 0.72f
                    typeface = ResourcesCompat.getFont(activity, R.font.nunito)
                }
                item.addView(txt); item.addView(rm)
                listActive.addView(item)
            }
        } else {
            listActive.visibility = View.GONE
        }

        tvFrom.text = format24h(draftFromMinute)
        tvTo.text = format24h(draftToMinute)
        btnFrom.setOnClickListener {
            TimePickerDialog(activity, { _, h, m ->
                draftFromMinute = h * 60 + m
                tvFrom.text = format24h(draftFromMinute)
            }, draftFromMinute / 60, draftFromMinute % 60, DateFormat.is24HourFormat(activity)).show()
        }
        btnTo.setOnClickListener {
            TimePickerDialog(activity, { _, h, m ->
                draftToMinute = h * 60 + m
                tvTo.text = format24h(draftToMinute)
            }, draftToMinute / 60, draftToMinute % 60, DateFormat.is24HourFormat(activity)).show()
        }

        // 7 day chips M T W T F S S
        val dayPairs = listOf(
            "M" to java.util.Calendar.MONDAY,
            "T" to java.util.Calendar.TUESDAY,
            "W" to java.util.Calendar.WEDNESDAY,
            "T" to java.util.Calendar.THURSDAY,
            "F" to java.util.Calendar.FRIDAY,
            "S" to java.util.Calendar.SATURDAY,
            "S" to java.util.Calendar.SUNDAY
        )
        val d = activity.resources.displayMetrics.density
        val activeTxt = ContextCompat.getColor(activity, R.color.pearl_btn_text)
        val idleTxt = ContextCompat.getColor(activity, R.color.pearl_ink)

        fun renderDays() {
            rowDays.removeAllViews()
            dayPairs.forEachIndexed { idx, (label, calDay) ->
                val bit = Downtime.dayBit(calDay)
                val selected = (draftDayMask and bit) != 0
                val chip = TextView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        (38f * d).toInt(), (38f * d).toInt()
                    ).apply {
                        if (idx < dayPairs.size - 1) marginEnd = (6f * d).toInt()
                    }
                    gravity = android.view.Gravity.CENTER
                    text = label
                    textSize = 13f
                    typeface = ResourcesCompat.getFont(activity, R.font.nunito)
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    setBackgroundResource(if (selected) R.drawable.bg_pearl_day_on else R.drawable.bg_pearl_day_off)
                    setTextColor(if (selected) activeTxt else idleTxt)
                    setOnClickListener {
                        draftDayMask = draftDayMask xor bit
                        renderDays()
                    }
                }
                rowDays.addView(chip)
            }
        }
        renderDays()

        btnSave.setOnClickListener {
            if (draftFromMinute == draftToMinute) {
                Toast.makeText(activity, "Start and end can't be the same time.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (draftDayMask == 0) {
                Toast.makeText(activity, "Pick at least one day.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val added = Downtime(draftFromMinute, draftToMinute, draftDayMask)
            dm.downtimes = dm.downtimes + added
            Toast.makeText(activity, "Downtime added: ${format24h(added.startMinute)} - ${format24h(added.endMinute)}", Toast.LENGTH_SHORT).show()
            refreshModesTiles()
            closeSheet()
        }
    }

    private fun confirmRemoveDowntime(target: Downtime) {
        val guarded = dm.isGuardianLockEnabled || dm.isChildModeEnabled
        if (guarded && !dm.isMaintenanceModeActive()) {
            Toast.makeText(activity, "Ask your guardian to unlock settings to remove a downtime.", Toast.LENGTH_LONG).show()
            return
        }
        if (target.removeAtMidnight) return
        val immediate = dm.isMaintenanceModeActive()
        activity.themedDialog()
            .setTitle("Remove this downtime?")
            .setMessage(
                if (immediate) "${format24h(target.startMinute)} - ${format24h(target.endMinute)}"
                else "${format24h(target.startMinute)} - ${format24h(target.endMinute)}\n\nTo stop late-night impulses, it keeps running today and is removed at midnight (00:00)."
            )
            .setPositiveButton(if (immediate) "Remove" else "Remove at midnight") { _, _ ->
                dm.downtimes = dm.downtimes.map {
                    if (it == target) it.copy(removeAtMidnight = true) else it
                }.filterNot { immediate && it.removeAtMidnight }
                refreshModesTiles()
                refreshActiveSheet()
            }
            .setNegativeButton("Keep", null)
            .show()
    }

    private fun canTurnOffPermissions(): Boolean {
        if (host.checkGuardianLocked()) return false
        if (dm.isStrictModeEnabled && !ScrollDataManager.isUninstallWindowOpen() && !dm.isMaintenanceModeActive()) {
            Toast.makeText(activity, "Strict Mode only allows turning off between 5:50 and 6:00 AM.", Toast.LENGTH_LONG).show()
            return false
        }
        return true
    }

    private fun handleOverlayTileAction() {
        if (!host.isOverlayGranted()) {
            host.requestOverlayPermission()
        } else if (canTurnOffPermissions()) {
            Toast.makeText(activity, "Switch off 'Display over other apps' in Settings.", Toast.LENGTH_SHORT).show()
            host.requestOverlayPermission()
        }
        refreshPermissionsPopupContent()
    }

    private fun handleAccessibilityTileAction() {
        if (!host.isAccessibilityGranted()) {
            host.openAccessibilitySettings()
        } else if (canTurnOffPermissions()) {
            host.disableAccessibilityFromUi()
        }
        refreshPermissionsPopupContent()
    }

    private fun bindPermissionsPopup(root: View) {
        root.findViewById<View>(R.id.btnPermPopupClose).setOnClickListener { closeSheet() }
        root.findViewById<View>(R.id.tilePermOverlay).setOnClickListener { handleOverlayTileAction() }
        root.findViewById<PearlToggleView>(R.id.togglePermOverlay).onCheckedChangeListener = { handleOverlayTileAction() }
        root.findViewById<View>(R.id.tilePermAccessibility).setOnClickListener { handleAccessibilityTileAction() }
        root.findViewById<PearlToggleView>(R.id.togglePermAccessibility).onCheckedChangeListener = { handleAccessibilityTileAction() }
        root.findViewById<View>(R.id.tilePermBattery).setOnClickListener { host.requestBatteryAndAutostart() }
        root.findViewById<PearlToggleView>(R.id.togglePermBattery).onCheckedChangeListener = { host.requestBatteryAndAutostart() }
        refreshPermissionsPopupContent()
    }

    private fun refreshPermissionsPopupContent() {
        val root = activeSheetView ?: return
        if (activeSheetType != SheetType.PERMISSIONS) return

        val over = host.isOverlayGranted()
        val acc = host.isAccessibilityGranted()
        val bat = host.isBatteryOptimizationIgnored()

        val tileOver = root.findViewById<View>(R.id.tilePermOverlay)
        val togOver = root.findViewById<PearlToggleView>(R.id.togglePermOverlay)
        val titleOver = root.findViewById<TextView>(R.id.tvPermOverlayTitle)
        val subOver = root.findViewById<TextView>(R.id.tvPermOverlaySub)

        val tileAcc = root.findViewById<View>(R.id.tilePermAccessibility)
        val togAcc = root.findViewById<PearlToggleView>(R.id.togglePermAccessibility)
        val titleAcc = root.findViewById<TextView>(R.id.tvPermAccessibilityTitle)
        val subAcc = root.findViewById<TextView>(R.id.tvPermAccessibilitySub)

        val tileBat = root.findViewById<View>(R.id.tilePermBattery)
        val togBat = root.findViewById<PearlToggleView>(R.id.togglePermBattery)
        val titleBat = root.findViewById<TextView>(R.id.tvPermBatteryTitle)
        val subBat = root.findViewById<TextView>(R.id.tvPermBatterySub)

        if (isSoftClay) {
            val clayInk = ContextCompat.getColor(activity, R.color.clay_ink)
            val clayFaint = ContextCompat.getColor(activity, R.color.clay_ink_faint)
            val mintInk = ContextCompat.getColor(activity, R.color.clay_mint_ink)
            val butterInk = ContextCompat.getColor(activity, R.color.clay_butter_ink)

            tileOver.setBackgroundResource(if (over) R.drawable.bg_clay_tile_mint else R.drawable.bg_clay_tile_off)
            PearlSoftClayStyler.applySoftShadow(tileOver, 6f)
            togOver.onClaySurface = true
            togOver.setChecked(over, animate = false)
            titleOver.setTextColor(if (over) mintInk else clayInk)
            subOver.setTextColor(if (over) mintInk else clayFaint)
            subOver.alpha = if (over) 0.74f else 1f
            subOver.text = if (over) "On · tap to turn off" else "Tap to enable"

            tileAcc.setBackgroundResource(if (acc) R.drawable.bg_clay_tile_butter else R.drawable.bg_clay_tile_off)
            PearlSoftClayStyler.applySoftShadow(tileAcc, 6f)
            togAcc.onClaySurface = true
            togAcc.setChecked(acc, animate = false)
            titleAcc.setTextColor(if (acc) butterInk else clayInk)
            subAcc.setTextColor(if (acc) butterInk else clayFaint)
            subAcc.alpha = if (acc) 0.74f else 1f
            subAcc.text = if (acc) "On · tap to turn off" else "Tap to enable"

            tileBat.setBackgroundResource(if (bat) R.drawable.bg_clay_tile_cyan else R.drawable.bg_clay_tile_off)
            PearlSoftClayStyler.applySoftShadow(tileBat, 6f)
            togBat.onClaySurface = true
            togBat.setChecked(bat, animate = false)
            val cyanInk = ContextCompat.getColor(activity, R.color.clay_cyan_ink)
            titleBat.setTextColor(if (bat) cyanInk else clayInk)
            subBat.setTextColor(if (bat) cyanInk else clayFaint)
            subBat.alpha = if (bat) 0.74f else 1f
            subBat.text = if (bat) "Unrestricted · tap for Autostart" else "Tap to stop OEM battery killers"
            return
        }

        val ink = ContextCompat.getColor(activity, R.color.pearl_ink)
        val faint = ContextCompat.getColor(activity, R.color.pearl_ink_faint)
        val limeInk = ContextCompat.getColor(activity, R.color.pearl_lime_ink)

        tileOver.setBackgroundResource(if (over) R.drawable.bg_pearl_tile_lime else R.drawable.bg_pearl_tile)
        togOver.onLimeSurface = over
        togOver.setChecked(over, animate = false)
        titleOver.setTextColor(if (over) limeInk else ink)
        subOver.setTextColor(if (over) limeInk else faint)
        subOver.alpha = if (over) 0.72f else 1f
        subOver.text = if (over) "On · tap to turn off" else "Tap to enable"

        tileAcc.setBackgroundResource(if (acc) R.drawable.bg_pearl_tile_lime else R.drawable.bg_pearl_tile)
        togAcc.onLimeSurface = acc
        togAcc.setChecked(acc, animate = false)
        titleAcc.setTextColor(if (acc) limeInk else ink)
        subAcc.setTextColor(if (acc) limeInk else faint)
        subAcc.alpha = if (acc) 0.72f else 1f
        subAcc.text = if (acc) "On · tap to turn off" else "Tap to enable"

        tileBat.setBackgroundResource(if (bat) R.drawable.bg_pearl_tile_lime else R.drawable.bg_pearl_tile)
        togBat.onLimeSurface = bat
        togBat.setChecked(bat, animate = false)
        titleBat.setTextColor(if (bat) limeInk else ink)
        subBat.setTextColor(if (bat) limeInk else faint)
        subBat.alpha = if (bat) 0.72f else 1f
        subBat.text = if (bat) "Unrestricted · tap for Autostart" else "Tap to stop OEM battery killers"
    }

    private fun format24h(minute: Int): String =
        String.format("%02d:%02d", (minute / 60).coerceIn(0, 23), (minute % 60).coerceIn(0, 59))
}
