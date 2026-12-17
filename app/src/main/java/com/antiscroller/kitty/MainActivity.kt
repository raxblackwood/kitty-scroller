package com.antiscroller.kitty

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.MaterialColors
import android.graphics.RenderEffect
import android.app.TimePickerDialog
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.text.InputType
import android.text.TextUtils
import android.text.format.DateUtils
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.view.accessibility.AccessibilityManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.antiscroller.kitty.admin.KittyAdminReceiver
import com.antiscroller.kitty.billing.BillingManager
import com.antiscroller.kitty.data.ScrollDataManager
import com.antiscroller.kitty.data.Downtime
import com.antiscroller.kitty.guardian.GuardianAlertManager
import com.antiscroller.kitty.guardian.GuardianLinkManager
import com.antiscroller.kitty.overlay.KittyOverlayManager
import com.antiscroller.kitty.audio.CatPurrSoundManager
import com.antiscroller.kitty.service.KittyAccessibilityService
import com.antiscroller.kitty.ui.PaywallBottomSheetDialog
import com.antiscroller.kitty.ui.applyThemeNightMode
import com.antiscroller.kitty.ui.themedLayout
import com.antiscroller.kitty.ui.ProgressHistoryBottomSheetDialog
import com.antiscroller.kitty.ui.KittyCurtainView
import com.antiscroller.kitty.worker.DailyResetWorker
import com.antiscroller.kitty.worker.GuardianHeartbeatWorker
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.firestore.ListenerRegistration

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.antiscroller.kitty.databinding.ActivityMainLightBinding
import com.antiscroller.kitty.databinding.ActivityMainPixelBinding

class MainActivity : AppCompatActivity() {

    private var bindingLight: ActivityMainLightBinding? = null
    private var bindingDark: ActivityMainPixelBinding? = null
    val isCalm: Boolean get() = ScrollDataManager.isCalm(dataManager.getUiTheme())
    private val isCalmDark: Boolean get() = dataManager.getUiTheme() == ScrollDataManager.UI_THEME_CALM_DARK
    // Clawse (calm) is built from the light layouts' views, so everything except 8-Bit Arcade is light-family.
    val isLightMode: Boolean get() = dataManager.getUiTheme() != ScrollDataManager.UI_THEME_DARK
    private var catSwayAnimator: ObjectAnimator? = null
    private lateinit var dataManager: ScrollDataManager
    private lateinit var overlayManager: KittyOverlayManager
    private lateinit var purrSoundManager: CatPurrSoundManager
    private lateinit var devicePolicyManager: DevicePolicyManager
    private lateinit var adminComponent: ComponentName
    private lateinit var billingManager: BillingManager

    private var previewedTheme: String = ScrollDataManager.THEME_GINGER
    private var isPreviewCurtainClosed: Boolean = false

