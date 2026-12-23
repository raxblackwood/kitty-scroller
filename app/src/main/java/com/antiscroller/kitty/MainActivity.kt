package com.antiscroller.kitty

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.app.TimePickerDialog
import android.app.admin.DevicePolicyManager
import android.appwidget.AppWidgetManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.text.InputType
import android.text.TextUtils
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.antiscroller.kitty.admin.KittyAdminReceiver
import com.antiscroller.kitty.audio.CatPurrSoundManager
import com.antiscroller.kitty.auth.GoogleAuthManager
import com.antiscroller.kitty.billing.BillingManager
import com.antiscroller.kitty.data.Downtime
import com.antiscroller.kitty.data.ScrollDataManager
import com.antiscroller.kitty.databinding.ActivityMainPearlBinding
import com.antiscroller.kitty.guardian.GuardianAlertManager
import com.antiscroller.kitty.guardian.GuardianLinkManager
import com.antiscroller.kitty.overlay.KittyOverlayManager
import com.antiscroller.kitty.service.KittyAccessibilityService
import com.antiscroller.kitty.ui.PaywallBottomSheetDialog
import com.antiscroller.kitty.ui.applyThemeNightMode
import com.antiscroller.kitty.ui.pearl.PearlHostCallbacks
import com.antiscroller.kitty.ui.pearl.PearlMainController
import com.antiscroller.kitty.ui.pearl.PearlSkinsCatalog
import com.antiscroller.kitty.ui.themedDialog
import com.antiscroller.kitty.ui.themedLayout
import com.antiscroller.kitty.widget.ClawseWidgetProvider
import com.antiscroller.kitty.worker.DailyResetWorker
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.material.color.MaterialColors
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import com.google.firebase.firestore.ListenerRegistration

class MainActivity : AppCompatActivity(), PearlHostCallbacks {

    private lateinit var binding: ActivityMainPearlBinding
    private lateinit var pearl: PearlMainController

    override lateinit var dataManager: ScrollDataManager
        private set
    private lateinit var overlayManager: KittyOverlayManager
    private lateinit var purrSoundManager: CatPurrSoundManager
    private lateinit var devicePolicyManager: DevicePolicyManager
    private lateinit var adminComponent: ComponentName
    private lateinit var billingManager: BillingManager

    private val handler = Handler(Looper.getMainLooper())
    private var initialSetupDialog: AlertDialog? = null
    companion object {
        const val ACTION_ENABLE_ACCESSIBILITY = "com.antiscroller.kitty.ENABLE_ACCESSIBILITY"
    }

    private var onboardingDialog: AlertDialog? = null
    private var accessibilityDisclosure: android.app.Dialog? = null
    private var appOpsListener: AppOpsManager.OnOpChangedListener? = null
    private var activeBlurCount = 0
    private var pairingListener: ListenerRegistration? = null
    private var guardianLinksListener: List<ListenerRegistration>? = null
    private var lastGuardianLinks: List<GuardianLinkManager.LinkStatus> = emptyList()
    private var childConfigRegistration: ListenerRegistration? = null
    private val syncedPinKeys = mutableSetOf<String>()

    private var bannerAdView: AdView? = null
    private var bannerLoaded = false
    private var bannerRetryDelayMs = 15_000L
    private val bannerRetry = Runnable { bannerAdView?.loadAd(AdRequest.Builder().build()) }
    private var skipPaywallThisLaunch = false
    private var hasRequestedNotifThisSession = false
    private lateinit var appUpdateManager: AppUpdateManager
    private var hasCheckedPlayUpdateThisSession = false
    private var updateReadyDialogShowing = false
    private val appUpdateLauncher =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { }
    private val installStateListener = InstallStateUpdatedListener { state ->
        if (state.installStatus() == InstallStatus.DOWNLOADED) {
            showUpdateDownloadedDialog()
        }
    }

