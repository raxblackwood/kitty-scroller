package com.antiscroller.kitty.ui.pearl

import android.animation.ValueAnimator
import android.app.TimePickerDialog
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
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
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.antiscroller.kitty.R
import com.antiscroller.kitty.billing.BillingManager
import com.antiscroller.kitty.data.Downtime
import com.antiscroller.kitty.data.ScrollDataManager
import com.antiscroller.kitty.databinding.ActivityMainPearlBinding
import com.antiscroller.kitty.guardian.GuardianLinkManager
import com.antiscroller.kitty.ui.themedDialog
import kotlin.math.abs

interface PearlHostCallbacks {
    val dataManager: ScrollDataManager
    fun isOverlayGranted(): Boolean
    fun isAccessibilityGranted(): Boolean
    fun isDeviceAdminActive(): Boolean
    fun requestOverlayPermission()
    fun openAccessibilitySettings()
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
    fun showConfigureGuardianEndpointDialog(onSaved: (() -> Unit)? = null)
    fun sendTestGuardianAlert()
    fun showUnlinkFromGuardianDialog()
    fun showChangeLimitDialog(onSave: ((Int) -> Unit)? = null)
    fun confirmResetChildToday(paired: GuardianLinkManager.LinkStatus)
    fun showGuardianChildAppChooserDialog(paired: GuardianLinkManager.LinkStatus)
    fun resetTodayCount()
    fun showPaywallDialog(targetProduct: String? = null)
    fun showStreakDialog()
    fun requestPinWidget()
    fun playNormalPurr()
    fun applyThemeChange(rawChoice: String)
    fun getLastGuardianLinks(): List<GuardianLinkManager.LinkStatus>
}