    private val handler = Handler(Looper.getMainLooper())
    private var activeSetupDialogUpdate: (() -> Unit)? = null
    private var initialSetupDialog: androidx.appcompat.app.AlertDialog? = null
    private var permissionSetupDialog: androidx.appcompat.app.AlertDialog? = null
    private var appOpsListener: AppOpsManager.OnOpChangedListener? = null
    private var activeBlurCount = 0
    private var pairingListener: ListenerRegistration? = null
    private var guardianLinksListener: List<ListenerRegistration>? = null
    private var lastGuardianLinks: List<GuardianLinkManager.LinkStatus> = emptyList()
    private var childConfigRegistration: ListenerRegistration? = null
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                Toast.makeText(this, "Allow notifications so guardian alerts can appear on this phone.", Toast.LENGTH_LONG).show()
            }
        }
    private var onDeviceAdminGranted: (() -> Unit)? = null
    private val deviceAdminLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            val then = onDeviceAdminGranted
            onDeviceAdminGranted = null
            updateStrictModeUI()
            if (isDeviceAdminActive()) {
                then?.invoke()
            } else {
                Toast.makeText(this, "Device Admin is needed so the home screen can't uninstall Clawse.", Toast.LENGTH_LONG).show()
            }
        }

    /** Pin Clawse's day or night colours before AppCompat builds this activity's resources, so every view and dialog agrees. */
    override fun attachBaseContext(newBase: Context) {
        applyThemeNightMode(newBase)
        super.attachBaseContext(newBase)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (ScrollDataManager.getInstance(this).getUiTheme() == ScrollDataManager.UI_THEME_CALM_LIGHT) {
            setTheme(R.style.Theme_AntiScrollerKitty_CalmLight)
        }
        super.onCreate(savedInstanceState)
        dataManager = ScrollDataManager.getInstance(this)

        if (isLightMode) {
            val bLight = if (isCalm) {
                ActivityMainLightBinding.bind(layoutInflater.inflate(R.layout.activity_main_calm, null))
            } else {
                ActivityMainLightBinding.inflate(layoutInflater)
            }
            bindingLight = bLight
            setContentView(bLight.root)

            val barColor = if (isCalm) R.color.calm_bg else skin(R.color.sticker_bg)
            window.statusBarColor = ContextCompat.getColor(this, barColor)
            window.navigationBarColor = ContextCompat.getColor(this, barColor)
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)
            val lightBars = !isCalmDark
            insetsController.isAppearanceLightStatusBars = lightBars
            insetsController.isAppearanceLightNavigationBars = lightBars

            ViewCompat.setOnApplyWindowInsetsListener(bLight.root) { view, windowInsets ->
                val insets = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
                )
                view.updatePadding(
                    left = insets.left,
                    top = insets.top,
                    right = insets.right,
                    bottom = insets.bottom
                )
                windowInsets
            }
        } else {
            // 8-Bit Arcade (Dark) Theme - Official Dark Mode
            val bDark = ActivityMainPixelBinding.inflate(layoutInflater)
            bindingDark = bDark
            setContentView(bDark.root)

            window.statusBarColor = ContextCompat.getColor(this, R.color.pixel_dark_bg)
            window.navigationBarColor = ContextCompat.getColor(this, R.color.pixel_dark_bg)
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)
            insetsController.isAppearanceLightStatusBars = false
            insetsController.isAppearanceLightNavigationBars = false

            ViewCompat.setOnApplyWindowInsetsListener(bDark.root) { view, windowInsets ->
                val insets = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
                )
                view.updatePadding(
                    left = insets.left,
                    top = insets.top,
                    right = insets.right,
                    bottom = insets.bottom
                )
                windowInsets
            }
        }
        overlayManager = KittyOverlayManager.getInstance(this)
        purrSoundManager = CatPurrSoundManager.getInstance(this)
        GuardianLinkManager.ensureNotificationChannel(this)
        if (dataManager.guardianModeLinkCodes.isNotEmpty() || dataManager.guardianLinkCode.isNotEmpty()) {
            requestNotificationPermissionIfNeeded()
        }
        devicePolicyManager = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        adminComponent = ComponentName(this, KittyAdminReceiver::class.java)

        billingManager = BillingManager(this) { _, msg ->
            runOnUiThread {
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                updateThemeChips()
                updateGuardianChildModeUI()
                updateEquipButtonState()
            }
        }

        DailyResetWorker.scheduleMidnightReset(this)

        try {
            val appOps = getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            val listener = AppOpsManager.OnOpChangedListener { _, pkg ->
                if (pkg == packageName) {
                    runOnUiThread {
                        checkPermissions()
                        activeSetupDialogUpdate?.invoke()
                    }
                }
            }
            appOpsListener = listener
            appOps?.startWatchingMode(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, packageName, listener)
        } catch (e: Exception) {
            Log.w("MainActivity", "Failed to register AppOps watcher", e)
        }

        if (isLightMode) {
            setupLightMode()
        } else {
            setupDarkMode()
        }
        if (!dataManager.hasSkippedFirstPaywallPrompt) {
            dataManager.hasSkippedFirstPaywallPrompt = true
            skipPaywallThisLaunch = true
        }
        setupAdBanner()
    }

    private fun isPremiumUser(): Boolean =
        dataManager.isCosmeticPackUnlocked || dataManager.isParentalSubscribed

    private fun hideAndDestroyBannerAd() {
        handler.removeCallbacks(bannerRetry)
        bannerAdView?.pause()
        bannerAdView?.destroy()
        bannerAdView = null
        bannerLoaded = false
        (bindingLight?.layoutAdContainer ?: bindingDark?.layoutAdContainer)?.let { container ->
            container.removeAllViews()
            container.visibility = View.GONE
        }
    }

    /**
     * Loads a Google AdMob banner into the blank ad slot at the top of the main screen
     * (it stays collapsed until a banner arrives).
     * Debug builds use Google's test units so our own taps never count as invalid traffic.
     */
    private fun setupAdBanner() {
        val container = bindingLight?.layoutAdContainer ?: bindingDark?.layoutAdContainer ?: return
        if (isPremiumUser()) {
            container.removeAllViews()
            container.visibility = View.GONE
        }
        MobileAds.initialize(this) {
            if (isPremiumUser()) {
                hideAndDestroyBannerAd()
                return@initialize
            }
            container.visibility = View.VISIBLE
            val adView = AdView(this).apply {
                adUnitId = if (BuildConfig.DEBUG) "ca-app-pub-3940256099942544/6300978111" else "ca-app-pub-3242087169838378/7535005851"
                setAdSize(AdSize.BANNER)
            }
            // The app made a single banner request per launch, so one no-fill or network error could
            // leave the slot empty for the session. Retry with backoff until the first banner fills;
            // after that the slot keeps its last ad and AdMob's own refresh takes over.
            adView.adListener = object : AdListener() {
                override fun onAdLoaded() {
                    bannerLoaded = true
                    bannerRetryDelayMs = 15_000L
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    if (bannerLoaded) return
                    Log.w("MainActivity", "Banner failed to load (code ${error.code}): ${error.message}, retrying in ${bannerRetryDelayMs / 1000}s")
                    handler.removeCallbacks(bannerRetry)
                    handler.postDelayed(bannerRetry, bannerRetryDelayMs)
                    bannerRetryDelayMs = (bannerRetryDelayMs * 2).coerceAtMost(120_000L)
                }
            }
            bannerAdView = adView
            container.removeAllViews()
            container.addView(adView)
            adView.loadAd(AdRequest.Builder().build())
        }
    }

    private var bannerAdView: AdView? = null
    private var bannerLoaded = false
    private var bannerRetryDelayMs = 15_000L
    private val bannerRetry = Runnable { bannerAdView?.loadAd(AdRequest.Builder().build()) }
    private var skipPaywallThisLaunch = false

    private fun updateStreakBadge(badge: TextView, upper: Boolean) {
        val days = dataManager.currentStreak
        val unit = if (days == 1) "day" else "days"
        badge.text = if (isCalm) "$days $unit clean" else "🔥 $days\n${if (upper) unit.uppercase() else "$unit clean"}"
        badge.contentDescription = "$days $unit clean streak. Opens streak rewards."
    }

    private fun showStreakDialog() {
        val loan = dataManager.loanedTheme
        val loanLine = if (loan != null) {
            val left = ((dataManager.loanExpiresAt - System.currentTimeMillis()) / 86_400_000L + 1).coerceAtLeast(1)
            "\n\n${getBreedDisplayName(loan)} is yours for $left more day${if (left == 1L) "" else "s"}."
        } else ""
        val reward = if (dataManager.isCosmeticPackUnlocked) "" else
            "\n\nReach 3, 7, 14 and 30 days (then every 30) to borrow a premium cat for ${ScrollDataManager.LOAN_DAYS} days."
        themedDialog()
            .setTitle("${dataManager.currentStreak}-day streak")
            .setMessage("A clean day is one where no curtain closes all the way from scrolling. Downtime doesn't count against you.\n\nBest: ${dataManager.bestStreak} days.$reward$loanLine")
            .setPositiveButton("OK", null)
            .show()
    }

    /** Once per loan: tell the user which cat their streak just earned. */
    private fun maybeAnnounceCatLoan() {
        val loan = dataManager.loanedTheme ?: return
        val prefs = getSharedPreferences("clawse_ui_flags", MODE_PRIVATE)
        if (prefs.getLong("announced_loan_expiry", 0L) == dataManager.loanExpiresAt) return
        prefs.edit().putLong("announced_loan_expiry", dataManager.loanExpiresAt).apply()
        themedDialog()
            .setTitle("${dataManager.currentStreak}-day streak!")
            .setMessage("${getBreedDisplayName(loan)} is guarding your curtain for the next ${ScrollDataManager.LOAN_DAYS} days. Keep your streak going to earn the next cat.")
            .setPositiveButton("Meet them") { _, _ -> updateDashboard() }
            .show()
    }

    private fun capLabel(max: Int): String {
        val pending = dataManager.pendingMaxDailyScrolls
        return buildString {
            append("Active Cap: $max Reels / day")
            if (pending > 0) append(" (Tomorrow: $pending Reels)")
        }
    }

    override fun onPause() {
        handler.removeCallbacks(paywallRunnable)
        bannerAdView?.pause()
        // No banner requests while the app is in the background; onResume picks the retry up again
        handler.removeCallbacks(bannerRetry)
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (isPremiumUser()) {
            hideAndDestroyBannerAd()
        } else {
            bannerAdView?.resume()
            if (bannerAdView != null && !bannerLoaded) handler.post(bannerRetry)
        }
        updateDashboard()
        checkPermissions()
        activeSetupDialogUpdate?.invoke()
        // Re-check after returning from Settings to overcome Binder IPC propagation delay
        handler.postDelayed({
            checkPermissions()
            activeSetupDialogUpdate?.invoke()
        }, 200)
        handler.postDelayed({
            checkPermissions()
            activeSetupDialogUpdate?.invoke()
        }, 500)
        handler.postDelayed({
            checkPermissions()
            activeSetupDialogUpdate?.invoke()
        }, 1000)
        updateThemeChips()
        updateGuardianChildModeUI()
        maybeAnnounceCatLoan()
        updateGuardianUI()
        updateGuardianPhoneUI()
        startGuardianLinksListener()
        if (childConfigRegistration == null && dataManager.guardianLinkCode.isNotEmpty()) {
            childConfigRegistration = GuardianLinkManager.listenToChildLink(this)
        }

        if (!dataManager.isOnboardingCompleted) {
            showOnboardingCarousel()
        } else if (!dataManager.isInitialSetupDone) {
            showInitialSetupDialog()
        } else {
            checkAndPromptPermissions()
            maybeShowPaywallOnOpen()
        }
    }

    /**
     * Surfaces the premium paywall unprompted, at most once every 3 days, once setup is
     * done and no permission dialog is already in front of it. Never fires for a user who
     * already has both the cosmetic pack and the Guardian subscription.
     */
    // Paywall waits until the app has stayed open this long, so it never greets you on launch.
    private val paywallOpenDelayMs = 3L * 60 * 1000
    private val paywallRunnable = Runnable {
        if (isFinishing || isDestroyed || !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) return@Runnable
        if (permissionSetupDialog?.isShowing == true || !isPaywallDue()) return@Runnable
        if (supportFragmentManager.findFragmentByTag(PaywallBottomSheetDialog.TAG) != null) return@Runnable
        dataManager.lastPaywallPromptTs = System.currentTimeMillis()
        showPaywallDialog()
    }

    private fun maybeShowPaywallOnOpen() {
        if (skipPaywallThisLaunch) return
        if (dataManager.isParentalSubscribed && dataManager.isCosmeticPackUnlocked) return
        if (permissionSetupDialog?.isShowing == true || !isPaywallDue()) return
        // Fires only if the app is still open 3 minutes from now; onPause cancels it.
        handler.removeCallbacks(paywallRunnable)
        handler.postDelayed(paywallRunnable, paywallOpenDelayMs)
    }

    private fun isPaywallDue(): Boolean {
        val last = dataManager.lastPaywallPromptTs
        return last == 0L || System.currentTimeMillis() - last >= 3L * 24 * 60 * 60 * 1000
    }

    
    override fun onDestroy() {
        // The delayed permission re-checks posted in onResume must not run against a destroyed activity
        handler.removeCallbacksAndMessages(null)
        bannerAdView?.destroy()
        bannerAdView = null
        pairingListener?.remove()
        pairingListener = null
        appOpsListener?.let {
            val appOps = getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            try {
                appOps?.stopWatchingMode(it)
            } catch (e: Exception) {
                Log.w("MainActivity", "Failed to unregister AppOps watcher", e)
            }
        }
        catSwayAnimator?.cancel()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val root = if (isLightMode) bindingLight?.root else bindingDark?.root
            root?.setRenderEffect(null)
        }
        activeBlurCount = 0
        childConfigRegistration?.remove()
        childConfigRegistration = null
        super.onDestroy()
        initialSetupDialog?.dismiss()
        initialSetupDialog = null
        permissionSetupDialog?.dismiss()
        permissionSetupDialog = null
        billingManager.endConnection()
    }


    private fun isDeviceAdminActive(): Boolean =
        try { devicePolicyManager.isAdminActive(adminComponent) } catch (_: Exception) { false }

    /** With Device Admin on, Android itself refuses to uninstall Clawse from any launcher until admin is removed. */
    private fun requestDeviceAdmin(onGranted: (() -> Unit)? = null) {
        if (isDeviceAdminActive()) {
            onGranted?.invoke()
            return
        }
        onDeviceAdminGranted = onGranted
        deviceAdminLauncher.launch(
            Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, getString(R.string.device_admin_description))
        )
    }

    private fun updateStrictModeUI() {
        val on = dataManager.isStrictModeEnabled
        val switch = bindingDark?.switchStrictMode ?: bindingLight?.switchStrictMode ?: return
        val status = bindingDark?.tvStrictModeStatus ?: bindingLight?.tvStrictModeStatus ?: return
        switch.tag = "PROGRAMMATIC"
        switch.isChecked = on
        switch.tag = null
        status.text = when {
            on && dataManager.isGuardianLockEnabled -> "On. Your Guardian PIN takes priority."
            on -> "On. Removal opens 5:50 to 6:00 AM."
            else -> "Uninstall only from 5:50 to 6:00 AM."
        }
    }

    private fun promptStrictMode(declineLabel: String) {
        themedDialog()
            .setTitle("Turn on Strict Mode?")
            .setMessage(
                "Clawse can then only be uninstalled, force stopped or switched off between 5:50 and 6:00 AM.\n\n" +
                "It also turns on Device Admin, so the home screen can't uninstall it.\n\n" +
                "You can only turn Strict Mode off in that same window."
            )
            .setPositiveButton("Turn on") { _, _ ->
                requestDeviceAdmin {
                    dataManager.isStrictModeEnabled = true
                    updateStrictModeUI()
                    Toast.makeText(this, "Strict Mode on. Removal opens 5:50 to 6:00 AM.", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton(declineLabel, null)
            .show()
    }

    /** Offered once during first setup, after accessibility is on (Strict Mode does nothing without it). */
    private fun maybeOfferStrictModeAfterSetup() {
        if (dataManager.isStrictModeOffered || dataManager.isStrictModeEnabled) return
        if (!isAccessibilityServiceEnabled(KittyAccessibilityService::class.java)) return
        dataManager.isStrictModeOffered = true
        promptStrictMode("Not now")
    }

    private fun setupStrictModeSwitch(switch: android.widget.CompoundButton) {
        updateStrictModeUI()
        switch.setOnCheckedChangeListener { _, isChecked ->
            if (switch.tag == "PROGRAMMATIC") return@setOnCheckedChangeListener
            updateStrictModeUI() // snap back; the dialogs below decide
            if (isChecked) {
                promptStrictMode("Cancel")
            } else if (ScrollDataManager.isUninstallWindowOpen() || dataManager.isMaintenanceModeActive()) {
                dataManager.isStrictModeEnabled = false
                updateStrictModeUI()
                Toast.makeText(this, "Strict Mode off.", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Strict Mode can only be turned off between 5:50 and 6:00 AM.", Toast.LENGTH_LONG).show()
            }
        }
    }

    // -------------------------------------------------------------------------

    // -------------------------------------------------------------------------
    // 8-BIT ARCADE (DARK THEME) Implementation
    // -------------------------------------------------------------------------
    private fun setupDarkMode() {
        val b = bindingDark ?: return
        previewedTheme = dataManager.kittyTheme
        updateDarkModeCatUI()
        updateDashboard()

        b.switchInstagram.tag = "PROGRAMMATIC"
        b.switchInstagram.isChecked = dataManager.isInstagramMonitored
        b.switchInstagram.tag = null

        b.switchYouTube.tag = "PROGRAMMATIC"
        b.switchYouTube.isChecked = dataManager.isYouTubeMonitored
        b.switchYouTube.tag = null

        b.switchYouTubeAllVideos.tag = "PROGRAMMATIC"
        b.switchYouTubeAllVideos.isEnabled = dataManager.isYouTubeMonitored
        b.switchYouTubeAllVideos.isChecked = dataManager.isYouTubeAllVideosEnabled
        b.switchYouTubeAllVideos.tag = null

        b.switchSnapchat.tag = "PROGRAMMATIC"
        b.switchSnapchat.isChecked = dataManager.isSnapchatMonitored
        b.switchSnapchat.tag = null

        b.switchFacebook.tag = "PROGRAMMATIC"
        b.switchFacebook.isChecked = dataManager.isFacebookMonitored
        b.switchFacebook.tag = null

        b.badgeHeaderStatus.setOnClickListener { showPermissionSetupDialog() }
        b.btnMenu.setOnClickListener { showMainMenuSheet() }
        b.cardPermissionFloater.setOnClickListener { showPermissionSetupDialog() }
        b.btnEnablePermissionsFloater.setOnClickListener { showPermissionSetupDialog() }
        b.tvStreakBadge.setOnClickListener { showStreakDialog() }

        b.btnProgressChart.setOnClickListener {
            ProgressHistoryBottomSheetDialog.newInstance()
                .show(supportFragmentManager, ProgressHistoryBottomSheetDialog.TAG)
        }

        b.btnUnlockBreeds.setOnClickListener {
            showPaywallDialog(BillingManager.PRODUCT_COSMETIC_PACK)
        }

        // Cat Card clicks in 3x2 grid + Casper
        b.cardCatGinger.setOnClickListener { selectDarkCat(ScrollDataManager.THEME_GINGER) }
        b.cardCatTabby.setOnClickListener { selectDarkCat(ScrollDataManager.THEME_TABBY) }
        b.cardCatSaturn.setOnClickListener { selectDarkCat(ScrollDataManager.THEME_SATURN) }
        b.cardCatRolex.setOnClickListener { selectDarkCat(ScrollDataManager.THEME_ROLEX) }
        b.cardCatSalmon.setOnClickListener { selectDarkCat(ScrollDataManager.THEME_SALMON) }
        b.cardCatKatrina.setOnClickListener { selectDarkCat(ScrollDataManager.THEME_KATRINA) }
        b.cardCatCasper.setOnClickListener { selectDarkCat(ScrollDataManager.THEME_CASPER) }
        b.cardCatToni.setOnClickListener { selectDarkCat(ScrollDataManager.THEME_TONI) }
        b.cardCatCypher.setOnClickListener { selectDarkCat(ScrollDataManager.THEME_CYPHER) }
        b.btnOpenCatDrawer.setOnClickListener { showCatDrawerSheet() }



        // Idle sway animation on the peeking cat companion
        b.ivHeroCatPreview.post {
            b.ivHeroCatPreview.pivotX = b.ivHeroCatPreview.width / 2f
            b.ivHeroCatPreview.pivotY = 0f
            catSwayAnimator?.cancel()
            val sway = ObjectAnimator.ofFloat(b.ivHeroCatPreview, View.ROTATION, -3f, 3f).apply {
                duration = 1800
                repeatMode = ValueAnimator.REVERSE
                repeatCount = ValueAnimator.INFINITE
                interpolator = AccelerateDecelerateInterpolator()
            }
            catSwayAnimator = sway
            sway.start()
        }

        // Protection panels: PIN Security & Daily Limit, Guardian Alerts, Strict Mode
        b.etCustomLimit.setText(dataManager.maxDailyScrolls.toString())
        b.tvCurrentLimitLabel.text = "Active Cap: ${dataManager.maxDailyScrolls} Reels / day"

        b.btnSetCustomLimit.setOnClickListener {
            val text = b.etCustomLimit.text.toString().trim()
            val newLimit = text.toIntOrNull()
            if (newLimit != null && newLimit in 5..1000) {
                dataManager.maxDailyScrolls = newLimit
                b.tvCurrentLimitLabel.text = "Active Cap: $newLimit Reels / day"
                updateDashboard()
                Toast.makeText(this, "Daily limit set to $newLimit reels.", Toast.LENGTH_SHORT).show()
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.hideSoftInputFromWindow(b.etCustomLimit.windowToken, 0)
                b.etCustomLimit.clearFocus()
            } else {
                Toast.makeText(this, "Please enter a valid limit between 5 and 1000.", Toast.LENGTH_SHORT).show()
            }
        }

        b.btnGuardianResetToday.setOnClickListener {
            sendBroadcast(Intent(com.antiscroller.kitty.service.KittyAccessibilityService.ACTION_RESET_REELS).setPackage(packageName))
            dataManager.resetDailyCount()
            dataManager.resetAppUsage()
            updateDashboard()
            Toast.makeText(this, "Today's scroll counter reset to 0.", Toast.LENGTH_SHORT).show()
        }

        b.btnConfigInstagram.setOnClickListener { showAppRuleDialog(ScrollDataManager.PKG_INSTAGRAM) }
        b.btnConfigYouTube.setOnClickListener { showAppRuleDialog(ScrollDataManager.PKG_YOUTUBE) }
        b.btnConfigSnapchat.setOnClickListener { showAppRuleDialog(ScrollDataManager.PKG_SNAPCHAT) }
        b.btnConfigFacebook.setOnClickListener { showAppRuleDialog(ScrollDataManager.PKG_FACEBOOK) }

        b.btnSetGuardianPin.setOnClickListener {
            if (!dataManager.isGuardianLockEnabled) {
                showSetPinDialog()
            } else if (dataManager.isMaintenanceModeActive()) {
                dataManager.lockMaintenanceNow()
                updateGuardianUI()
                Toast.makeText(this, "Settings locked now.", Toast.LENGTH_SHORT).show()
            } else {
                showUnlockPinDialog()
            }
        }

        b.btnUnlockGuardian.setOnClickListener {
            if (dataManager.isMaintenanceModeActive()) {
                dataManager.lockMaintenanceNow()
                updateGuardianUI()
                Toast.makeText(this, "Settings locked now.", Toast.LENGTH_SHORT).show()
            } else {
                showUnlockPinDialog()
            }
        }

        b.btnConfigGuardianEndpoint.setOnClickListener {
            showGuardianRoleChooserDialog()
        }
        b.btnGuardianPairAnother.setOnClickListener {
            showPairChildPhoneDialog()
        }
        b.btnSendTestGuardianAlert.setOnClickListener {
            sendTestGuardianAlert()
        }
        b.btnUnlinkGuardianChild.setOnClickListener {
            showUnlinkFromGuardianDialog()
        }

        setupStrictModeSwitch(b.switchStrictMode)

        setupDarkAppSwitches()
        updateDarkGuardianUI()
        updateGuardianChildModeUI()
    }

    private fun setupDarkAppSwitches() {
        val b = bindingDark ?: return

        b.switchInstagram.setOnCheckedChangeListener { _, isChecked ->
            if (b.switchInstagram.tag == "PROGRAMMATIC") return@setOnCheckedChangeListener
            if (isChecked) {
                dataManager.isInstagramMonitored = true
                dataManager.pendingDisableInstagram = false
                Toast.makeText(this, "Instagram Reels protection active.", Toast.LENGTH_SHORT).show()
            } else {
                if (checkGuardianLocked()) {
                    b.switchInstagram.tag = "PROGRAMMATIC"
                    b.switchInstagram.isChecked = true
                    b.switchInstagram.tag = null
                    return@setOnCheckedChangeListener
                }
                if (dataManager.isMaintenanceModeActive()) {
                    dataManager.isInstagramMonitored = false
                    dataManager.pendingDisableInstagram = false
                    Toast.makeText(this, "Instagram monitoring disabled by Guardian.", Toast.LENGTH_SHORT).show()
                    return@setOnCheckedChangeListener
                }

                b.switchInstagram.tag = "PROGRAMMATIC"
                b.switchInstagram.isChecked = true
                b.switchInstagram.tag = null

                if (dataManager.isLimitReached()) {
                    themedDialog()
                        .setTitle("Today's Limit Reached")
                        .setMessage("You have completed your daily scroll budget today!\n\nTo break compulsive doomscrolling loops, protection stays active until tomorrow at midnight (00:00).")
                        .setPositiveButton("I'll Respect My Limit", null)
                        .show()
                } else {
                    themedDialog()
                        .setTitle("Anti-Doomscroll Cooling-Off")
                        .setMessage("To stop impulsive binge scrolling, turning off protection for Instagram cannot be done instantly during an active day.\n\nWould you like to schedule turning off protection starting tomorrow at midnight (00:00)?")
                        .setPositiveButton("Schedule for Tomorrow") { _, _ ->
                            dataManager.pendingDisableInstagram = true
                            Toast.makeText(this, "Protection stays active today and will turn off tomorrow at midnight.", Toast.LENGTH_LONG).show()
                        }
                        .setNegativeButton("Keep Active Today", null)
                        .show()
                }
            }
        }

        b.switchYouTube.setOnCheckedChangeListener { _, isChecked ->
            if (b.switchYouTube.tag == "PROGRAMMATIC") return@setOnCheckedChangeListener
            if (isChecked) {
                dataManager.isYouTubeMonitored = true
                dataManager.pendingDisableYouTube = false
                b.switchYouTubeAllVideos.isEnabled = true
                Toast.makeText(this, "YouTube protection active.", Toast.LENGTH_SHORT).show()
            } else {
                if (checkGuardianLocked()) {
                    b.switchYouTube.tag = "PROGRAMMATIC"
                    b.switchYouTube.isChecked = true
                    b.switchYouTube.tag = null
                    return@setOnCheckedChangeListener
                }
                if (dataManager.isMaintenanceModeActive()) {
                    dataManager.isYouTubeMonitored = false
                    dataManager.pendingDisableYouTube = false
                    b.switchYouTubeAllVideos.isEnabled = false
                    Toast.makeText(this, "YouTube Shorts monitoring disabled by Guardian.", Toast.LENGTH_SHORT).show()
                    return@setOnCheckedChangeListener
                }

                b.switchYouTube.tag = "PROGRAMMATIC"
                b.switchYouTube.isChecked = true
                b.switchYouTube.tag = null

                if (dataManager.isLimitReached()) {
                    themedDialog()
                        .setTitle("Today's Limit Reached")
                        .setMessage("You have completed your daily scroll budget today!\n\nProtection stays active until tomorrow at midnight (00:00).")
                        .setPositiveButton("I'll Respect My Limit", null)
                        .show()
                } else {
                    themedDialog()
                        .setTitle("Anti-Doomscroll Cooling-Off")
                        .setMessage("Turning off protection for YouTube Shorts cannot be done instantly during an active day.\n\nSchedule turning off protection starting tomorrow at midnight (00:00)?")
                        .setPositiveButton("Schedule for Tomorrow") { _, _ ->
                            dataManager.pendingDisableYouTube = true
                            Toast.makeText(this, "Protection stays active today and will turn off tomorrow at midnight.", Toast.LENGTH_LONG).show()
                        }
                        .setNegativeButton("Keep Active Today", null)
                        .show()
                }
            }
        }

        b.switchYouTubeAllVideos.setOnCheckedChangeListener { _, isChecked ->
            if (b.switchYouTubeAllVideos.tag == "PROGRAMMATIC") return@setOnCheckedChangeListener
            if (!isChecked && checkGuardianLocked()) {
                b.switchYouTubeAllVideos.tag = "PROGRAMMATIC"
                b.switchYouTubeAllVideos.isChecked = true
                b.switchYouTubeAllVideos.tag = null
                return@setOnCheckedChangeListener
            }
            dataManager.isYouTubeAllVideosEnabled = isChecked
            val msg = if (isChecked) "YouTube protection set to entire app (feeds & videos)." else "YouTube protection set to Shorts only."
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }

        b.switchSnapchat.setOnCheckedChangeListener { _, isChecked ->
            if (b.switchSnapchat.tag == "PROGRAMMATIC") return@setOnCheckedChangeListener
            if (isChecked) {
                dataManager.isSnapchatMonitored = true
                dataManager.pendingDisableSnapchat = false
                Toast.makeText(this, "Snapchat Spotlight protection active.", Toast.LENGTH_SHORT).show()
            } else {
                if (checkGuardianLocked()) {
                    b.switchSnapchat.tag = "PROGRAMMATIC"
                    b.switchSnapchat.isChecked = true
                    b.switchSnapchat.tag = null
                    return@setOnCheckedChangeListener
                }
                if (dataManager.isMaintenanceModeActive()) {
                    dataManager.isSnapchatMonitored = false
                    dataManager.pendingDisableSnapchat = false
                    Toast.makeText(this, "Snapchat Spotlight monitoring disabled by Guardian.", Toast.LENGTH_SHORT).show()
                    return@setOnCheckedChangeListener
                }

                b.switchSnapchat.tag = "PROGRAMMATIC"
                b.switchSnapchat.isChecked = true
                b.switchSnapchat.tag = null

                if (dataManager.isLimitReached()) {
                    themedDialog()
                        .setTitle("Today's Limit Reached")
                        .setMessage("You have completed your daily scroll budget today!\n\nProtection stays active until tomorrow at midnight (00:00).")
                        .setPositiveButton("I'll Respect My Limit", null)
                        .show()
                } else {
                    themedDialog()
                        .setTitle("Anti-Doomscroll Cooling-Off")
                        .setMessage("Turning off protection for Snapchat Spotlight cannot be done instantly during an active day.\n\nSchedule turning off protection starting tomorrow at midnight (00:00)?")
                        .setPositiveButton("Schedule for Tomorrow") { _, _ ->
                            dataManager.pendingDisableSnapchat = true
                            Toast.makeText(this, "Protection stays active today and will turn off tomorrow at midnight.", Toast.LENGTH_LONG).show()
                        }
                        .setNegativeButton("Keep Active Today", null)
                        .show()
                }
            }
        }

        b.switchFacebook.setOnCheckedChangeListener { _, isChecked ->
            if (b.switchFacebook.tag == "PROGRAMMATIC") return@setOnCheckedChangeListener
            if (isChecked) {
                dataManager.isFacebookMonitored = true
                dataManager.pendingDisableFacebook = false
                Toast.makeText(this, "Facebook Reels protection active.", Toast.LENGTH_SHORT).show()
            } else {
                if (checkGuardianLocked()) {
                    b.switchFacebook.tag = "PROGRAMMATIC"
                    b.switchFacebook.isChecked = true
                    b.switchFacebook.tag = null
                    return@setOnCheckedChangeListener
                }
                if (dataManager.isMaintenanceModeActive()) {
                    dataManager.isFacebookMonitored = false
                    dataManager.pendingDisableFacebook = false
                    Toast.makeText(this, "Facebook Reels monitoring disabled by Guardian.", Toast.LENGTH_SHORT).show()
                    return@setOnCheckedChangeListener
                }

                b.switchFacebook.tag = "PROGRAMMATIC"
                b.switchFacebook.isChecked = true
                b.switchFacebook.tag = null

                if (dataManager.isLimitReached()) {
                    themedDialog()
                        .setTitle("Today's Limit Reached")
                        .setMessage("You have completed your daily scroll budget today!\n\nProtection stays active until tomorrow at midnight (00:00).")
                        .setPositiveButton("I'll Respect My Limit", null)
                        .show()
                } else {
                    themedDialog()
                        .setTitle("Anti-Doomscroll Cooling-Off")
                        .setMessage("Turning off protection for Facebook Reels cannot be done instantly during an active day.\n\nSchedule turning off protection starting tomorrow at midnight (00:00)?")
                        .setPositiveButton("Schedule for Tomorrow") { _, _ ->
                            dataManager.pendingDisableFacebook = true
                            Toast.makeText(this, "Protection stays active today and will turn off tomorrow at midnight.", Toast.LENGTH_LONG).show()
                        }
                        .setNegativeButton("Keep Active Today", null)
                        .show()
                }
            }
        }

        b.btnConfigInstagram.setOnClickListener { showAppRuleDialog(ScrollDataManager.PKG_INSTAGRAM) }
        b.btnConfigYouTube.setOnClickListener { showAppRuleDialog(ScrollDataManager.PKG_YOUTUBE) }
        b.btnConfigSnapchat.setOnClickListener { showAppRuleDialog(ScrollDataManager.PKG_SNAPCHAT) }
        b.btnConfigFacebook.setOnClickListener { showAppRuleDialog(ScrollDataManager.PKG_FACEBOOK) }
    }

    private fun selectDarkCat(theme: String) {
        val wasPreviewing = (previewedTheme == theme)
        previewedTheme = theme
        updateDarkModeCatUI()

        val isUnlocked = dataManager.isThemeUnlocked(theme)
        val breedName = getBreedDisplayName(theme)
        if (isUnlocked) {
            dataManager.kittyTheme = theme
            Toast.makeText(this, "$breedName equipped!", Toast.LENGTH_SHORT).show()
            updateDashboard()
        } else {
            if (wasPreviewing) {
                showPaywallDialog(BillingManager.PRODUCT_COSMETIC_PACK)
            } else {
                Toast.makeText(this, "Previewing $breedName. Tap again or tap 'Unlock breeds' to unlock!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun updateDarkDashboard(count: Int, max: Int, pct: Float) {
        val b = bindingDark ?: return
        b.tvScrollCount.text = count.toString()
        b.tvScrollLimit.text = "/ $max reels"

        val pctInt = (pct * 100).toInt()
        b.tvPercentDown.text = "$pctInt% down"
        b.tvCurrentLimitLabel.text = capLabel(dataManager.maxDailyScrolls)
        updateStreakBadge(b.tvStreakBadge, upper = true)
        b.segmentedProgressBar.setProgress(pct)
        b.segmentedProgressBar.filledColor = getColor(R.color.pixel_dark_awning_yellow)
        b.segmentedProgressBar.emptyColor = getColor(R.color.pixel_dark_tally_empty)
    }

    private fun updateDarkPermissions(isAccessibilityEnabled: Boolean, isOverlayEnabled: Boolean) {
        val b = bindingDark ?: return
        if (isOverlayEnabled && isAccessibilityEnabled) {
            b.tvHeaderStatus.text = "ON GUARD"
            b.tvHeaderStatus.setTextColor(getColor(R.color.pixel_dark_awning_yellow))
            b.badgeHeaderStatus.setBackgroundResource(R.drawable.bg_pixel_dark_badge_onguard)
            b.cardPermissionFloater.visibility = View.GONE
        } else {
            b.tvHeaderStatus.text = "! SETUP"
            b.tvHeaderStatus.setTextColor(getColor(R.color.accent_red))
            b.badgeHeaderStatus.setBackgroundResource(R.drawable.bg_pixel_dark_cat_card_selected)
            b.cardPermissionFloater.visibility = View.VISIBLE
        }
    }

    private fun updateDarkModeCatUI() {
        val b = bindingDark ?: return

        // 1. Prominently show previewed cat on the hero card (hanging sprite!)
        b.ivHeroCatPreview.setImageResource(getCatStickerRes(previewedTheme))

        // 2. Personality speech bubble
        b.tvSpeechBubble.text = when (previewedTheme) {
            ScrollDataManager.THEME_TABBY, ScrollDataManager.THEME_BLACK -> "Tabby judges every scroll."
            ScrollDataManager.THEME_SATURN -> "Saturn: nap through the noise."
            ScrollDataManager.THEME_ROLEX -> "Rolex: time is ticking. Put it down."
            ScrollDataManager.THEME_SALMON -> "Salmon: have a fishy alibi!"
            ScrollDataManager.THEME_KATRINA -> "Katrina: knock that reel off the shelf!"
            ScrollDataManager.THEME_CASPER -> "Casper: quietly haunts your feed"
            else -> when {
                dataManager.dailyScrollCount == 0 -> "Clear mind. Go conquer your day."
                dataManager.dailyScrollCount < dataManager.effectiveDailyLimit / 2 -> "Looking good. Keep it mindful."
                !dataManager.isLimitReached() -> "Halfway. I'm watching you."
                else -> "Daily limit reached! Nap o'clock"
            }
        }

        // 3. Highlight previewed card with glowing gold border
        b.cardCatGinger.setBackgroundResource(if (previewedTheme == ScrollDataManager.THEME_GINGER) R.drawable.bg_pixel_dark_cat_card_selected else R.drawable.bg_pixel_dark_cat_card_unselected)
        b.cardCatTabby.setBackgroundResource(if (previewedTheme == ScrollDataManager.THEME_TABBY || previewedTheme == ScrollDataManager.THEME_BLACK) R.drawable.bg_pixel_dark_cat_card_selected else R.drawable.bg_pixel_dark_cat_card_unselected)
        b.cardCatSaturn.setBackgroundResource(if (previewedTheme == ScrollDataManager.THEME_SATURN) R.drawable.bg_pixel_dark_cat_card_selected else R.drawable.bg_pixel_dark_cat_card_unselected)
        b.cardCatRolex.setBackgroundResource(if (previewedTheme == ScrollDataManager.THEME_ROLEX) R.drawable.bg_pixel_dark_cat_card_selected else R.drawable.bg_pixel_dark_cat_card_unselected)
        b.cardCatSalmon.setBackgroundResource(if (previewedTheme == ScrollDataManager.THEME_SALMON) R.drawable.bg_pixel_dark_cat_card_selected else R.drawable.bg_pixel_dark_cat_card_unselected)
        b.cardCatKatrina.setBackgroundResource(if (previewedTheme == ScrollDataManager.THEME_KATRINA) R.drawable.bg_pixel_dark_cat_card_selected else R.drawable.bg_pixel_dark_cat_card_unselected)
        b.cardCatCasper.setBackgroundResource(if (previewedTheme == ScrollDataManager.THEME_CASPER) R.drawable.bg_pixel_dark_cat_card_selected else R.drawable.bg_pixel_dark_cat_card_unselected)
        b.cardCatToni.setBackgroundResource(if (previewedTheme == ScrollDataManager.THEME_TONI) R.drawable.bg_pixel_dark_cat_card_selected else R.drawable.bg_pixel_dark_cat_card_unselected)
        b.cardCatCypher.setBackgroundResource(if (previewedTheme == ScrollDataManager.THEME_CYPHER) R.drawable.bg_pixel_dark_cat_card_selected else R.drawable.bg_pixel_dark_cat_card_unselected)

        // 4. Lock/equipped badge on every card, matching the light theme's cat drawer
        val equippedTheme = dataManager.kittyTheme
        updateDarkCardBadge(b.badgeCatGinger, ScrollDataManager.THEME_GINGER, equippedTheme)
        updateDarkCardBadge(b.badgeCatTabby, ScrollDataManager.THEME_TABBY, equippedTheme)
        updateDarkCardBadge(b.badgeCatSaturn, ScrollDataManager.THEME_SATURN, equippedTheme)
        updateDarkCardBadge(b.badgeCatRolex, ScrollDataManager.THEME_ROLEX, equippedTheme)
        updateDarkCardBadge(b.badgeCatSalmon, ScrollDataManager.THEME_SALMON, equippedTheme)
        updateDarkCardBadge(b.badgeCatKatrina, ScrollDataManager.THEME_KATRINA, equippedTheme)
        updateDarkCardBadge(b.badgeCatCasper, ScrollDataManager.THEME_CASPER, equippedTheme)
        updateDarkCardBadge(b.badgeCatToni, ScrollDataManager.THEME_TONI, equippedTheme)
        updateDarkCardBadge(b.badgeCatCypher, ScrollDataManager.THEME_CYPHER, equippedTheme)
    }

    private fun updateDarkCardBadge(badgeView: ImageView, breedTheme: String, equippedTheme: String) {
        val isEquipped = (breedTheme == equippedTheme)
        val isUnlocked = dataManager.isThemeUnlocked(breedTheme)

        if (isEquipped) {
            badgeView.visibility = View.VISIBLE
            badgeView.setBackgroundResource(R.drawable.bg_pixel_dark_cat_badge_equipped)
            badgeView.setImageResource(R.drawable.ic_check_24)
            badgeView.imageTintList = ColorStateList.valueOf(getColor(R.color.pixel_dark_bg))
        } else if (isUnlocked) {
            badgeView.visibility = View.GONE
        } else {
            badgeView.visibility = View.VISIBLE
            badgeView.setBackgroundResource(R.drawable.bg_pixel_dark_cat_badge_locked)
            badgeView.setImageResource(R.drawable.ic_sec_lock)
            badgeView.imageTintList = ColorStateList.valueOf(getColor(R.color.pixel_dark_ink_bright))
        }
    }

    private fun getCatStickerRes(theme: String): Int = when (theme) {
        ScrollDataManager.THEME_TABBY, ScrollDataManager.THEME_BLACK -> R.drawable.kitty_tabby_sticker
        ScrollDataManager.THEME_SATURN -> R.drawable.kitty_saturn_sticker
        ScrollDataManager.THEME_ROLEX -> R.drawable.kitty_rolex_sticker
        ScrollDataManager.THEME_SALMON -> R.drawable.kitty_salmon_sticker
        ScrollDataManager.THEME_KATRINA -> R.drawable.kitty_katrina_sticker
        ScrollDataManager.THEME_CASPER -> R.drawable.kitty_casper_sticker
        ScrollDataManager.THEME_TONI -> R.drawable.kitty_toni_sticker
        ScrollDataManager.THEME_CYPHER -> R.drawable.kitty_cypher_sticker
        else -> R.drawable.kitty_ginger_sticker
    }

    private fun updateDarkGuardianUI() {
        val b = bindingDark ?: return
        val isUnlocked = dataManager.isMaintenanceModeActive()
        b.llGuardianProtectedSettings.visibility = if (isUnlocked) View.VISIBLE else View.GONE

        if (!dataManager.isGuardianLockEnabled) {
            b.tvGuardianStatus.text = "Locks your settings behind a PIN."
            b.tvGuardianStatus.setTextColor(getColor(R.color.pixel_dark_ink_muted))
            b.btnSetGuardianPin.text = "Set PIN"
            b.btnUnlockGuardian.visibility = View.GONE
            setDarkSettingsLocked(false)
        } else {
            if (isUnlocked) {
                val mins = (dataManager.getRemainingMaintenanceSeconds() / 60) + 1
                b.tvGuardianStatus.text = "Unlocked by Guardian (${mins}m remaining)"
                b.tvGuardianStatus.setTextColor(getColor(R.color.pixel_dark_accent_mint))
                b.btnSetGuardianPin.text = "Change PIN"
                b.btnUnlockGuardian.visibility = View.VISIBLE
                b.btnUnlockGuardian.text = "Lock Now"
                setDarkSettingsLocked(false)
            } else {
                b.tvGuardianStatus.text = "Locked by Guardian PIN"
                b.tvGuardianStatus.setTextColor(getColor(R.color.pixel_dark_awning_yellow))
                b.btnSetGuardianPin.text = "Change PIN"
                b.btnUnlockGuardian.visibility = View.VISIBLE
                b.btnUnlockGuardian.text = "Unlock (5m)"
                setDarkSettingsLocked(true)
            }
        }
    }

    private fun setDarkSettingsLocked(locked: Boolean) {
        val b = bindingDark ?: return
        val alpha = if (locked) 0.55f else 1.0f
        b.etCustomLimit.alpha = alpha
        b.btnSetCustomLimit.alpha = alpha
        b.btnSetCustomLimit.isEnabled = !locked
        b.switchInstagram.alpha = alpha
        b.switchYouTube.alpha = alpha
        b.switchSnapchat.alpha = alpha
        b.switchFacebook.alpha = alpha
    }

    // LIGHT THEME (Sticker Pop - Default) Implementation
    // -------------------------------------------------------------------------
    private fun setupLightMode() {
        val b = bindingLight ?: return
        previewedTheme = dataManager.kittyTheme
        updateThemeChips()
        updateEquipButtonState()
        updateDashboard()

        b.etCustomLimit.setText(dataManager.maxDailyScrolls.toString())
        b.tvCurrentLimitLabel.text = "Active Cap: ${dataManager.maxDailyScrolls} Reels / day"

        b.switchInstagram.tag = "PROGRAMMATIC"
        b.switchInstagram.isChecked = dataManager.isInstagramMonitored
        b.switchInstagram.tag = null

        b.switchYouTube.tag = "PROGRAMMATIC"
        b.switchYouTube.isChecked = dataManager.isYouTubeMonitored
        b.switchYouTube.tag = null

        b.switchYouTubeAllVideos.tag = "PROGRAMMATIC"
        b.switchYouTubeAllVideos.isEnabled = dataManager.isYouTubeMonitored
        b.switchYouTubeAllVideos.isChecked = dataManager.isYouTubeAllVideosEnabled
        b.switchYouTubeAllVideos.tag = null

        b.switchSnapchat.tag = "PROGRAMMATIC"
        b.switchSnapchat.isChecked = dataManager.isSnapchatMonitored
        b.switchSnapchat.tag = null

        b.switchFacebook.tag = "PROGRAMMATIC"
        b.switchFacebook.isChecked = dataManager.isFacebookMonitored
        b.switchFacebook.tag = null

        // Live authentic Kitty Curtain in hero preview card
        b.heroCurtainView.previewMode = true
        b.heroCurtainView.catHorizontalBias = 0.80f
        b.heroCurtainView.cornerRadius = resources.displayMetrics.density * 26f
        b.heroCurtainView.applyTheme(previewedTheme)
        b.heroCurtainView.setDropPercentage(0.42f, animate = false)
        b.heroCurtainView.setOnClickListener {
            // Little playful tug animation
            b.heroCurtainView.setDropPercentage(0.48f, animate = true)
            handler.postDelayed({
                b.heroCurtainView.setDropPercentage(0.42f, animate = true)
            }, 300)
        }

        b.btnOpenCatDrawer.setOnClickListener { showCatDrawerSheet() }

        b.badgeHeaderStatus.setOnClickListener { showPermissionSetupDialog() }
        b.btnMenu.setOnClickListener { showMainMenuSheet() }

        b.cardPermissionFloater.setOnClickListener { showPermissionSetupDialog() }
        b.btnEnablePermissionsFloater.setOnClickListener { showPermissionSetupDialog() }
        b.tvStreakBadge.setOnClickListener { showStreakDialog() }

        b.btnViewProgress.setOnClickListener {
            ProgressHistoryBottomSheetDialog.newInstance()
                .show(supportFragmentManager, ProgressHistoryBottomSheetDialog.TAG)
        }

        b.btnSetCustomLimit.setOnClickListener {
            val textLimit = b.etCustomLimit.text?.toString()?.trim() ?: ""
            val parsed = textLimit.toIntOrNull()
            if (parsed == null) {
                Toast.makeText(this, "Please type a valid number of reels.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            attemptChangeDailyLimit(parsed)
        }

                b.switchInstagram.setOnCheckedChangeListener { _, isChecked ->
            if (b.switchInstagram.tag == "PROGRAMMATIC") return@setOnCheckedChangeListener
            if (isChecked) {
                dataManager.isInstagramMonitored = true
                dataManager.pendingDisableInstagram = false
                Toast.makeText(this, "Instagram Reels protection active.", Toast.LENGTH_SHORT).show()
            } else {
                if (checkGuardianLocked()) {
                    b.switchInstagram.tag = "PROGRAMMATIC"
                    b.switchInstagram.isChecked = true
                    b.switchInstagram.tag = null
                    return@setOnCheckedChangeListener
                }
                if (dataManager.isMaintenanceModeActive()) {
                    dataManager.isInstagramMonitored = false
                    dataManager.pendingDisableInstagram = false
                    Toast.makeText(this, "Instagram monitoring disabled by Guardian.", Toast.LENGTH_SHORT).show()
                    return@setOnCheckedChangeListener
                }

                // Solo mode: Revert switch back to ON and offer cooling-off schedule
                b.switchInstagram.tag = "PROGRAMMATIC"
                b.switchInstagram.isChecked = true
                b.switchInstagram.tag = null

                if (dataManager.isLimitReached()) {
                    themedDialog()
                        .setTitle("Today's Limit Reached")
                        .setMessage("You have completed your daily scroll budget today!\n\nTo break compulsive doomscrolling loops, you cannot turn off app protection to bypass the curtain. Protection stays active until tomorrow at midnight (00:00).")
                        .setPositiveButton("I'll Respect My Limit", null)
                        .show()
                } else {
                    themedDialog()
                        .setTitle("Anti-Doomscroll Cooling-Off")
                        .setMessage("To stop impulsive binge scrolling, turning off protection for Instagram cannot be done instantly during an active day.\n\nWould you like to schedule turning off protection starting tomorrow at midnight (00:00)?")
                        .setPositiveButton("Schedule for Tomorrow") { _, _ ->
                            dataManager.pendingDisableInstagram = true
                            Toast.makeText(this, "Protection stays active today and will turn off tomorrow at midnight.", Toast.LENGTH_LONG).show()
                        }
                        .setNegativeButton("Keep Active Today", null)
                        .show()
                }
            }
        }

        b.switchYouTube.setOnCheckedChangeListener { _, isChecked ->
            if (b.switchYouTube.tag == "PROGRAMMATIC") return@setOnCheckedChangeListener
            if (isChecked) {
                dataManager.isYouTubeMonitored = true
                dataManager.pendingDisableYouTube = false
                b.switchYouTubeAllVideos.isEnabled = true
                Toast.makeText(this, "YouTube Shorts protection active.", Toast.LENGTH_SHORT).show()
            } else {
                if (checkGuardianLocked()) {
                    b.switchYouTube.tag = "PROGRAMMATIC"
                    b.switchYouTube.isChecked = true
                    b.switchYouTube.tag = null
                    return@setOnCheckedChangeListener
                }
                if (dataManager.isMaintenanceModeActive()) {
                    dataManager.isYouTubeMonitored = false
                    dataManager.pendingDisableYouTube = false
                    b.switchYouTubeAllVideos.isEnabled = false
                    Toast.makeText(this, "YouTube monitoring disabled by Guardian.", Toast.LENGTH_SHORT).show()
                    return@setOnCheckedChangeListener
                }

                // Solo mode: Revert switch back to ON and offer cooling-off schedule
                b.switchYouTube.tag = "PROGRAMMATIC"
                b.switchYouTube.isChecked = true
                b.switchYouTube.tag = null

                if (dataManager.isLimitReached()) {
                    themedDialog()
                        .setTitle("Today's Limit Reached")
                        .setMessage("You have completed your daily scroll budget today!\n\nTo break compulsive doomscrolling loops, you cannot turn off app protection to bypass the curtain. Protection stays active until tomorrow at midnight (00:00).")
                        .setPositiveButton("I'll Respect My Limit", null)
                        .show()
                } else {
                    themedDialog()
                        .setTitle("Anti-Doomscroll Cooling-Off")
                        .setMessage("To stop impulsive binge scrolling, turning off protection for YouTube cannot be done instantly during an active day.\n\nWould you like to schedule turning off protection starting tomorrow at midnight (00:00)?")
                        .setPositiveButton("Schedule for Tomorrow") { _, _ ->
                            dataManager.pendingDisableYouTube = true
                            Toast.makeText(this, "Protection stays active today and will turn off tomorrow at midnight.", Toast.LENGTH_LONG).show()
                        }
                        .setNegativeButton("Keep Active Today", null)
                        .show()
                }
            }
        }

        b.switchYouTubeAllVideos.setOnCheckedChangeListener { _, isChecked ->
            if (b.switchYouTubeAllVideos.tag == "PROGRAMMATIC") return@setOnCheckedChangeListener
            if (!isChecked && checkGuardianLocked()) {
                b.switchYouTubeAllVideos.tag = "PROGRAMMATIC"
                b.switchYouTubeAllVideos.isChecked = true
                b.switchYouTubeAllVideos.tag = null
                return@setOnCheckedChangeListener
            }
            dataManager.isYouTubeAllVideosEnabled = isChecked
            val msg = if (isChecked) "YouTube protection set to entire app (feeds & videos)." else "YouTube protection set to Shorts only."
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }

        b.switchSnapchat.setOnCheckedChangeListener { _, isChecked ->
            if (b.switchSnapchat.tag == "PROGRAMMATIC") return@setOnCheckedChangeListener
            if (isChecked) {
                dataManager.isSnapchatMonitored = true
                dataManager.pendingDisableSnapchat = false
                Toast.makeText(this, "Snapchat Spotlight protection active.", Toast.LENGTH_SHORT).show()
            } else {
                if (checkGuardianLocked()) {
                    b.switchSnapchat.tag = "PROGRAMMATIC"
                    b.switchSnapchat.isChecked = true
                    b.switchSnapchat.tag = null
                    return@setOnCheckedChangeListener
                }
                if (dataManager.isMaintenanceModeActive()) {
                    dataManager.isSnapchatMonitored = false
                    dataManager.pendingDisableSnapchat = false
                    Toast.makeText(this, "Snapchat monitoring disabled by Guardian.", Toast.LENGTH_SHORT).show()
                    return@setOnCheckedChangeListener
                }

                b.switchSnapchat.tag = "PROGRAMMATIC"
                b.switchSnapchat.isChecked = true
                b.switchSnapchat.tag = null

                if (dataManager.isLimitReached()) {
                    themedDialog()
                        .setTitle("Today's Limit Reached")
                        .setMessage("You have completed your daily scroll budget today!\n\nTo break compulsive doomscrolling loops, you cannot turn off app protection to bypass the curtain. Protection stays active until tomorrow at midnight (00:00).")
                        .setPositiveButton("I'll Respect My Limit", null)
                        .show()
                } else {
                    themedDialog()
                        .setTitle("Anti-Doomscroll Cooling-Off")
                        .setMessage("To stop impulsive binge scrolling, turning off protection for Snapchat Spotlight cannot be done instantly during an active day.\n\nWould you like to schedule turning off protection starting tomorrow at midnight (00:00)?")
                        .setPositiveButton("Schedule for Tomorrow") { _, _ ->
                            dataManager.pendingDisableSnapchat = true
                            Toast.makeText(this, "Protection stays active today and will turn off tomorrow at midnight.", Toast.LENGTH_LONG).show()
                        }
                        .setNegativeButton("Keep Active Today", null)
                        .show()
                }
            }
        }

        b.switchFacebook.setOnCheckedChangeListener { _, isChecked ->
            if (b.switchFacebook.tag == "PROGRAMMATIC") return@setOnCheckedChangeListener
            if (isChecked) {
                dataManager.isFacebookMonitored = true
                dataManager.pendingDisableFacebook = false
                Toast.makeText(this, "Facebook Reels protection active.", Toast.LENGTH_SHORT).show()
            } else {
                if (checkGuardianLocked()) {
                    b.switchFacebook.tag = "PROGRAMMATIC"
                    b.switchFacebook.isChecked = true
                    b.switchFacebook.tag = null
                    return@setOnCheckedChangeListener
                }
                if (dataManager.isMaintenanceModeActive()) {
                    dataManager.isFacebookMonitored = false
                    dataManager.pendingDisableFacebook = false
                    Toast.makeText(this, "Facebook monitoring disabled by Guardian.", Toast.LENGTH_SHORT).show()
                    return@setOnCheckedChangeListener
                }

                b.switchFacebook.tag = "PROGRAMMATIC"
                b.switchFacebook.isChecked = true
                b.switchFacebook.tag = null

                if (dataManager.isLimitReached()) {
                    themedDialog()
                        .setTitle("Today's Limit Reached")
                        .setMessage("You have completed your daily scroll budget today!\n\nTo break compulsive doomscrolling loops, you cannot turn off app protection to bypass the curtain. Protection stays active until tomorrow at midnight (00:00).")
                        .setPositiveButton("I'll Respect My Limit", null)
                        .show()
                } else {
                    themedDialog()
                        .setTitle("Anti-Doomscroll Cooling-Off")
                        .setMessage("To stop impulsive binge scrolling, turning off protection for Facebook Reels cannot be done instantly during an active day.\n\nWould you like to schedule turning off protection starting tomorrow at midnight (00:00)?")
                        .setPositiveButton("Schedule for Tomorrow") { _, _ ->
                            dataManager.pendingDisableFacebook = true
                            Toast.makeText(this, "Protection stays active today and will turn off tomorrow at midnight.", Toast.LENGTH_LONG).show()
                        }
                        .setNegativeButton("Keep Active Today", null)
                        .show()
                }
            }
        }

        b.btnGuardianResetToday.setOnClickListener {
            sendBroadcast(Intent(com.antiscroller.kitty.service.KittyAccessibilityService.ACTION_RESET_REELS).setPackage(packageName))
            dataManager.resetDailyCount()
            dataManager.resetAppUsage()
            updateDashboard()
            Toast.makeText(this, "Today's scroll counter reset to 0.", Toast.LENGTH_SHORT).show()
        }

        b.btnConfigInstagram.setOnClickListener { showAppRuleDialog(ScrollDataManager.PKG_INSTAGRAM) }
        b.btnConfigYouTube.setOnClickListener { showAppRuleDialog(ScrollDataManager.PKG_YOUTUBE) }
        b.btnConfigSnapchat.setOnClickListener { showAppRuleDialog(ScrollDataManager.PKG_SNAPCHAT) }
        b.btnConfigFacebook.setOnClickListener { showAppRuleDialog(ScrollDataManager.PKG_FACEBOOK) }

        b.btnSetGuardianPin.setOnClickListener {
            if (!dataManager.isGuardianLockEnabled) {
                showSetPinDialog()
            } else if (dataManager.isMaintenanceModeActive()) {
                dataManager.lockMaintenanceNow()
                updateGuardianUI()
                Toast.makeText(this, "Settings locked now.", Toast.LENGTH_SHORT).show()
            } else {
                showUnlockPinDialog()
            }
        }

        b.btnConfigGuardianEndpoint.setOnClickListener {
            showGuardianRoleChooserDialog()
        }
        b.btnGuardianPairAnother.setOnClickListener {
            showPairChildPhoneDialog()
        }
        b.btnSendTestGuardianAlert.setOnClickListener {
            sendTestGuardianAlert()
        }
        b.btnUnlinkGuardianChild.setOnClickListener {
            showUnlinkFromGuardianDialog()
        }

        setupStrictModeSwitch(b.switchStrictMode)

        b.btnUnlockCosmeticsBanner.setOnClickListener {
            showPaywallDialog()
        }

        // Cat Card clicks in 3x2 grid
        b.cardCatGinger.setOnClickListener { selectLightCat(ScrollDataManager.THEME_GINGER) }
        b.cardCatTabby.setOnClickListener { selectLightCat(ScrollDataManager.THEME_TABBY) }
        b.cardCatSaturn.setOnClickListener { selectLightCat(ScrollDataManager.THEME_SATURN) }
        b.cardCatRolex.setOnClickListener { selectLightCat(ScrollDataManager.THEME_ROLEX) }
        b.cardCatSalmon.setOnClickListener { selectLightCat(ScrollDataManager.THEME_SALMON) }
        b.cardCatKatrina.setOnClickListener { selectLightCat(ScrollDataManager.THEME_KATRINA) }
        b.cardCatCasper.setOnClickListener { selectLightCat(ScrollDataManager.THEME_CASPER) }
        b.cardCatToni.setOnClickListener { selectLightCat(ScrollDataManager.THEME_TONI) }
        b.cardCatCypher.setOnClickListener { selectLightCat(ScrollDataManager.THEME_CYPHER) }

        b.btnEquipOrUnlock.setOnClickListener {
            val isEquipped = (previewedTheme == dataManager.kittyTheme)
            val isUnlocked = dataManager.isThemeUnlocked(previewedTheme)
            val breedName = getBreedDisplayName(previewedTheme)
            if (isEquipped) {
                Toast.makeText(this, "$breedName is already on duty!", Toast.LENGTH_SHORT).show()
            } else if (isUnlocked) {
                dataManager.kittyTheme = previewedTheme
                Toast.makeText(this, "$breedName equipped!", Toast.LENGTH_SHORT).show()
                updateThemeChips()
                updateEquipButtonState()
            } else {
                showPaywallDialog()
            }
        }
    }

    private fun selectLightCat(theme: String) {
        previewedTheme = theme
        updateThemeChips()
        updateEquipButtonState()
    }

    private fun updateLightDashboard(count: Int, max: Int, pct: Float) {
        val b = bindingLight ?: return
        b.tvScrollCount.text = count.toString()
        b.tvMaxScrolls.text = "/ $max"
        b.tvDropPercentage.text = "${(pct * 100).toInt()}% covered"

        val remaining = (max - count).coerceAtLeast(0)
        b.tvSpeechBubble.text = when {
            count == 0 -> "A fresh day! Ready when you are."
            remaining > 0 -> "$remaining left, then it's nap o'clock!"
            else -> "All $max reels watched! Nap o'clock"
        }

        b.frameProgressContainer.post {
            val containerWidth = b.frameProgressContainer.width
            val progressFraction = (count.toFloat() / max.toFloat()).coerceIn(0f, 1f)
            val fillWidth = (containerWidth * progressFraction).toInt()
            val lp = b.viewStickerProgressFill.layoutParams
            lp.width = fillWidth
            b.viewStickerProgressFill.layoutParams = lp
        }

        b.tvCurrentLimitLabel.text = capLabel(dataManager.maxDailyScrolls)
        updateStreakBadge(b.tvStreakBadge, upper = false)

        val baseLimit = dataManager.maxDailyScrolls
        val currentInput = b.etCustomLimit.text?.toString()?.trim()
        if (currentInput.isNullOrEmpty() || currentInput.toIntOrNull() != baseLimit) {
            b.etCustomLimit.setText(baseLimit.toString())
        }
    }

    private fun updateLightPermissions(isAccessibilityEnabled: Boolean, isOverlayEnabled: Boolean) {
        val b = bindingLight ?: return
        if (isOverlayEnabled && isAccessibilityEnabled) {
            b.badgeHeaderStatus.setBackgroundResource(skin(R.drawable.bg_sticker_active_pill))
            b.dotHeaderStatus.setBackgroundResource(skin(R.drawable.dot_green))
            b.tvHeaderStatus.text = "Active"
            b.tvHeaderStatus.setTextColor(getColor(skin(R.color.sticker_ink)))
            b.cardPermissionFloater.visibility = View.GONE
        } else {
            b.badgeHeaderStatus.setBackgroundResource(skin(R.drawable.bg_sticker_circle_btn_yellow))
            b.dotHeaderStatus.setBackgroundResource(skin(R.drawable.dot_orange))
            b.tvHeaderStatus.text = "Setup"
            b.tvHeaderStatus.setTextColor(getColor(skin(R.color.sticker_ink)))
            b.cardPermissionFloater.visibility = View.VISIBLE
        }
    }

    /** Clawse twin of a Sticker Pop color or drawable (same name with "sticker" swapped for "calm"); other themes pass through. */
    private fun skin(id: Int): Int {
        if (!isCalm) return id
        val twin = when (id) {
            R.drawable.dot_green -> R.drawable.bg_calm_dot_on
            R.drawable.dot_orange -> R.drawable.bg_calm_dot_off
            else -> resources.getIdentifier(
                resources.getResourceEntryName(id).replace("sticker", "calm"), resources.getResourceTypeName(id), packageName)
        }
        return if (twin != 0) twin else id
    }

    private fun updateLightModeCatUI() {
        val b = bindingLight ?: return
        val isUnlocked = dataManager.isCosmeticPackUnlocked
        b.btnUnlockCosmeticsBanner.visibility = if (isUnlocked) View.GONE else View.VISIBLE

        b.heroCurtainView.applyTheme(previewedTheme)
        b.heroCurtainView.setDropPercentage(0.42f, animate = false)

        val equippedTheme = dataManager.kittyTheme
        updateLightCardBadge(b.badgeCatGinger, ScrollDataManager.THEME_GINGER, equippedTheme)
        updateLightCardBadge(b.badgeCatTabby, ScrollDataManager.THEME_TABBY, equippedTheme)
        updateLightCardBadge(b.badgeCatSaturn, ScrollDataManager.THEME_SATURN, equippedTheme)
        updateLightCardBadge(b.badgeCatRolex, ScrollDataManager.THEME_ROLEX, equippedTheme)
        updateLightCardBadge(b.badgeCatSalmon, ScrollDataManager.THEME_SALMON, equippedTheme)
        updateLightCardBadge(b.badgeCatKatrina, ScrollDataManager.THEME_KATRINA, equippedTheme)
        updateLightCardBadge(b.badgeCatCasper, ScrollDataManager.THEME_CASPER, equippedTheme)
        updateLightCardBadge(b.badgeCatToni, ScrollDataManager.THEME_TONI, equippedTheme)
        updateLightCardBadge(b.badgeCatCypher, ScrollDataManager.THEME_CYPHER, equippedTheme)

        if (isCalm) markCalmCatSelection(b)
        updateLightModeEquipState()
    }

    /** Clawse: the previewed cat's tile gets the ink outline; the rest stay plain. */
    private fun markCalmCatSelection(b: ActivityMainLightBinding) {
        listOf(
            b.cardCatGinger to ScrollDataManager.THEME_GINGER, b.cardCatTabby to ScrollDataManager.THEME_TABBY,
            b.cardCatSaturn to ScrollDataManager.THEME_SATURN, b.cardCatRolex to ScrollDataManager.THEME_ROLEX,
            b.cardCatSalmon to ScrollDataManager.THEME_SALMON, b.cardCatKatrina to ScrollDataManager.THEME_KATRINA,
            b.cardCatCasper to ScrollDataManager.THEME_CASPER, b.cardCatToni to ScrollDataManager.THEME_TONI,
            b.cardCatCypher to ScrollDataManager.THEME_CYPHER,
        ).forEach { (card, theme) ->
            card.setBackgroundResource(if (previewedTheme == theme) R.drawable.bg_calm_cat_selected else R.drawable.bg_calm_card_paper)
        }
    }

    private fun updateLightCardBadge(badgeView: ImageView, breedTheme: String, equippedTheme: String) {
        val isEquipped = (breedTheme == equippedTheme)
        val isUnlocked = dataManager.isThemeUnlocked(breedTheme)

        if (isEquipped) {
            badgeView.visibility = View.VISIBLE
            badgeView.setBackgroundResource(skin(R.drawable.bg_sticker_cat_badge_equipped))
            badgeView.setImageResource(R.drawable.ic_check_24)
            badgeView.imageTintList = ColorStateList.valueOf(getColor(skin(R.color.sticker_mint)))
        } else if (isUnlocked) {
            badgeView.visibility = View.GONE
        } else {
            badgeView.visibility = View.VISIBLE
            badgeView.setBackgroundResource(skin(R.drawable.bg_sticker_cat_badge_locked))
            badgeView.setImageResource(R.drawable.ic_sec_lock)
            badgeView.imageTintList = ColorStateList.valueOf(getColor(skin(R.color.sticker_ink)))
        }
    }

    private fun updateLightModeEquipState() {
        val b = bindingLight ?: return
        val isEquipped = (previewedTheme == dataManager.kittyTheme)
        val isUnlocked = dataManager.isThemeUnlocked(previewedTheme)
        val breedName = getBreedDisplayName(previewedTheme)

        when {
            isEquipped -> {
                b.btnEquipOrUnlock.text = "✓ $breedName's on duty"
                b.btnEquipOrUnlock.alpha = 1.0f
            }
            isUnlocked -> {
                b.btnEquipOrUnlock.text = "Equip $breedName"
                b.btnEquipOrUnlock.alpha = 1.0f
            }
            else -> {
                b.btnEquipOrUnlock.text = "Unlock $breedName"
                b.btnEquipOrUnlock.alpha = 1.0f
            }
        }
    }

    private fun updateLightGuardianUI() {
        val b = bindingLight ?: return
        val isUnlocked = dataManager.isMaintenanceModeActive()
        b.llGuardianProtectedSettings.visibility = if (isUnlocked) View.VISIBLE else View.GONE

        if (!dataManager.isGuardianLockEnabled) {
            b.tvGuardianStatus.text = "Locks your settings behind a PIN."
            b.btnSetGuardianPin.text = "Set up"
            setLightSettingsLocked(false)
        } else {
            if (isUnlocked) {
                val mins = (dataManager.getRemainingMaintenanceSeconds() / 60) + 1
                b.tvGuardianStatus.text = "Unlocked by Parent/Partner (${mins}m remaining)"
                b.btnSetGuardianPin.text = "Lock Now"
                setLightSettingsLocked(false)
            } else {
                b.tvGuardianStatus.text = "Locked by Guardian PIN"
                b.btnSetGuardianPin.text = "Unlock (5m)"
                setLightSettingsLocked(true)
            }
        }
    }

    private fun setLightSettingsLocked(locked: Boolean) {
        val b = bindingLight ?: return
        val alpha = if (locked) 0.55f else 1.0f
        b.etCustomLimit.alpha = alpha
        b.btnSetCustomLimit.alpha = alpha
        b.btnSetCustomLimit.isEnabled = !locked
        b.switchInstagram.alpha = alpha
        b.switchYouTube.alpha = alpha
        b.switchSnapchat.alpha = alpha
        b.switchFacebook.alpha = alpha
    }

    private fun showThemeSelectionDialog() {
        val layoutRes = themedLayout(this, R.layout.dialog_theme_picker_light, R.layout.dialog_theme_picker)
        val dialogView = layoutInflater.inflate(layoutRes, null)
        val currentTheme = dataManager.getUiTheme()
        val dialog = themedDialog().setView(dialogView).create()
        applyGlassBlur(dialog)

        dialogView.findViewById<View>(
            when (currentTheme) {
                ScrollDataManager.UI_THEME_CALM_LIGHT -> R.id.ivThemeCheckCalmLight
                ScrollDataManager.UI_THEME_CALM_DARK -> R.id.ivThemeCheckCalmDark
                ScrollDataManager.UI_THEME_LIGHT -> R.id.ivThemeCheckLight
                else -> R.id.ivThemeCheckDark
            }
        ).visibility = View.VISIBLE

        fun choose(chosenTheme: String) {
            dialog.dismiss()
            dataManager.setUiTheme(chosenTheme)
            if (chosenTheme != currentTheme) recreate()
        }
        dialogView.findViewById<View>(R.id.themeOptionCalmLight).setOnClickListener { choose(ScrollDataManager.UI_THEME_CALM_LIGHT) }
        dialogView.findViewById<View>(R.id.themeOptionCalmDark).setOnClickListener { choose(ScrollDataManager.UI_THEME_CALM_DARK) }
        dialogView.findViewById<View>(R.id.themeOptionLight).setOnClickListener { choose(ScrollDataManager.UI_THEME_LIGHT) }
        dialogView.findViewById<View>(R.id.themeOptionDark).setOnClickListener { choose(ScrollDataManager.UI_THEME_DARK) }
        dialogView.findViewById<View>(R.id.btnThemeCancel).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    /** Alert dialog styled to the active app theme (cream/ink or dark/amber), never bare Material. */
    private fun themedDialog(): MaterialAlertDialogBuilder =
        MaterialAlertDialogBuilder(this,
            when {
                isCalm -> R.style.ThemeOverlay_Clawse_Dialog_Calm
                isLightMode -> R.style.ThemeOverlay_Clawse_Dialog_Light
                else -> R.style.ThemeOverlay_Clawse_Dialog_Pixel
            })

    private fun checkGuardianLocked(): Boolean {
        if (!dataManager.isLooseningLocked()) return false
        // A linked child phone without a PIN used to fall through to the solo "schedule for tomorrow" paths,
        // so a child could raise the guardian's limits or switch apps off overnight.
        val msg = if (dataManager.isGuardianLockEnabled) {
            "Locked by Guardian PIN. Tap 'Unlock (5m)' in Guardian section to make changes."
        } else {
            "Your guardian manages limits on this phone. They can change them from their Clawse app."
        }
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        return true
    }

    private fun getBreedDisplayName(theme: String): String {
        return when (theme) {
            ScrollDataManager.THEME_TABBY, ScrollDataManager.THEME_BLACK -> "Tabby"
            ScrollDataManager.THEME_SATURN -> "Saturn"
            ScrollDataManager.THEME_ROLEX -> "Rolex"
            ScrollDataManager.THEME_SALMON -> "Salmon"
            ScrollDataManager.THEME_KATRINA -> "Katrina"
            ScrollDataManager.THEME_CASPER -> "Casper"
            ScrollDataManager.THEME_TONI -> "Toni"
            ScrollDataManager.THEME_CYPHER -> "Cypher"
            else -> "Ginger"
        }
    }

    private fun getBreedLoafRes(theme: String): Int = com.antiscroller.kitty.widget.ClawseWidgetProvider.loafRes(theme)


    private fun updateEquipButtonState() {
        if (isLightMode) {
            updateLightModeEquipState()
        }
        // Dark theme shows equip state via the cat-card badges (updateDarkCardBadge),
        // not a dedicated equip button.
    }

    private fun updateThemeChips() {
        if (isLightMode) {
            updateLightModeCatUI()
        } else {
            updateDarkModeCatUI()
        }
        updateEquipButtonState()
    }

    private fun updateGuardianChildModeUI() {
        updateGuardianViews()
    }

    private fun startGuardianLinksListener() {
        guardianLinksListener?.forEach { it.remove() }
        guardianLinksListener = null
        if (dataManager.guardianModeLinkCodes.isNotEmpty()) {
            guardianLinksListener = GuardianLinkManager.listenToGuardianLinks(this) { links ->
                if (isFinishing || isDestroyed) return@listenToGuardianLinks
                updateGuardianViews(links)
            }
        }
    }

    private fun adjustGuardianCardPosition(isGuardianMode: Boolean) {
        val guardianCard = bindingLight?.cardGuardianProtection
            ?: bindingDark?.cardGuardianProtection
            ?: return
        val topContainer = bindingLight?.containerTopGuardian
            ?: bindingDark?.containerTopGuardian
            ?: return
        val bottomContainer = bindingLight?.containerBottomGuardian
            ?: bindingDark?.containerBottomGuardian
            ?: return
        val currentParent = guardianCard.parent as? ViewGroup ?: return

        if (isGuardianMode) {
            if (currentParent != topContainer) {
                currentParent.removeView(guardianCard)
                topContainer.addView(guardianCard)
            }
        } else {
            if (currentParent != bottomContainer) {
                currentParent.removeView(guardianCard)
                bottomContainer.addView(guardianCard)
            }
        }
        // The pixel hero card only has a 6dp top margin, which left the card touching it; make that gap 14dp.
        topContainer.updatePadding(bottom = if (isGuardianMode && !isLightMode) (8 * resources.displayMetrics.density).toInt() else 0)
    }

    private fun updateGuardianViews(links: List<GuardianLinkManager.LinkStatus> = emptyList()) {
        if (links.isNotEmpty()) {
            lastGuardianLinks = links
        }
        val effectiveLinks = if (links.isNotEmpty()) links else lastGuardianLinks
        val isGuardianMode = dataManager.guardianModeLinkCodes.isNotEmpty()
        val isChildMode = dataManager.guardianLinkCode.isNotEmpty()

        adjustGuardianCardPosition(isGuardianMode)

        // Both themes share these ids, so one pass serves either layout. The pixel theme sets titles in caps.
        val root = (bindingLight?.root ?: bindingDark?.root) ?: return
        fun title(text: String) = if (isLightMode) text else text.uppercase()
        val tvTitle = root.findViewById<TextView>(R.id.tvGuardianCardTitle)
        val tvSummary = root.findViewById<TextView>(R.id.tvGuardianEndpointSummary)
        val btnConfig = root.findViewById<TextView>(R.id.btnConfigGuardianEndpoint)
        val btnShowCode = root.findViewById<TextView>(R.id.btnGuardianPairAnother)
        val guardianDetails = root.findViewById<View>(R.id.llGuardianModeDetails)
        val childDetails = root.findViewById<View>(R.id.llChildModeDetails)

        btnShowCode.visibility = View.GONE
        guardianDetails.visibility = View.GONE
        childDetails.visibility = View.GONE
        btnConfig.visibility = if (isGuardianMode) View.GONE else View.VISIBLE

        when {
            isGuardianMode -> {
                val paired = effectiveLinks.firstOrNull { it.isPaired }
                if (paired == null) {
                    val code = dataManager.guardianModeLinkCodes.firstOrNull().orEmpty()
                    tvTitle.text = title("Guardian Mode")
                    tvSummary.text = if (code.isNotEmpty()) "Waiting for a phone to enter ${GuardianLinkManager.formatCode(code)}" else "No phone linked yet."
                    btnShowCode.visibility = View.VISIBLE
                    return
                }
                val seen = paired.lastHeartbeat?.let {
                    DateUtils.getRelativeTimeSpanString(it.time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
                } ?: "never"
                tvTitle.text = title(paired.childDeviceName.ifEmpty { "Child phone" })
                tvSummary.text = statusLine(!paired.isOffline, "${if (paired.isOffline) "Offline" else "Active"} · checked in $seen")
                guardianDetails.visibility = View.VISIBLE

                val count = paired.todayScrollCount
                val limit = if (paired.dailyLimit > 0) paired.dailyLimit else 100
                root.findViewById<TextView>(R.id.tvChildScrollCount).text = "$count of $limit reels today"
                root.findViewById<android.widget.ProgressBar>(R.id.progressChildScroll).progress =
                    ((count.toFloat() / limit) * 100).toInt().coerceIn(0, 100)
                root.findViewById<View>(R.id.tvChildLimitBadge).visibility = if (count >= limit) View.VISIBLE else View.GONE

                root.findViewById<View>(R.id.btnGuardianChildLimit).setOnClickListener {
                    showChangeLimitDialog { newLimit ->
                        GuardianLinkManager.pushChildAppLimits(
                            paired.code, dailyLimit = newLimit,
                            onSuccess = { Toast.makeText(this, "Limit set to $newLimit reels on ${paired.childDeviceName.ifEmpty { "their phone" }}.", Toast.LENGTH_SHORT).show() },
                            onError = { msg -> Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
                        )
                    }
                }
                root.findViewById<View>(R.id.btnGuardianChildReset).setOnClickListener { confirmResetChildToday(paired) }
                root.findViewById<View>(R.id.btnGuardianManageChildLimits).setOnClickListener {
                    showGuardianChildAppChooserDialog(paired)
                }
            }
            isChildMode -> {
                tvTitle.text = title("Protected Phone")
                tvSummary.text = "Linked to guardian ${GuardianLinkManager.formatCode(dataManager.guardianLinkCode)}"
                btnConfig.text = "Change"
                childDetails.visibility = View.VISIBLE
                root.findViewById<TextView>(R.id.tvChildProtectedStatus).text =
                    "● Protected · Scrolling & tamper alerts reporting to guardian."
            }
            else -> {
                tvTitle.text = title("Guardian Alerts")
                tvSummary.text = "A parent or partner gets a ping if Clawse is removed."
                btnConfig.text = "Link"
            }
        }
    }

    private fun confirmResetChildToday(paired: GuardianLinkManager.LinkStatus) {
        val name = paired.childDeviceName.ifEmpty { "their phone" }
        themedDialog()
            .setTitle("Reset today's reels?")
            .setMessage("$name goes back to 0 of ${if (paired.dailyLimit > 0) paired.dailyLimit else 100} reels for the rest of today.")
            .setPositiveButton("Reset") { _, _ ->
                GuardianLinkManager.pushChildAppLimits(
                    paired.code, resetToday = true,
                    onSuccess = { Toast.makeText(this, "Reset sent to $name.", Toast.LENGTH_SHORT).show() },
                    onError = { msg -> Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
                )
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun sendTestGuardianAlert() {
        if (!hasGuardianAlertTarget()) {
            Toast.makeText(this, "Link a guardian phone first!", Toast.LENGTH_SHORT).show()
            return
        }
        Toast.makeText(this, "Sending test alert to guardian...", Toast.LENGTH_SHORT).show()
        GuardianAlertManager.sendAlert(this, GuardianAlertManager.EVENT_SETUP_TEST) { ok, msg ->
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        }
    }

    private fun showUnlinkFromGuardianDialog() {
        // Unlinking used to delete the link silently: the guardian's list just lost the phone.
        if (dataManager.isGuardianLockEnabled && !dataManager.isMaintenanceModeActive()) {
            checkGuardianLocked()
            return
        }
        themedDialog()
            .setTitle("Unlink from Guardian?")
            .setMessage("Your guardian will be told, and this phone will stop reporting scrolling and sending alerts to them.")
            .setPositiveButton("Unlink") { _, _ ->
                val code = dataManager.guardianLinkCode
                if (code.isNotEmpty()) {
                    GuardianLinkManager.unlink(this, code) { ok ->
                        updateGuardianViews()
                        val msg = if (ok) "Unlinked from guardian." else "Couldn't reach your guardian. Connect to the internet and try again."
                        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                    }
                } else {
                    dataManager.guardianLinkCode = ""
                    dataManager.isChildModeEnabled = false
                    updateGuardianViews()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** One status line with a colored dot: green when healthy, red when attention is needed. */
    private fun statusLine(healthy: Boolean, text: String): CharSequence {
        val line = android.text.SpannableStringBuilder("●  $text")
        line.setSpan(
            android.text.style.ForegroundColorSpan(getColor(if (healthy) R.color.accent_green else R.color.accent_red)),
            0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        return line
    }

    private fun hasGuardianAlertTarget(): Boolean =
        dataManager.guardianLinkCode.isNotEmpty() || dataManager.guardianAlertEndpoint.isNotEmpty()

    private fun showGuardianRoleChooserDialog() {
        val layoutRes = themedLayout(this, R.layout.dialog_guardian_role_light, R.layout.dialog_guardian_role)
        val dialogView = layoutInflater.inflate(layoutRes, null)
        val btnGuardian = dialogView.findViewById<View>(R.id.btnRoleGuardian)
        val btnChild = dialogView.findViewById<View>(R.id.btnRoleChild)
        val btnCancel = dialogView.findViewById<View>(R.id.btnCancelRole)

        val dialog = themedDialog()
            .setView(dialogView)
            .create()

        applyGlassBlur(dialog)

        btnGuardian.setOnClickListener {
            dialog.dismiss()
            showPairChildPhoneDialog()
        }

        btnChild.setOnClickListener {
            dialog.dismiss()
            showConfigureGuardianEndpointDialog()
        }

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun showConfigureGuardianEndpointDialog(onSaved: (() -> Unit)? = null) {
        // Views take the dialog's themed context: the activity theme is dark, so its text was white on Sticker Pop paper.
        val builder = themedDialog()
        val ctx = builder.context
        val ink = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSurface, Color.BLACK)
        val inkSoft = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY)
        val font = androidx.core.content.res.ResourcesCompat.getFont(ctx, if (isLightMode) R.font.nunito else R.font.space_grotesk)
        // EditText backgrounds inset their text by about 4dp, so the container is 4dp narrower
        // than the dialog's 24dp text inset and labels add the 4dp back: everything lines up.
        val density = resources.displayMetrics.density
        val inset = (20 * density).toInt()
        val labelInset = (4 * density).toInt()
        val layout = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(inset, (8 * density).toInt(), inset, 0)
        }

        val tvCodeLabel = TextView(ctx).apply {
            text = "Pairing code"
            setTextColor(inkSoft)
            textSize = 12f
            setPadding(labelInset, 0, 0, 0)
        }
        val etCode = EditText(ctx).apply {
            hint = "e.g. ABCD-2345"
            setText(GuardianLinkManager.formatCode(dataManager.guardianLinkCode))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        }

        val tvEpLabel = TextView(ctx).apply {
            text = "Advanced (optional): webhook or ntfy topic"
            setTextColor(inkSoft)
            textSize = 12f
            setPadding(labelInset, (16 * density).toInt(), 0, 0)
        }
        val etEndpoint = EditText(ctx).apply {
            hint = "e.g. my-alerts-topic"
            setText(dataManager.guardianAlertEndpoint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }

        val tvEpWarning = TextView(ctx).apply {
            text = "A bare topic (no https://) posts via the public ntfy.sh service. " +
                "Anyone who guesses or learns that topic name can read the alerts. " +
                "Use a long random topic, or a full webhook URL you control."
            setTextColor(inkSoft)
            textSize = 11f
            setPadding(labelInset, (4 * density).toInt(), 0, 0)
        }

        val tvDeviceLabel = TextView(ctx).apply {
            text = "Name for this phone (shown to the guardian)"
            setTextColor(inkSoft)
            textSize = 12f
            setPadding(labelInset, (16 * density).toInt(), 0, 0)
        }
        val etDeviceName = EditText(ctx).apply {
            hint = "e.g. Timmy's Phone"
            setText(dataManager.childDeviceName)
            inputType = InputType.TYPE_CLASS_TEXT
        }

        listOf(tvCodeLabel, etCode, tvEpLabel, etEndpoint, tvEpWarning, tvDeviceLabel, etDeviceName).forEach { it.typeface = font }
        listOf(etCode, etEndpoint, etDeviceName).forEach { it.setTextColor(ink); it.setHintTextColor(ColorUtils.setAlphaComponent(inkSoft, 0x99)) }

        layout.addView(tvCodeLabel)
        layout.addView(etCode)
        layout.addView(tvDeviceLabel)
        layout.addView(etDeviceName)
        layout.addView(tvEpLabel)
        layout.addView(etEndpoint)
        layout.addView(tvEpWarning)

        builder
            .setTitle("Enter Guardian Code")
            .setMessage("On the parent's or partner's phone, open Clawse, tap Link on Guardian Alerts and choose Guardian's Phone. Type the code it shows here.")
            .setView(layout)
            .setPositiveButton("Save") { _, _ ->
                val ep = etEndpoint.text.toString().trim()
                val dev = etDeviceName.text.toString().trim()
                val code = GuardianLinkManager.normalizeCode(etCode.text.toString())
                dataManager.guardianAlertEndpoint = ep
                if (dev.isNotEmpty()) {
                    dataManager.childDeviceName = dev
                }
                if (code.isEmpty() || code == dataManager.guardianLinkCode) {
                    if (code.isEmpty()) dataManager.guardianLinkCode = ""
                    updateGuardianChildModeUI()
                    onSaved?.invoke()
                    Toast.makeText(this, "Guardian alert configuration saved!", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                Toast.makeText(this, "Linking to guardian phone...", Toast.LENGTH_SHORT).show()
                GuardianLinkManager.claimLink(this, code, dataManager.childDeviceName) { ok, msg ->
                    Toast.makeText(this, if (ok) "$msg" else "Couldn't link: $msg", Toast.LENGTH_LONG).show()
                    updateGuardianChildModeUI()
                    updateGuardianPhoneUI()
                    if (ok) onSaved?.invoke()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun updateGuardianPhoneUI() {
        GuardianLinkManager.loadGuardianLinks(this) { links ->
            if (isFinishing || isDestroyed) return@loadGuardianLinks
            updateGuardianViews(links)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun showPairChildPhoneDialog() {
        requestNotificationPermissionIfNeeded()
        GuardianLinkManager.ensureNotificationChannel(this)

        // Views take the dialog's themed context: the activity theme is dark, so its text was white on Sticker Pop paper.
        val builder = themedDialog()
        val ctx = builder.context
        val ink = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSurface, Color.BLACK)
        val inkSoft = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY)
        val font = androidx.core.content.res.ResourcesCompat.getFont(ctx, if (isLightMode) R.font.nunito else R.font.space_grotesk)
        val density = resources.displayMetrics.density
        val tvInstructions = TextView(ctx).apply {
            text = "Creating a pairing code..."
            setTextColor(inkSoft)
            textSize = 15f
            setLineSpacing(0f, 1.15f)
        }
        val tvCode = TextView(ctx).apply {
            visibility = View.GONE
            gravity = Gravity.CENTER
            setTextColor(ink)
            textSize = 34f
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD)
            letterSpacing = 0.12f
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(ColorUtils.setAlphaComponent(ink, 0x14))
                cornerRadius = 12 * density
            }
            val pad = (16 * density).toInt()
            setPadding(pad, pad, pad, pad)
            contentDescription = "Pairing code. Tap to copy."
        }
        val tvFootnote = TextView(ctx).apply {
            visibility = View.GONE
            text = "Tap the code to copy it. It works for 15 minutes. Keep this screen open until the other phone is linked."
            setTextColor(inkSoft)
            textSize = 13f
            setLineSpacing(0f, 1.15f)
        }
        tvInstructions.typeface = font
        tvFootnote.typeface = font
        val content = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val side = (24 * density).toInt()
            setPadding(side, (8 * density).toInt(), side, 0)
            addView(tvInstructions)
            addView(tvCode, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (16 * density).toInt(); bottomMargin = (16 * density).toInt() })
            addView(tvFootnote)
        }

        val progress = builder
            .setTitle("Pairing Code")
            .setView(content)
            .setNegativeButton("Close", null)
            .show()
        progress.setOnDismissListener {
            pairingListener?.remove()
            pairingListener = null
            updateGuardianPhoneUI()
        }

        GuardianLinkManager.createLink(this, Build.MODEL) { code, error ->
            if (!progress.isShowing) return@createLink
            if (code == null) {
                tvInstructions.text = "Couldn't create a code: $error"
                return@createLink
            }
            val formatted = GuardianLinkManager.formatCode(code)
            updateGuardianViews()
            startGuardianLinksListener()
            tvInstructions.text = "On the phone you want to protect, open Clawse, tap Link on Guardian Alerts, choose Phone to Protect and type this code:"
            tvCode.text = formatted
            tvCode.visibility = View.VISIBLE
            tvFootnote.visibility = View.VISIBLE
            tvCode.setOnClickListener {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Clawse pairing code", formatted))
                Toast.makeText(this, "Code copied", Toast.LENGTH_SHORT).show()
            }
            pairingListener?.remove()
            pairingListener = GuardianLinkManager.watchForPairing(code) { childName ->
                Toast.makeText(this, "Linked to ${childName.ifEmpty { "child phone" }}!", Toast.LENGTH_LONG).show()
                progress.dismiss()
            }
        }
    }

    private fun showUnlinkChildPhoneDialog() {
        GuardianLinkManager.loadGuardianLinks(this) { links ->
            val paired = links.filter { it.isPaired }
            if (paired.isEmpty() || isFinishing || isDestroyed) return@loadGuardianLinks
            val names = paired.map { "${it.childDeviceName.ifEmpty { "Child phone" }} (${GuardianLinkManager.formatCode(it.code)})" }
            themedDialog()
                .setTitle("Unlink which phone?")
                .setItems(names.toTypedArray()) { _, which ->
                    GuardianLinkManager.unlink(this, paired[which].code) { ok ->
                        Toast.makeText(this, if (ok) "Phone unlinked." else "Couldn't unlink. Check your connection.", Toast.LENGTH_SHORT).show()
                        updateGuardianPhoneUI()
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun showPaywallDialog(targetProduct: String? = null) {
        val dialog = PaywallBottomSheetDialog.newInstance(targetProduct)
        dialog.setBillingManager(billingManager)
        dialog.onPurchaseCompletedListener = {
            updateThemeChips()
            updateGuardianChildModeUI()
            updateEquipButtonState()
            if (isPremiumUser()) hideAndDestroyBannerAd()
        }
        dialog.show(supportFragmentManager, PaywallBottomSheetDialog.TAG)
    }

    private fun updateGuardianUI() {
        if (isLightMode) {
            updateLightGuardianUI()
        } else {
            updateDarkGuardianUI()
        }

        if (!dataManager.isGuardianLockEnabled) {
            setSettingsLocked(false)
        } else if (dataManager.isMaintenanceModeActive()) {
            setSettingsLocked(false)
        } else {
            setSettingsLocked(true)
        }
    }

    private fun setSettingsLocked(locked: Boolean) {
        if (isLightMode) {
            setLightSettingsLocked(locked)
        } else {
            setDarkSettingsLocked(locked)
        }
    }

    private fun showSetPinDialog() {
        if (dataManager.isGuardianLockEnabled) {
            showPromptDialog("Enter Current Guardian PIN", isPassword = true) { currentPin ->
                if (dataManager.verifyPin(currentPin)) {
                    showNewPinPromptDialog()
                } else {
                    Toast.makeText(this, wrongPinMessage("Incorrect current PIN!"), Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            showNewPinPromptDialog()
        }
    }

    private fun showNewPinPromptDialog() {
        showPromptDialog("Create 4-Digit Guardian PIN", isPassword = true) { newPin ->
            if (newPin.length >= 4) {
                dataManager.setGuardianPin(newPin)
                dataManager.unlockMaintenance(5)
                updateGuardianUI()
                updateStrictModeUI()
                Toast.makeText(this, "Guardian PIN set! Settings & uninstallation are now protected.", Toast.LENGTH_LONG).show()
                requestDeviceAdmin()
            } else {
                Toast.makeText(this, "PIN must be at least 4 digits!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showUnlockPinDialog() {
        showPromptDialog("Enter Guardian Security PIN", isPassword = true) { inputPin ->
            if (dataManager.verifyPin(inputPin)) {
                dataManager.unlockMaintenance(5)
                updateGuardianUI()
                Toast.makeText(this, "Settings unlocked for 5 minutes.", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, wrongPinMessage("Incorrect PIN!"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun wrongPinMessage(incorrect: String): String {
        val lockedSeconds = dataManager.getPinLockoutRemainingSeconds()
        return if (lockedSeconds > 0) "Too many wrong PINs. Try again in ${lockedSeconds}s." else incorrect
    }

    private fun showPromptDialog(title: String, isPassword: Boolean, onConfirmed: (String) -> Unit) {
        // Views take the dialog's themed context: the activity theme is dark, so its text was white on Sticker Pop paper.
        val builder = themedDialog()
        val ctx = builder.context
        val ink = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSurface, Color.BLACK)
        val input = EditText(ctx).apply {
            inputType = if (isPassword) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD else InputType.TYPE_CLASS_TEXT
            maxLines = 1
            gravity = Gravity.CENTER
            textSize = 22f
            setPadding(40, 40, 40, 40)
            setTextColor(ink)
        }

        builder
            .setTitle(title)
            .setView(input)
            .setPositiveButton("Confirm") { _, _ ->
                onConfirmed(input.text.toString().trim())
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun updateDashboard() {
        dataManager.checkAndPerformMidnightReset()
        val count = dataManager.dailyScrollCount
        val max = dataManager.effectiveDailyLimit
        val screenHeight = resources.displayMetrics.heightPixels
        val pct = dataManager.getDropPercentage(screenHeight)

        if (isLightMode) {
            updateLightDashboard(count, max, pct)
        } else {
            updateDarkDashboard(count, max, pct)
        }
    }

    private fun attemptChangeDailyLimit(newLimit: Int) {
        if (checkGuardianLocked()) return

        val currentLimit = dataManager.maxDailyScrolls

        if (newLimit < 5) {
            Toast.makeText(this, "Minimum allowed limit is 5 reels.", Toast.LENGTH_SHORT).show()
            updateDashboard()
            return
        }

        if (newLimit == currentLimit) {
            Toast.makeText(this, "Daily limit is already $newLimit reels.", Toast.LENGTH_SHORT).show()
            return
        }

        // Tightening/reducing the limit is always allowed immediately
        if (newLimit < currentLimit) {
            dataManager.maxDailyScrolls = newLimit
            dataManager.pendingMaxDailyScrolls = 0
            updateDashboard()
            Toast.makeText(this, "Daily limit tightened to $newLimit reels!", Toast.LENGTH_SHORT).show()
            return
        }

        // Guardian unlocked (maintenance mode): immediate increase
        if (dataManager.isMaintenanceModeActive()) {
            dataManager.maxDailyScrolls = newLimit
            dataManager.pendingMaxDailyScrolls = 0
            updateDashboard()
            Toast.makeText(this, "Daily limit updated to $newLimit reels by Guardian.", Toast.LENGTH_SHORT).show()
            return
        }

        // Solo Mode: Enforce 24-hour cooling-off (scheduled for tomorrow at midnight)
        val isReached = dataManager.isLimitReached()
        val title = if (isReached) "Today's Limit Reached" else "24-Hour Cooling-Off"
        val message = if (isReached) {
            "You have already reached your limit of $currentLimit reels today!\n\nTo break the compulsive doomscrolling habit, you cannot increase your cap today.\n\nWould you like to schedule this increase ($newLimit reels) to take effect tomorrow at midnight (00:00)?"
        } else {
            "To prevent impulsive binge scrolling, increasing your cap from $currentLimit to $newLimit reels takes effect tomorrow at midnight (00:00).\n\nTightening your limit is always applied immediately.\n\nSchedule this limit increase for tomorrow?"
        }

        themedDialog()
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("Schedule for Tomorrow ($newLimit Reels)") { _, _ ->
                dataManager.pendingMaxDailyScrolls = newLimit
                updateDashboard()
                Toast.makeText(
                    this,
                    "Scheduled: Daily limit will increase to $newLimit reels tomorrow at midnight.",
                    Toast.LENGTH_LONG
                ).show()
            }
            .setNegativeButton("Keep Today's Cap ($currentLimit)", null)
            .show()
    }

    data class OnboardingSlide(
        val imageRes: Int,
        val title: String,
        val description: String
    )

    private var onboardingDialog: AlertDialog? = null

    private fun showOnboardingCarousel(canDismiss: Boolean = false) {
        if (onboardingDialog?.isShowing == true) return

        val slides = listOf(
            OnboardingSlide(
                imageRes = R.mipmap.ic_kitty_launcher,
                title = "Meet Clawse",
                description = "A mindful focus companion that quietly watches over your scrolling so you enjoy Reels and Shorts without losing hours."
            ),
            OnboardingSlide(
                imageRes = R.drawable.kitty_ginger_loaf,
                title = "The Kitty Curtain",
                description = "As you scroll Reels and Shorts, an animated kitten slowly lowers a curtain. When your daily budget is reached, doomscrolling is paused."
            ),
            OnboardingSlide(
                imageRes = R.drawable.kitty_salmon_loaf,
                title = "Security & Anti-Tamper",
                description = "Protect your limits with an optional PIN, 60-second cooldown friction, and device admin shields against uninstalls or bypasses."
            ),
            OnboardingSlide(
                imageRes = R.mipmap.ic_kitty_launcher,
                title = "Private & Secure",
                description = "Clawse runs with strict privacy: no accounts, no logins, and zero tracking of personal data. Only Reels and Shorts scroll distance is counted."
            )
        )

        val layoutRes = themedLayout(this, R.layout.dialog_onboarding_light, R.layout.dialog_onboarding)
        val dialogView = layoutInflater.inflate(layoutRes, null)
        val displayWidth = resources.displayMetrics.widthPixels
        val density = resources.displayMetrics.density
        val dialogWidth = (displayWidth * 0.92f).toInt().coerceAtMost((420 * density).toInt())
        dialogView.minimumWidth = dialogWidth

        val pager = dialogView.findViewById<ViewPager2>(R.id.pagerOnboarding)
        val btnSkip = dialogView.findViewById<View>(R.id.btnOnboardingSkip)
        val btnAction = dialogView.findViewById<TextView>(R.id.btnOnboardingAction)
        val layoutDots = dialogView.findViewById<LinearLayout>(R.id.layoutDots)
        layoutDots.removeAllViews()
        val dots = mutableListOf<View>()
        for (i in slides.indices) {
            val dot = View(this).apply {
                val w = if (i == 0) (24 * density).toInt() else (8 * density).toInt()
                val h = (8 * density).toInt()
                val lp = LinearLayout.LayoutParams(w, h).apply {
                    if (i < slides.size - 1) marginEnd = (6 * density).toInt()
                }
                layoutParams = lp
                val activeDot = if (isLightMode) skin(R.drawable.bg_sticker_dot_active) else R.drawable.bg_onboarding_dot_active
                val inactiveDot = if (isLightMode) skin(R.drawable.bg_sticker_dot_inactive) else R.drawable.bg_onboarding_dot_inactive
                setBackgroundResource(if (i == 0) activeDot else inactiveDot)
            }
            layoutDots.addView(dot)
            dots.add(dot)
        }

        fun updateDots(position: Int) {
            dots.forEachIndexed { index, dot ->
                val params = dot.layoutParams
                val activeDot = if (isLightMode) skin(R.drawable.bg_sticker_dot_active) else R.drawable.bg_onboarding_dot_active
                val inactiveDot = if (isLightMode) skin(R.drawable.bg_sticker_dot_inactive) else R.drawable.bg_onboarding_dot_inactive
                if (index == position) {
                    dot.setBackgroundResource(activeDot)
                    params.width = (24 * resources.displayMetrics.density).toInt()
                } else {
                    dot.setBackgroundResource(inactiveDot)
                    params.width = (8 * resources.displayMetrics.density).toInt()
                }
                dot.layoutParams = params
            }

            if (position == slides.size - 1) {
                btnAction.text = "Get Started"
                btnSkip.visibility = View.INVISIBLE
            } else {
                btnAction.text = "Continue"
                btnSkip.visibility = View.VISIBLE
            }
        }

        class OnboardingAdapter : RecyclerView.Adapter<OnboardingAdapter.SlideViewHolder>() {
            inner class SlideViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
                val ivImage: ImageView = itemView.findViewById(R.id.ivSlideImage)
                val tvTitle: TextView = itemView.findViewById(R.id.tvSlideTitle)
                val tvDesc: TextView = itemView.findViewById(R.id.tvSlideDesc)
            }

            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SlideViewHolder {
                val slideLayout = themedLayout(this@MainActivity, R.layout.item_onboarding_slide_light, R.layout.item_onboarding_slide)
                val v = layoutInflater.inflate(slideLayout, parent, false)
                v.layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                return SlideViewHolder(v)
            }

            override fun onBindViewHolder(holder: SlideViewHolder, position: Int) {
                val slide = slides[position]
                holder.ivImage.setImageResource(slide.imageRes)
                holder.tvTitle.text = slide.title
                holder.tvDesc.text = slide.description
            }

            override fun getItemCount(): Int = slides.size
        }

        pager.adapter = OnboardingAdapter()
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                super.onPageSelected(position)
                updateDots(position)
            }
        })

        val dialog = themedDialog()
            .setView(dialogView)
            .setCancelable(canDismiss)
            .create()

        applyGlassBlur(dialog) {
            onboardingDialog = null
        }
        onboardingDialog = dialog

        dialog.setOnShowListener {
            dialog.window?.setLayout(dialogWidth, WindowManager.LayoutParams.WRAP_CONTENT)
            pager.post {
                pager.requestLayout()
                (pager.getChildAt(0) as? RecyclerView)?.adapter?.notifyDataSetChanged()
            }
        }

        val completeOnboarding = {
            dataManager.isOnboardingCompleted = true
            dialog.dismiss()
            onboardingDialog = null
            if (!dataManager.isInitialSetupDone) {
                showInitialSetupDialog()
            } else {
                checkAndPromptPermissions()
            }
        }

        btnSkip.setOnClickListener { completeOnboarding() }

        btnAction.setOnClickListener {
            if (pager.currentItem < slides.size - 1) {
                pager.currentItem = pager.currentItem + 1
            } else {
                completeOnboarding()
            }
        }

        dialog.show()
    }

    private fun showInitialSetupDialog() {
        if (initialSetupDialog?.isShowing == true) return
        if (dataManager.isInitialSetupDone) return

        val layoutRes = themedLayout(this, R.layout.dialog_initial_setup_light, R.layout.dialog_initial_setup)
        val dialogView = layoutInflater.inflate(layoutRes, null)
        val displayWidth = resources.displayMetrics.widthPixels
        val density = resources.displayMetrics.density
        val dialogWidth = (displayWidth * 0.92f).toInt().coerceAtMost((420 * density).toInt())
        dialogView.minimumWidth = dialogWidth

        val etLimit = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.etSetupLimit)
        val switchInsta = dialogView.findViewById<com.google.android.material.switchmaterial.SwitchMaterial>(R.id.switchSetupInstagram)
        val switchYt = dialogView.findViewById<com.google.android.material.switchmaterial.SwitchMaterial>(R.id.switchSetupYouTube)
        val switchSnap = dialogView.findViewById<com.google.android.material.switchmaterial.SwitchMaterial>(R.id.switchSetupSnapchat)
        val switchFb = dialogView.findViewById<com.google.android.material.switchmaterial.SwitchMaterial>(R.id.switchSetupFacebook)
        val btnLock = dialogView.findViewById<TextView>(R.id.btnLockInSetup)

        // Empty text so the translucent "Example: 25" placeholder shows cleanly
        etLimit.setText("")
        switchInsta.isChecked = dataManager.isInstagramMonitored
        switchYt.isChecked = dataManager.isYouTubeMonitored
        switchSnap?.isChecked = dataManager.isSnapchatMonitored
        switchFb?.isChecked = dataManager.isFacebookMonitored

        val dialog = themedDialog()
            .setView(dialogView)
            .setCancelable(false)
            .create()

        applyGlassBlur(dialog) {
            initialSetupDialog = null
        }
        initialSetupDialog = dialog

        dialog.setOnShowListener {
            dialog.window?.setLayout(dialogWidth, WindowManager.LayoutParams.WRAP_CONTENT)
        }

        btnLock.setOnClickListener {
            val inputStr = etLimit.text?.toString()?.trim() ?: ""
            val parsedLimit = inputStr.toIntOrNull() ?: 25
            val finalLimit = parsedLimit.coerceIn(5, 500)

            dataManager.maxDailyScrolls = finalLimit
            dataManager.isInstagramMonitored = switchInsta.isChecked
            dataManager.isYouTubeMonitored = switchYt.isChecked
            dataManager.isSnapchatMonitored = switchSnap?.isChecked ?: true
            dataManager.isFacebookMonitored = switchFb?.isChecked ?: true
            dataManager.isInitialSetupDone = true

            updateDashboard()
            checkPermissions()
            Toast.makeText(this, "Daily focus boundary locked in ($finalLimit reels)!", Toast.LENGTH_LONG).show()

            dialog.dismiss()
            initialSetupDialog = null

            // Prompt permissions step only after daily boundary is locked in
            checkAndPromptPermissions()
        }

        dialog.show()
    }

    private fun checkAndPromptPermissions() {
        val isOverlayGranted = isOverlayPermissionGranted()
        val isAccessibilityGranted = isAccessibilityServiceEnabled(KittyAccessibilityService::class.java)

        if (!isOverlayGranted || !isAccessibilityGranted) {
            showPermissionSetupDialog()
        }
    }

    private fun showPermissionSetupDialog() {
        if (permissionSetupDialog?.isShowing == true) return

        val layoutRes = themedLayout(this, R.layout.dialog_permission_setup_light, R.layout.dialog_permission_setup)
        val dialogView = layoutInflater.inflate(layoutRes, null)
        val btnClose = dialogView.findViewById<android.widget.ImageView>(R.id.btnClosePermDialog)
        val btnSetupOverlay = dialogView.findViewById<TextView>(R.id.btnSetupOverlay)
        val btnSetupAccessibility = dialogView.findViewById<TextView>(R.id.btnSetupAccessibility)
        val btnDone = dialogView.findViewById<TextView>(R.id.btnDonePermissions)
        val btnSkip = dialogView.findViewById<TextView>(R.id.btnSkipPermissions)

        fun updatePermButtons() {
            val isOver = isOverlayPermissionGranted()
            val isAcc = isAccessibilityServiceEnabled(KittyAccessibilityService::class.java)

            if (isCalm) {
                fun status(v: TextView, granted: Boolean) {
                    val ink = getColor(if (granted) R.color.calm_ok_ink else R.color.calm_warn_ink)
                    v.text = if (granted) "Granted" else "Enable"
                    v.setBackgroundResource(if (granted) R.drawable.bg_calm_status_ok else R.drawable.bg_calm_status_warn)
                    v.setTextColor(ink)
                    v.setCompoundDrawablesRelativeWithIntrinsicBounds(if (granted) R.drawable.ic_calm_check else 0, 0, 0, 0)
                    v.compoundDrawableTintList = ColorStateList.valueOf(ink)
                    v.compoundDrawablePadding = (4 * resources.displayMetrics.density).toInt()
                    v.isEnabled = !granted
                }
                status(btnSetupOverlay, isOver)
                status(btnSetupAccessibility, isAcc)
                // Everything granted: only the green "All set" button; otherwise only "Later".
                btnDone.text = "All set"
                btnDone.visibility = if (isOver && isAcc) View.VISIBLE else View.GONE
                btnSkip.visibility = if (isOver && isAcc) View.GONE else View.VISIBLE
            } else if (isLightMode) {
                if (isOver) {
                    btnSetupOverlay.text = "Granted ✓"
                    btnSetupOverlay.setBackgroundResource(skin(R.drawable.bg_sticker_btn_pill_mint))
                    btnSetupOverlay.setTextColor(getColor(skin(R.color.sticker_ink)))
                    btnSetupOverlay.isEnabled = false
                } else {
                    btnSetupOverlay.text = "Enable"
                    btnSetupOverlay.setBackgroundResource(skin(R.drawable.bg_sticker_card_yellow))
                    btnSetupOverlay.setTextColor(getColor(skin(R.color.sticker_ink)))
                    btnSetupOverlay.isEnabled = true
                }

                if (isAcc) {
                    btnSetupAccessibility.text = "Granted ✓"
                    btnSetupAccessibility.setBackgroundResource(skin(R.drawable.bg_sticker_btn_pill_mint))
                    btnSetupAccessibility.setTextColor(getColor(skin(R.color.sticker_ink)))
                    btnSetupAccessibility.isEnabled = false
                } else {
                    btnSetupAccessibility.text = "Enable"
                    btnSetupAccessibility.setBackgroundResource(skin(R.drawable.bg_sticker_card_yellow))
                    btnSetupAccessibility.setTextColor(getColor(skin(R.color.sticker_ink)))
                    btnSetupAccessibility.isEnabled = true
                }

                if (isOver && isAcc) {
                    btnDone.text = "All Set! Enter Clawse"
                    btnDone.setBackgroundResource(skin(R.drawable.bg_sticker_card_mint))
                    btnDone.setTextColor(getColor(skin(R.color.sticker_ink)))
                } else {
                    btnDone.text = "Done / Go to Dashboard"
                    btnDone.setBackgroundResource(skin(R.drawable.bg_sticker_action_dark))
                    btnDone.setTextColor(getColor(skin(R.color.sticker_paper)))
                }
            } else {
                if (isOver) {
                    btnSetupOverlay.text = "Granted ✓"
                    (btnSetupOverlay as? MaterialButton)?.backgroundTintList = ColorStateList.valueOf(getColor(R.color.accent_green))
                    btnSetupOverlay.isEnabled = false
                } else {
                    btnSetupOverlay.text = "Enable"
                    (btnSetupOverlay as? MaterialButton)?.backgroundTintList = ColorStateList.valueOf(getColor(R.color.primary))
                    btnSetupOverlay.isEnabled = true
                }

                if (isAcc) {
                    btnSetupAccessibility.text = "Granted ✓"
                    (btnSetupAccessibility as? MaterialButton)?.backgroundTintList = ColorStateList.valueOf(getColor(R.color.accent_green))
                    btnSetupAccessibility.isEnabled = false
                } else {
                    btnSetupAccessibility.text = "Enable"
                    (btnSetupAccessibility as? MaterialButton)?.backgroundTintList = ColorStateList.valueOf(getColor(R.color.primary))
                    btnSetupAccessibility.isEnabled = true
                }

                if (isOver && isAcc) {
                    btnDone.text = "All Set! Enter Clawse"
                    (btnDone as? MaterialButton)?.backgroundTintList = ColorStateList.valueOf(getColor(R.color.accent_green))
                } else {
                    btnDone.text = "Done / Go to Dashboard"
                    (btnDone as? MaterialButton)?.backgroundTintList = ColorStateList.valueOf(getColor(R.color.primary))
                }
            }
        }

        updatePermButtons()

        btnSetupOverlay.setOnClickListener {
            requestOverlayPermission()
        }

        btnSetupAccessibility.setOnClickListener {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            startActivity(intent)
            Toast.makeText(
                this,
                "Tap 'Clawse' under Downloaded / Installed apps and turn it ON",
                Toast.LENGTH_LONG
            ).show()
        }

        val displayWidth = resources.displayMetrics.widthPixels
        val density = resources.displayMetrics.density
        val dialogWidth = (displayWidth * 0.92f).toInt().coerceAtMost((420 * density).toInt())
        dialogView.minimumWidth = dialogWidth

        val dialog = themedDialog()
            .setView(dialogView)
            .setCancelable(true)
            .create()

        applyGlassBlur(dialog) {
            permissionSetupDialog = null
            activeSetupDialogUpdate = null
            checkPermissions()
            if (dataManager.isInitialSetupDone) maybeShowPaywallOnOpen()
        }
        permissionSetupDialog = dialog
        dialog.setOnShowListener {
            dialog.window?.setLayout(dialogWidth, WindowManager.LayoutParams.WRAP_CONTENT)
        }
        activeSetupDialogUpdate = { updatePermButtons() }

        val dismissAction = {
            dialog.dismiss()
        }

        btnClose.setOnClickListener { dismissAction() }
        btnSkip.setOnClickListener { dismissAction() }
        btnDone.setOnClickListener {
            dismissAction()
            maybeOfferStrictModeAfterSetup()
        }

        dialog.show()
    }

    private fun showCatDrawerSheet() {
        val sheet = BottomSheetDialog(this)
        val layoutRes = when {
            isCalm -> R.layout.sheet_cat_drawer_calm
            isLightMode -> R.layout.sheet_cat_drawer_light
            else -> R.layout.sheet_cat_drawer
        }
        val sheetView = layoutInflater.inflate(layoutRes, null)
        sheet.setContentView(sheetView)

        sheet.setOnShowListener {
            val bottomSheet = sheet.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            bottomSheet?.setBackgroundResource(android.R.color.transparent)
        }
        applyGlassBlur(sheet)

        val btnClose = sheetView.findViewById<View>(R.id.btnDrawerClose)
        btnClose?.setOnClickListener { sheet.dismiss() }

        val btnEquip = sheetView.findViewById<TextView>(R.id.btnDrawerEquipOrUnlock)
        val drawerCurtainView = sheetView.findViewById<KittyCurtainView>(R.id.drawerHeroCurtainView)
        val tvTag = sheetView.findViewById<TextView>(R.id.drawerBadgeBreedTag)
        val tvName = sheetView.findViewById<TextView>(R.id.drawerTvCatName)
        val tvDesc = sheetView.findViewById<TextView>(R.id.drawerTvCatDesc)
        val tvSpeech = sheetView.findViewById<TextView>(R.id.drawerTvSpeechBubble)

        drawerCurtainView?.previewMode = true
        drawerCurtainView?.catHorizontalBias = 0.80f
        drawerCurtainView?.cornerRadius = resources.displayMetrics.density * 22f
        drawerCurtainView?.applyTheme(previewedTheme)
        drawerCurtainView?.setDropPercentage(0.42f, animate = false)

        fun updateDrawerPreviewHero(theme: String) {
            drawerCurtainView?.applyTheme(theme)
            drawerCurtainView?.setDropPercentage(0.42f, animate = false)

            val isEquipped = (theme == dataManager.kittyTheme)
            val breedName = getBreedDisplayName(theme)

            tvTag?.text = if (isEquipped) {
                if (isLightMode) "$breedName on duty ✓" else "${breedName.uppercase()} ON DUTY"
            } else {
                if (isLightMode) "Previewing $breedName" else "PREVIEWING ${breedName.uppercase()}"
            }
            tvName?.text = breedName

            val (desc, speech) = when (theme) {
                ScrollDataManager.THEME_TABBY -> Pair("Dark slate guardian. Silent, watchful, and strict.", "Focus mode engaged. Put the phone down.")
                ScrollDataManager.THEME_SATURN -> Pair("Athletic pull-up champion doing reps on your feed.", "One more pull-up! Scroll and I growl!")
                ScrollDataManager.THEME_ROLEX -> Pair("Checking the time so you don't scroll past midnight.", "Tick tock! Check the clock, scroll later.")
                ScrollDataManager.THEME_SALMON -> Pair("Fishy alibi to break infinite reels.", "Smells like reel trouble... time for fresh air!")
                ScrollDataManager.THEME_KATRINA -> Pair("Feisty calico knocking phones out of doomscrolls.", "Knocking that reel right off the table!")
                ScrollDataManager.THEME_CASPER -> Pair("Quietly haunts your feed to guard your limits.", "Boo! Back to the real world, human.")
                ScrollDataManager.THEME_TONI -> Pair("Stealth ninja cat slicing reels in silence.", "Swift ninja slice! Reel scrolling terminated.")
                ScrollDataManager.THEME_CYPHER -> Pair("Cyber calico hacking into your scrolling loop.", "Access denied! Scrolling loop breached.")
                else -> Pair("The classic orange loaf. Loves naps, hates reels.", "Ready to stop your scrolling loop!")
            }
            tvDesc?.text = desc
            tvSpeech?.text = speech
        }

        fun updateDrawerEquipButton() {
            val isEquipped = (previewedTheme == dataManager.kittyTheme)
            val isUnlocked = dataManager.isThemeUnlocked(previewedTheme)
            val breedName = getBreedDisplayName(previewedTheme)

            if (isEquipped) {
                btnEquip?.text = if (isLightMode) "✓ $breedName's on duty" else "✓ ${breedName.uppercase()} ON DUTY"
                btnEquip?.setBackgroundResource(if (isLightMode) skin(R.drawable.bg_sticker_action_dark) else R.drawable.bg_pixel_dark_btn_equipped)
                btnEquip?.setTextColor(getColor(if (isLightMode) skin(R.color.sticker_paper) else R.color.pixel_dark_ink_bright))
            } else if (isUnlocked) {
                btnEquip?.text = if (isLightMode) "Equip $breedName" else "EQUIP ${breedName.uppercase()}"
                btnEquip?.setBackgroundResource(if (isLightMode) skin(R.drawable.bg_sticker_pill_yellow) else R.drawable.bg_pixel_dark_btn_action)
                btnEquip?.setTextColor(getColor(if (isLightMode) skin(R.color.sticker_ink) else R.color.pixel_dark_awning_yellow))
            } else {
                btnEquip?.text = if (isLightMode) "Unlock $breedName" else "UNLOCK ${breedName.uppercase()}"
                btnEquip?.setBackgroundResource(if (isLightMode) skin(R.drawable.bg_sticker_pill_yellow) else R.drawable.bg_pixel_dark_btn_action)
                btnEquip?.setTextColor(getColor(if (isLightMode) skin(R.color.sticker_ink) else R.color.pixel_dark_awning_yellow))
            }
        }

        fun updateDrawerBadges() {
            val equippedTheme = dataManager.kittyTheme
            val cats = listOf(
                Pair(R.id.drawerBadgeGinger, ScrollDataManager.THEME_GINGER),
                Pair(R.id.drawerBadgeTabby, ScrollDataManager.THEME_TABBY),
                Pair(R.id.drawerBadgeSaturn, ScrollDataManager.THEME_SATURN),
                Pair(R.id.drawerBadgeRolex, ScrollDataManager.THEME_ROLEX),
                Pair(R.id.drawerBadgeSalmon, ScrollDataManager.THEME_SALMON),
                Pair(R.id.drawerBadgeKatrina, ScrollDataManager.THEME_KATRINA),
                Pair(R.id.drawerBadgeCasper, ScrollDataManager.THEME_CASPER),
                Pair(R.id.drawerBadgeToni, ScrollDataManager.THEME_TONI),
                Pair(R.id.drawerBadgeCypher, ScrollDataManager.THEME_CYPHER)
            )

            for ((viewId, theme) in cats) {
                val badge = sheetView.findViewById<ImageView>(viewId) ?: continue
                if (isLightMode) {
                    updateLightCardBadge(badge, theme, equippedTheme)
                } else {
                    val isEquipped = (theme == equippedTheme)
                    val isUnlocked = dataManager.isThemeUnlocked(theme)
                    if (isEquipped) {
                        badge.visibility = View.VISIBLE
                        badge.setImageResource(R.drawable.ic_check_24)
                    } else if (isUnlocked) {
                        badge.visibility = View.GONE
                    } else {
                        badge.visibility = View.VISIBLE
                        badge.setImageResource(R.drawable.ic_sec_lock)
                    }
                }
            }
        }

        fun selectCatInDrawer(theme: String) {
            if (isLightMode) {
                selectLightCat(theme)
            } else {
                selectDarkCat(theme)
            }
            updateDrawerPreviewHero(theme)
            updateDrawerEquipButton()
            updateDrawerBadges()
        }

        val cards = listOf(
            Pair(R.id.drawerCardGinger, ScrollDataManager.THEME_GINGER),
            Pair(R.id.drawerCardTabby, ScrollDataManager.THEME_TABBY),
            Pair(R.id.drawerCardSaturn, ScrollDataManager.THEME_SATURN),
            Pair(R.id.drawerCardRolex, ScrollDataManager.THEME_ROLEX),
            Pair(R.id.drawerCardSalmon, ScrollDataManager.THEME_SALMON),
            Pair(R.id.drawerCardKatrina, ScrollDataManager.THEME_KATRINA),
            Pair(R.id.drawerCardCasper, ScrollDataManager.THEME_CASPER),
            Pair(R.id.drawerCardToni, ScrollDataManager.THEME_TONI),
            Pair(R.id.drawerCardCypher, ScrollDataManager.THEME_CYPHER)
        )

        for ((cardId, theme) in cards) {
            sheetView.findViewById<View>(cardId)?.setOnClickListener {
                selectCatInDrawer(theme)
            }
        }

        btnEquip?.setOnClickListener {
            val isEquipped = (previewedTheme == dataManager.kittyTheme)
            val isUnlocked = dataManager.isThemeUnlocked(previewedTheme)
            val breedName = getBreedDisplayName(previewedTheme)

            if (isEquipped) {
                Toast.makeText(this, "$breedName is already on duty!", Toast.LENGTH_SHORT).show()
                sheet.dismiss()
            } else if (isUnlocked) {
                dataManager.kittyTheme = previewedTheme
                Toast.makeText(this, "$breedName equipped!", Toast.LENGTH_SHORT).show()
                updateThemeChips()
                updateEquipButtonState()
                updateDrawerEquipButton()
                updateDrawerBadges()
                updateDrawerPreviewHero(previewedTheme)
                sheet.dismiss()
            } else {
                sheet.dismiss()
                showPaywallDialog()
            }
        }

        updateDrawerPreviewHero(previewedTheme)
        updateDrawerEquipButton()
        updateDrawerBadges()
        sheet.show()
    }


    private fun showMainMenuSheet() {
        val sheet = BottomSheetDialog(this)
        val layoutRes = when {
            isCalm -> R.layout.sheet_main_menu_calm
            isLightMode -> R.layout.sheet_main_menu_light
            else -> R.layout.sheet_main_menu
        }
        val sheetView = layoutInflater.inflate(layoutRes, null)
        sheet.setContentView(sheetView)

        sheet.setOnShowListener {
            val bottomSheet = sheet.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            bottomSheet?.setBackgroundResource(android.R.color.transparent)
        }
        applyGlassBlur(sheet)

        val itemChangeLimit = sheetView.findViewById<View>(R.id.menuItemChangeLimit)
        val itemTargetApps = sheetView.findViewById<View>(R.id.menuItemTargetApps)
        val itemPermissions = sheetView.findViewById<View>(R.id.menuItemPermissions)

        itemTargetApps?.setOnClickListener {
            sheet.dismiss()
            showTargetAppsAndFoundationsDialog()
        }
        sheetView.findViewById<View>(R.id.menuItemDowntime)?.setOnClickListener {
            sheet.dismiss()
            showDowntimeDialog()
        }
        sheetView.findViewById<View>(R.id.menuItemAddWidget)?.setOnClickListener {
            sheet.dismiss()
            requestPinWidget()
        }
        val itemHowItWorks = sheetView.findViewById<View>(R.id.menuItemHowItWorks)

        itemChangeLimit.setOnClickListener {
            sheet.dismiss()
            showChangeLimitDialog()
        }

        itemPermissions.setOnClickListener {
            sheet.dismiss()
            showPermissionSetupDialog()
        }

        itemHowItWorks?.setOnClickListener {
            sheet.dismiss()
            showOnboardingCarousel(canDismiss = true)
        }

        val itemThemeMode = sheetView.findViewById<View>(R.id.menuItemThemeMode)
        val tvCurrentThemeValue = sheetView.findViewById<TextView>(R.id.tvCurrentThemeValue)

        val currentTheme = dataManager.getUiTheme()
        tvCurrentThemeValue?.text = when (currentTheme) {
            ScrollDataManager.UI_THEME_CALM_LIGHT -> "Clawse Light"
            ScrollDataManager.UI_THEME_CALM_DARK -> "Clawse Dark"
            ScrollDataManager.UI_THEME_LIGHT -> "Sticker Pop"
            else -> "8-Bit Arcade"
        }

        // Each row shows its current state, so the sheet answers "what is set?" without opening anything
        sheetView.findViewById<TextView>(R.id.tvMenuLimitValue)?.text = dataManager.maxDailyScrolls.toString()
        val apps = ScrollDataManager.MONITORED_APPS
        sheetView.findViewById<TextView>(R.id.tvMenuAppsValue)?.text =
            "${apps.count { dataManager.isPackageMonitored(it) }} of ${apps.size}"
        val downtimes = dataManager.downtimes
        sheetView.findViewById<TextView>(R.id.tvMenuDowntimeValue)?.text = when (downtimes.size) {
            0 -> "Off"
            1 -> "${formatMinuteOfDay(downtimes[0].startMinute)} to ${formatMinuteOfDay(downtimes[0].endMinute)}"
            else -> "${downtimes.size} set"
        }
        val missingPermissions = listOf(
            isOverlayPermissionGranted(),
            isAccessibilityServiceEnabled(KittyAccessibilityService::class.java)
        ).count { !it }
        sheetView.findViewById<TextView>(R.id.tvMenuPermissionsValue)?.apply {
            text = if (missingPermissions == 0) "All set" else "$missingPermissions to fix"
            if (isCalm) {
                setTextColor(getColor(if (missingPermissions == 0) R.color.calm_ok_ink else R.color.calm_warn_ink))
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                // A status pill, like the Permissions pop-up, so the state reads without the words
                setBackgroundResource(if (missingPermissions == 0) R.drawable.bg_calm_status_ok else R.drawable.bg_calm_status_warn)
                val padH = (10 * resources.displayMetrics.density).toInt()
                val padV = (4 * resources.displayMetrics.density).toInt()
                setPadding(padH, padV, padH, padV)
            } else if (missingPermissions > 0) {
                setTextColor(getColor(if (isLightMode) skin(R.color.sticker_warn_text) else R.color.pixel_dark_warn_text))
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
        }

        itemThemeMode?.setOnClickListener {
            sheet.dismiss()
            showThemeSelectionDialog()
        }


        val itemHideShorts = sheetView.findViewById<View>(R.id.menuItemHideShorts)
        val switchHideShorts = sheetView.findViewById<android.widget.CompoundButton>(R.id.switchHideShorts)
        switchHideShorts?.isChecked = dataManager.isHideReelsButtonEnabled
        val toggleShorts = {
            val currentState = dataManager.isHideReelsButtonEnabled
            if (!currentState) {
                // Turning ON is always immediate
                dataManager.isHideReelsButtonEnabled = true
                dataManager.isPendingDisableHideReels = false
                dataManager.pendingDisableHideReelsAt = 0L
                switchHideShorts?.isChecked = true
                Toast.makeText(this, "Short-form video buttons hidden across apps.", Toast.LENGTH_SHORT).show()
            } else if (checkGuardianLocked()) {
                switchHideShorts?.isChecked = true
            } else {
                // Turning OFF: Check Guardian maintenance mode
                if (dataManager.isMaintenanceModeActive()) {
                    dataManager.isHideReelsButtonEnabled = false
                    dataManager.isPendingDisableHideReels = false
                    dataManager.pendingDisableHideReelsAt = 0L
                    switchHideShorts?.isChecked = false
                    Toast.makeText(this, "Buttons restored by Guardian.", Toast.LENGTH_SHORT).show()
                } else {
                    // Revert switch visually to ON
                    switchHideShorts?.isChecked = true

                    if (dataManager.isPendingDisableHideReels) {
                        val remainingMs = dataManager.pendingDisableHideReelsAt - System.currentTimeMillis()
                        val hoursRemaining = if (remainingMs > 0) (remainingMs / (1000 * 60 * 60)).coerceAtLeast(1) else 0
                        themedDialog()
                            .setTitle("⏳ 24-Hour Timer Active")
                            .setMessage("Short-form button hider is scheduled to turn OFF in approximately $hoursRemaining hour(s) (tomorrow at midnight).\n\nDo you want to cancel the scheduled turn-off and keep hiding buttons?")
                            .setPositiveButton("Keep Hiding Buttons", null)
                            .setNegativeButton("Cancel Scheduled Turn-Off") { _, _ ->
                                dataManager.isPendingDisableHideReels = false
                                dataManager.pendingDisableHideReelsAt = 0L
                                Toast.makeText(this, "Scheduled turn-off cancelled.", Toast.LENGTH_SHORT).show()
                            }
                            .show()
                    } else {
                        themedDialog()
                            .setTitle("24-Hour Cooling-Off")
                            .setMessage("To stop impulsive doomscrolling, turning off the Short-Form Button Hider cannot be done instantly during an active day.\n\nButtons will remain hidden for 24 hours and turn back on tomorrow at midnight (00:00).\n\nSchedule turning off for tomorrow?")
                            .setPositiveButton("Schedule for Tomorrow") { _, _ ->
                                dataManager.isPendingDisableHideReels = true
                                dataManager.pendingDisableHideReelsAt = System.currentTimeMillis() + 24 * 60 * 60 * 1000L
                                Toast.makeText(
                                    this,
                                    "Scheduled: Buttons stay hidden today and will turn off tomorrow at midnight.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                            .setNegativeButton("Keep Active Today", null)
                            .show()
                    }
                }
            }
        }
        itemHideShorts?.setOnClickListener { toggleShorts() }
        switchHideShorts?.setOnClickListener { toggleShorts() }

        val switchPurr = sheetView.findViewById<android.widget.CompoundButton>(R.id.switchPurrSound)
        switchPurr.isChecked = dataManager.isPurrSoundEnabled
        sheetView.findViewById<View>(R.id.menuItemPurrSound).setOnClickListener {
            dataManager.isPurrSoundEnabled = !dataManager.isPurrSoundEnabled
            switchPurr.isChecked = dataManager.isPurrSoundEnabled
        }
        // Previews play even with sounds off, so you can hear them before choosing.
        sheetView.findViewById<View>(R.id.btnTestNormalPurr).setOnClickListener { purrSoundManager.playNormalPurr() }
        sheetView.findViewById<View>(R.id.btnTestAngryPurr).setOnClickListener { purrSoundManager.playAngryPurr() }
        sheetView.findViewById<View>(R.id.btnTestEndSound).setOnClickListener { purrSoundManager.playEndSound() }

        sheet.show()
    }

    /** [onSave] set: the guardian is choosing a limit for a child phone, so it's pushed there instead of applied here. */
    private fun showChangeLimitDialog(onSave: ((Int) -> Unit)? = null) {
        val layoutRes = themedLayout(this, R.layout.dialog_change_limit_light, R.layout.dialog_change_limit)
        val dialogView = layoutInflater.inflate(layoutRes, null)
        val etLimit = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.etChangeLimit)
        val btnSave = dialogView.findViewById<TextView>(R.id.btnSaveChangeLimit)
        val btnCancel = dialogView.findViewById<TextView>(R.id.btnCancelChangeLimit)

        // Empty text so the translucent "Example: 25" placeholder shows cleanly
        etLimit.setText("")
        if (onSave != null) {
            dialogView.findViewById<TextView>(R.id.tvChangeLimitTitle).text = "Child's daily reel limit"
            dialogView.findViewById<TextView>(R.id.tvChangeLimitBody).text = "Applies on their phone right away, up or down."
            btnSave.text = "Set limit"
        }

        val dialog = themedDialog()
            .setView(dialogView)
            .create()

        applyGlassBlur(dialog)

        btnCancel.setOnClickListener { dialog.dismiss() }

        btnSave.setOnClickListener {
            val text = etLimit.text?.toString()?.trim() ?: ""
            val parsed = text.toIntOrNull()
            if (parsed == null || parsed < 5) {
                Toast.makeText(this, "Please enter at least 5 reels.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            dialog.dismiss()
            if (onSave != null) onSave(parsed) else attemptChangeDailyLimit(parsed)
        }

        dialog.show()
    }

    private fun applyGlassBlur(dialog: android.app.Dialog, onDismissExtra: (() -> Unit)? = null) {
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setDimAmount(0.40f)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                attributes = attributes?.apply {
                    blurBehindRadius = 60
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            activeBlurCount++
            // Real, hardware GPU Gaussian blur directly on the activity dashboard behind the modal
            val blur = RenderEffect.createBlurEffect(50f, 50f, Shader.TileMode.CLAMP)
            val root = if (isLightMode) bindingLight?.root else bindingDark?.root
            root?.setRenderEffect(blur)
        }

        dialog.setOnDismissListener {
            onDismissExtra?.invoke()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                activeBlurCount = (activeBlurCount - 1).coerceAtLeast(0)
                if (activeBlurCount == 0) {
                    val root = if (isLightMode) bindingLight?.root else bindingDark?.root
                    root?.setRenderEffect(null)
                }
            }
        }
    }

    private fun checkPermissions() {
        val isAccessibilityEnabled = isAccessibilityServiceEnabled(KittyAccessibilityService::class.java)
        val isOverlayEnabled = isOverlayPermissionGranted()

        if (isLightMode) {
            updateLightPermissions(isAccessibilityEnabled, isOverlayEnabled)
        } else {
            updateDarkPermissions(isAccessibilityEnabled, isOverlayEnabled)
        }
    }

    private fun requestOverlayPermission() {
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        } catch (e: Exception) {
            try {
                val fallbackIntent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                startActivity(fallbackIntent)
            } catch (e2: Exception) {
                Toast.makeText(this, "Please allow 'Display over other apps' in Settings", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun isOverlayPermissionGranted(): Boolean {
        if (Settings.canDrawOverlays(this)) return true
        return try {
            val appOps = getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps?.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
                    Process.myUid(),
                    packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps?.checkOpNoThrow(
                    AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
                    Process.myUid(),
                    packageName
                )
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (e: Exception) {
            false
        }
    }

    private fun isAccessibilityServiceEnabled(serviceClass: Class<*>): Boolean {
        val expectedComponentName = ComponentName(this, serviceClass)
        val enabledServicesSetting = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: ""
        if (enabledServicesSetting.isNotEmpty()) {
            val colonSplitter = TextUtils.SimpleStringSplitter(':')
            colonSplitter.setString(enabledServicesSetting)
            while (colonSplitter.hasNext()) {
                val componentNameString = colonSplitter.next()
                val enabledComponent = ComponentName.unflattenFromString(componentNameString)
                if (enabledComponent != null &&
                    enabledComponent.packageName == expectedComponentName.packageName &&
                    enabledComponent.className == expectedComponentName.className
                ) {
                    return true
                }
            }
        }

        val am = getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        for (service in enabledServices) {
            if (service.id.contains(expectedComponentName.packageName) &&
                service.id.contains(expectedComponentName.className)) {
                return true
            }
        }
        return false
    }

    private fun showGuardianChildAppChooserDialog(paired: GuardianLinkManager.LinkStatus) {
        val packages = ScrollDataManager.MONITORED_APPS
        // Downtime is global for the child, so it leads the list; the rest are per-app.
        val items = (listOf("⏰ Downtime (bedtime, study)") +
            packages.map { ScrollDataManager.APP_NAMES.getValue(it) } +
            listOf("Link another phone", "Unlink a phone")).toTypedArray()

        themedDialog()
            .setTitle("Manage ${paired.childDeviceName.ifEmpty { "child phone" }}")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> showChildDowntimeDialog(paired)
                    items.size - 2 -> showPairChildPhoneDialog()
                    items.size - 1 -> showUnlinkChildPhoneDialog()
                    else -> showAppRuleDialog(packages[which - 1], childCode = paired.code, initialRuleJson = paired.appLimits)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** Guardian edits the child's downtime windows and pushes them to the child's phone. */
    private fun showChildDowntimeDialog(paired: GuardianLinkManager.LinkStatus) {
        val windows = dataManager.parseDowntimes(paired.downtimes ?: "[]")
        fun push(next: List<Downtime>) {
            GuardianLinkManager.pushChildAppLimits(
                paired.code, downtimesJson = dataManager.serializeDowntimes(next),
                onSuccess = { Toast.makeText(this, "Child downtime updated.", Toast.LENGTH_SHORT).show() },
                onError = { msg -> Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
            )
        }
        val builder = themedDialog()
            .setTitle("Child Downtime")
            .setPositiveButton("Add") { _, _ -> pickChildDowntime(paired, windows) }
            .setNegativeButton("Done", null)
        if (windows.isEmpty()) {
            builder.setMessage("During downtime the curtain closes fully on every app on ${paired.childDeviceName}. The child cannot shorten or remove it.")
        } else {
            builder.setItems(windows.map { describeDowntime(it) }.toTypedArray()) { _, which ->
                themedDialog()
                    .setTitle("Remove this downtime?")
                    .setMessage(describeDowntime(windows[which]))
                    .setPositiveButton("Remove") { _, _ -> push(windows - windows[which]); showChildDowntimeDialog(paired.copy(downtimes = dataManager.serializeDowntimes(windows - windows[which]))) }
                    .setNegativeButton("Keep", null)
                    .show()
            }
        }
        builder.show()
    }

    private fun pickChildDowntime(paired: GuardianLinkManager.LinkStatus, existing: List<Downtime>) {
        TimePickerDialog(this, { _, sh, sm ->
            TimePickerDialog(this, { _, eh, em ->
                val dayMasks = intArrayOf(Downtime.ALL_DAYS, Downtime.WEEKDAYS, Downtime.WEEKENDS)
                themedDialog()
                    .setTitle("Which days does it start on?")
                    .setItems(arrayOf("Every day", "Mon-Fri", "Sat-Sun")) { _, which ->
                        if (sh * 60 + sm == eh * 60 + em) {
                            Toast.makeText(this, "Start and end can't be the same time.", Toast.LENGTH_SHORT).show()
                            return@setItems
                        }
                        val next = existing + Downtime(sh * 60 + sm, eh * 60 + em, dayMasks[which])
                        GuardianLinkManager.pushChildAppLimits(
                            paired.code, downtimesJson = dataManager.serializeDowntimes(next),
                            onSuccess = { Toast.makeText(this, "Child downtime updated.", Toast.LENGTH_SHORT).show() },
                            onError = { msg -> Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
                        )
                        showChildDowntimeDialog(paired.copy(downtimes = dataManager.serializeDowntimes(next)))
                    }
                    .show()
            }, 7, 0, android.text.format.DateFormat.is24HourFormat(this)).apply { setTitle("Downtime ends") }.show()
        }, 22, 0, android.text.format.DateFormat.is24HourFormat(this)).apply { setTitle("Downtime starts") }.show()
    }

    private fun showAppRuleDialog(packageName: String, childCode: String? = null, initialRuleJson: String? = null, onSaved: (() -> Unit)? = null) {
        val isRemote = childCode != null
        if (!isRemote && checkGuardianLocked()) {
            return
        }

        val rule = if (isRemote) {
            val rules = dataManager.parseAppRules(initialRuleJson ?: "")
            rules[packageName] ?: dataManager.getDefaultAppRule(packageName)
        } else {
            dataManager.getAppRule(packageName)
        }

        val appName = ScrollDataManager.APP_NAMES[packageName] ?: packageName

        val layoutRes = themedLayout(this, R.layout.dialog_app_rule_config_light, R.layout.dialog_app_rule_config)
        val dialogView = layoutInflater.inflate(layoutRes, null)

        val tvTitle = dialogView.findViewById<TextView>(R.id.tvAppRuleTitle)
        val switchEnabled = dialogView.findViewById<android.widget.CompoundButton>(R.id.switchAppEnabled)
        val btnModeReels = dialogView.findViewById<TextView>(R.id.btnModeReels)
        val btnModeTime = dialogView.findViewById<TextView>(R.id.btnModeTime)
        val tvLimitLabel = dialogView.findViewById<TextView>(R.id.tvLimitLabel)
        val etAppLimit = dialogView.findViewById<EditText>(R.id.etAppLimit)
        val limitBox = etAppLimit.parent as View
        val switchSchedule = dialogView.findViewById<android.widget.CompoundButton>(R.id.switchAppSchedule)
        val llScheduleRow = dialogView.findViewById<View>(R.id.llScheduleTimeRow)
        val btnStartTime = dialogView.findViewById<TextView>(R.id.btnStartTime)
        val btnEndTime = dialogView.findViewById<TextView>(R.id.btnEndTime)
        val btnSave = dialogView.findViewById<View>(R.id.btnSaveAppRule)
        val btnCancel = dialogView.findViewById<View>(R.id.btnCancelAppRule)

        tvTitle.text = if (isRemote) "$appName (Child Phone)" else "$appName Foundation"

        val llHideReelsRow = dialogView.findViewById<View>(R.id.llHideReelsRow)
        val tvHideReelsTitle = dialogView.findViewById<TextView>(R.id.tvHideReelsTitle)
        val tvHideReelsDesc = dialogView.findViewById<TextView>(R.id.tvHideReelsDesc)
        val switchHideReels = dialogView.findViewById<android.widget.CompoundButton>(R.id.switchHideReels)

        val isSupportedApp = packageName == ScrollDataManager.PKG_INSTAGRAM ||
                packageName == ScrollDataManager.PKG_YOUTUBE ||
                packageName == ScrollDataManager.PKG_SNAPCHAT ||
                packageName == ScrollDataManager.PKG_FACEBOOK ||
                packageName == ScrollDataManager.PKG_FACEBOOK_LITE

        if (isSupportedApp) {
            llHideReelsRow?.visibility = View.VISIBLE
            when (packageName) {
                ScrollDataManager.PKG_INSTAGRAM -> {
                    tvHideReelsTitle?.text = "HIDE REELS BUTTON"
                    tvHideReelsDesc?.text = "Masks and blocks the Reels tab icon"
                }
                ScrollDataManager.PKG_YOUTUBE -> {
                    tvHideReelsTitle?.text = "HIDE SHORTS BUTTON"
                    tvHideReelsDesc?.text = "Masks and blocks the Shorts tab icon"
                }
                ScrollDataManager.PKG_SNAPCHAT -> {
                    tvHideReelsTitle?.text = "HIDE SPOTLIGHT BUTTON"
                    tvHideReelsDesc?.text = "Masks and blocks the Spotlight icon"
                }
                else -> {
                    tvHideReelsTitle?.text = "HIDE VIDEO TAB"
                    tvHideReelsDesc?.text = "Masks and blocks the Video/Reels tab icon"
                }
            }
            switchHideReels?.isChecked = rule.hideReelsButton || dataManager.isHideReelsButtonEnabled
        } else {
            llHideReelsRow?.visibility = View.GONE
        }

        var currentMode = rule.mode
        var currentStartHour = rule.startHour
        var currentStartMinute = rule.startMinute
        var currentEndHour = rule.endHour
        var currentEndMinute = rule.endMinute

        switchEnabled.isChecked = rule.isEnabled
        switchSchedule.isChecked = rule.scheduleEnabled
        llScheduleRow.visibility = if (rule.scheduleEnabled) View.VISIBLE else View.GONE

        fun formatTimeDisplay(hour: Int, minute: Int): String {
            val ampm = if (hour >= 12) "PM" else "AM"
            val displayHour = when {
                hour == 0 -> 12
                hour > 12 -> hour - 12
                else -> hour
            }
            return String.format("%02d:%02d %s", displayHour, minute, ampm)
        }

        btnStartTime.text = "From: ${formatTimeDisplay(currentStartHour, currentStartMinute)}"
        btnEndTime.text = "To: ${formatTimeDisplay(currentEndHour, currentEndMinute)}"

        fun updateModeUI() {
            if (currentMode == ScrollDataManager.AppRule.MODE_REELS) {
                if (isLightMode) {
                    btnModeReels.setBackgroundResource(skin(R.drawable.bg_sticker_card_yellow))
                    btnModeTime.setBackgroundResource(skin(R.drawable.bg_sticker_card_paper))
                } else {
                    btnModeReels.setBackgroundResource(R.drawable.bg_pixel_dark_btn_action)
                    btnModeReels.setTextColor(getColor(R.color.pixel_dark_bg))
                    btnModeTime.setBackgroundResource(R.drawable.bg_pixel_dark_btn_secondary)
                    btnModeTime.setTextColor(getColor(R.color.pixel_dark_ink_bright))
                }
                // Reels are one shared count, so the limit is global: set it from the main screen.
                tvLimitLabel.text = if (isRemote) "COUNTS TOWARD THE DAILY REEL LIMIT" else "COUNTS TOWARD YOUR DAILY LIMIT · ${dataManager.maxDailyScrolls} REELS"
                limitBox.visibility = View.GONE
            } else {
                limitBox.visibility = View.VISIBLE
                if (isLightMode) {
                    btnModeReels.setBackgroundResource(skin(R.drawable.bg_sticker_card_paper))
                    btnModeTime.setBackgroundResource(skin(R.drawable.bg_sticker_card_yellow))
                    tvLimitLabel.text = "DAILY TIME LIMIT (MINUTES)"
                } else {
                    btnModeReels.setBackgroundResource(R.drawable.bg_pixel_dark_btn_secondary)
                    btnModeReels.setTextColor(getColor(R.color.pixel_dark_ink_bright))
                    btnModeTime.setBackgroundResource(R.drawable.bg_pixel_dark_btn_action)
                    btnModeTime.setTextColor(getColor(R.color.pixel_dark_bg))
                    tvLimitLabel.text = "DAILY TIME LIMIT (MINUTES)"
                }
                etAppLimit.hint = "30"
                if (etAppLimit.text.isNullOrEmpty()) {
                    etAppLimit.setText(rule.timeLimitMinutes.toString())
                }
            }
        }

        etAppLimit.setText(rule.timeLimitMinutes.toString())
        updateModeUI()

        btnModeReels.setOnClickListener {
            if (currentMode != ScrollDataManager.AppRule.MODE_REELS) {
                currentMode = ScrollDataManager.AppRule.MODE_REELS
                updateModeUI()
            }
        }

        btnModeTime.setOnClickListener {
            if (currentMode != ScrollDataManager.AppRule.MODE_TIME) {
                currentMode = ScrollDataManager.AppRule.MODE_TIME
                etAppLimit.setText(rule.timeLimitMinutes.toString())
                updateModeUI()
            }
        }

        switchSchedule.setOnCheckedChangeListener { _, isChecked ->
            llScheduleRow.visibility = if (isChecked) View.VISIBLE else View.GONE
        }

        btnStartTime.setOnClickListener {
            TimePickerDialog(this, { _, h, m ->
                currentStartHour = h
                currentStartMinute = m
                btnStartTime.text = "From: ${formatTimeDisplay(h, m)}"
            }, currentStartHour, currentStartMinute, false).show()
        }

        btnEndTime.setOnClickListener {
            TimePickerDialog(this, { _, h, m ->
                currentEndHour = h
                currentEndMinute = m
                btnEndTime.text = "To: ${formatTimeDisplay(h, m)}"
            }, currentEndHour, currentEndMinute, false).show()
        }

        val dialog = themedDialog()
            .setView(dialogView)
            .create()

        applyGlassBlur(dialog)

        btnCancel.setOnClickListener { dialog.dismiss() }

        btnSave.setOnClickListener {
            val inputMinutes = etAppLimit.text?.toString()?.trim()?.toIntOrNull()?.coerceAtLeast(1) ?: 30
            val hideReels = switchHideReels?.isChecked == true
            val effectiveHideReels = if (!hideReels && (rule.hideReelsButton || dataManager.isHideReelsButtonEnabled)) {
                if (!dataManager.isMaintenanceModeActive()) {
                    Toast.makeText(this, "Button hider is locked for 24 hours. Turn off via Main Settings.", Toast.LENGTH_SHORT).show()
                    true
                } else {
                    false
                }
            } else {
                hideReels
            }

            val newRule = ScrollDataManager.AppRule(
                packageName = packageName,
                isEnabled = switchEnabled.isChecked,
                mode = currentMode,
                timeLimitMinutes = if (currentMode == ScrollDataManager.AppRule.MODE_TIME) inputMinutes else rule.timeLimitMinutes,
                scheduleEnabled = switchSchedule.isChecked,
                startHour = currentStartHour,
                startMinute = currentStartMinute,
                endHour = currentEndHour,
                endMinute = currentEndMinute,
                hideReelsButton = effectiveHideReels
            )

            if (isRemote) {
                val allRules = dataManager.parseAppRules(initialRuleJson ?: "").toMutableMap()
                allRules[packageName] = newRule
                val updatedJson = dataManager.serializeAppRules(allRules)
                Toast.makeText(this, "Updating child app limits...", Toast.LENGTH_SHORT).show()
                GuardianLinkManager.pushChildAppLimits(childCode!!, updatedJson, null,
                    onSuccess = {
                        runOnUiThread {
                            Toast.makeText(this, "Updated $appName settings on child device!", Toast.LENGTH_SHORT).show()
                            dialog.dismiss()
                            updateGuardianPhoneUI()
                        }
                    },
                    onError = { err ->
                        runOnUiThread {
                            Toast.makeText(this, "Failed to update child: $err", Toast.LENGTH_LONG).show()
                        }
                    }
                )
            } else {
                val wasEnabled = dataManager.isPackageMonitored(packageName)
                if (wasEnabled && !newRule.isEnabled) {
                    if (checkGuardianLocked()) return@setOnClickListener
                    if (dataManager.isMaintenanceModeActive()) {
                        dataManager.setAppMonitoredImmediate(packageName, false)
                        dataManager.saveAppRule(newRule.copy(isEnabled = false))
                        syncAppSwitchUI(packageName, false)
                        Toast.makeText(this, "$appName protection disabled by Guardian.", Toast.LENGTH_SHORT).show()
                        onSaved?.invoke()
                        dialog.dismiss()
                        updateDashboard()
                    } else {
                        themedDialog()
                            .setTitle("Anti-Doomscroll Cooling-Off")
                            .setMessage("To stop impulsive binge scrolling, turning off protection for $appName cannot be done instantly during an active day.\n\nSchedule turning off protection starting tomorrow at midnight (00:00)?")
                            .setPositiveButton("Schedule for Tomorrow") { _, _ ->
                                dataManager.setAppPendingDisable(packageName, true)
                                dataManager.saveAppRule(newRule.copy(isEnabled = true))
                                syncAppSwitchUI(packageName, true)
                                Toast.makeText(this, "Protection stays active today and will turn off tomorrow at midnight.", Toast.LENGTH_LONG).show()
                                onSaved?.invoke()
                                dialog.dismiss()
                                updateDashboard()
                            }
                            .setNegativeButton("Keep Active Today") { _, _ ->
                                dataManager.saveAppRule(newRule.copy(isEnabled = true))
                                syncAppSwitchUI(packageName, true)
                                onSaved?.invoke()
                                dialog.dismiss()
                                updateDashboard()
                            }
                            .show()
                        return@setOnClickListener
                    }
                } else if (!wasEnabled && newRule.isEnabled) {
                    dataManager.setAppMonitoredImmediate(packageName, true)
                    dataManager.saveAppRule(newRule.copy(isEnabled = true))
                    syncAppSwitchUI(packageName, true)
                    Toast.makeText(this, "$appName protection active immediately!", Toast.LENGTH_SHORT).show()
                    onSaved?.invoke()
                    dialog.dismiss()
                    updateDashboard()
                } else {
                    dataManager.saveAppRule(newRule)
                    syncAppSwitchUI(packageName, newRule.isEnabled)
                    Toast.makeText(this, "Saved foundation for $appName!", Toast.LENGTH_SHORT).show()
                    onSaved?.invoke()
                    dialog.dismiss()
                    updateDashboard()
                }
            }
        }

        dialog.show()
    }

    private fun syncAppSwitchUI(packageName: String, isEnabled: Boolean) {
        val bDark = bindingDark
        if (bDark != null) {
            when (packageName) {
                ScrollDataManager.PKG_INSTAGRAM -> {
                    bDark.switchInstagram.tag = "PROGRAMMATIC"
                    bDark.switchInstagram.isChecked = isEnabled
                    bDark.switchInstagram.tag = null
                }
                ScrollDataManager.PKG_YOUTUBE -> {
                    bDark.switchYouTube.tag = "PROGRAMMATIC"
                    bDark.switchYouTube.isChecked = isEnabled
                    bDark.switchYouTube.tag = null
                }
                ScrollDataManager.PKG_SNAPCHAT -> {
                    bDark.switchSnapchat.tag = "PROGRAMMATIC"
                    bDark.switchSnapchat.isChecked = isEnabled
                    bDark.switchSnapchat.tag = null
                }
                ScrollDataManager.PKG_FACEBOOK -> {
                    bDark.switchFacebook.tag = "PROGRAMMATIC"
                    bDark.switchFacebook.isChecked = isEnabled
                    bDark.switchFacebook.tag = null
                }
            }
        }
        val bLight = bindingLight
        if (bLight != null) {
            when (packageName) {
                ScrollDataManager.PKG_INSTAGRAM -> {
                    bLight.switchInstagram.tag = "PROGRAMMATIC"
                    bLight.switchInstagram.isChecked = isEnabled
                    bLight.switchInstagram.tag = null
                }
                ScrollDataManager.PKG_YOUTUBE -> {
                    bLight.switchYouTube.tag = "PROGRAMMATIC"
                    bLight.switchYouTube.isChecked = isEnabled
                    bLight.switchYouTube.tag = null
                }
                ScrollDataManager.PKG_SNAPCHAT -> {
                    bLight.switchSnapchat.tag = "PROGRAMMATIC"
                    bLight.switchSnapchat.isChecked = isEnabled
                    bLight.switchSnapchat.tag = null
                }
                ScrollDataManager.PKG_FACEBOOK -> {
                    bLight.switchFacebook.tag = "PROGRAMMATIC"
                    bLight.switchFacebook.isChecked = isEnabled
                    bLight.switchFacebook.tag = null
                }
            }
        }
    }

    private fun formatMinuteOfDay(minute: Int): String =
        android.text.format.DateFormat.getTimeFormat(this).format(
            java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, minute / 60)
                set(java.util.Calendar.MINUTE, minute % 60)
            }.time
        )

    private fun describeDowntime(d: Downtime): String {
        val days = when (d.days) {
            Downtime.ALL_DAYS -> "Every day"
            Downtime.WEEKDAYS -> "Mon-Fri"
            Downtime.WEEKENDS -> "Sat-Sun"
            else -> "Custom days"
        }
        val now = when {
            d.removeAtMidnight -> " (removed at midnight)"
            d.isActive() -> " (now)"
            else -> ""
        }
        return "${formatMinuteOfDay(d.startMinute)} - ${formatMinuteOfDay(d.endMinute)} · $days$now"
    }

    /**
     * Bedtime / study hours: the curtain closes fully on every monitored app. Adding a window is
     * always allowed; removing one is the loosening path, so it is refused while that window is
     * running (when the urge hits) and needs the guardian's unlock on a guarded or linked phone.
     */
    /** Offers to pin the Clawse widget; falls back to instructions when the launcher can't pin. */
    private fun requestPinWidget() {
        val mgr = getSystemService(android.appwidget.AppWidgetManager::class.java)
        val provider = android.content.ComponentName(this, com.antiscroller.kitty.widget.ClawseWidgetProvider::class.java)
        if (mgr != null && mgr.isRequestPinAppWidgetSupported) {
            mgr.requestPinAppWidget(provider, null, null)
        } else {
            Toast.makeText(this, "Press and hold your home screen, tap Widgets, and pick Clawse.", Toast.LENGTH_LONG).show()
        }
    }

    private fun showDowntimeDialog() {
        val windows = dataManager.downtimes
        val builder = themedDialog()
            .setTitle("Downtime")
            .setPositiveButton("Add downtime") { _, _ -> pickNewDowntime() }
            .setNegativeButton("Done", null)
        if (windows.isEmpty()) {
            builder.setMessage("Pick bedtime or study hours. During them the curtain closes fully on every app Clawse watches, no matter how many reels are left.")
        } else {
            builder.setItems(windows.map { describeDowntime(it) }.toTypedArray()) { _, which ->
                confirmRemoveDowntime(windows[which])
            }
        }
        builder.show()
    }

    private fun confirmRemoveDowntime(target: Downtime) {
        val guarded = dataManager.isGuardianLockEnabled || dataManager.isChildModeEnabled
        if (guarded && !dataManager.isMaintenanceModeActive()) {
            Toast.makeText(this, "Ask your guardian to unlock settings to remove a downtime.", Toast.LENGTH_LONG).show()
            return
        }
        if (target.removeAtMidnight) return
        val immediate = dataManager.isMaintenanceModeActive()
        themedDialog()
            .setTitle("Remove this downtime?")
            .setMessage(if (immediate) describeDowntime(target) else
                "${describeDowntime(target)}\n\nTo stop late-night impulses, it keeps running today and is removed at midnight (00:00).")
            .setPositiveButton(if (immediate) "Remove" else "Remove at midnight") { _, _ ->
                dataManager.downtimes = dataManager.downtimes.map {
                    if (it == target) it.copy(removeAtMidnight = true) else it
                }.filterNot { immediate && it.removeAtMidnight }
                showDowntimeDialog()
            }
            .setNegativeButton("Keep", null)
            .show()
    }

    private fun pickNewDowntime() {
        TimePickerDialog(this, { _, sh, sm ->
            TimePickerDialog(this, { _, eh, em ->
                val dayOptions = arrayOf("Every day", "Mon-Fri", "Sat-Sun")
                val dayMasks = intArrayOf(Downtime.ALL_DAYS, Downtime.WEEKDAYS, Downtime.WEEKENDS)
                themedDialog()
                    .setTitle("Which days does it start on?")
                    .setItems(dayOptions) { _, which ->
                        val added = Downtime(sh * 60 + sm, eh * 60 + em, dayMasks[which])
                        if (added.startMinute == added.endMinute) {
                            Toast.makeText(this, "Start and end can't be the same time.", Toast.LENGTH_SHORT).show()
                            return@setItems
                        }
                        dataManager.downtimes = dataManager.downtimes + added
                        Toast.makeText(this, "Downtime added: ${describeDowntime(added)}", Toast.LENGTH_SHORT).show()
                        showDowntimeDialog()
                    }
                    .show()
            }, 7, 0, android.text.format.DateFormat.is24HourFormat(this)).apply { setTitle("Downtime ends") }.show()
        }, 22, 0, android.text.format.DateFormat.is24HourFormat(this)).apply { setTitle("Downtime starts") }.show()
    }

    private fun showTargetAppsAndFoundationsDialog() {
        val layoutRes = themedLayout(this, R.layout.dialog_target_apps_light, R.layout.dialog_target_apps)
        val dialogView = layoutInflater.inflate(layoutRes, null)

        class AppRow(val pkg: String, val switchView: android.widget.CompoundButton, val tvSub: TextView, val tvStatus: TextView, val btnConfig: View)
        fun row(pkg: String, switchId: Int, subId: Int, statusId: Int, configId: Int) = AppRow(
            pkg, dialogView.findViewById(switchId), dialogView.findViewById(subId), dialogView.findViewById(statusId), dialogView.findViewById(configId)
        )
        val rows = listOf(
            row(ScrollDataManager.PKG_INSTAGRAM, R.id.switchTargetInstagram, R.id.tvSubtitleInstagram, R.id.tvStatusInstagram, R.id.btnConfigTargetInstagram),
            row(ScrollDataManager.PKG_YOUTUBE, R.id.switchTargetYouTube, R.id.tvSubtitleYouTube, R.id.tvStatusYouTube, R.id.btnConfigTargetYouTube),
            row(ScrollDataManager.PKG_SNAPCHAT, R.id.switchTargetSnapchat, R.id.tvSubtitleSnapchat, R.id.tvStatusSnapchat, R.id.btnConfigTargetSnapchat),
            row(ScrollDataManager.PKG_FACEBOOK, R.id.switchTargetFacebook, R.id.tvSubtitleFacebook, R.id.tvStatusFacebook, R.id.btnConfigTargetFacebook),
            row(ScrollDataManager.PKG_TIKTOK, R.id.switchTargetTikTok, R.id.tvSubtitleTikTok, R.id.tvStatusTikTok, R.id.btnConfigTargetTikTok),
            row(ScrollDataManager.PKG_REDDIT, R.id.switchTargetReddit, R.id.tvSubtitleReddit, R.id.tvStatusReddit, R.id.btnConfigTargetReddit),
            row(ScrollDataManager.PKG_X, R.id.switchTargetX, R.id.tvSubtitleX, R.id.tvStatusX, R.id.btnConfigTargetX),
            row(ScrollDataManager.PKG_BROWSERS, R.id.switchTargetBrowsers, R.id.tvSubtitleBrowsers, R.id.tvStatusBrowsers, R.id.btnConfigTargetBrowsers)
        )
        val switchYtAll = dialogView.findViewById<android.widget.CompoundButton>(R.id.switchTargetYouTubeAllVideos)
        val wholeFeedSwitches = mapOf(
            ScrollDataManager.PKG_REDDIT to dialogView.findViewById<android.widget.CompoundButton>(R.id.switchTargetRedditWholeFeed),
            ScrollDataManager.PKG_X to dialogView.findViewById<android.widget.CompoundButton>(R.id.switchTargetXWholeFeed)
        )
        val btnClose = dialogView.findViewById<View>(R.id.btnCloseTargetApps)

        fun updateAppRow(r: AppRow) {
            val rule = dataManager.getAppRule(r.pkg)
            r.switchView.tag = "PROGRAMMATIC"
            r.switchView.isChecked = dataManager.isPackageMonitored(r.pkg)
            r.switchView.tag = null

            val modeStr = if (rule.mode == ScrollDataManager.AppRule.MODE_TIME) "${rule.timeLimitMinutes}m/day (Time)" else "Counts toward daily limit"
            val schedStr = if (rule.scheduleEnabled) " · ${String.format("%02d:%02d-%02d:%02d", rule.startHour, rule.startMinute, rule.endHour, rule.endMinute)}" else ""
            r.tvSub.text = "$modeStr$schedStr"

            if (dataManager.isAppPendingDisable(r.pkg)) {
                r.tvStatus.visibility = View.VISIBLE
                r.tvStatus.text = "⏳ Turning OFF tomorrow at midnight (00:00)"
            } else {
                r.tvStatus.visibility = View.GONE
            }
        }

        val tvGlobalLimit = dialogView.findViewById<TextView>(R.id.tvGlobalReelLimit)
        dialogView.findViewById<View>(R.id.btnChangeGlobalReelLimit).setOnClickListener { showChangeLimitDialog() }

        fun refreshAllRows() {
            val limit = dataManager.maxDailyScrolls
            tvGlobalLimit.text = if (isLightMode) "Daily reel limit · $limit" else "DAILY REEL LIMIT · $limit"
            rows.forEach { updateAppRow(it) }
            switchYtAll.tag = "PROGRAMMATIC"
            switchYtAll.isChecked = dataManager.isYouTubeAllVideosEnabled
            switchYtAll.tag = null
            for ((pkg, sw) in wholeFeedSwitches) {
                sw.tag = "PROGRAMMATIC"
                sw.isChecked = dataManager.isWholeFeedEnabled(pkg)
                sw.tag = null
            }
        }

        refreshAllRows()

        fun handleAppToggle(pkg: String, appName: String, switchView: android.widget.CompoundButton, isChecked: Boolean) {
            if (switchView.tag == "PROGRAMMATIC") return
            if (isChecked) {
                dataManager.setAppMonitoredImmediate(pkg, true)
                syncAppSwitchUI(pkg, true)
                refreshAllRows()
                Toast.makeText(this, "$appName protection active immediately!", Toast.LENGTH_SHORT).show()
            } else {
                switchView.tag = "PROGRAMMATIC"
                switchView.isChecked = true
                switchView.tag = null

                if (checkGuardianLocked()) return
                if (dataManager.isMaintenanceModeActive()) {
                    dataManager.setAppMonitoredImmediate(pkg, false)
                    syncAppSwitchUI(pkg, false)
                    refreshAllRows()
                    Toast.makeText(this, "$appName protection turned off by Guardian.", Toast.LENGTH_SHORT).show()
                    return
                }
                // New-in-1.0.84 apps were auto-enrolled by the update: let the first turn-off be instant.
                if (dataManager.canTurnOffInstantly(pkg)) {
                    dataManager.consumeInstantOff(pkg)
                    dataManager.setAppMonitoredImmediate(pkg, false)
                    syncAppSwitchUI(pkg, false)
                    refreshAllRows()
                    Toast.makeText(this, "$appName protection turned off.", Toast.LENGTH_SHORT).show()
                    return
                }

                themedDialog()
                    .setTitle("Anti-Doomscroll Cooling-Off")
                    .setMessage("To stop impulsive binge scrolling, turning off protection for $appName cannot be done instantly during an active day.\n\nSchedule turning off protection starting tomorrow at midnight (00:00)?")
                    .setPositiveButton("Schedule for Tomorrow") { _, _ ->
                        dataManager.setAppPendingDisable(pkg, true)
                        refreshAllRows()
                        Toast.makeText(this, "Protection stays active today and will turn off tomorrow at midnight.", Toast.LENGTH_LONG).show()
                    }
                    .setNegativeButton("Keep Active Today", null)
                    .show()
            }
        }

        for (r in rows) {
            val name = ScrollDataManager.APP_NAMES.getValue(r.pkg)
            r.switchView.setOnCheckedChangeListener { _, isChecked -> handleAppToggle(r.pkg, name, r.switchView, isChecked) }
            r.btnConfig.setOnClickListener { showAppRuleDialog(r.pkg) { refreshAllRows() } }
        }

        switchYtAll.setOnCheckedChangeListener { _, isChecked ->
            if (switchYtAll.tag == "PROGRAMMATIC") return@setOnCheckedChangeListener
            if (!isChecked && checkGuardianLocked()) {
                switchYtAll.tag = "PROGRAMMATIC"
                switchYtAll.isChecked = true
                switchYtAll.tag = null
                return@setOnCheckedChangeListener
            }
            dataManager.isYouTubeAllVideosEnabled = isChecked
            val msg = if (isChecked) "YouTube protection set to entire app (feeds & videos)." else "YouTube protection set to Shorts only."
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }

        for ((pkg, sw) in wholeFeedSwitches) {
            sw.setOnCheckedChangeListener { _, isChecked ->
                if (sw.tag == "PROGRAMMATIC") return@setOnCheckedChangeListener
                if (!isChecked && checkGuardianLocked()) {
                    sw.tag = "PROGRAMMATIC"
                    sw.isChecked = true
                    sw.tag = null
                    return@setOnCheckedChangeListener
                }
                dataManager.setWholeFeedEnabled(pkg, isChecked)
                val name = ScrollDataManager.APP_NAMES.getValue(pkg)
                val msg = if (isChecked) "$name: scrolling anywhere in the feed now counts." else "$name: only the full-screen video player counts."
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            }
        }

        val dialog = themedDialog()
            .setView(dialogView)
            .create()

        applyGlassBlur(dialog)
        btnClose.setOnClickListener { dialog.dismiss() }
        dialog.show()
        // Back from the limit or per-app dialogs: show what they changed.
        dialog.window?.decorView?.viewTreeObserver?.addOnWindowFocusChangeListener { hasFocus -> if (hasFocus) refreshAllRows() }
    }

}