    private val isNightMode: Boolean
        get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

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
            pearl.refreshAll()
            if (isDeviceAdminActive()) {
                then?.invoke()
            } else {
                Toast.makeText(this, "Device Admin is needed so the home screen can't uninstall Clawse.", Toast.LENGTH_LONG).show()
            }
        }

    override fun attachBaseContext(newBase: Context) {
        applyThemeNightMode(newBase)
        super.attachBaseContext(newBase)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val isSoftClay = ScrollDataManager.isSoftClay(ScrollDataManager.getInstance(this).getUiTheme())
        setTheme(if (isSoftClay) R.style.Theme_AntiScrollerKitty_SoftClay else R.style.Theme_AntiScrollerKitty_Pearl)
        super.onCreate(savedInstanceState)

        dataManager = ScrollDataManager.getInstance(this)
        dataManager.loadCachedPairedChild()?.takeIf { dataManager.guardianModeLinkCodes.contains(it.code) }?.let { cached ->
            lastGuardianLinks = listOf(
                GuardianLinkManager.LinkStatus(
                    code = cached.code,
                    isPaired = true,
                    childDeviceName = cached.deviceName,
                    lastHeartbeat = null,
                    isOffline = cached.isOffline,
                    todayScrollCount = cached.todayScrollCount,
                    dailyLimit = cached.dailyLimit,
                    isReelsAllowed = cached.isReelsAllowed
                )
            )
        }
        binding = ActivityMainPearlBinding.inflate(layoutInflater)
        setContentView(binding.root)

        window.statusBarColor = ContextCompat.getColor(
            this,
            if (isSoftClay) R.color.clay_bg else R.color.pearl_bg_top
        )
        window.navigationBarColor = ContextCompat.getColor(
            this,
            if (isSoftClay) R.color.clay_bg else R.color.pearl_bg_bottom
        )
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        val lightBars = isSoftClay || !isNightMode
        insetsController.isAppearanceLightStatusBars = lightBars
        insetsController.isAppearanceLightNavigationBars = lightBars

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, windowInsets ->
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
                pearl.refreshAll()
                if (isPremiumUser()) hideAndDestroyBannerAd()
            }
        }
        appUpdateManager = AppUpdateManagerFactory.create(this)
        appUpdateManager.registerListener(installStateListener)

        DailyResetWorker.scheduleMidnightReset(this)

        try {
            val appOps = getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            val listener = AppOpsManager.OnOpChangedListener { _, pkg ->
                if (pkg == packageName) {
                    runOnUiThread { pearl.refreshPermissionsUi() }
                }
            }
            appOpsListener = listener
            appOps?.startWatchingMode(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, packageName, listener)
        } catch (e: Exception) {
            Log.w("MainActivity", "Failed to register AppOps watcher", e)
        }

        pearl = PearlMainController(this, binding, this)
        pearl.init()
        handleDebugPromoIntent(intent)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!pearl.onBackPressed()) {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        if (!dataManager.hasSkippedFirstPaywallPrompt) {
            dataManager.hasSkippedFirstPaywallPrompt = true
            skipPaywallThisLaunch = true
        }
        setupAdBanner()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDebugPromoIntent(intent)
    }

    private fun handleDebugPromoIntent(launchIntent: Intent?) {
        if (!BuildConfig.DEBUG) return
        Log.i("ClawseDebug", "promoDeviceId=${dataManager.promoDeviceId} unlocked=${dataManager.isPromoUnlocked}")
        val key = launchIntent?.getStringExtra("debug_promo_key")?.trim()
        if (!key.isNullOrEmpty()) {
            val ok = dataManager.redeemPromoKey(key)
            Log.i("ClawseDebug", "promoRedeemResult=$ok unlocked=${dataManager.isPromoUnlocked}")
            if (ok) {
                pearl.refreshAll()
                if (isPremiumUser()) hideAndDestroyBannerAd()
                Toast.makeText(this, "Premium unlocked on this phone!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (::pearl.isInitialized && pearl.onDispatchTouchEvent(ev)) {
            val cancel = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
            return true
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onPause() {
        handler.removeCallbacks(paywallRunnable)
        if (::pearl.isInitialized) pearl.setSwipeCueActive(false)
        bannerAdView?.pause()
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

        pearl.refreshAll()
        if (pearl.syncAuthGate()) {
            pearl.setSwipeCueActive(false)
            return
        }
        binding.homeMorphContainer.resetIdleIfNeeded()
        binding.homeTopModeMorph.resetIdleIfNeeded()
        pearl.setSwipeCueActive(true)
        handler.postDelayed({ pearl.refreshPermissionsUi() }, 200)
        handler.postDelayed({ pearl.refreshPermissionsUi() }, 500)
        handler.postDelayed({ pearl.refreshPermissionsUi() }, 1000)

        continueAfterAuthGate()
    }

    override fun onAuthGateCleared() {
        binding.homeMorphContainer.resetIdleIfNeeded()
        binding.homeTopModeMorph.resetIdleIfNeeded()
        pearl.setSwipeCueActive(true)
        continueAfterAuthGate()
    }

    private fun continueAfterAuthGate() {
        GoogleAuthManager.loadEntitlementsFromAccount(this) {
            if (isFinishing || isDestroyed) return@loadEntitlementsFromAccount
            if (isPremiumUser()) hideAndDestroyBannerAd()
            pearl.refreshAll()
        }
        maybeAnnounceCatLoan()
        updateGuardianPhoneUI()
        startGuardianLinksListener()
        if (childConfigRegistration == null && dataManager.guardianLinkCode.isNotEmpty()) {
            childConfigRegistration = GuardianLinkManager.listenToChildLink(this)
        }

        if (intent.action == ACTION_ENABLE_ACCESSIBILITY) {
            intent.action = null
            if (!isAccessibilityGranted()) {
                openAccessibilitySettings()
                return
            }
        }

        if (!dataManager.isOnboardingCompleted) {
            showOnboardingCarousel()
        } else if (!dataManager.isInitialSetupDone) {
            showInitialSetupDialog()
        } else {
            if (!hasRequestedNotifThisSession && isAccessibilityGranted()) {
                hasRequestedNotifThisSession = true
                requestNotificationPermissionIfNeeded()
            }
            checkAndPromptPermissions()
            maybeShowPaywallOnOpen()
            checkForPlayStoreUpdate()
        }
    }

    private fun checkForPlayStoreUpdate() {
        appUpdateManager.appUpdateInfo
            .addOnSuccessListener { info ->
                if (isFinishing || isDestroyed) return@addOnSuccessListener
                if (info.installStatus() == InstallStatus.DOWNLOADED) {
                    showUpdateDownloadedDialog()
                    return@addOnSuccessListener
                }
                if (!hasCheckedPlayUpdateThisSession &&
                    info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                    info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)
                ) {
                    hasCheckedPlayUpdateThisSession = true
                    try {
                        appUpdateManager.startUpdateFlowForResult(
                            info,
                            appUpdateLauncher,
                            AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build()
                        )
                    } catch (e: Exception) {
                        Log.w("MainActivity", "Failed to start Play in-app update: ${e.message}")
                    }
                }
            }
            .addOnFailureListener { e ->
                // Expected on sideloaded/debug builds not installed from Google Play.
                Log.w("MainActivity", "Play in-app update check unavailable: ${e.message}")
            }
    }

    private fun showUpdateDownloadedDialog() {
        if (isFinishing || isDestroyed || updateReadyDialogShowing) return
        updateReadyDialogShowing = true
        val dialog = themedDialog()
            .setTitle("Update ready")
            .setMessage("A new version of Clawse has finished downloading. Restart to install it.")
            .setPositiveButton("Restart") { _, _ -> appUpdateManager.completeUpdate() }
            .setNegativeButton("Later", null)
            .setOnDismissListener { updateReadyDialogShowing = false }
            .create()
        applyGlassBlur(dialog, transparentWindow = false)
        dialog.show()
    }

    override fun onDestroy() {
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            binding.root.setRenderEffect(null)
            binding.pearlContentBackdrop.setRenderEffect(null)
        }
        activeBlurCount = 0
        childConfigRegistration?.remove()
        childConfigRegistration = null
        initialSetupDialog?.dismiss()
        initialSetupDialog = null
        onboardingDialog?.dismiss()
        onboardingDialog = null
        accessibilityDisclosure?.dismiss()
        accessibilityDisclosure = null
        billingManager.endConnection()
        if (::appUpdateManager.isInitialized) {
            appUpdateManager.unregisterListener(installStateListener)
        }
        super.onDestroy()
    }

    // -------------------------------------------------------------------------
    // ADS & PAYWALL TIMING
    // -------------------------------------------------------------------------

    private fun isPremiumUser(): Boolean =
        dataManager.isCosmeticPackUnlocked || dataManager.hasPaidParentalSubscription

    private fun hideAndDestroyBannerAd() {
        handler.removeCallbacks(bannerRetry)
        bannerAdView?.pause()
        bannerAdView?.destroy()
        bannerAdView = null
        bannerLoaded = false
        binding.layoutAdContainer.removeAllViews()
        binding.layoutAdContainer.visibility = View.GONE
    }

    private fun setupAdBanner() {
        val container = binding.layoutAdContainer
        if (isPremiumUser()) {
            container.removeAllViews()
            container.visibility = View.GONE
            return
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
            val lp = android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL
            )
            container.addView(adView, lp)
            adView.loadAd(AdRequest.Builder().build())
        }
    }

    private val paywallOpenDelayMs = 3L * 60 * 1000
    private val paywallRunnable = Runnable {
        if (isFinishing || isDestroyed || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@Runnable
        if (pearl.isPermissionsPopupShowing() || !isPaywallDue()) return@Runnable
        if (supportFragmentManager.findFragmentByTag(PaywallBottomSheetDialog.TAG) != null) return@Runnable
        dataManager.lastPaywallPromptTs = System.currentTimeMillis()
        showPaywallDialog()
    }

    private fun maybeShowPaywallOnOpen() {
        if (skipPaywallThisLaunch) return
        if (dataManager.hasPaidParentalSubscription && dataManager.isCosmeticPackUnlocked) return
        if (pearl.isPermissionsPopupShowing() || !isPaywallDue()) return
        handler.removeCallbacks(paywallRunnable)
        handler.postDelayed(paywallRunnable, paywallOpenDelayMs)
    }

    private fun isPaywallDue(): Boolean {
        val last = dataManager.lastPaywallPromptTs
        return last == 0L || System.currentTimeMillis() - last >= 3L * 24 * 60 * 60 * 1000
    }

    // -------------------------------------------------------------------------
    // PEARL HOST CALLBACKS
    // -------------------------------------------------------------------------

    override fun isOverlayGranted(): Boolean = isOverlayPermissionGranted()

    override fun isAccessibilityGranted(): Boolean = isAccessibilityServiceEnabled(KittyAccessibilityService::class.java)

    override fun isBatteryOptimizationIgnored(): Boolean {
        val pm = getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(packageName)
    }

    override fun requestBatteryAndAutostart() {
        val pm = getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
        if (pm != null && !pm.isIgnoringBatteryOptimizations(packageName)) {
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
                Toast.makeText(this, "Tap Allow, then open Autostart on Xiaomi/Vivo/Oppo/Realme if available.", Toast.LENGTH_LONG).show()
                return
            } catch (_: Exception) {
                try {
                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    return
                } catch (_: Exception) { }
            }
        }
        // Try OEM-specific Autostart / Background launch screens (Xiaomi/MIUI, Oppo/Realme/OnePlus, Vivo, Huawei, Samsung)
        val oemIntents = listOf(
            Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
            Intent().setComponent(ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity")),
            Intent().setComponent(ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity")),
            Intent().setComponent(ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager")),
            Intent().setComponent(ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")),
            Intent().setComponent(ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")),
            Intent().setComponent(ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"))
        )
        for (intent in oemIntents) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (packageManager.resolveActivity(intent, 0) != null) {
                    startActivity(intent)
                    Toast.makeText(this, "Enable Autostart / Allow background for Clawse.", Toast.LENGTH_LONG).show()
                    return
                }
            } catch (_: Exception) { }
        }
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            Toast.makeText(this, "Set Battery to Unrestricted so Android doesn't kill Clawse.", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            Toast.makeText(this, "Disable battery optimization for Clawse in Settings.", Toast.LENGTH_LONG).show()
        }
    }

    override fun isDeviceAdminActive(): Boolean =
        try { devicePolicyManager.isAdminActive(adminComponent) } catch (_: Exception) { false }

    override fun requestOverlayPermission() {
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            } catch (_: Exception) {
                Toast.makeText(this, "Please allow 'Display over other apps' in Settings", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** Play policy: nothing may open Accessibility settings to enable us without an explicit Agree here first. */
    override fun openAccessibilitySettings() {
        if (accessibilityDisclosure?.isShowing == true) return
        val dialog = themedDialog()
            .setTitle(R.string.accessibility_disclosure_title)
            .setMessage(R.string.accessibility_disclosure_message)
            .setPositiveButton(R.string.accessibility_disclosure_agree) { _, _ -> launchAccessibilitySettings() }
            .setNegativeButton(R.string.accessibility_disclosure_decline, null)
            .setCancelable(false) // Back or an outside tap must never read as an answer
            .create()
        applyGlassBlur(dialog, transparentWindow = false)
        accessibilityDisclosure = dialog
        dialog.show()
    }

    private fun launchAccessibilitySettings() {
        startActivity(KittyAccessibilityService.createAccessibilitySettingsIntent(this))
        Toast.makeText(this, "Tap 'Clawse' under Downloaded / Installed apps and turn it ON", Toast.LENGTH_LONG).show()
    }

    override fun disableAccessibilityFromUi() {
        if (KittyAccessibilityService.disableFromApp()) {
            Toast.makeText(this, "Clawse Accessibility turned off.", Toast.LENGTH_SHORT).show()
            handler.postDelayed({ pearl.refreshPermissionsUi() }, 250)
            handler.postDelayed({ pearl.refreshPermissionsUi() }, 700)
        } else {
            launchAccessibilitySettings() // turning it off needs no consent
        }
    }

    override fun requestDeviceAdmin(onGranted: (() -> Unit)?) {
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

    override fun attemptChangeDailyLimit(newLimit: Int) {
        if (checkGuardianLocked()) return
        val currentLimit = dataManager.maxDailyScrolls
        if (newLimit < 5) {
            Toast.makeText(this, "Minimum allowed limit is 5 reels.", Toast.LENGTH_SHORT).show()
            pearl.refreshHome()
            return
        }
        if (newLimit > 250) {
            Toast.makeText(this, "Maximum allowed limit is 250 reels.", Toast.LENGTH_SHORT).show()
            pearl.refreshHome()
            return
        }
        if (newLimit == currentLimit) return

        if (newLimit < currentLimit) {
            dataManager.maxDailyScrolls = newLimit
            dataManager.pendingMaxDailyScrolls = 0
            pearl.refreshHome()
            Toast.makeText(this, "Daily limit tightened to $newLimit reels!", Toast.LENGTH_SHORT).show()
            return
        }

        if (dataManager.isMaintenanceModeActive()) {
            dataManager.maxDailyScrolls = newLimit
            dataManager.pendingMaxDailyScrolls = 0
            pearl.refreshHome()
            Toast.makeText(this, "Daily limit updated to $newLimit reels by Guardian.", Toast.LENGTH_SHORT).show()
            return
        }

        val isReached = dataManager.isLimitReached()
        val title = if (isReached) "Today's Limit Reached" else "24-Hour Cooling-Off"
        val message = if (isReached) {
            "You have already reached your limit of $currentLimit reels today!\n\nTo break the compulsive doomscrolling habit, you cannot increase your cap today.\n\nSchedule this increase ($newLimit reels) for tomorrow at midnight (00:00)?"
        } else {
            "To prevent impulsive binge scrolling, increasing your cap from $currentLimit to $newLimit reels takes effect tomorrow at midnight (00:00).\n\nTightening your limit is always applied immediately.\n\nSchedule this limit increase for tomorrow?"
        }

        themedDialog()
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("Schedule for Tomorrow ($newLimit Reels)") { _, _ ->
                dataManager.pendingMaxDailyScrolls = newLimit
                pearl.refreshHome()
                Toast.makeText(this, "Scheduled: Daily limit will increase to $newLimit reels tomorrow at midnight.", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Keep Today's Cap ($currentLimit)", null)
            .show()
    }

    override fun showPromptNumberDialog(current: Int, onPicked: (Int) -> Unit) {
        val builder = themedDialog()
        val ctx = builder.context
        val ink = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSurface, Color.BLACK)
        val input = EditText(ctx).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            maxLines = 1
            gravity = Gravity.CENTER
            textSize = 22f
            setPadding(40, 40, 40, 40)
            setTextColor(ink)
            setText(current.toString())
            setSelection(text.length)
        }
        builder
            .setTitle("Daily reel limit")
            .setView(input)
            .setPositiveButton("Set") { _, _ ->
                val v = input.text.toString().trim().toIntOrNull()
                if (v != null && v in 5..250) {
                    onPicked(v)
                } else {
                    Toast.makeText(this, "Enter between 5 and 250 reels.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun toggleStrictModeFromUi(turnOn: Boolean) {
        if (turnOn) {
            promptStrictMode("Cancel")
        } else if (ScrollDataManager.isUninstallWindowOpen() || dataManager.isMaintenanceModeActive()) {
            dataManager.isStrictModeEnabled = false
            pearl.refreshAll()
            Toast.makeText(this, "Strict Mode off.", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Strict Mode can only be turned off between 5:50 and 6:00 AM.", Toast.LENGTH_LONG).show()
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
                    pearl.refreshAll()
                    Toast.makeText(this, "Strict Mode on. Removal opens 5:50 to 6:00 AM.", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton(declineLabel, null)
            .show()
    }

    private fun maybeOfferStrictModeAfterSetup() {
        if (dataManager.isStrictModeOffered || dataManager.isStrictModeEnabled) return
        if (!isAccessibilityGranted()) return
        dataManager.isStrictModeOffered = true
        promptStrictMode("Not now")
    }

    override fun toggleHideShortFormButtons(turnOn: Boolean, onDone: () -> Unit) {
        if (turnOn) {
            dataManager.isHideReelsButtonEnabled = true
            dataManager.isPendingDisableHideReels = false
            dataManager.pendingDisableHideReelsAt = 0L
            Toast.makeText(this, "Short-form video buttons hidden across apps.", Toast.LENGTH_SHORT).show()
            onDone()
            return
        }
        if (checkGuardianLocked()) {
            onDone()
            return
        }
        if (dataManager.isMaintenanceModeActive()) {
            dataManager.isHideReelsButtonEnabled = false
            dataManager.isPendingDisableHideReels = false
            dataManager.pendingDisableHideReelsAt = 0L
            Toast.makeText(this, "Buttons restored by Guardian.", Toast.LENGTH_SHORT).show()
            onDone()
            return
        }
        if (dataManager.isPendingDisableHideReels) {
            val remainingMs = dataManager.pendingDisableHideReelsAt - System.currentTimeMillis()
            val hoursRemaining = if (remainingMs > 0) (remainingMs / (1000 * 60 * 60)).coerceAtLeast(1) else 0
            themedDialog()
                .setTitle("24-Hour Timer Active")
                .setMessage("Short-form button hider is scheduled to turn OFF in approximately $hoursRemaining hour(s) (tomorrow at midnight).\n\nCancel the scheduled turn-off?")
                .setPositiveButton("Keep Hiding Buttons") { _, _ -> onDone() }
                .setNegativeButton("Cancel Scheduled Turn-Off") { _, _ ->
                    dataManager.isPendingDisableHideReels = false
                    dataManager.pendingDisableHideReelsAt = 0L
                    Toast.makeText(this, "Scheduled turn-off cancelled.", Toast.LENGTH_SHORT).show()
                    onDone()
                }
                .show()
        } else {
            themedDialog()
                .setTitle("24-Hour Cooling-Off")
                .setMessage("Turning off the Short-Form Button Hider cannot be done instantly during an active day.\n\nSchedule turning off for tomorrow at midnight (00:00)?")
                .setPositiveButton("Schedule for Tomorrow") { _, _ ->
                    dataManager.isPendingDisableHideReels = true
                    dataManager.pendingDisableHideReelsAt = System.currentTimeMillis() + 24 * 60 * 60 * 1000L
                    Toast.makeText(this, "Scheduled: Buttons stay hidden today and turn off tomorrow at midnight.", Toast.LENGTH_LONG).show()
                    onDone()
                }
                .setNegativeButton("Keep Active Today") { _, _ -> onDone() }
                .show()
        }
    }

    override fun toggleAppMonitored(pkg: String, appName: String, turnOn: Boolean, onDone: () -> Unit) {
        if (turnOn) {
            dataManager.setAppMonitoredImmediate(pkg, true)
            Toast.makeText(this, "$appName protection active immediately!", Toast.LENGTH_SHORT).show()
            onDone()
            return
        }
        if (checkGuardianLocked()) {
            onDone()
            return
        }
        if (dataManager.isMaintenanceModeActive()) {
            dataManager.setAppMonitoredImmediate(pkg, false)
            Toast.makeText(this, "$appName protection turned off by Guardian.", Toast.LENGTH_SHORT).show()
            onDone()
            return
        }
        if (dataManager.canTurnOffInstantly(pkg)) {
            dataManager.consumeInstantOff(pkg)
            dataManager.setAppMonitoredImmediate(pkg, false)
            Toast.makeText(this, "$appName protection turned off.", Toast.LENGTH_SHORT).show()
            onDone()
            return
        }
        themedDialog()
            .setTitle("Anti-Doomscroll Cooling-Off")
            .setMessage("To stop impulsive binge scrolling, turning off protection for $appName cannot be done instantly during an active day.\n\nSchedule turning off protection starting tomorrow at midnight (00:00)?")
            .setPositiveButton("Schedule for Tomorrow") { _, _ ->
                dataManager.setAppPendingDisable(pkg, true)
                Toast.makeText(this, "Protection stays active today and will turn off tomorrow at midnight.", Toast.LENGTH_LONG).show()
                onDone()
            }
            .setNegativeButton("Keep Active Today") { _, _ -> onDone() }
            .show()
    }

    override fun toggleYouTubeAllVideos(turnOn: Boolean, onDone: () -> Unit) {
        if (!turnOn && checkGuardianLocked()) {
            onDone()
            return
        }
        dataManager.isYouTubeAllVideosEnabled = turnOn
        val msg = if (turnOn) "YouTube protection set to entire app (feeds & videos)." else "YouTube protection set to Shorts only."
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        onDone()
    }

    override fun toggleWholeFeed(pkg: String, turnOn: Boolean, onDone: () -> Unit) {
        if (!turnOn && checkGuardianLocked()) {
            onDone()
            return
        }
        dataManager.setWholeFeedEnabled(pkg, turnOn)
        val name = ScrollDataManager.APP_NAMES.getValue(pkg)
        val msg = if (turnOn) "$name: scrolling anywhere in the feed now counts." else "$name: only the full-screen video player counts."
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        onDone()
    }

    override fun checkGuardianLocked(): Boolean {
        if (!dataManager.isLooseningLocked()) return false
        val msg = if (dataManager.isGuardianLockEnabled) {
            "Locked by Guardian PIN. Open Modes -> Guardian -> Unlock (5m) to make changes."
        } else {
            "Your guardian manages limits on this phone. They can change them from their Clawse app."
        }
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        return true
    }

    override fun resetTodayCount() {
        sendBroadcast(Intent(KittyAccessibilityService.ACTION_RESET_REELS).setPackage(packageName))
        dataManager.resetDailyCount()
        dataManager.resetAppUsage()
        pearl.refreshHome()
        Toast.makeText(this, "Today's scroll counter reset to 0.", Toast.LENGTH_SHORT).show()
    }

    override fun playNormalPurr() {
        purrSoundManager.playNormalPurr()
    }

    override fun applyThemeChange(rawChoice: String) {
        val currentRaw = dataManager.getStoredUiThemeRaw()
        dataManager.setUiTheme(rawChoice)
        applyThemeNightMode(this)
        if (currentRaw != rawChoice) {
            recreate()
        } else {
            pearl.refreshAll()
        }
    }

    override fun getLastGuardianLinks(): List<GuardianLinkManager.LinkStatus> = lastGuardianLinks

    override fun cancelPendingGuardianInvite(onDone: () -> Unit) {
        val pairedCodes = lastGuardianLinks.filter { it.isPaired }.map { it.code }.toSet()
        val unclaimedCodes = dataManager.guardianModeLinkCodes.filter { it !in pairedCodes }
        dataManager.guardianModeLinkCodes = dataManager.guardianModeLinkCodes - unclaimedCodes.toSet()
        lastGuardianLinks = lastGuardianLinks.filter { it.isPaired }
        for (code in unclaimedCodes) {
            GuardianLinkManager.unlink(this, code) {}
        }
        startGuardianLinksListener()
        pearl.refreshAll()
        onDone()
    }

    override fun requestPinWidget() {
        val mgr = getSystemService(AppWidgetManager::class.java)
        val provider = ComponentName(this, ClawseWidgetProvider::class.java)
        if (mgr != null && mgr.isRequestPinAppWidgetSupported) {
            mgr.requestPinAppWidget(provider, null, null)
        } else {
            Toast.makeText(this, "Press and hold your home screen, tap Widgets, and pick Clawse.", Toast.LENGTH_LONG).show()
        }
    }

    override fun showPaywallDialog(targetProduct: String?) {
        val dialog = PaywallBottomSheetDialog.newInstance(targetProduct)
        dialog.setBillingManager(billingManager)
        dialog.onPurchaseCompletedListener = {
            pearl.refreshAll()
            if (isPremiumUser()) hideAndDestroyBannerAd()
        }
        dialog.show(supportFragmentManager, PaywallBottomSheetDialog.TAG)
    }

    // -------------------------------------------------------------------------
    // STREAKS & LOANED CATS
    // -------------------------------------------------------------------------

    override fun showStreakDialog() {
        val streak = dataManager.currentStreak
        val nextGoal = ((streak / ScrollDataManager.STREAK_DAYS_FOR_SKIN) + 1) * ScrollDataManager.STREAK_DAYS_FOR_SKIN
        val daysLeft = (nextGoal - streak).coerceAtLeast(1)
        val reward = if (dataManager.isCosmeticPackUnlocked) "" else
            "\n\nStay under ${ScrollDataManager.STREAK_MAX_REELS} reels and ${ScrollDataManager.STREAK_MAX_GAME_MINUTES}m of games for ${ScrollDataManager.STREAK_DAYS_FOR_SKIN} days in a row to permanently unlock a skin ($daysLeft day${if (daysLeft == 1) "" else "s"} to next unlock)."
        themedDialog()
            .setTitle("$streak-day streak")
            .setMessage("A clean day is under ${ScrollDataManager.STREAK_MAX_REELS} reels and under ${ScrollDataManager.STREAK_MAX_GAME_MINUTES} min of games.\n\nBest: ${dataManager.bestStreak} days.$reward")
            .setPositiveButton("OK", null)
            .show()
    }

    private fun maybeAnnounceCatLoan() {
        val unlocked = dataManager.lastStreakUnlockedTheme ?: return
        val prefs = getSharedPreferences("clawse_ui_flags", MODE_PRIVATE)
        val marker = "${dataManager.currentStreak}:$unlocked"
        if (prefs.getString("announced_streak_unlock", "") == marker) return
        prefs.edit().putString("announced_streak_unlock", marker).apply()
        val name = PearlSkinsCatalog.byTheme(unlocked).displayName
        themedDialog()
            .setTitle("${dataManager.currentStreak}-day streak!")
            .setMessage("You stayed under ${ScrollDataManager.STREAK_MAX_REELS} reels and ${ScrollDataManager.STREAK_MAX_GAME_MINUTES}m of games. $name is now permanently unlocked!")
            .setPositiveButton("Meet them") { _, _ -> pearl.refreshAll() }
            .show()
    }

    // -------------------------------------------------------------------------
    // GUARDIAN PIN, LINKING & CHILD SUPERVISION
    // -------------------------------------------------------------------------

    private fun applyGuardianLinksUpdate(links: List<GuardianLinkManager.LinkStatus>) {
        lastGuardianLinks = links
        val paired = links.firstOrNull { it.isPaired }
        if (paired != null) {
            dataManager.saveCachedPairedChild(
                code = paired.code,
                deviceName = paired.childDeviceName,
                todayScrollCount = paired.todayScrollCount,
                dailyLimit = paired.dailyLimit,
                isReelsAllowed = paired.isReelsAllowed,
                isOffline = paired.isOffline
            )
            if (dataManager.isGuardianLockEnabled) {
                val localHash = dataManager.guardianPinHash
                val localSalt = dataManager.guardianPinSalt
                val remotePin = ScrollDataManager.parseGuardianPinSync(paired.appLimits)
                val syncKey = "${paired.code}:$localHash:$localSalt"
                val remoteMatches = remotePin?.first == localHash && remotePin.second == localSalt
                if (localHash.isNotEmpty() && localSalt.isNotEmpty() &&
                    !remoteMatches && syncedPinKeys.add(syncKey)
                ) {
                    GuardianLinkManager.syncGuardianPinToChild(
                        this, paired.code, paired.appLimits, localHash, localSalt
                    ) { ok ->
                        if (!ok) syncedPinKeys.remove(syncKey)
                    }
                }
            }
        } else if (dataManager.guardianModeLinkCodes.isEmpty() || links.none { it.isPaired }) {
            dataManager.clearCachedPairedChild()
        }
        ClawseWidgetProvider.refresh(this)
        pearl.refreshAll()
    }

    private fun startGuardianLinksListener() {
        guardianLinksListener?.forEach { it.remove() }
        guardianLinksListener = null
        if (dataManager.guardianModeLinkCodes.isNotEmpty()) {
            guardianLinksListener = GuardianLinkManager.listenToGuardianLinks(this) { links ->
                if (isFinishing || isDestroyed) return@listenToGuardianLinks
                applyGuardianLinksUpdate(links)
            }
        } else {
            lastGuardianLinks = emptyList()
            dataManager.clearCachedPairedChild()
        }
    }

    private fun updateGuardianPhoneUI() {
        GuardianLinkManager.loadGuardianLinks(this) { links ->
            if (isFinishing || isDestroyed) return@loadGuardianLinks
            applyGuardianLinksUpdate(links)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun requireGuardianSubscription(): Boolean {
        if (dataManager.isParentalSubscribed) return true
        showPaywallDialog(BillingManager.PRODUCT_PARENTAL_MONTHLY)
        return false
    }

    override fun showSetPinDialog() {
        if (!requireGuardianSubscription()) return
        if (dataManager.isGuardianLockEnabled && !dataManager.isMaintenanceModeActive()) {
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
        if (!requireGuardianSubscription()) return
        showPromptDialog("Create 4-Digit Guardian PIN", isPassword = true) { newPin ->
            if (newPin.length >= 4) {
                dataManager.setGuardianPin(newPin)
                dataManager.unlockMaintenance(5)
                val localHash = dataManager.guardianPinHash
                val localSalt = dataManager.guardianPinSalt
                val pairedChildren = lastGuardianLinks.filter { it.isPaired }
                pearl.refreshAll()
                if (pairedChildren.isNotEmpty() && localHash.isNotEmpty() && localSalt.isNotEmpty()) {
                    var remaining = pairedChildren.size
                    var anyFailed = false
                    for (child in pairedChildren) {
                        val syncKey = "${child.code}:$localHash:$localSalt"
                        syncedPinKeys.add(syncKey)
                        GuardianLinkManager.syncGuardianPinToChild(
                            this, child.code, child.appLimits, localHash, localSalt
                        ) { ok ->
                            if (!ok) {
                                syncedPinKeys.remove(syncKey)
                                anyFailed = true
                            }
                            remaining--
                            if (remaining == 0 && !isFinishing && !isDestroyed) {
                                val msg = if (anyFailed) {
                                    "Guardian PIN saved locally. Sync failed; will retry online."
                                } else {
                                    "Guardian PIN set and synced to linked child phone!"
                                }
                                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                } else {
                    Toast.makeText(this, "Guardian PIN set! Settings & uninstallation are now protected.", Toast.LENGTH_LONG).show()
                }
                requestDeviceAdmin()
            } else {
                Toast.makeText(this, "PIN must be at least 4 digits!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun showUnlockPinDialog() {
        showPromptDialog("Enter Guardian Security PIN", isPassword = true) { inputPin ->
            if (dataManager.verifyPin(inputPin)) {
                dataManager.unlockMaintenance(5)
                pearl.refreshAll()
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
        val dialog = builder
            .setTitle(title)
            .setView(input)
            .setPositiveButton("Confirm") { _, _ -> onConfirmed(input.text.toString().trim()) }
            .setNegativeButton("Cancel", null)
            .create()
        applyGlassBlur(dialog, transparentWindow = false)
        dialog.show()
    }

    override fun showGuardianRoleChooserDialog() {
        val layoutRes = themedLayout(this, R.layout.dialog_guardian_role_light, R.layout.dialog_guardian_role)
        val dialogView = layoutInflater.inflate(layoutRes, null)
        val dialog = themedDialog().setView(dialogView).create()
        applyGlassBlur(dialog)

        dialogView.findViewById<View>(R.id.btnRoleGuardian).setOnClickListener {
            dialog.dismiss()
            showPairChildPhoneDialog()
        }
        dialogView.findViewById<View>(R.id.btnRoleChild).setOnClickListener {
            dialog.dismiss()
            showConfigureGuardianEndpointDialog { pearl.refreshAll() }
        }
        dialogView.findViewById<View>(R.id.btnCancelRole).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    override fun showConfigureGuardianEndpointDialog(onSaved: (() -> Unit)?) {
        val builder = themedDialog()
        val ctx = builder.context
        val ink = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSurface, Color.BLACK)
        val inkSoft = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY)
        val font = ResourcesCompat.getFont(ctx, R.font.nunito)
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
            text = "A bare topic (no https://) posts via the public ntfy.sh service. Use a long random topic, or a full webhook URL you control."
            setTextColor(inkSoft)
            textSize = 11f
            setPadding(labelInset, (4 * density).toInt(), 0, 0)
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

        val dialog = builder
            .setTitle("Enter Guardian Code")
            .setMessage("On the guardian's phone, open Modes -> Guardian and tap Send invite. Type the code it shows here.")
            .setView(layout)
            .setPositiveButton("Save") { _, _ ->
                val ep = etEndpoint.text.toString().trim()
                val dev = etDeviceName.text.toString().trim()
                val code = GuardianLinkManager.normalizeCode(etCode.text.toString())
                dataManager.guardianAlertEndpoint = ep
                if (dev.isNotEmpty()) dataManager.childDeviceName = dev
                if (code.isEmpty() || code == dataManager.guardianLinkCode) {
                    if (code.isEmpty()) dataManager.guardianLinkCode = ""
                    pearl.refreshAll()
                    onSaved?.invoke()
                    Toast.makeText(this, "Guardian configuration saved!", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                Toast.makeText(this, "Linking to guardian phone...", Toast.LENGTH_SHORT).show()
                GuardianLinkManager.claimLink(this, code, dataManager.childDeviceName) { ok, msg ->
                    Toast.makeText(this, if (ok) msg else "Couldn't link: $msg", Toast.LENGTH_LONG).show()
                    pearl.refreshAll()
                    updateGuardianPhoneUI()
                    if (ok) onSaved?.invoke()
                }
            }
            .setNegativeButton("Cancel", null)
            .create()
        applyGlassBlur(dialog, transparentWindow = false)
        dialog.show()
    }

    override fun showUpgradeUnlimitedHostPhonesDialog() {
        val price = billingManager.getParentalUnlimitedFormattedPrice()
        val cta = if (price != null) "Upgrade · $price" else "Upgrade plan"
        val dialog = themedDialog()
            .setTitle("Upgrade to Unlimited")
            .setMessage("Add/upgrade the plan to get unlimited, to connect unlimited host phones.")
            .setPositiveButton(cta) { _, _ ->
                billingManager.launchParentalUnlimitedPurchase(this)
            }
            .setNegativeButton("Cancel", null)
            .create()
        applyGlassBlur(dialog, transparentWindow = false)
        dialog.show()
    }

    override fun showPairChildPhoneDialog() {
        if (!requireGuardianSubscription()) return
        val pairedCount = lastGuardianLinks.count { it.isPaired }
        if (pairedCount >= 1 && !dataManager.isParentalUnlimited) {
            showUpgradeUnlimitedHostPhonesDialog()
            return
        }
        requestNotificationPermissionIfNeeded()
        GuardianLinkManager.ensureNotificationChannel(this)

        val builder = themedDialog()
        val ctx = builder.context
        val ink = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSurface, Color.BLACK)
        val inkSoft = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY)
        val font = ResourcesCompat.getFont(ctx, R.font.nunito)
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
        }
        val tvFootnote = TextView(ctx).apply {
            visibility = View.GONE
            text = "Tap the code to copy it. Works for 15 minutes."
            setTextColor(inkSoft)
            textSize = 13f
        }
        tvInstructions.typeface = font
        tvFootnote.typeface = font
        val content = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val side = (24 * density).toInt()
            setPadding(side, (8 * density).toInt(), side, 0)
            addView(tvInstructions)
            addView(tvCode, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (16 * density).toInt(); bottomMargin = (16 * density).toInt()
            })
            addView(tvFootnote)
        }

        val existingPendingCode = lastGuardianLinks.firstOrNull { !it.isPaired }?.code
            ?: dataManager.guardianModeLinkCodes.firstOrNull { code ->
                lastGuardianLinks.none { it.code == code && it.isPaired }
            }

        lateinit var progress: androidx.appcompat.app.AlertDialog
        progress = builder
            .setTitle("Pairing Code")
            .setView(content)
            .setNeutralButton("Change role") { _, _ ->
                progress.dismiss()
                cancelPendingGuardianInvite { showGuardianRoleChooserDialog() }
            }
            .setNegativeButton("Close", null)
            .create()
        applyGlassBlur(progress, transparentWindow = false) {
            pairingListener?.remove()
            pairingListener = null
            updateGuardianPhoneUI()
        }
        progress.show()

        fun showCodeInDialog(code: String) {
            val formatted = GuardianLinkManager.formatCode(code)
            pearl.refreshAll()
            startGuardianLinksListener()
            tvInstructions.text = "On the phone to protect, open Modes -> Guardian -> Link a phone -> Phone to protect and enter:"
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

        if (!existingPendingCode.isNullOrEmpty()) {
            showCodeInDialog(existingPendingCode)
        } else {
            GuardianLinkManager.createLink(this, Build.MODEL) { code, error ->
                if (!progress.isShowing) return@createLink
                if (code == null) {
                    tvInstructions.text = "Couldn't create a code: $error"
                    return@createLink
                }
                showCodeInDialog(code)
            }
        }
    }

    override fun sendTestGuardianAlert() {
        if (!requireGuardianSubscription()) return
        if (dataManager.guardianLinkCode.isEmpty() && dataManager.guardianAlertEndpoint.isEmpty()) {
            Toast.makeText(this, "Link a guardian phone first!", Toast.LENGTH_SHORT).show()
            return
        }
        Toast.makeText(this, "Sending test alert to guardian...", Toast.LENGTH_SHORT).show()
        GuardianAlertManager.sendAlert(this, GuardianAlertManager.EVENT_SETUP_TEST) { _, msg ->
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        }
    }

    override fun showUnlinkFromGuardianDialog() {
        if (dataManager.isGuardianLockEnabled && !dataManager.isMaintenanceModeActive()) {
            checkGuardianLocked()
            return
        }
        val dialog = themedDialog()
            .setTitle("Unlink from Guardian?")
            .setMessage("Your guardian will be told, and this phone will stop reporting scrolling and sending alerts to them.")
            .setPositiveButton("Unlink") { _, _ ->
                val code = dataManager.guardianLinkCode
                if (code.isNotEmpty()) {
                    GuardianLinkManager.unlink(this, code) { ok ->
                        pearl.refreshAll()
                        val msg = if (ok) "Unlinked from guardian." else "Couldn't reach your guardian. Connect to the internet and try again."
                        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                    }
                } else {
                    dataManager.guardianLinkCode = ""
                    dataManager.isChildModeEnabled = false
                    pearl.refreshAll()
                }
            }
            .setNegativeButton("Cancel", null)
            .create()
        applyGlassBlur(dialog, transparentWindow = false)
        dialog.show()
    }

    override fun confirmUnlinkChildPhone(paired: GuardianLinkManager.LinkStatus) {
        val name = paired.childDeviceName.ifEmpty { "Child phone" }
        val dialog = themedDialog()
            .setTitle("Remove $name?")
            .setMessage("Stop monitoring $name and unlink it from this phone.")
            .setPositiveButton("Remove") { _, _ ->
                GuardianLinkManager.unlink(this, paired.code) { ok ->
                    Toast.makeText(
                        this,
                        if (ok) "Removed $name." else "Couldn't remove. Check your connection.",
                        Toast.LENGTH_SHORT
                    ).show()
                    updateGuardianPhoneUI()
                }
            }
            .setNegativeButton("Cancel", null)
            .create()
        applyGlassBlur(dialog, transparentWindow = false)
        dialog.show()
    }

    private fun showUnlinkChildPhoneDialog() {
        GuardianLinkManager.loadGuardianLinks(this) { links ->
            val paired = links.filter { it.isPaired }
            if (paired.isEmpty() || isFinishing || isDestroyed) return@loadGuardianLinks
            val names = paired.map { "${it.childDeviceName.ifEmpty { "Child phone" }} (${GuardianLinkManager.formatCode(it.code)})" }
            val dialog = themedDialog()
                .setTitle("Unlink which phone?")
                .setItems(names.toTypedArray()) { _, which ->
                    GuardianLinkManager.unlink(this, paired[which].code) { ok ->
                        Toast.makeText(this, if (ok) "Phone unlinked." else "Couldn't unlink. Check your connection.", Toast.LENGTH_SHORT).show()
                        updateGuardianPhoneUI()
                    }
                }
                .setNegativeButton("Cancel", null)
                .create()
            applyGlassBlur(dialog, transparentWindow = false)
            dialog.show()
        }
    }

    override fun showChangeLimitDialog(onSave: ((Int) -> Unit)?) {
        val layoutRes = themedLayout(this, R.layout.dialog_change_limit_light, R.layout.dialog_change_limit)
        val dialogView = layoutInflater.inflate(layoutRes, null)
        val etLimit = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.etChangeLimit)
        val btnSave = dialogView.findViewById<TextView>(R.id.btnSaveChangeLimit)
        val btnCancel = dialogView.findViewById<TextView>(R.id.btnCancelChangeLimit)
        etLimit.filters = max250InputFilters()
        etLimit.setText("")
        if (onSave != null) {
            dialogView.findViewById<TextView>(R.id.tvChangeLimitTitle).text = "Child's daily reel limit"
            dialogView.findViewById<TextView>(R.id.tvChangeLimitBody).text = "Applies on their phone right away, up or down."
            btnSave.text = "Set limit"
        }
        val dialog = themedDialog().setView(dialogView).create()
        applyGlassBlur(dialog)
        btnCancel.setOnClickListener { dialog.dismiss() }
        btnSave.setOnClickListener {
            val parsed = etLimit.text?.toString()?.trim()?.toIntOrNull()
            if (parsed == null || parsed !in 5..250) {
                Toast.makeText(this, "Enter between 5 and 250 reels.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            dialog.dismiss()
            if (onSave != null) onSave(parsed) else attemptChangeDailyLimit(parsed)
        }
        dialog.show()
    }

    override fun confirmResetChildToday(paired: GuardianLinkManager.LinkStatus) {
        val name = paired.childDeviceName.ifEmpty { "their phone" }
        val dialog = themedDialog()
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
            .create()
        applyGlassBlur(dialog, transparentWindow = false)
        dialog.show()
    }

    override fun showChildDowntimeDialog(paired: GuardianLinkManager.LinkStatus) {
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
            builder.setMessage("During downtime the curtain closes fully on every app on ${paired.childDeviceName}.")
        } else {
            builder.setItems(windows.map { "${String.format("%02d:%02d", it.startMinute / 60, it.startMinute % 60)} - ${String.format("%02d:%02d", it.endMinute / 60, it.endMinute % 60)}" }.toTypedArray()) { _, which ->
                val rmDialog = themedDialog()
                    .setTitle("Remove this downtime?")
                    .setPositiveButton("Remove") { _, _ ->
                        val next = windows - windows[which]
                        push(next)
                        showChildDowntimeDialog(paired.copy(downtimes = dataManager.serializeDowntimes(next)))
                    }
                    .setNegativeButton("Keep", null)
                    .create()
                applyGlassBlur(rmDialog, transparentWindow = false)
                rmDialog.show()
            }
        }
        val dialog = builder.create()
        applyGlassBlur(dialog, transparentWindow = false)
        dialog.show()
    }

    private fun pickChildDowntime(paired: GuardianLinkManager.LinkStatus, existing: List<Downtime>) {
        TimePickerDialog(this, { _, sh, sm ->
            TimePickerDialog(this, { _, eh, em ->
                val dayMasks = intArrayOf(Downtime.ALL_DAYS, Downtime.WEEKDAYS, Downtime.WEEKENDS)
                val dayDialog = themedDialog()
                    .setTitle("Which days?")
                    .setItems(arrayOf("Every day", "Mon-Fri", "Sat-Sun")) { _, which ->
                        if (sh * 60 + sm == eh * 60 + em) return@setItems
                        val next = existing + Downtime(sh * 60 + sm, eh * 60 + em, dayMasks[which])
                        GuardianLinkManager.pushChildAppLimits(
                            paired.code, downtimesJson = dataManager.serializeDowntimes(next),
                            onSuccess = { Toast.makeText(this, "Child downtime updated.", Toast.LENGTH_SHORT).show() },
                            onError = { msg -> Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
                        )
                        showChildDowntimeDialog(paired.copy(downtimes = dataManager.serializeDowntimes(next)))
                    }
                    .create()
                applyGlassBlur(dayDialog, transparentWindow = false)
                dayDialog.show()
            }, 7, 0, android.text.format.DateFormat.is24HourFormat(this)).show()
        }, 22, 0, android.text.format.DateFormat.is24HourFormat(this)).show()
    }

    // -------------------------------------------------------------------------
    // FIRST-LAUNCH ONBOARDING, INITIAL SETUP & PERMISSIONS
    // -------------------------------------------------------------------------

    data class OnboardingSlide(val imageRes: Int, val title: String, val description: String)

    private fun showOnboardingCarousel(canDismiss: Boolean = false) {
        if (onboardingDialog?.isShowing == true) return
        val slides = listOf(
            OnboardingSlide(R.mipmap.ic_kitty_launcher, "Meet Clawse", "A mindful focus companion that quietly watches over your scrolling so you enjoy Reels and Shorts without losing hours."),
            OnboardingSlide(R.drawable.kitty_ginger_loaf, "The Kitty Curtain", "As you scroll Reels and Shorts, an animated kitten slowly lowers a curtain. When your daily budget is reached, doomscrolling is paused."),
            OnboardingSlide(R.drawable.kitty_salmon_loaf, "Security & Anti-Tamper", "Protect your limits with an optional PIN, 60-second cooldown friction, and device admin shields."),
            OnboardingSlide(R.mipmap.ic_kitty_launcher, "Private & Secure", "Clawse runs with strict privacy: what it reads is processed on your device, only an optional Guardian gets your counts and alerts, and your data is never sold.")
        )
        val layoutRes = themedLayout(this, R.layout.dialog_onboarding_light, R.layout.dialog_onboarding)
        val dialogView = layoutInflater.inflate(layoutRes, null)
        val density = resources.displayMetrics.density
        val dialogWidth = (resources.displayMetrics.widthPixels * 0.92f).toInt().coerceAtMost((420 * density).toInt())
        dialogView.minimumWidth = dialogWidth

        val pager = dialogView.findViewById<ViewPager2>(R.id.pagerOnboarding)
        val btnSkip = dialogView.findViewById<View>(R.id.btnOnboardingSkip)
        val btnAction = dialogView.findViewById<TextView>(R.id.btnOnboardingAction)

        pager.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                val slideLayout = themedLayout(this@MainActivity, R.layout.item_onboarding_slide_light, R.layout.item_onboarding_slide)
                val v = layoutInflater.inflate(slideLayout, parent, false)
                v.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                return object : RecyclerView.ViewHolder(v) {}
            }

            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                val s = slides[position]
                holder.itemView.findViewById<ImageView>(R.id.ivSlideImage).setImageResource(s.imageRes)
                holder.itemView.findViewById<TextView>(R.id.tvSlideTitle).text = s.title
                holder.itemView.findViewById<TextView>(R.id.tvSlideDesc).text = s.description
            }

            override fun getItemCount(): Int = slides.size
        }
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                if (position == slides.size - 1) {
                    btnAction.text = "Get Started"
                    btnSkip.visibility = View.INVISIBLE
                } else {
                    btnAction.text = "Continue"
                    btnSkip.visibility = View.VISIBLE
                }
            }
        })

        val dialog = themedDialog().setView(dialogView).setCancelable(canDismiss).create()
        applyGlassBlur(dialog) { onboardingDialog = null }
        onboardingDialog = dialog
        dialog.setOnShowListener { dialog.window?.setLayout(dialogWidth, WindowManager.LayoutParams.WRAP_CONTENT) }

        val complete = {
            dataManager.isOnboardingCompleted = true
            dialog.dismiss()
            onboardingDialog = null
            if (!dataManager.isInitialSetupDone) showInitialSetupDialog() else checkAndPromptPermissions()
        }
        btnSkip.setOnClickListener { complete() }
        btnAction.setOnClickListener {
            if (pager.currentItem < slides.size - 1) pager.currentItem += 1 else complete()
        }
        dialog.show()
    }

    private fun showInitialSetupDialog() {
        if (initialSetupDialog?.isShowing == true || dataManager.isInitialSetupDone) return
        val layoutRes = themedLayout(this, R.layout.dialog_initial_setup_light, R.layout.dialog_initial_setup)
        val dialogView = layoutInflater.inflate(layoutRes, null)
        val density = resources.displayMetrics.density
        val dialogWidth = (resources.displayMetrics.widthPixels * 0.92f).toInt().coerceAtMost((420 * density).toInt())
        dialogView.minimumWidth = dialogWidth

        val etLimit = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.etSetupLimit)
        val rowDrawer = dialogView.findViewById<View?>(R.id.rowSetupAppsDrawer)
        val layoutDrawer = dialogView.findViewById<LinearLayout?>(R.id.layoutSetupAppsDrawer)
        val tvAppsCount = dialogView.findViewById<TextView?>(R.id.tvSetupAppsCount)
        val ivChevron = dialogView.findViewById<View?>(R.id.ivSetupAppsChevron)
        val btnLock = dialogView.findViewById<TextView>(R.id.btnLockInSetup)

        etLimit.filters = max250InputFilters()
        etLimit.setText("")

        val appSwitches = LinkedHashMap<String, com.google.android.material.switchmaterial.SwitchMaterial>()
        val updateAppsCount = {
            val enabled = appSwitches.values.count { it.isChecked }
            tvAppsCount?.text = "$enabled of ${appSwitches.size}"
        }
        val switchCtx = dialogView.context
        val switchColor = etLimit.currentTextColor
        val switchTypeface = etLimit.typeface
        for (pkg in ScrollDataManager.MONITORED_APPS) {
            val sw = com.google.android.material.switchmaterial.SwitchMaterial(switchCtx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                text = ScrollDataManager.APP_NAMES[pkg] ?: pkg
                isChecked = dataManager.getAppRule(pkg).isEnabled
                setTextColor(switchColor)
                textSize = 14.5f
                if (switchTypeface != null) typeface = switchTypeface
                setOnCheckedChangeListener { _, _ -> updateAppsCount() }
            }
            appSwitches[pkg] = sw
            layoutDrawer?.addView(sw)
        }
        updateAppsCount()

        rowDrawer?.setOnClickListener {
            val opening = layoutDrawer?.visibility != View.VISIBLE
            layoutDrawer?.visibility = if (opening) View.VISIBLE else View.GONE
            ivChevron?.animate()?.rotation(if (opening) 180f else 0f)?.setDuration(180L)?.start()
        }

        val dialog = themedDialog().setView(dialogView).setCancelable(false).create()
        applyGlassBlur(dialog) { initialSetupDialog = null }
        initialSetupDialog = dialog
        dialog.setOnShowListener { dialog.window?.setLayout(dialogWidth, WindowManager.LayoutParams.WRAP_CONTENT) }

        btnLock.setOnClickListener {
            val raw = etLimit.text?.toString()?.trim().orEmpty()
            val finalLimit = if (raw.isEmpty()) {
                25
            } else {
                val parsed = raw.toIntOrNull()
                if (parsed == null || parsed !in 5..250) {
                    Toast.makeText(this, "Enter between 5 and 250 reels.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                parsed
            }
            dataManager.maxDailyScrolls = finalLimit
            for ((pkg, sw) in appSwitches) {
                dataManager.setAppMonitoredImmediate(pkg, sw.isChecked)
            }
            dataManager.isInitialSetupDone = true
            pearl.refreshAll()
            Toast.makeText(this, "Daily focus boundary locked in ($finalLimit reels)!", Toast.LENGTH_LONG).show()
            dialog.dismiss()
            initialSetupDialog = null
            checkAndPromptPermissions()
        }
        dialog.show()
    }

    private fun max250InputFilters(): Array<android.text.InputFilter> = arrayOf(
        android.text.InputFilter.LengthFilter(3),
        android.text.InputFilter { source, start, end, dest, dstart, dend ->
            val candidate = dest.subSequence(0, dstart).toString() +
                source.subSequence(start, end).toString() +
                dest.subSequence(dend, dest.length).toString()
            if (candidate.isEmpty()) return@InputFilter null
            val num = candidate.toIntOrNull()
            if (num == null || num > 250) "" else null
        }
    )

    private fun checkAndPromptPermissions() {
        if ((!isOverlayGranted() || !isAccessibilityGranted()) && !pearl.isPermissionsPopupShowing()) {
            pearl.openPermissionsPopup()
        } else if (isOverlayGranted() && isAccessibilityGranted()) {
            maybeOfferStrictModeAfterSetup()
        }
    }

    fun isOverlayPermissionGranted(): Boolean {
        if (Settings.canDrawOverlays(this)) return true
        return try {
            val appOps = getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps?.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, Process.myUid(), packageName)
            } else {
                @Suppress("DEPRECATION")
                appOps?.checkOpNoThrow(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, Process.myUid(), packageName)
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) {
            false
        }
    }

    private fun isAccessibilityServiceEnabled(serviceClass: Class<*>): Boolean {
        val expectedComponentName = ComponentName(this, serviceClass)
        val enabledServicesSetting = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: ""
        if (enabledServicesSetting.isNotEmpty()) {
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabledServicesSetting)
            while (splitter.hasNext()) {
                val enabled = ComponentName.unflattenFromString(splitter.next())
                if (enabled != null &&
                    enabled.packageName == expectedComponentName.packageName &&
                    enabled.className == expectedComponentName.className
                ) {
                    return true
                }
            }
        }
        val am = getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        return enabledServices.any {
            it.id.contains(expectedComponentName.packageName) && it.id.contains(expectedComponentName.className)
        }
    }

    private fun applyGlassBlur(
        dialog: android.app.Dialog,
        transparentWindow: Boolean = true,
        onDismissExtra: (() -> Unit)? = null
    ) {
        dialog.window?.apply {
            if (transparentWindow) {
                setBackgroundDrawableResource(android.R.color.transparent)
            }
            setDimAmount(0.40f)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                attributes = attributes?.apply { blurBehindRadius = 60 }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            activeBlurCount++
            binding.root.setRenderEffect(RenderEffect.createBlurEffect(50f, 50f, Shader.TileMode.CLAMP))
        }
        dialog.setOnDismissListener {
            onDismissExtra?.invoke()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                activeBlurCount = (activeBlurCount - 1).coerceAtLeast(0)
                if (activeBlurCount == 0) binding.root.setRenderEffect(null)
            }
        }
    }
}