class PearlMainController(
    private val activity: AppCompatActivity,
    private val binding: ActivityMainPearlBinding,
    private val host: PearlHostCallbacks
) {
    private enum class SubPage { REEL_LIMIT, APPS_WATCHED, APP_DETAIL, THEME, HISTORY, HOW_IT_WORKS }
    private enum class SheetType { STRICT, GUARDIAN, DOWNTIME, PERMISSIONS }

    private val dm: ScrollDataManager get() = host.dataManager
    private val inflater: LayoutInflater get() = activity.layoutInflater
    private val ease = PathInterpolator(0.32f, 0.72f, 0f, 1f)
    private val soothingEase = PathInterpolator(0.22f, 1f, 0.36f, 1f)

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
    private var glowAnimator: ValueAnimator? = null
    private var skinBounceRunnable: Runnable? = null
    private var editingLimitValue = 25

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

    fun init() {
        setupHomeInteractions()
        setupModesLayer()
        setupSkinsLayer()
        setupSubPageChrome()
        setupSheetScrim()
        refreshAll()
    }

    fun refreshAll() {
        refreshHome()
        refreshPermissionsUi()
        refreshModesTiles()
        if (isSkinsOpen) refreshSkinsView()
        refreshActiveSheet()
        refreshActiveSubPage()
    }

    fun onBackPressed(): Boolean {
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

    /**
     * Tracks full-screen vertical swipes (Home <-> Modes) and Skins horizontal swipes before child views
     * consume touches. Returns true when a swipe fires so the child under the finger doesn't also click.
     */
    fun onDispatchTouchEvent(ev: MotionEvent): Boolean {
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
                    if (dx > threshold && abs(dx) > abs(dy) * 1.3f) {
                        setPopoverOpen(true)
                        return true
                    }
                } else if (isModesOpen && isPopoverOpen && !isSkinsOpen && currentSubPage == null && activeSheetType == null) {
                    if (dx < -threshold && abs(dx) > abs(dy) * 1.3f) {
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
        binding.pillGuardianLive.setOnClickListener {
            setModesOpen(true)
            openSheet(SheetType.GUARDIAN)
        }
        binding.homeBarsContainer.setOnClickListener { openSubPage(SubPage.HISTORY) }
        binding.btnSwipeUpModesHint.setOnClickListener { setModesOpen(true) }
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

        val streak = dm.currentStreak
        binding.tvHomeStreakMini.text = if (streak == 1) "1d streak" else "${streak}d streak"

        val history = dm.getDailyHistory(7)
        binding.homeWeekBars.setSlots(PearlChartHelper.buildWeekSlots(history, cap))

        // Guardian live pill on Home when supervising a child phone
        val paired = host.getLastGuardianLinks().firstOrNull { it.isPaired }
        if (dm.guardianModeLinkCodes.isNotEmpty() && paired != null) {
            val childCap = if (paired.dailyLimit > 0) paired.dailyLimit else 100
            val name = paired.childDeviceName.ifEmpty { "Child" }.split(" ").firstOrNull() ?: "Child"
            binding.tvGuardianLiveChip.text = "$name ${paired.todayScrollCount}/$childCap"
            binding.pillGuardianLive.visibility = View.VISIBLE
        } else {
            binding.pillGuardianLive.visibility = View.GONE
        }
    }

    fun refreshPermissionsUi() {
        val ok = host.isOverlayGranted() && host.isAccessibilityGranted()
        if (ok) {
            binding.badgeHeaderStatus.setBackgroundResource(R.drawable.bg_pearl_pill_ok)
            binding.dotHeaderStatus.backgroundTintList = ContextCompat.getColorStateList(activity, R.color.pearl_ok_dot)
            binding.tvHeaderStatus.text = "Active"
            binding.tvHeaderStatus.setTextColor(ContextCompat.getColor(activity, R.color.pearl_ok_ink))
        } else {
            binding.badgeHeaderStatus.setBackgroundResource(R.drawable.bg_pearl_pill_warn)
            binding.dotHeaderStatus.backgroundTintList = ContextCompat.getColorStateList(activity, R.color.pearl_warn_dot)
            binding.tvHeaderStatus.text = "Setup"
            binding.tvHeaderStatus.setTextColor(ContextCompat.getColor(activity, R.color.pearl_warn_ink))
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

        binding.menuOptReelLimit.setOnClickListener {
            setPopoverOpen(false)
            openSubPage(SubPage.REEL_LIMIT)
        }

        binding.menuOptAppsWatched.setOnClickListener {
            setPopoverOpen(false)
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
        binding.tileStrictMode.setOnClickListener { openSheet(SheetType.STRICT) }
        binding.toggleTileStrict.onCheckedChangeListener = { checked ->
            host.toggleStrictModeFromUi(checked)
            refreshModesTiles()
        }

        binding.tileGuardian.setOnClickListener { openSheet(SheetType.GUARDIAN) }
        binding.toggleTileGuardian.onCheckedChangeListener = { checked ->
            // Toggle opens Guardian sheet or locks/unlocks PIN maintenance
            binding.toggleTileGuardian.setChecked(!checked, animate = false)
            openSheet(SheetType.GUARDIAN)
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
            binding.layerModes.animate()
                .translationY(h)
                .setDuration(380L)
                .setInterpolator(ease)
                .withEndAction {
                    if (!isModesOpen) binding.layerModes.visibility = View.GONE
                }.start()
        }
    }

    private fun setPopoverOpen(open: Boolean) {
        isPopoverOpen = open
        binding.tvMenuReelLimitValue.text = dm.effectiveDailyLimit.toString()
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
        val ink = ContextCompat.getColor(activity, R.color.pearl_ink)
        val faint = ContextCompat.getColor(activity, R.color.pearl_ink_faint)
        val limeInk = ContextCompat.getColor(activity, R.color.pearl_lime_ink)
        val tealInk = ContextCompat.getColor(activity, R.color.pearl_teal_ink)

        // 1. Strict mode
        val strictOn = dm.isStrictModeEnabled
        binding.tileStrictMode.setBackgroundResource(if (strictOn) R.drawable.bg_pearl_tile_lime else R.drawable.bg_pearl_tile)
        binding.toggleTileStrict.onLimeSurface = strictOn
        binding.toggleTileStrict.setChecked(strictOn, animate = false)
        binding.tvTileStrictTitle.setTextColor(if (strictOn) limeInk else ink)
        binding.tvTileStrictSub.setTextColor(if (strictOn) limeInk else faint)
        binding.tvTileStrictSub.alpha = if (strictOn) 0.72f else 1f
        binding.tvTileStrictSub.text = when {
            strictOn && dm.isGuardianLockEnabled -> "PIN priority"
            strictOn -> "No pause, 5:50 AM lock"
            else -> "Off · tap to configure"
        }

        // 2. Guardian (teal border when bought OR linked/PIN active; lock badge before buying)
        val guardianOwned = dm.isParentalSubscribed || dm.guardianModeLinkCodes.isNotEmpty() || dm.guardianLinkCode.isNotEmpty() || dm.isGuardianLockEnabled
        val guardianActive = dm.guardianModeLinkCodes.isNotEmpty() || dm.guardianLinkCode.isNotEmpty() || dm.isGuardianLockEnabled
        if (guardianOwned) {
            binding.tileGuardian.setBackgroundResource(R.drawable.bg_pearl_tile_teal)
            binding.ivTileGuardianLock.visibility = View.GONE
            binding.toggleTileGuardian.visibility = View.VISIBLE
            binding.toggleTileGuardian.setChecked(guardianActive, animate = false)
            binding.tvTileGuardianTitle.setTextColor(tealInk)
            binding.tvTileGuardianSub.setTextColor(tealInk)
            binding.tvTileGuardianSub.alpha = 0.78f
            val paired = host.getLastGuardianLinks().firstOrNull { it.isPaired }
            binding.tvTileGuardianSub.text = when {
                paired != null -> "${paired.childDeviceName.ifEmpty { "Child" }} linked"
                dm.guardianModeLinkCodes.isNotEmpty() -> "Invite ready"
                dm.guardianLinkCode.isNotEmpty() -> "Guarded phone"
                dm.isGuardianLockEnabled -> "PIN active"
                else -> "Unlocked · tap to link"
            }
        } else {
            binding.tileGuardian.setBackgroundResource(R.drawable.bg_pearl_tile)
            binding.ivTileGuardianLock.visibility = View.VISIBLE
            binding.toggleTileGuardian.visibility = View.GONE
            binding.tvTileGuardianTitle.setTextColor(ink)
            binding.tvTileGuardianSub.setTextColor(faint)
            binding.tvTileGuardianSub.alpha = 1f
            binding.tvTileGuardianSub.text = "PIN & family alerts"
        }

        // 3. Skins
        val skin = PearlSkinsCatalog.byTheme(dm.kittyTheme)
        binding.tvTileSkinsSub.text = skin.displayName

        // 4. Downtime
        val downtimes = dm.downtimes
        val hasDowntime = downtimes.isNotEmpty()
        binding.tileDowntime.setBackgroundResource(if (hasDowntime) R.drawable.bg_pearl_tile_lime else R.drawable.bg_pearl_tile)
        binding.toggleTileDowntime.onLimeSurface = hasDowntime
        binding.toggleTileDowntime.setChecked(hasDowntime, animate = false)
        binding.tvTileDowntimeTitle.setTextColor(if (hasDowntime) limeInk else ink)
        binding.tvTileDowntimeSub.setTextColor(if (hasDowntime) limeInk else faint)
        binding.tvTileDowntimeSub.alpha = if (hasDowntime) 0.72f else 1f
        binding.tvTileDowntimeSub.text = when (downtimes.size) {
            0 -> "Off · tap to set"
            1 -> "${format24h(downtimes[0].startMinute)} - ${format24h(downtimes[0].endMinute)}"
            else -> "${downtimes.size} windows active"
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
        val fromGlow = currentGlowColor
        val targetSkin = PearlSkinsCatalog.ALL_SKINS[clamped]
        selectedSkinIndex = clamped

        // Smoothly cross-fade card aura
        glowAnimator?.cancel()
        glowAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 380L
            interpolator = soothingEase
            addUpdateListener { anim ->
                val blended = ColorUtils.blendARGB(fromGlow, targetSkin.glowColor, anim.animatedValue as Float)
                currentGlowColor = blended
                binding.skinGlowCard.background = PearlSkinsCatalog.createGlowCardDrawable(activity, blended)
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
                binding.tvSkinNameMonospace.text = targetSkin.displayName.uppercase()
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
                binding.tvSkinBadge.setBackgroundResource(R.drawable.bg_pearl_pill_ok)
                binding.tvSkinBadge.setTextColor(ContextCompat.getColor(activity, R.color.pearl_ok_ink))
            }
            onLoan -> {
                binding.tvSkinBadge.text = "Streak loan"
                binding.tvSkinBadge.setBackgroundResource(R.drawable.bg_pearl_pill_ok)
                binding.tvSkinBadge.setTextColor(ContextCompat.getColor(activity, R.color.pearl_ok_ink))
            }
            unlocked -> {
                binding.tvSkinBadge.text = "Free"
                binding.tvSkinBadge.setBackgroundResource(R.drawable.bg_pearl_pill_ok)
                binding.tvSkinBadge.setTextColor(ContextCompat.getColor(activity, R.color.pearl_ok_ink))
            }
            else -> {
                binding.tvSkinBadge.text = "Locked"
                binding.tvSkinBadge.setBackgroundResource(R.drawable.bg_pearl_pill_warn)
                binding.tvSkinBadge.setTextColor(ContextCompat.getColor(activity, R.color.pearl_warn_ink))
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
        currentGlowColor = skin.glowColor
        binding.skinGlowCard.background = PearlSkinsCatalog.createGlowCardDrawable(activity, skin.glowColor)
        binding.skinCurtainPreview.applyTheme(skin.themeKey)
        binding.skinCurtainPreview.setDropPercentage(0.42f, animate = false)
        binding.tvSkinNameMonospace.text = skin.displayName.uppercase()
        binding.tvSkinTagline.text = skin.tagline
        refreshSkinsMetaOnly(updateWheel = updateWheel)
    }

    private fun rebuildAllSkinsGrid() {
        val d = activity.resources.displayMetrics.density
        val grid = binding.gridAllSkins
        grid.removeAllViews()
        val equippedTheme = dm.kittyTheme
        val ink = ContextCompat.getColor(activity, R.color.pearl_ink)
        val faint = ContextCompat.getColor(activity, R.color.pearl_ink_faint)

        PearlSkinsCatalog.ALL_SKINS.forEachIndexed { idx, skin ->
            val isSelected = idx == selectedSkinIndex
            val isEquipped = skin.themeKey.equals(equippedTheme, ignoreCase = true)
            val isUnlocked = dm.isThemeUnlocked(skin.themeKey)

            val tile = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                setBackgroundResource(if (isSelected) R.drawable.bg_pearl_skin_tile_sel else R.drawable.bg_pearl_skin_tile)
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
                    setBackgroundResource(R.drawable.bg_pearl_icon_circle)
                    val p = (3f * d).toInt()
                    setPadding(p, p, p, p)
                    setImageResource(if (isEquipped) R.drawable.ic_pearl_check else R.drawable.ic_pearl_lock)
                    imageTintList = ContextCompat.getColorStateList(activity, R.color.pearl_ink)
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
                typeface = ResourcesCompat.getFont(activity, R.font.nunito)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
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
                typeface = ResourcesCompat.getFont(activity, R.font.nunito)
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
        }
        val content = inflater.inflate(layoutRes, binding.subPageContent, false)
        binding.subPageContent.addView(content)

        binding.tvSubPageTitle.text = when (page) {
            SubPage.REEL_LIMIT -> "Reel limit"
            SubPage.APPS_WATCHED -> "Apps watched"
            SubPage.APP_DETAIL -> ScrollDataManager.APP_NAMES[appPkg] ?: "App settings"
            SubPage.THEME -> "Theme"
            SubPage.HISTORY -> "History"
            SubPage.HOW_IT_WORKS -> "How it works"
        }

        when (page) {
            SubPage.REEL_LIMIT -> bindReelLimitPage(content)
            SubPage.APPS_WATCHED -> bindAppsWatchedPage(content)
            SubPage.APP_DETAIL -> bindAppDetailPage(content, appPkg ?: ScrollDataManager.PKG_INSTAGRAM)
            SubPage.THEME -> bindThemePage(content)
            SubPage.HISTORY -> bindHistoryPage(content)
            SubPage.HOW_IT_WORKS -> bindHowItWorksPage(content)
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
            ScrollDataManager.PKG_BROWSERS to "WEB"
        )
        val subtitles = mapOf(
            ScrollDataManager.PKG_INSTAGRAM to "Reels tab",
            ScrollDataManager.PKG_YOUTUBE to "Shorts shelf",
            ScrollDataManager.PKG_SNAPCHAT to "Spotlight",
            ScrollDataManager.PKG_FACEBOOK to "Reels",
            ScrollDataManager.PKG_TIKTOK to "Video feed",
            ScrollDataManager.PKG_REDDIT to "Video player",
            ScrollDataManager.PKG_X to "Video player",
            ScrollDataManager.PKG_BROWSERS to "Short-video URLs"
        )

        for (pkg in ScrollDataManager.MONITORED_APPS) {
            val row = inflater.inflate(R.layout.pearl_item_app_row, list, false)
            val appName = ScrollDataManager.APP_NAMES.getValue(pkg)
            val rule = dm.getAppRule(pkg)
            row.findViewById<TextView>(R.id.tvAppBadge).text = badges[pkg] ?: appName.take(2).uppercase()
            row.findViewById<TextView>(R.id.tvAppRowTitle).text = appName

            val modeText = if (rule.mode == ScrollDataManager.AppRule.MODE_TIME) {
                "${rule.timeLimitMinutes} min/day"
            } else {
                subtitles[pkg] ?: "Counts toward limit"
            }
            val schedText = if (rule.scheduleEnabled) {
                " · ${format24h(rule.startHour * 60 + rule.startMinute)}-${format24h(rule.endHour * 60 + rule.endMinute)}"
            } else ""
            val pendingText = if (dm.isAppPendingDisable(pkg)) " · Off at midnight" else ""
            row.findViewById<TextView>(R.id.tvAppRowSub).text = "$modeText$schedText$pendingText"

            val toggle = row.findViewById<PearlToggleView>(R.id.toggleAppRow)
            toggle.setChecked(dm.isPackageMonitored(pkg), animate = false)
            toggle.onCheckedChangeListener = { checked ->
                host.toggleAppMonitored(pkg, appName, checked) {
                    bindAppsWatchedPage(root)
                }
            }
            row.setOnClickListener {
                openSubPage(SubPage.APP_DETAIL, pkg)
            }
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
            val mins = etMinutes.text?.toString()?.trim()?.toIntOrNull()?.coerceIn(1, 600) ?: rule.timeLimitMinutes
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
            ScrollDataManager.UI_THEME_CALM_LIGHT, ScrollDataManager.UI_THEME_LIGHT -> "light"
            ScrollDataManager.UI_THEME_CALM_DARK, ScrollDataManager.UI_THEME_DARK, ScrollDataManager.UI_THEME_PIXEL -> "dark"
            else -> "system"
        }

        val optLight = root.findViewById<View>(R.id.themeOptLight)
        val optDark = root.findViewById<View>(R.id.themeOptDark)
        val optSys = root.findViewById<View>(R.id.themeOptSystem)
        val chkLight = root.findViewById<View>(R.id.ivThemeCheckLight)
        val chkDark = root.findViewById<View>(R.id.ivThemeCheckDark)
        val chkSys = root.findViewById<View>(R.id.ivThemeCheckSystem)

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

        styleRow(optLight, chkLight, R.id.tvThemeLightTitle, R.id.tvThemeLightSub, selected == "light")
        styleRow(optDark, chkDark, R.id.tvThemeDarkTitle, R.id.tvThemeDarkSub, selected == "dark")
        styleRow(optSys, chkSys, R.id.tvThemeSystemTitle, R.id.tvThemeSystemSub, selected == "system")

        optLight.setOnClickListener { host.applyThemeChange(ScrollDataManager.UI_THEME_CALM_LIGHT) }
        optDark.setOnClickListener { host.applyThemeChange(ScrollDataManager.UI_THEME_CALM_DARK) }
        optSys.setOnClickListener { host.applyThemeChange(ScrollDataManager.UI_THEME_CALM) }
    }

    private fun bindHistoryPage(root: View) {
        val tabWeek = root.findViewById<TextView>(R.id.tabHistoryWeek)
        val tabMonth = root.findViewById<TextView>(R.id.tabHistoryMonth)
        val chart = root.findViewById<PearlWeekBarView>(R.id.historyBarsChart)
        val tvSelected = root.findViewById<TextView>(R.id.tvHistorySelectedDay)
        val tvStreak = root.findViewById<TextView>(R.id.tvHistoryStreak)
        val tvBest = root.findViewById<TextView>(R.id.tvHistoryBestDay)
        val cardStreak = root.findViewById<View>(R.id.cardHistoryStreak)

        val days = dm.currentStreak
        tvStreak.text = if (days == 1) "1 day" else "$days days"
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
            val activeText = ContextCompat.getColor(activity, R.color.pearl_btn_text)
            val idleText = ContextCompat.getColor(activity, R.color.pearl_ink)
            if (!month) {
                tabWeek.setBackgroundResource(R.drawable.bg_pearl_seg_active)
                tabWeek.setTextColor(activeText)
                tabMonth.background = null
                tabMonth.setTextColor(idleText)
                val week = PearlChartHelper.buildWeekSlots(dm.getDailyHistory(7), dm.effectiveDailyLimit)
                chart.setSlots(week, selectToday = true)
            } else {
                tabMonth.setBackgroundResource(R.drawable.bg_pearl_seg_active)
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

    private fun openSheet(type: SheetType) {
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

        binding.layerSheetScrim.setBackgroundColor(
            if (type == SheetType.PERMISSIONS) Color.parseColor("#4D000000") else Color.parseColor("#6B000000")
        )
        binding.layerSheetScrim.visibility = View.VISIBLE
        binding.layerSheetScrim.alpha = 0f
        binding.layerSheetScrim.animate().alpha(1f).setDuration(240L).start()

        if (type == SheetType.PERMISSIONS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            binding.pearlContentBackdrop.setRenderEffect(
                RenderEffect.createBlurEffect(28f, 28f, Shader.TileMode.CLAMP)
            )
        }

        binding.layerSheetContainer.visibility = View.VISIBLE
        if (type == SheetType.PERMISSIONS) {
            view.alpha = 0f
            view.scaleX = 0.94f
            view.scaleY = 0.94f
            view.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(260L).setInterpolator(ease).start()
        } else {
            view.translationY = 1200f
            view.animate().translationY(0f).setDuration(340L).setInterpolator(ease).start()
        }
    }

    private fun closeSheet() {
        val type = activeSheetType ?: return
        val view = activeSheetView
        activeSheetType = null
        activeSheetView = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            binding.pearlContentBackdrop.setRenderEffect(null)
        }
        binding.layerSheetScrim.animate().alpha(0f).setDuration(200L).withEndAction {
            if (activeSheetType == null) binding.layerSheetScrim.visibility = View.GONE
        }.start()
        if (view != null) {
            val anim = if (type == SheetType.PERMISSIONS) {
                view.animate().alpha(0f).scaleX(0.94f).scaleY(0.94f).setDuration(180L)
            } else {
                view.animate().translationY(1200f).setDuration(240L).setInterpolator(ease)
            }
            anim.withEndAction {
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
        val toggleStrict = root.findViewById<PearlToggleView>(R.id.toggleSheetStrict)
        val tvStrictStatus = root.findViewById<TextView>(R.id.tvSheetStrictStatus)
        val rowAdmin = root.findViewById<View>(R.id.rowSheetDeviceAdmin)
        val tvAdminStatus = root.findViewById<TextView>(R.id.tvSheetDeviceAdminStatus)
        val tvAdminPill = root.findViewById<TextView>(R.id.tvSheetDeviceAdminPill)
        val toggleHide = root.findViewById<PearlToggleView>(R.id.toggleSheetHideShorts)

        val strictOn = dm.isStrictModeEnabled
        toggleStrict.setChecked(strictOn, animate = false)
        tvStrictStatus.text = when {
            strictOn && dm.isGuardianLockEnabled -> "On · Guardian PIN takes priority"
            strictOn -> "On · Removal opens 5:50 to 6:00 AM"
            else -> "Uninstall only from 5:50 to 6:00 AM"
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
        val btnUnlinkChild = root.findViewById<View>(R.id.btnSheetUnlinkChild)
        val btnResetToday = root.findViewById<View>(R.id.btnSheetResetToday)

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

        val isGuardian = dm.guardianModeLinkCodes.isNotEmpty()
        val isChild = dm.guardianLinkCode.isNotEmpty()
        val paired = host.getLastGuardianLinks().firstOrNull { it.isPaired }

        cardChild.visibility = View.GONE
        rowChildActions.visibility = View.GONE

        when {
            isGuardian && paired != null -> {
                cardChild.visibility = View.VISIBLE
                val childCap = if (paired.dailyLimit > 0) paired.dailyLimit else 100
                tvChildName.text = paired.childDeviceName.ifEmpty { "Child phone" }
                tvChildSummary.text = "${paired.todayScrollCount} of $childCap reels today · ${if (paired.isOffline) "Offline" else "Active"}"
                btnChildLimit.setOnClickListener {
                    host.showChangeLimitDialog { newLimit ->
                        GuardianLinkManager.pushChildAppLimits(
                            paired.code, dailyLimit = newLimit,
                            onSuccess = { Toast.makeText(activity, "Limit set to $newLimit reels.", Toast.LENGTH_SHORT).show() },
                            onError = { msg -> Toast.makeText(activity, msg, Toast.LENGTH_LONG).show() }
                        )
                    }
                }
                btnChildManage.setOnClickListener { host.showGuardianChildAppChooserDialog(paired) }
                btnChildReset.setOnClickListener { host.confirmResetChildToday(paired) }

                tvLinkTitle.text = "Pair another phone"
                tvLinkSub.text = "Generate a new pairing code"
                rowLink.setOnClickListener { host.showPairChildPhoneDialog() }
                tvPrimary.text = "Manage child apps"
                btnPrimary.setOnClickListener { host.showGuardianChildAppChooserDialog(paired) }
            }
            isGuardian -> {
                val code = dm.guardianModeLinkCodes.firstOrNull().orEmpty()
                tvLinkTitle.text = "Waiting for phone"
                tvLinkSub.text = if (code.isNotEmpty()) "Code ${GuardianLinkManager.formatCode(code)}" else "Tap to show pairing code"
                rowLink.setOnClickListener { host.showPairChildPhoneDialog() }
                tvPrimary.text = "Show pairing code"
                btnPrimary.setOnClickListener { host.showPairChildPhoneDialog() }
            }
            isChild -> {
                rowChildActions.visibility = View.VISIBLE
                tvLinkTitle.text = "Protected phone"
                tvLinkSub.text = "Linked to ${GuardianLinkManager.formatCode(dm.guardianLinkCode)}"
                rowLink.setOnClickListener { host.showConfigureGuardianEndpointDialog { refreshActiveSheet() } }
                btnTestAlert.setOnClickListener { host.sendTestGuardianAlert() }
                btnUnlinkChild.setOnClickListener { host.showUnlinkFromGuardianDialog() }
                tvPrimary.text = "Change guardian code"
                btnPrimary.setOnClickListener { host.showConfigureGuardianEndpointDialog { refreshActiveSheet() } }
            }
            else -> {
                tvLinkTitle.text = "Link a phone"
                tvLinkSub.text = "Choose Guardian phone or Phone to protect"
                rowLink.setOnClickListener { host.showGuardianRoleChooserDialog() }
                tvPrimary.text = "Send invite"
                btnPrimary.setOnClickListener { host.showPairChildPhoneDialog() }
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
        refreshPermissionsPopupContent()
    }

    private fun refreshPermissionsPopupContent() {
        val root = activeSheetView ?: return
        if (activeSheetType != SheetType.PERMISSIONS) return

        val over = host.isOverlayGranted()
        val acc = host.isAccessibilityGranted()
        val ink = ContextCompat.getColor(activity, R.color.pearl_ink)
        val faint = ContextCompat.getColor(activity, R.color.pearl_ink_faint)
        val limeInk = ContextCompat.getColor(activity, R.color.pearl_lime_ink)

        val tileOver = root.findViewById<View>(R.id.tilePermOverlay)
        val togOver = root.findViewById<PearlToggleView>(R.id.togglePermOverlay)
        val titleOver = root.findViewById<TextView>(R.id.tvPermOverlayTitle)
        val subOver = root.findViewById<TextView>(R.id.tvPermOverlaySub)
        tileOver.setBackgroundResource(if (over) R.drawable.bg_pearl_tile_lime else R.drawable.bg_pearl_tile)
        togOver.onLimeSurface = over
        togOver.setChecked(over, animate = false)
        titleOver.setTextColor(if (over) limeInk else ink)
        subOver.setTextColor(if (over) limeInk else faint)
        subOver.alpha = if (over) 0.72f else 1f
        subOver.text = if (over) "On · tap to turn off" else "Tap to enable"

        val tileAcc = root.findViewById<View>(R.id.tilePermAccessibility)
        val togAcc = root.findViewById<PearlToggleView>(R.id.togglePermAccessibility)
        val titleAcc = root.findViewById<TextView>(R.id.tvPermAccessibilityTitle)
        val subAcc = root.findViewById<TextView>(R.id.tvPermAccessibilitySub)
        tileAcc.setBackgroundResource(if (acc) R.drawable.bg_pearl_tile_lime else R.drawable.bg_pearl_tile)
        togAcc.onLimeSurface = acc
        togAcc.setChecked(acc, animate = false)
        titleAcc.setTextColor(if (acc) limeInk else ink)
        subAcc.setTextColor(if (acc) limeInk else faint)
        subAcc.alpha = if (acc) 0.72f else 1f
        subAcc.text = if (acc) "On · tap to turn off" else "Tap to enable"
    }

    private fun format24h(minute: Int): String =
        String.format("%02d:%02d", (minute / 60).coerceIn(0, 23), (minute % 60).coerceIn(0, 59))
}
