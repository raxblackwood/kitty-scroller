package com.antiscroller.kitty.service



import android.accessibilityservice.AccessibilityService
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import com.antiscroller.kitty.admin.KittyAdminReceiver
import androidx.core.app.NotificationCompat
import com.antiscroller.kitty.R

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat

import android.content.pm.PackageManager

import android.os.Build
import androidx.annotation.RequiresApi
import android.os.Handler

import android.os.Looper

import android.util.Log

import android.view.accessibility.AccessibilityEvent
import android.graphics.Rect
import java.util.Locale
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

import android.widget.Toast

import com.antiscroller.kitty.data.ScrollDataManager
import com.antiscroller.kitty.data.ShortForm

import com.antiscroller.kitty.guardian.GuardianAlertManager
import com.antiscroller.kitty.guardian.GuardianLinkManager
import com.antiscroller.kitty.worker.GuardianHeartbeatWorker
import com.google.firebase.firestore.ListenerRegistration

import com.antiscroller.kitty.overlay.KittyOverlayManager

import com.antiscroller.kitty.ui.BreathingFrictionActivity

import com.antiscroller.kitty.ui.GuardianUnlockActivity



/**

 * Core Accessibility Service:

 * 1. Measures scroll distance in pixels: 1 Reel unit = 1 full phone screen height.

 * 2. Filters out tab switching (Home, Reels, Messages, Profile) and horizontal swipes.

 * 3. Ignores Direct Messages, Profile editing, and Stories.

 * 4. Multi-layer anti-tamper self-defense (Guardian PIN & 60s Cooling-Off Breathing Room).

 */

class KittyAccessibilityService : AccessibilityService() {



    companion object {

        private const val TAG = "KittyAccessibility"
        /** After the cover is hidden in a watched app, re-check every 200ms for ~2.4s so it returns once a transition settles. */
        private const val MASK_SETTLE_RETRIES = 12
        private const val MASK_RETRY_MS = 200L
        const val ACTION_RESET_REELS = "com.clawse.app.RESET_REELS"
        const val ACTION_PAUSE_FOR_PAYMENT = "com.clawse.app.PAUSE_FOR_PAYMENT"
        private const val PKG_GPAY = "com.google.android.apps.nbu.paisa.user"
        private val GPAY_PACKAGES = setOf(PKG_GPAY, "com.google.android.apps.walletnfcrel")
        private const val PAYMENT_CHANNEL_ID = "payment_pause"
        private const val NOTIF_PAY_OFFER = 4101
        private const val NOTIF_PAY_RESUME = 4102

        @Volatile
        private var activeInstance: KittyAccessibilityService? = null

        fun disableFromApp(): Boolean {
            val svc = activeInstance ?: return false
            svc.mainHandler.post {
                svc.overlayManager.hideGPayEdgeTray()
                svc.overlayManager.hideOverlay()
                svc.overlayManager.hideReelsMask()
                svc.disableSelf()
            }
            return true
        }

        fun createAccessibilitySettingsIntent(context: Context): Intent {
            val componentKey = "${context.packageName}/${KittyAccessibilityService::class.java.name}"
            val args = android.os.Bundle().apply {
                putString(":settings:fragment_args_key", componentKey)
            }
            return Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .putExtra(":settings:fragment_args_key", componentKey)
                .putExtra(":settings:show_fragment_args", args)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }



        const val PKG_SETTINGS = "com.android.settings"

        const val PKG_PACKAGE_INSTALLER_1 = "com.google.android.packageinstaller"

        const val PKG_PACKAGE_INSTALLER_2 = "com.android.packageinstaller"

        const val PKG_VENDING = "com.android.vending"

        /** Apps whose curtain follows a live on-screen check instead of covering the whole app. */
        private val SURFACE_CHECKED_APPS = setOf(ScrollDataManager.PKG_BROWSERS, ScrollDataManager.PKG_REDDIT, ScrollDataManager.PKG_X)
        private const val PAGER_SETTLE_MS = 400L
        /** Play timers, view and like counts ("-2:58", "2.9K", "1,204"): they change while a page plays. */
        private val VOLATILE_TEXT = Regex("""^[-+]?[\d\s:.,KMBkmb]+$""")



        // Multi-language tampering and uninstallation keywords

        private val TAMPER_KEYWORDS = listOf(

            // English

            "uninstall", "force stop", "clear storage", "clear data", "delete data", "deactivate",

            "remove admin", "turn off admin", "stop clawse", "stop pawse", "stop clawback",

            "turn off clawse", "turn off", "stop service",

            // Spanish

            "desinstalar", "forzar detención", "borrar almacenamiento", "borrar datos", "desactivar",

            // French

            "désinstaller", "forcer l'arrêt", "effacer le stockage", "effacer les données", "désactiver",

            // German

            "deinstallieren", "stoppen erzwingen", "beenden erzwingen", "speicherinhalt löschen", "deaktivieren",

            // Hindi

            "अनइंस्टॉल", "फ़ोर्स स्टॉप", "डेटा साफ़ करें"

        )



        // Multi-language system uninstall dialog prompts

        private val UNINSTALL_PROMPTS = listOf(

            "do you want to uninstall this app?",

            "do you want to uninstall",

            "uninstall this app?",

            "uninstall clawse?",

            "uninstall app?",

            "¿quieres desinstalar esta aplicación?",

            "¿deseas desinstalar",

            "voulez-vous désinstaller",

            "möchten sie diese app deinstallieren",

            "vuoi disinstallare questa app",

            "wil je deze app verwijderen",

            "czy chcesz odinstalować tę aplikację",

            "vill du avinstallera den här appen",

            "क्या आप इस ऐप को अनइंस्टॉल करना चाहते हैं",

            "manage device administrators",

            "active device administrator"

        )

    }



    private lateinit var dataManager: ScrollDataManager

    private lateinit var overlayManager: KittyOverlayManager

    private val mainHandler = Handler(Looper.getMainLooper())



    private var currentForegroundPackage: String = ""

    private var lastInstagramIndex: Int = -1
    private var maxInstagramIndex: Int = -1
    private var isInstagramReelsCurrentlyActive: Boolean = false
    private var isInstagramDmCurrentlyActive: Boolean = false
    private val visitedInstagramReels = LinkedHashSet<String>()
    private var currentInstagramReelSignature: String? = null
    private var lastInstagramContentCheckTs: Long = 0L

    private var lastYouTubeIndex: Int = -1
    private val visitedYouTubeShorts = LinkedHashSet<String>()
    private var currentYouTubeShortSignature: String? = null

    private var lastSnapchatIndex: Int = -1

    private var lastFacebookIndex: Int = -1

    // TikTok, Reddit and X pagers share one index: only one app is in the foreground at a time.
    private var lastGenericIndex: Int = -1
    // Reddit / X: whether their full-screen video pager is on screen (their text feeds stay uncurtained).
    private var isVideoPagerActive: Boolean = false
    private var videoPagerMisses: Int = 0
    // Browsers: the short-form video page open now (null when not on one) and those seen this session.
    private var browserShortKey: String? = null
    // Browsers: the app whose whole-feed rule covers the site open now (reddit.com / x.com), or null.
    private var browserFeedPkg: String? = null
    // Reddit / X whole feed: last scroll position of the feed list, to derive a delta they don't report.
    private var lastFeedScrollKey: String? = null
    private var lastFeedScrollY: Int = -1
    private var lastFeedDirection: Int = 0
    private val visitedBrowserShorts = LinkedHashSet<String>()
    private var lastSurfaceCheckTs: Long = 0L
    // Reddit / X pagers report no index or delta, so new pages are told apart by their text once a swipe settles.
    private var pagerSettleRunnable: Runnable? = null
    private var currentPagerSignature: String? = null
    private val visitedPagerPages = LinkedHashSet<String>()

    private var lastInstagramReelRefreshTs: Long = 0L

    private val REEL_REFRESH_DEBOUNCE_MS: Long = 2500L

    private var lastUpwardScrollTs: Long = 0L

    private val UPWARD_SCROLL_COOLDOWN_MS: Long = 400L

    private val DISCRETE_SWIPE_DEBOUNCE_MS: Long = 350L

    private var lastDiscreteSwipeTs: Long = 0L

    // YouTube Shorts gives no adapter index and no usable scroll delta (net deltaY across a
    // settle sequence always sums to 0 regardless of whether the page changed). Direction/novelty
    // is instead decided from the content-description signature once the fling settles.
    private val YT_SHORTS_SETTLE_WINDOW_MS: Long = 300L
    private var ytShortsSettleRunnable: Runnable? = null

    private var isSnapchatSpotlightCurrentlyActive: Boolean = false

    private var isYouTubeShortsCurrentlyActive: Boolean = false
    private var lastYouTubeContentCheckTs: Long = 0L

    private var lastWindowSwitchTs: Long = 0L

    private val RESUME_SCROLL_GRACE_PERIOD_MS = 800L



    @Volatile

    private var lastClawseInteractionTs: Long = 0L



    private fun scheduleOverlayUpdate(dropPercentage: Float) {

        // Hand straight to the overlay thread. Re-posting through this (event-saturated) main thread
        // starved the update for the whole fling (600-800ms measured).
        overlayManager.showOrUpdateOverlay(dropPercentage)

    }



    private val launcherPackages = mutableSetOf<String>()

    private fun refreshLauncherPackages() {
        try {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            } else {
                @Suppress("DEPRECATION")
                packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            }
            for (ri in resolveInfos) {
                ri.activityInfo?.packageName?.let { launcherPackages.add(it.lowercase()) }
            }
            val defaultRi = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            defaultRi?.activityInfo?.packageName?.let { launcherPackages.add(it.lowercase()) }
        } catch (_: Exception) {}
    }

    private var childLinkRegistration: ListenerRegistration? = null
    private val usageTimerHandler = Handler(Looper.getMainLooper())
    private var isUsageTimerRunning = false

    private val usageTimerRunnable = object : Runnable {
        override fun run() {
            val pkg = currentForegroundPackage
            if (pkg != null && dataManager.isPackageMonitored(pkg)) {
                // Browsers, Reddit and X only count (and curtain) their short-video screens.
                if (!isShortFormSurfaceCached(pkg)) {
                    usageTimerHandler.postDelayed(this, 1000)
                    return
                }
                dataManager.addAppUsageSeconds(pkg, 1)
                val isGame = dataManager.resolveCanonicalPackage(pkg) == ScrollDataManager.PKG_GAMES
                val rule = dataManager.getAppRule(pkg)
                if (isGame && rule.mode == ScrollDataManager.AppRule.MODE_TIME && rule.timeLimitMinutes > 0) {
                    val remaining = dataManager.effectiveGameLimitSecondsToday() - dataManager.getAppUsageSeconds(pkg)
                    if (remaining == 600L || remaining == 60L) {
                        val mins = remaining / 60L
                        val hint = if (mins == 10L && dataManager.canUseGameGraceToday()) " (10m grace available in Clawse)" else ""
                        android.widget.Toast.makeText(
                            this@KittyAccessibilityService,
                            "$mins min left for games today$hint",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                val screenHeight = resources.displayMetrics.heightPixels
                val dropPercentage = dataManager.getDropPercentage(screenHeight, pkg)
                // Re-checked every second so a schedule, game timer expiry, or downtime drops the lock cleanly.
                if (rule.scheduleEnabled || rule.mode == ScrollDataManager.AppRule.MODE_TIME || dataManager.isInDowntime()) {
                    if (dropPercentage > 0.0001f) {
                        scheduleOverlayUpdate(dropPercentage)
                    } else if (isGame && overlayManager.isAttached()) {
                        overlayManager.hideOverlay()
                    }
                    if (dropPercentage >= 0.98f) {
                        dataManager.checkAndDispatchLimitAlert()
                    }
                }
                usageTimerHandler.postDelayed(this, 1000)
            } else {
                isUsageTimerRunning = false
            }
        }
    }

    
    private val resetReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_RESET_REELS -> resetSessionAndCounters()
                ACTION_PAUSE_FOR_PAYMENT -> pauseForPayment()
            }
        }
    }

    private fun resetSessionAndCounters() {
        dataManager.resetDailyCount()
        dataManager.resetAppUsage()
        lastInstagramIndex = -1
        maxInstagramIndex = -1
        isInstagramReelsCurrentlyActive = false
        visitedInstagramReels.clear()
        currentInstagramReelSignature = null
        lastInstagramContentCheckTs = 0L
        lastYouTubeIndex = -1
        visitedYouTubeShorts.clear()
        currentYouTubeShortSignature = null
        ytShortsSettleRunnable?.let { mainHandler.removeCallbacks(it) }
        ytShortsSettleRunnable = null
        overlayManager.hideOverlay()
        overlayManager.hideReelsMask()
        Log.i(TAG, "Reels and session state completely reset via broadcast.")
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = this
        dataManager = ScrollDataManager.getInstance(this)
        overlayManager = KittyOverlayManager.getInstance(this)
        getSystemService(NotificationManager::class.java)?.apply {
            cancel(NOTIF_PAY_RESUME)
            cancel(NOTIF_PAY_OFFER)
        }
        refreshLauncherPackages()
        try {
            childLinkRegistration?.remove()
            childLinkRegistration = GuardianLinkManager.listenToChildLink(this)
        } catch (_: Exception) {}
        try {
            // App-private: as an exported receiver any installed app could zero today's count.
            val filter = IntentFilter(ACTION_RESET_REELS).apply { addAction(ACTION_PAUSE_FOR_PAYMENT) }
            ContextCompat.registerReceiver(this, resetReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register resetReceiver", e)
        }
        Log.i(TAG, "Kitty Accessibility Service connected and active.")
    }



    override fun onAccessibilityEvent(event: AccessibilityEvent?) {

        if (event == null) return



        val eventPkg = event.packageName?.toString()
            ?: (if (event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) getActiveForegroundPackage() else null)
            ?: return



        // Ignore our own overlay window, keyboards, and keyguard

        if (isIgnoredPackage(eventPkg)) {

            return

        }

        if (eventPkg in GPAY_PACKAGES) {
            overlayManager.hideOverlay()
            overlayManager.hideReelsMask()
            if (!gpayTrayDismissedThisVisit) {
                overlayManager.showGPayEdgeTray(
                    onTurnOff = { pauseForPayment() },
                    onKeepOn = {
                        gpayTrayDismissedThisVisit = true
                        overlayManager.hideGPayEdgeTray()
                        Toast.makeText(applicationContext, "Clawse staying active.", Toast.LENGTH_SHORT).show()
                    }
                )
            }
            checkGPayPaymentBlock()
            return
        }

        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            val activePkg = getActiveForegroundPackage()
            if (activePkg != null && activePkg !in GPAY_PACKAGES) {
                gpayTrayDismissedThisVisit = false
                overlayManager.hideGPayEdgeTray()
            } else if (activePkg == null && eventPkg !in GPAY_PACKAGES) {
                gpayTrayDismissedThisVisit = false
                overlayManager.hideGPayEdgeTray()
            }
        }



        // Fast path for monitored apps (Instagram, YouTube, Snapchat, Facebook) -> zero lag, instant processing

        if (event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            val fg = currentForegroundPackage
            if (fg != null && dataManager.isPackageMonitored(fg) && dataManager.isHideShortFormButtonEnabled(fg)) {
                scheduleShortFormButtonCheck()
            }
        }

        if (dataManager.isPackageMonitored(eventPkg)) {

            if (eventPkg == ScrollDataManager.PKG_INSTAGRAM) {
                if (event.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT ||
                    event.eventType == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED ||
                    (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
                        (!event.text.isNullOrEmpty() || !event.contentDescription.isNullOrBlank()))) {
                    checkInstagramRefreshAnnouncement(event)
                }
            }
            if (eventPkg == ScrollDataManager.PKG_YOUTUBE && dataManager.isAutoSkipAdsEnabled) {
                if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
                    event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                    checkAndSkipYouTubeAd(event)
                }
            }

            val isTargetShortsApp = eventPkg == ScrollDataManager.PKG_INSTAGRAM ||
                    eventPkg == ScrollDataManager.PKG_YOUTUBE ||
                    eventPkg == ScrollDataManager.PKG_SNAPCHAT ||
                    eventPkg == ScrollDataManager.PKG_FACEBOOK ||
                    eventPkg == ScrollDataManager.PKG_FACEBOOK_LITE
            if (isTargetShortsApp && (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                        event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
                        event.eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED)) {
                if (dataManager.isHideShortFormButtonEnabled(eventPkg)) {
                    scheduleShortFormButtonCheck()
                }
            }



            when (event.eventType) {
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                AccessibilityEvent.TYPE_WINDOWS_CHANGED -> {
                    handleWindowStateChanged(eventPkg, event)
                }
                AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                    handleViewScrolled(eventPkg, event)
                }
                AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                    handleViewClicked(eventPkg, event)
                }
                AccessibilityEvent.TYPE_ANNOUNCEMENT,
                AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED,
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                    if (eventPkg == ScrollDataManager.PKG_INSTAGRAM &&
                        event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
                        val now = System.currentTimeMillis()
                        if (now - lastInstagramContentCheckTs > 350L) {
                            lastInstagramContentCheckTs = now
                            checkInstagramReelsRefreshBySignature()
                        }
                    }
                    if (ScrollDataManager.canonicalPackage(eventPkg) in SURFACE_CHECKED_APPS &&
                        event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
                        val now = System.currentTimeMillis()
                        if (now - lastSurfaceCheckTs > 400L) {
                            lastSurfaceCheckTs = now
                            refreshShortFormSurface(eventPkg)
                        }
                    }
                    if (eventPkg == ScrollDataManager.PKG_YOUTUBE) {
                        val now = System.currentTimeMillis()
                        if (now - lastYouTubeContentCheckTs > 300L) {
                            lastYouTubeContentCheckTs = now
                            val screenHeight = resources.displayMetrics.heightPixels
                            val dropPercentage = dataManager.getDropPercentage(screenHeight, ScrollDataManager.PKG_YOUTUBE)
                            if (dataManager.isYouTubeAllVideosEnabled) {
                                if (dropPercentage > 0.0001f && !overlayManager.isAttached()) {
                                    overlayManager.showOrUpdateOverlay(dropPercentage)
                                }
                            } else {
                                val isShorts = isYouTubeShortsActive()
                                if (isShorts) {
                                    if (dropPercentage > 0.0001f && !overlayManager.isAttached()) {
                                        overlayManager.showOrUpdateOverlay(dropPercentage)
                                    }
                                } else {
                                    if (overlayManager.isAttached()) {
                                        overlayManager.hideOverlay()
                                    }
                                }
                            }
                        }
                    }
                }
            }
            return
        }

        // Track clicks or long-clicks on Clawse in launcher / app drawer
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED ||
            event.eventType == AccessibilityEvent.TYPE_VIEW_LONG_CLICKED) {
            trackClawseInteractions(event, eventPkg)
        }

        // Intercept tampering in Settings, Package Installer, or Google Play Store
        if (isSettingsOrInstaller(eventPkg)) {
            pendingProtectionPkg = eventPkg
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                mainHandler.removeCallbacks(protectionCheckRunnable)
                protectionCheckRunnable.run()
            } else if (!isProtectionCheckScheduled) {
                isProtectionCheckScheduled = true
                mainHandler.postDelayed(protectionCheckRunnable, 150L)
            }
        }

        // Unmonitored genuine app (Browser, Chrome, WhatsApp, Notes, Calculator, etc.):
        // Guarantee that the overlay is immediately hidden and never leaks into any unmonitored experience!
        // Ignore transient overlays/banners (e.g. Play Games toast) while a monitored app still holds focus.
        if (!isIgnoredPackage(eventPkg) && !dataManager.isPackageMonitored(eventPkg)) {
            val activePkg = if (dataManager.isPackageMonitored(currentForegroundPackage)) {
                getActiveForegroundPackage()
            } else {
                null
            }
            if (activePkg != null && dataManager.isPackageMonitored(activePkg)) {
                return
            }
            if (currentForegroundPackage != eventPkg) {
                currentForegroundPackage = eventPkg
                if (isUsageTimerRunning) {
                    isUsageTimerRunning = false
                    usageTimerHandler.removeCallbacks(usageTimerRunnable)
                }
            }
            if (overlayManager.isAttached()) {
                Log.i(TAG, "Curtain leak prevented: Hiding overlay in unmonitored app $eventPkg")
                overlayManager.hideOverlay()
            }
        }

        // Window change transition handling away from monitored apps:
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {

            val activePkg = getActiveForegroundPackage()

            // If the active foreground window is known, trust it over trailing animation events (e.g. Recents exit).
            if (activePkg != null) {
                if (isLauncherPackage(activePkg) || (!isIgnoredPackage(activePkg) && !dataManager.isPackageMonitored(activePkg))) {
                    currentForegroundPackage = activePkg
                    if (isUsageTimerRunning) {
                        isUsageTimerRunning = false
                        usageTimerHandler.removeCallbacks(usageTimerRunnable)
                    }
                    dismissAllOverlays()
                    return
                }
                handleWindowStateChanged(activePkg, event)
                return
            }

            // Home launcher transition: immediately dismiss overlay
            if (isLauncherPackage(eventPkg)) {
                currentForegroundPackage = eventPkg
                dismissAllOverlays()
                return
            }

            // Direct switch to an unmonitored app: immediately dismiss overlay
            if (!isIgnoredPackage(eventPkg) && !dataManager.isPackageMonitored(eventPkg)) {
                currentForegroundPackage = eventPkg
                dismissAllOverlays()
                return
            }

            // Fallback: dismiss overlay only if current app is not monitored (prevents transient system UI like volume slider from dropping overlay)
            if (!dataManager.isPackageMonitored(currentForegroundPackage)) {
                currentForegroundPackage = eventPkg
                dismissAllOverlays()
            }
        }

    }



    @Volatile
    internal var lastTargetedLauncherApp: String = ""
    @Volatile
    internal var lastTargetedLauncherAppTs: Long = 0L

    private fun trackClawseInteractions(event: AccessibilityEvent, eventPkg: String) {
        val myPkg = applicationContext.packageName.lowercase()
        val now = System.currentTimeMillis()
        if (eventPkg.lowercase() == myPkg) {
            lastClawseInteractionTs = now
            lastTargetedLauncherApp = "clawse"
            lastTargetedLauncherAppTs = now
            return
        }

        val appLabel = try {
            applicationInfo.loadLabel(packageManager).toString().lowercase()
        } catch (_: Exception) { "clawse" }

        val candidates = mutableListOf<String>()
        val textList = event.text
        if (textList != null) {
            for (t in textList) {
                val str = t?.toString()?.trim()?.lowercase() ?: ""
                if (str.isNotEmpty()) candidates.add(str)
            }
        }
        val desc = event.contentDescription?.toString()?.trim()?.lowercase() ?: ""
        if (desc.isNotEmpty()) {
            candidates.add(desc)
        }

        // If user tapped a popup menu action (e.g. "uninstall", "app info", "pause app"):
        // preserve the previously selected app rather than overwriting with the action name
        val isPopupAction = candidates.any {
            it == "uninstall" || it == "app info" || it == "desinstalar" ||
            it == "pause app" || it == "edit" || it == "widgets" ||
            it == "información de la app" || it.contains("info de la")
        }
        if (isPopupAction) {
            return
        }

        val isClawse = candidates.any {
            it.contains("clawse") || it.contains("clawback") || it.contains("pawse") ||
            it.contains(myPkg) || (appLabel.isNotEmpty() && it.contains(appLabel))
        }

        if (isClawse) {
            lastClawseInteractionTs = now
            lastTargetedLauncherApp = "clawse"
            lastTargetedLauncherAppTs = now
        } else if (isLauncherPackage(eventPkg) && candidates.isNotEmpty()) {
            // User selected another app on launcher
            lastTargetedLauncherApp = candidates.first()
            lastTargetedLauncherAppTs = now
        }
    }



    private fun isIgnoredPackage(pkg: String): Boolean {
        val lower = pkg.lowercase()
        val myPkg = applicationContext.packageName.lowercase()
        return lower == myPkg ||
               lower == "android" ||
               lower.contains("systemui") ||
               lower.contains("volume") ||
               lower.contains("inputmethod") ||
               lower.contains("keyboard") ||
               lower.contains("honeyboard") ||
               lower.contains("keyguard") ||
               // OEM game dashboards/boosters pop an overlay edge window as soon as a game launches.
               lower.contains("gamedashboard") ||
               lower.contains("gametools") ||
               lower.contains("gamespace") ||
               lower.contains("gameturbo") ||
               lower == "com.oplus.games" ||
               lower == "com.vivo.game"
    }



    private fun isLauncherPackage(pkg: String): Boolean {
        if (pkg.isEmpty()) return false
        val lower = pkg.lowercase()
        if (launcherPackages.contains(lower)) return true
        if (lower.contains("launcher") || lower.contains("home") ||
            lower.contains("quickstep") || lower.contains("pixelsearch") ||
            lower == "com.google.android.apps.nexuslauncher" ||
            lower == "com.android.launcher3" ||
            lower == "com.sec.android.app.launcher" ||
            lower == "com.miui.home" ||
            lower == "com.miui.launcher" ||
            lower == "com.oppo.launcher" ||
            lower == "com.coloros.launcher" ||
            lower == "com.bbk.launcher2" ||
            lower == "com.vivo.launcher" ||
            lower == "com.oneplus.launcher" ||
            lower == "com.motorola.launcher3" ||
            lower == "com.motorola.home" ||
            lower == "com.huawei.android.launcher" ||
            lower == "com.hihonor.android.launcher" ||
            lower == "com.transsion.hilauncher" ||
            lower == "com.transsion.xoslauncher" ||
            lower == "com.asus.launcher" ||
            lower == "com.nothing.launcher" ||
            lower == "com.teslacoilsw.launcher") {
            return true
        }
        return try {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val defaultLauncher = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            if (defaultLauncher != null) {
                launcherPackages.add(defaultLauncher.lowercase())
                pkg.equals(defaultLauncher, ignoreCase = true)
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun isAppInPictureInPicture(packageName: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        try {
            val windowList = windows ?: return false
            for (w in windowList) {
                if (w.isInPictureInPictureMode) {
                    val root = w.root
                    val pkg = root?.packageName?.toString()
                    root?.recycle()
                    if (pkg.equals(packageName, ignoreCase = true)) return true
                }
            }
        } catch (_: Exception) {}
        return false
    }

    private fun getActiveForegroundPackage(): String? {
        try {
            val windowList = windows
            if (!windowList.isNullOrEmpty()) {
                // Prioritize active or focused TYPE_APPLICATION window that is NOT in Picture-in-Picture
                for (w in windowList) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && w.isInPictureInPictureMode) {
                        continue
                    }
                    if (w.type == AccessibilityWindowInfo.TYPE_APPLICATION && (w.isFocused || w.isActive)) {
                        val root = w.root
                        val pkg = root?.packageName?.toString()
                        root?.recycle()
                        if (!pkg.isNullOrEmpty() && !isIgnoredPackage(pkg)) {
                            return pkg
                        }
                    }
                }
                // Fallback: any TYPE_APPLICATION window not in PiP
                for (w in windowList) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && w.isInPictureInPictureMode) {
                        continue
                    }
                    if (w.type == AccessibilityWindowInfo.TYPE_APPLICATION) {
                        val root = w.root
                        val pkg = root?.packageName?.toString()
                        root?.recycle()
                        if (!pkg.isNullOrEmpty() && !isIgnoredPackage(pkg)) {
                            return pkg
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        return try {
            val root = rootInActiveWindow
            val pkg = root?.packageName?.toString()
            root?.recycle()
            if (!pkg.isNullOrEmpty() && !isIgnoredPackage(pkg)) {
                pkg
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }



    /**

     * Fast, lightweight check to see if the scrolled view belongs to a comment section or bottom sheet.

     */

    private fun isCommentScroll(sourceNode: AccessibilityNodeInfo?): Boolean {

        if (sourceNode == null) return false

        val sourceId = sourceNode.viewIdResourceName?.lowercase() ?: ""

        val sourceCls = sourceNode.className?.toString()?.lowercase() ?: ""

        val sourceDesc = sourceNode.contentDescription?.toString()?.lowercase() ?: ""



        if (sourceId.contains("comment") || sourceId.contains("engagement_panel") ||

            sourceId.contains("reply") || sourceCls.contains("comment") || sourceDesc.contains("comment")) {

            return true

        }



        var current: AccessibilityNodeInfo? = sourceNode.parent

        var depth = 0

        while (current != null && depth < 10) {

            val pId = current.viewIdResourceName?.lowercase() ?: ""

            val pDesc = current.contentDescription?.toString()?.lowercase() ?: ""

            if (pId.contains("comment") || pId.contains("engagement_panel") ||

                pId.contains("reply") || pDesc.contains("comment")) {

                current.recycle()

                return true

            }

            val next = current.parent

            current.recycle()

            current = next

            depth++

        }

        return false

    }



    /**

     * Fast check to see if the scrolled view belongs to Instagram Story creation, Gallery picker,

     * Camera, Album selector, Drafts, Filters, or Composer.

     */

    private fun isInstagramStoryOrGalleryOrCreation(sourceNode: AccessibilityNodeInfo?): Boolean {

        if (sourceNode == null) return false



        val creationKeywords = arrayOf(

            "gallery", "picker", "camera", "capture", "creation",

            "composer", "story", "stories", "album", "draft",

            "media_grid", "media_picker", "photo", "filter",

            "sticker", "effect", "canvas", "clip_editor", "clips_creation",

            "reel_feed_timeline" // horizontal stories tray on home feed

        )



        var current: AccessibilityNodeInfo? = sourceNode

        var depth = 0

        while (current != null && depth < 10) {

            val viewId = current.viewIdResourceName?.lowercase() ?: ""

            val cls = current.className?.toString()?.lowercase() ?: ""

            val desc = current.contentDescription?.toString()?.lowercase() ?: ""

            val text = current.text?.toString()?.lowercase() ?: ""



            for (kw in creationKeywords) {

                if (viewId.contains(kw) || desc.contains(kw) || text.contains(kw) || cls.contains(kw)) {

                    if (current != sourceNode) current.recycle()

                    return true

                }

            }



            // Specific user-facing strings in gallery and story creation UI

            if (desc.contains("recents") || text.contains("recents") ||

                desc.contains("camera roll") || text.contains("camera roll") ||

                desc.contains("albums") || text.contains("albums") ||

                desc.contains("new post") || text.contains("new post") ||

                desc.contains("new story") || text.contains("new story") ||

                desc.contains("add to story") || text.contains("add to story") ||

                desc.contains("your story") || text.contains("your story")) {

                if (current != sourceNode) current.recycle()

                return true

            }



            val next = current.parent

            if (current != sourceNode) current.recycle()

            current = next

            depth++

        }

        return false

    }



    /**

     * Fast check to see if the scrolled view belongs to Instagram Direct Messages (inbox, threads, chat).

     */

    private fun isInstagramDmScroll(sourceNode: AccessibilityNodeInfo?): Boolean {

        if (sourceNode == null) return false



        val dmKeywords = arrayOf(

            "direct", "thread", "message", "inbox", "recipient",

            "chat", "conversation", "voice_message", "audio_bubble",

            "row_message", "message_content", "direct_v2", "messaging",

            "notes_tray", "direct_inbox", "direct_thread", "direct_share",

            "direct_star", "direct_search"

        )



        var current: AccessibilityNodeInfo? = sourceNode

        var depth = 0

        while (current != null && depth < 10) {

            val viewId = current.viewIdResourceName?.lowercase() ?: ""

            val desc = current.contentDescription?.toString()?.lowercase() ?: ""



            for (kw in dmKeywords) {

                if (viewId.contains(kw) || desc.contains(kw)) {

                    if (current != sourceNode) current.recycle()

                    return true

                }

            }



            val next = current.parent

            if (current != sourceNode) current.recycle()

            current = next

            depth++

        }

        return false

    }



    /**

     * Fast check to see if the scrolled view belongs to Instagram Explore (Search grid), Profile, Settings, or Notifications.

     */

    private fun isInstagramExploreOrProfileOrSettings(sourceNode: AccessibilityNodeInfo?): Boolean {

        if (sourceNode == null) return false



        val nonTargetKeywords = arrayOf(

            "explore", "search", "discover", "profile", "user_profile", "account",

            "edit_profile", "following", "followers", "settings",

            "saved", "archive", "notification", "activity", "newsfeed_feed"

        )



        var current: AccessibilityNodeInfo? = sourceNode

        var depth = 0

        while (current != null && depth < 10) {

            val viewId = current.viewIdResourceName?.lowercase() ?: ""

            val desc = current.contentDescription?.toString()?.lowercase() ?: ""



            for (kw in nonTargetKeywords) {

                if (viewId.contains(kw) || desc.contains(kw)) {

                    if (current != sourceNode) current.recycle()

                    return true

                }

            }



            val next = current.parent

            if (current != sourceNode) current.recycle()

            current = next

            depth++

        }

        return false

    }



    /**

     * Strictly verifies if the scrolled view in Instagram is either:

     * 1. Home Feed (main post/reel feed)

     * 2. Reels (Reels tab or full-screen Reel viewer)

     * 

     * Rejects ALL other areas:

     * - Story creator, gallery picker, camera, drafts, filters

     * - Direct Messages (inbox, chat threads)

     * - Explore / Search grid

     * - Profile grid & settings

     * - Comments bottom sheet

     */

    private fun isInstagramTargetScroll(sourceNode: AccessibilityNodeInfo?): Boolean {

        if (sourceNode == null) return false



        // 1. First, check negative filters (Story, Gallery, DMs, Comments, Explore, Profile, Settings)

        if (isInstagramStoryOrGalleryOrCreation(sourceNode) ||

            isInstagramDmScroll(sourceNode) ||

            isCommentScroll(sourceNode) ||

            isInstagramExploreOrProfileOrSettings(sourceNode)) {

            return false

        }



        // 2. Positive check: Must belong to Home Feed or Reels container

        var current: AccessibilityNodeInfo? = sourceNode

        var depth = 0

        var isFeedOrReels = false



        while (current != null && depth < 10) {

            val viewId = current.viewIdResourceName?.lowercase() ?: ""



            if (viewId.contains("feed") ||

                viewId.contains("clips") ||

                viewId.contains("reel") ||

                viewId.contains("vertical_view_pager") ||

                viewId.contains("sticky_header_list") ||

                viewId.contains("refresh") ||

                viewId.contains("swipe")) {

                isFeedOrReels = true

                if (current != sourceNode) current.recycle()

                break

            }



            val next = current.parent

            if (current != sourceNode) current.recycle()

            current = next

            depth++

        }



        return isFeedOrReels

    }



    /**

     * Checks if the scrolled node belongs to a ViewPager container (used for Reels and Shorts full-screen snaps).

     */

    private fun getEntryName(node: AccessibilityNodeInfo?): String {

        val id = node?.viewIdResourceName ?: return ""

        return id.substringAfter(":id/").lowercase()

    }



    private fun isInstagramReels(sourceNode: AccessibilityNodeInfo?): Boolean {
        if (sourceNode == null) return false
        var current: AccessibilityNodeInfo? = sourceNode
        var depth = 0
        while (current != null && depth < 10) {
            val id = getEntryName(current)
            val desc = current.contentDescription?.toString()?.lowercase() ?: ""
            if (id.contains("clips") || id.contains("reel") || id.contains("vertical_view_pager") ||
                desc.contains("reel") || desc.contains("clips")) {
                if (current != sourceNode) current.recycle()
                return true
            }
            val next = current.parent
            if (current != sourceNode) current.recycle()
            current = next
            depth++
        }
        return false
    }

    private fun isSnapchatSpotlightActive(): Boolean {
        val root = try { rootInActiveWindow } catch (_: Exception) { null }
        if (root == null) {
            return isSnapchatSpotlightCurrentlyActive
        }

        try {
            val spotlightNodes = root.findAccessibilityNodeInfosByText("Spotlight")
            if (spotlightNodes != null && spotlightNodes.isNotEmpty()) {
                for (node in spotlightNodes) {
                    val p = node.parent
                    val isSelected = node.isSelected || (p != null && p.isSelected)
                    p?.recycle()
                    node.recycle()
                    if (isSelected) {
                        isSnapchatSpotlightCurrentlyActive = true
                        return true
                    }
                }
            }

            val nodes = root.findAccessibilityNodeInfosByViewId("com.snapchat.android:id/ngs_spotlight_icon_container")
            if (nodes != null && nodes.isNotEmpty()) {
                for (node in nodes) {
                    val isSel = node.isSelected
                    node.recycle()
                    if (isSel) {
                        isSnapchatSpotlightCurrentlyActive = true
                        return true
                    }
                }
            }

            val spotlightPlayerNodes = root.findAccessibilityNodeInfosByViewId("com.snapchat.android:id/spotlight_fullscreen_player")
            if (spotlightPlayerNodes != null && spotlightPlayerNodes.isNotEmpty()) {
                for (node in spotlightPlayerNodes) { node.recycle() }
                isSnapchatSpotlightCurrentlyActive = true
                return true
            }

            val spotlightFeedNodes = root.findAccessibilityNodeInfosByViewId("com.snapchat.android:id/spotlight_feed")
            if (spotlightFeedNodes != null && spotlightFeedNodes.isNotEmpty()) {
                for (node in spotlightFeedNodes) { node.recycle() }
                isSnapchatSpotlightCurrentlyActive = true
                return true
            }

            val operaNodes = root.findAccessibilityNodeInfosByViewId("com.snapchat.android:id/opera_page_view")
            if (operaNodes != null && operaNodes.isNotEmpty()) {
                for (node in operaNodes) { node.recycle() }
                if (isSnapchatSpotlightCurrentlyActive) return true
            }
        } catch (_: Exception) {
            return isSnapchatSpotlightCurrentlyActive
        } finally {
            root.recycle()
        }

        isSnapchatSpotlightCurrentlyActive = false
        return false
    }

    private fun getAppRoot(targetPkg: String): AccessibilityNodeInfo? {
        val root = try { rootInActiveWindow } catch (_: Exception) { null }
        if (root != null && root.packageName?.toString() == targetPkg) {
            return root
        }
        root?.recycle()
        try {
            val windowList = windows ?: return null
            for (w in windowList) {
                if (w.type == AccessibilityWindowInfo.TYPE_APPLICATION) {
                    val r = w.root ?: continue
                    if (r.packageName?.toString() == targetPkg) {
                        return r
                    }
                    r.recycle()
                }
            }
        } catch (_: Exception) {}
        return null
    }

    private fun isYouTubeShortsActive(): Boolean {
        val root = try { getAppRoot(ScrollDataManager.PKG_YOUTUBE) } catch (_: Exception) { null }
        if (root == null) {
            return isYouTubeShortsCurrentlyActive
        }

        try {
            // 1. Regular video watch screen check:
            // If regular video watch panel, watch_scroll_view, or video_actions is present, NOT Shorts.
            val regularWatchIds = listOf(
                "com.google.android.youtube:id/watch_panel",
                "com.google.android.youtube:id/watch_scroll_view",
                "com.google.android.youtube:id/below_player_view",
                "com.google.android.youtube:id/video_actions"
            )
            for (wId in regularWatchIds) {
                val wNodes = root.findAccessibilityNodeInfosByViewId(wId)
                if (!wNodes.isNullOrEmpty()) {
                    wNodes.forEach { it.recycle() }
                    return markYouTubeShortsActive(false)
                }
            }

            // 2. Home / Browse feed screen check:
            // YouTube Home feed displays the feed results list, top tabs_bar, feed_filter_bar, or youtube_logo.
            // When a Short is actively playing (either via dedicated Shorts tab or opened from Home suggestions),
            // all of these Home feed components are completely detached from the window hierarchy.
            val homeFeedIds = listOf(
                "com.google.android.youtube:id/results",
                "com.google.android.youtube:id/results_recycler_view",
                "com.google.android.youtube:id/tabs_bar",
                "com.google.android.youtube:id/feed_filter_bar",
                "com.google.android.youtube:id/youtube_logo"
            )
            for (hId in homeFeedIds) {
                val hNodes = root.findAccessibilityNodeInfosByViewId(hId)
                if (!hNodes.isNullOrEmpty()) {
                    hNodes.forEach { it.recycle() }
                    return markYouTubeShortsActive(false)
                }
            }

            // 3. Dedicated Shorts bottom navigation tab check:
            // In the bottom bar, check if the "Shorts" tab button is selected.
            val shortsButtons = root.findAccessibilityNodeInfosByText("Shorts")
            if (!shortsButtons.isNullOrEmpty()) {
                var isShortsTabSelected = false
                for (btn in shortsButtons) {
                    val desc = btn.contentDescription?.toString()?.lowercase() ?: ""
                    val txt = btn.text?.toString()?.lowercase() ?: ""
                    if ((desc == "shorts" || txt == "shorts") && btn.isSelected) {
                        isShortsTabSelected = true
                        break
                    }
                }
                shortsButtons.forEach { it.recycle() }
                if (isShortsTabSelected) {
                    return markYouTubeShortsActive(true)
                }
            }

            // 4. Actively playing Shorts reel seekbar check:
            // On the Home feed, reel_time_bar sits as an empty container (childCount == 0),
            // but while a Short is actively playing on screen, it contains a child SeekBar (childCount > 0).
            val timeBars = root.findAccessibilityNodeInfosByViewId("com.google.android.youtube:id/reel_time_bar")
            if (!timeBars.isNullOrEmpty()) {
                val hasActiveSeekBar = timeBars.any { it.childCount > 0 }
                timeBars.forEach { it.recycle() }
                if (hasActiveSeekBar) {
                    return markYouTubeShortsActive(true)
                }
            }

            // 5. Active Shorts reel container check:
            // reel_recycler or reel_player_underlay indicates active Shorts playback.
            val reelIds = listOf(
                "com.google.android.youtube:id/reel_recycler",
                "com.google.android.youtube:id/reel_player_underlay"
            )
            for (rId in reelIds) {
                val rNodes = root.findAccessibilityNodeInfosByViewId(rId)
                if (!rNodes.isNullOrEmpty()) {
                    rNodes.forEach { it.recycle() }
                    return markYouTubeShortsActive(true)
                }
            }
        } catch (_: Exception) {
            return isYouTubeShortsCurrentlyActive
        } finally {
            root.recycle()
        }

        return markYouTubeShortsActive(false)
    }

    private fun markYouTubeShortsActive(active: Boolean): Boolean {
        if (active && !isYouTubeShortsCurrentlyActive) {
            currentYouTubeShortSignature = null
            visitedYouTubeShorts.clear()
            val screenHeight = resources.displayMetrics.heightPixels
            val dropPercentage = dataManager.getDropPercentage(screenHeight, ScrollDataManager.PKG_YOUTUBE)
            if (dropPercentage > 0.0001f) {
                overlayManager.showOrUpdateOverlay(dropPercentage)
            }
        } else if (!active) {
            if (isYouTubeShortsCurrentlyActive) {
                currentYouTubeShortSignature = null
                visitedYouTubeShorts.clear()
            }
            if (!dataManager.isYouTubeAllVideosEnabled && overlayManager.isAttached()) {
                overlayManager.hideOverlay()
            }
        }
        isYouTubeShortsCurrentlyActive = active
        return active
    }

    private fun getYouTubeShortSignature(root: AccessibilityNodeInfo?): String? {
        if (root == null) return null
        if (!isYouTubeShortsCurrentlyActive) return null
        try {
            // Verify that a Shorts reel container is present in the hierarchy
            val reelIds = listOf(
                "com.google.android.youtube:id/reel_recycler",
                "com.google.android.youtube:id/reel_watch_fragment",
                "com.google.android.youtube:id/reel_watch_fragment_root",
                "com.google.android.youtube:id/reel_player_page_container",
                "com.google.android.youtube:id/reel_time_bar"
            )
            var hasReel = false
            for (rId in reelIds) {
                val nodes = root.findAccessibilityNodeInfosByViewId(rId)
                if (!nodes.isNullOrEmpty()) {
                    nodes.forEach { it.recycle() }
                    hasReel = true
                    break
                }
            }
            if (!hasReel) return null

            // Search the whole window directly for the channel/subscribe node by its known text,
            // rather than walking a specific container: the Shorts pager keeps several
            // reel_player_page_container nodes mounted at once (prev/current/next) for smooth
            // swiping, and the channel node for the on-screen Short is not reliably reachable from
            // whichever one happens to be marked isVisibleToUser. A generic content-description
            // fallback (e.g. "Video Progress") is identical across every Short and must not be used.
            val queries = arrayOf("Go to channel", "Subscribe to", "Remix this Short", "like this video", "Dislike this video")
            for (query in queries) {
                val nodes = root.findAccessibilityNodeInfosByText(query) ?: continue
                try {
                    val match = nodes.firstOrNull { it.isVisibleToUser && !it.contentDescription.isNullOrBlank() }
                        ?: nodes.firstOrNull { !it.contentDescription.isNullOrBlank() }
                    if (match != null) return match.contentDescription.toString().trim()
                } finally {
                    for (n in nodes) n.recycle()
                }
            }
        } catch (_: Exception) {}
        return null
    }

    private fun isFacebookReelsActive(): Boolean {

        val root = try { rootInActiveWindow } catch (_: Exception) { null } ?: return false

        try {

            val reelsNodes = root.findAccessibilityNodeInfosByText("Reels")

            if (reelsNodes != null && reelsNodes.isNotEmpty()) {

                for (node in reelsNodes) {

                    val p = node.parent

                    val isSelected = node.isSelected || (p != null && p.isSelected)

                    p?.recycle()

                    node.recycle()

                    if (isSelected) return true

                }

            }

            val shortsNodes = root.findAccessibilityNodeInfosByViewId("com.facebook.katana:id/fb_shorts_container")

            if (shortsNodes != null && shortsNodes.isNotEmpty()) {

                for (node in shortsNodes) { node.recycle() }

                return true

            }

        } catch (_: Exception) {

            // ignore

        } finally {

            root.recycle()

        }

        return false

    }



    private fun isViewPagerScroll(sourceNode: AccessibilityNodeInfo?): Boolean {
        if (sourceNode == null) return false
        val cls = sourceNode.className?.toString()?.lowercase() ?: ""
        val id = getEntryName(sourceNode)

        if (cls.contains("viewpager") || id.contains("view_pager") ||
            id.contains("clips") || id.contains("reel") || id.contains("shorts") ||
            id.contains("spotlight") || id.contains("fb_shorts")) {
            return true
        }

        var current: AccessibilityNodeInfo? = sourceNode.parent
        var depth = 0
        while (current != null && depth < 10) {
            val pId = getEntryName(current)
            val pCls = current.className?.toString()?.lowercase() ?: ""

            if (pCls.contains("viewpager") || pId.contains("view_pager") ||
                pId.contains("clips") || pId.contains("reel") || pId.contains("shorts") ||
                pId.contains("spotlight") || pId.contains("fb_shorts") ||
                pId.contains("reel_watch_fragment") || pId.contains("reel_player_overlay")) {
                current.recycle()
                return true
            }
            val next = current.parent
            current.recycle()
            current = next
            depth++
        }
        return false
    }



    /**
     * Fast check to see if the scrolled view belongs to YouTube Shorts.
     * Rejects regular Video Watch Player, search results, comments, and home feed.
     */
    private fun isYouTubeShortsScroll(sourceNode: AccessibilityNodeInfo?): Boolean {
        if (sourceNode == null) return false

        // Reject comments immediately
        if (isCommentScroll(sourceNode)) return false

        // Reject immediately if current screen is not Shorts
        if (!isYouTubeShortsActive()) return false

        val sourceId = sourceNode.viewIdResourceName?.lowercase() ?: ""

        // Hard reject regular video watch panel, comments, search results, or home feed containers
        if (sourceId.contains("comment") || sourceId.contains("engagement_panel") ||
            sourceId.contains("results_recycler_view") || sourceId.contains("feed_filter_bar") ||
            sourceId.contains("watch_panel") || sourceId.contains("watch_scroll_view") ||
            sourceId.contains("search") || sourceId.contains("pane_fragment") ||
            sourceId.contains("browse_fragment") || sourceId.contains("results")) {
            return false
        }

        if (sourceId.contains("reel") || sourceId.contains("shorts")) {
            return true
        }

        var current: AccessibilityNodeInfo? = sourceNode.parent
        var depth = 0
        while (current != null && depth < 10) {
            val pId = current.viewIdResourceName?.lowercase() ?: ""
            if (pId.contains("comment") || pId.contains("engagement_panel") ||
                pId.contains("results_recycler_view") || pId.contains("watch_panel") ||
                pId.contains("watch_scroll_view") || pId.contains("pane_fragment") ||
                pId.contains("browse_fragment") || pId.contains("results")) {
                current.recycle()
                return false
            }
            if (pId.contains("reel") || pId.contains("shorts")) {
                current.recycle()
                return true
            }
            val next = current.parent
            current.recycle()
            current = next
            depth++
        }

        return sourceNode.isScrollable
    }

    /**
     * Fast check to see if the scrolled view belongs to Snapchat Spotlight.
     * Rejects Camera (viewfinder/lenses), Chat/Direct messaging, Snap Map, Memories, and Profile.
     */
    private fun isSnapchatSpotlightScroll(sourceNode: AccessibilityNodeInfo?): Boolean {
        if (sourceNode == null) return false

        if (isCommentScroll(sourceNode)) return false

        val entryName = getEntryName(sourceNode)
        val sourceCls = sourceNode.className?.toString()?.lowercase() ?: ""
        val sourceDesc = sourceNode.contentDescription?.toString()?.lowercase() ?: ""

        val rejectKeywords = arrayOf(
            "camera", "capture", "shutter", "lens", "camera_view", "ar_lens", "viewfinder",
            "conversation", "friend_feed", "presence", "chat_message", "message_list", "chat_v3",
            "input_bar", "map_view", "snap_map", "profile", "avatar", "settings",
            "memories", "gallery", "camera_roll", "snap_preview", "direct_snap"
        )
        for (kw in rejectKeywords) {
            if (entryName.contains(kw) || sourceDesc.contains(kw)) {
                return false
            }
        }
        if (entryName == "chat" || entryName.startsWith("chat_") || entryName.endsWith("_chat")) {
            return false
        }

        val spotlightKeywords = arrayOf(
            "spotlight", "ngs_spotlight"
        )
        for (kw in spotlightKeywords) {
            if (entryName.contains(kw) || sourceDesc.contains(kw)) {
                return true
            }
        }

        var current: AccessibilityNodeInfo? = sourceNode.parent
        var depth = 0
        while (current != null && depth < 10) {
            val pEntry = getEntryName(current)
            val pDesc = current.contentDescription?.toString()?.lowercase() ?: ""
            for (kw in rejectKeywords) {
                if (pEntry.contains(kw) || pDesc.contains(kw)) {
                    current.recycle()
                    return false
                }
            }
            if (pEntry == "chat" || pEntry.startsWith("chat_") || pEntry.endsWith("_chat")) {
                current.recycle()
                return false
            }
            for (kw in spotlightKeywords) {
                if (pEntry.contains(kw) || pDesc.contains(kw)) {
                    current.recycle()
                    return true
                }
            }
            val next = current.parent
            current.recycle()
            current = next
            depth++
        }

        // Fallback: If Spotlight is active, vertical scroll is on Spotlight!
        return isSnapchatSpotlightActive()
    }



    /**

     * Fast check to see if the scrolled view belongs to Facebook Reels or Short-Form Video.

     * Rejects Messenger/chat, Marketplace, Comments/discussion sheets, Groups, and Profile.

     */

    private fun isFacebookReelsScroll(sourceNode: AccessibilityNodeInfo?): Boolean {

        if (sourceNode == null) return false



        val entryName = getEntryName(sourceNode)

        val sourceCls = sourceNode.className?.toString()?.lowercase() ?: ""

        val sourceDesc = sourceNode.contentDescription?.toString()?.lowercase() ?: ""



        val rejectKeywords = arrayOf(

            "messenger", "message", "thread", "inbox",

            "marketplace", "comment", "reply", "feedback_reactions",

            "settings", "menu"

        )

        for (kw in rejectKeywords) {

            if (entryName.contains(kw) || sourceDesc.contains(kw) || sourceCls.contains(kw)) {

                return false

            }

        }

        if (entryName == "chat" || entryName.startsWith("chat_")) return false



        val reelsKeywords = arrayOf(

            "fb_shorts", "reel", "short_form_video", "reel_viewer",

            "reels_tab", "reel_feed", "reel_recycler_view", "video_reels_tray",

            "clips_viewer", "fb_reel", "shorts"

        )

        for (kw in reelsKeywords) {

            if (entryName.contains(kw) || sourceDesc.contains(kw)) {

                return true

            }

        }



        var current: AccessibilityNodeInfo? = sourceNode.parent

        var depth = 0

        while (current != null && depth < 10) {

            val pEntry = getEntryName(current)

            val pDesc = current.contentDescription?.toString()?.lowercase() ?: ""

            for (kw in rejectKeywords) {

                if (pEntry.contains(kw) || pDesc.contains(kw)) {

                    current.recycle()

                    return false

                }

            }

            if (pEntry == "chat" || pEntry.startsWith("chat_")) {

                current.recycle()

                return false

            }

            for (kw in reelsKeywords) {

                if (pEntry.contains(kw) || pDesc.contains(kw)) {

                    current.recycle()

                    return true

                }

            }

            val next = current.parent

            current.recycle()

            current = next

            depth++

        }



        return isFacebookReelsActive()

    }



    /**

     * Detects on-screen announcements and texts like "A new reel is loaded", "new reel loaded",

     * "a new release loaded", or pull-to-refresh completions on Instagram Reels.

     * Closes the loophole where refreshing index 0 avoided incrementing the reel counter.

     */

    private fun checkInstagramRefreshAnnouncement(event: AccessibilityEvent) {
        val texts = mutableListOf<String>()
        event.text?.forEach { t -> if (t != null) texts.add(t.toString().lowercase()) }
        val desc = event.contentDescription?.toString()?.lowercase() ?: ""
        if (desc.isNotEmpty()) texts.add(desc)

        fun matchesRefresh(txt: String): Boolean {
            return (txt.contains("loaded") && (txt.contains("reel") || txt.contains("release") || txt.contains("new") || txt.contains("clip"))) ||
                txt.contains("new reel") ||
                txt.contains("new reels") ||
                txt.contains("new release") ||
                txt.contains("new clips") ||
                txt.contains("refreshed") ||
                (txt.contains("release") && txt.contains("loaded"))
        }

        val matchedText = texts.firstOrNull { matchesRefresh(it) }
        if (matchedText != null) {
            triggerInstagramReelRefresh("Announcement: '$matchedText'")
        }
    }

    private fun isInstagramReelsActiveInWindow(root: AccessibilityNodeInfo): Boolean {
        if (isInstagramDmOpen(root)) return false
        try {
            val tabNodes = root.findAccessibilityNodeInfosByViewId("com.instagram.android:id/clips_tab")
            if (!tabNodes.isNullOrEmpty()) {
                var anyVisibleTab = false
                var isSelectedTab = false
                for (tab in tabNodes) {
                    if (tab.isVisibleToUser) {
                        anyVisibleTab = true
                        val p = try { tab.parent } catch (_: Exception) { null }
                        if (tab.isSelected || (p?.isSelected == true)) {
                            isSelectedTab = true
                        }
                        p?.recycle()
                    }
                    tab.recycle()
                }
                if (anyVisibleTab) return isSelectedTab
            }

            val reelContainerIds = listOf(
                "com.instagram.android:id/clips_viewer_view_pager",
                "com.instagram.android:id/clips_video_container",
                "com.instagram.android:id/reel_viewer_root"
            )
            for (rId in reelContainerIds) {
                val nodes = root.findAccessibilityNodeInfosByViewId(rId)
                if (!nodes.isNullOrEmpty()) {
                    val visible = nodes.any { it.isVisibleToUser }
                    nodes.forEach { it.recycle() }
                    if (visible) return true
                }
            }
        } catch (_: Exception) {
            return isInstagramReelsCurrentlyActive
        }
        return false
    }

    private fun getInstagramReelSignature(root: AccessibilityNodeInfo): String? {
        if (isInstagramDmOpen(root)) return null
        try {
            // Skip while comments or bottom sheets are open so scrolling comments never triggers a false refresh
            val commentIds = listOf(
                "com.instagram.android:id/comment_composer_edittext",
                "com.instagram.android:id/layout_comment_thread_edittext"
            )
            for (cId in commentIds) {
                val cNodes = root.findAccessibilityNodeInfosByViewId(cId)
                if (!cNodes.isNullOrEmpty()) {
                    val visible = cNodes.any { it.isVisibleToUser }
                    cNodes.forEach { it.recycle() }
                    if (visible) return null
                }
            }

            val authorIds = listOf(
                "com.instagram.android:id/clips_author_username",
                "com.instagram.android:id/reel_viewer_username"
            )
            for (aId in authorIds) {
                val nodes = root.findAccessibilityNodeInfosByViewId(aId) ?: continue
                try {
                    val match = nodes.firstOrNull {
                        it.isVisibleToUser && (!it.text.isNullOrBlank() || !it.contentDescription.isNullOrBlank())
                    }
                    if (match != null) {
                        val sig = match.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                            ?: match.contentDescription?.toString()?.trim()
                        if (!sig.isNullOrEmpty()) return sig
                    }
                } finally {
                    nodes.forEach { it.recycle() }
                }
            }

            val queries = arrayOf("Reel by", "Profile picture of")
            for (query in queries) {
                val nodes = root.findAccessibilityNodeInfosByText(query) ?: continue
                try {
                    val match = nodes.firstOrNull {
                        it.isVisibleToUser && !it.contentDescription.isNullOrBlank() && !isCommentScroll(it)
                    }
                    if (match != null) return match.contentDescription.toString().trim()
                } finally {
                    nodes.forEach { it.recycle() }
                }
            }
        } catch (_: Exception) {}
        return null
    }

    private fun checkInstagramReelsRefreshBySignature() {
        val root = try { getAppRoot(ScrollDataManager.PKG_INSTAGRAM) } catch (_: Exception) { null } ?: return
        try {
            val inReels = isInstagramReelsActiveInWindow(root)
            if (!inReels) {
                isInstagramReelsCurrentlyActive = false
                currentInstagramReelSignature = null
                return
            }
            isInstagramReelsCurrentlyActive = true

            // Only check signature changes at the top reel (index <= 0); swiping down is already
            // tracked by fromIndex > maxInstagramIndex.
            if (lastInstagramIndex > 0) return

            val newSig = getInstagramReelSignature(root) ?: return
            if (newSig == currentInstagramReelSignature) return

            if (currentInstagramReelSignature == null) {
                currentInstagramReelSignature = newSig
                visitedInstagramReels.add(newSig)
                Log.i(TAG, "Instagram Reels: Initial Reel seeded without scroll penalty (sig=$newSig)")
            } else {
                currentInstagramReelSignature = newSig
                if (visitedInstagramReels.contains(newSig)) {
                    Log.i(TAG, "Instagram Reels: Reel already visited (no curtain drop) (sig=$newSig)")
                } else {
                    visitedInstagramReels.add(newSig)
                    triggerInstagramReelRefresh("New reel loaded at index 0 (sig=$newSig)")
                }
            }
        } finally {
            root.recycle()
        }
    }

    private fun triggerInstagramReelRefresh(reason: String) {

        val now = System.currentTimeMillis()

        if (now - lastInstagramReelRefreshTs < REEL_REFRESH_DEBOUNCE_MS) return

        lastInstagramReelRefreshTs = now

        lastInstagramIndex = 0
        maxInstagramIndex = 0

        Log.i(TAG, "Instagram Reel refresh ($reason) -> +1 Reel")

        val screenHeight = resources.displayMetrics.heightPixels

        val newDropPercentage = dataManager.addSingleScrollReel(screenHeight, ScrollDataManager.PKG_INSTAGRAM)

        scheduleOverlayUpdate(newDropPercentage)

    }



    private fun dismissAllOverlays() {
        overlayManager.hideOverlay()
        overlayManager.hideReelsMask()
    }

    /** Live check: is [pkg] showing the screen the curtain belongs on? (Walks the tree; not for per-second use.) */
    private fun isShortFormSurfaceActive(pkg: String): Boolean = when (ScrollDataManager.canonicalPackage(pkg)) {
        ScrollDataManager.PKG_INSTAGRAM -> {
            val root = try { getAppRoot(ScrollDataManager.PKG_INSTAGRAM) } catch (_: Exception) { null }
            val dmOpen = if (root != null) {
                try {
                    isInstagramDmOpen(root)
                } finally {
                    root.recycle()
                }
            } else {
                isInstagramDmCurrentlyActive
            }
            isInstagramDmCurrentlyActive = dmOpen
            !dmOpen
        }
        ScrollDataManager.PKG_SNAPCHAT -> isSnapchatSpotlightActive()
        ScrollDataManager.PKG_YOUTUBE -> dataManager.isYouTubeAllVideosEnabled || isYouTubeShortsActive()
        ScrollDataManager.PKG_REDDIT, ScrollDataManager.PKG_X ->
            dataManager.isWholeFeedEnabled(pkg) || isVideoPagerOnScreen(pkg).also { isVideoPagerActive = it }
        ScrollDataManager.PKG_BROWSERS -> readBrowserUrl(pkg)?.let { url ->
            ShortForm.shortFormKey(url) != null || ShortForm.feedSite(url)?.let { dataManager.isWholeFeedEnabled(it) } == true
        } ?: (browserShortKey != null || browserFeedPkg != null)
        else -> true
    }

    /** Cheap check from the last known state, for the once-a-second usage timer. */
    private fun isShortFormSurfaceCached(pkg: String): Boolean = when (ScrollDataManager.canonicalPackage(pkg)) {
        ScrollDataManager.PKG_INSTAGRAM -> !isInstagramDmCurrentlyActive
        ScrollDataManager.PKG_SNAPCHAT -> isSnapchatSpotlightCurrentlyActive
        ScrollDataManager.PKG_YOUTUBE -> dataManager.isYouTubeAllVideosEnabled || isYouTubeShortsCurrentlyActive
        ScrollDataManager.PKG_REDDIT, ScrollDataManager.PKG_X -> dataManager.isWholeFeedEnabled(pkg) || isVideoPagerActive
        ScrollDataManager.PKG_BROWSERS -> browserShortKey != null || browserFeedPkg != null
        else -> true
    }

    /**
     * Browsers: counts each new short-form video URL as one reel (the first one per browser visit is
     * free, like the first Short in the YouTube app). Reddit / X: shows the curtain only while their
     * full-screen video pager is up. Both hide the curtain everywhere else in the app.
     */
    private fun refreshShortFormSurface(pkg: String) {
        val screenHeight = resources.displayMetrics.heightPixels
        if (ScrollDataManager.canonicalPackage(pkg) == ScrollDataManager.PKG_BROWSERS) {
            val url = readBrowserUrl(pkg) ?: return // toolbar hidden mid-scroll: keep the last state
            browserFeedPkg = ShortForm.feedSite(url)?.takeIf { dataManager.isWholeFeedEnabled(it) }
            val key = ShortForm.shortFormKey(url)
            if (key == null) {
                browserShortKey = null
                if (browserFeedPkg == null) {
                    if (overlayManager.isAttached()) overlayManager.hideOverlay()
                    return
                }
            } else if (key != browserShortKey) {
                browserShortKey = key
                val isFirst = visitedBrowserShorts.isEmpty()
                if (ShortForm.isVideoKey(key) && visitedBrowserShorts.add(key) && !isFirst) {
                    Log.i(TAG, "Browser short-form: new video ($key, visited=${visitedBrowserShorts.size})")
                    scheduleOverlayUpdate(dataManager.addSingleScrollReel(screenHeight, pkg))
                    return
                }
            }
        } else if (!dataManager.isWholeFeedEnabled(pkg)) {
            if (isVideoPagerOnScreen(pkg)) {
                videoPagerMisses = 0
                if (!isVideoPagerActive) {
                    Log.i(TAG, "Video pager on screen in $pkg")
                    // The video the user tapped into is free; swipes from it are counted.
                    if (currentPagerSignature == null) currentPagerSignature = readPagerSignature(pkg)?.also { visitedPagerPages += it }
                }
                isVideoPagerActive = true
            } else {
                // Two misses in a row, so one mid-swipe frame (two half pages) never flickers the curtain off.
                if (++videoPagerMisses >= 2) {
                    if (isVideoPagerActive) Log.i(TAG, "Video pager left in $pkg")
                    isVideoPagerActive = false
                    if (overlayManager.isAttached()) overlayManager.hideOverlay()
                }
                return
            }
        }
        val drop = dataManager.getDropPercentage(screenHeight, pkg)
        if (drop > 0.0001f && !overlayManager.isAttached()) overlayManager.showOrUpdateOverlay(drop)
    }

    private fun readBrowserUrl(pkg: String): String? {
        val barId = ShortForm.BROWSER_URL_BARS[pkg] ?: return null
        val root = try { getAppRoot(pkg) } catch (_: Exception) { null } ?: return null
        return try {
            val nodes = root.findAccessibilityNodeInfosByViewId("$pkg:id/$barId")
            val text = nodes?.firstOrNull()?.text?.toString()
            nodes?.forEach { it.recycle() }
            text
        } catch (_: Exception) {
            null
        } finally {
            root.recycle()
        }
    }

    private fun isTallScroller(node: AccessibilityNodeInfo): Boolean {
        val r = Rect()
        node.getBoundsInScreen(r)
        return r.height() >= resources.displayMetrics.heightPixels * 0.6f
    }

    /** Tab pagers (X's For you / Following) have full-size pages too, but swipe sideways. */
    private fun isHorizontalScroller(node: AccessibilityNodeInfo): Boolean {
        val ci = node.collectionInfo
        if (ci != null && ci.rowCount == 1 && ci.columnCount > 1) return true
        val ids = node.actionList.map { it.id }
        val sideways = mutableListOf(
            AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_LEFT.id,
            AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_RIGHT.id
        )
        val vertical = mutableListOf(
            AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_UP.id,
            AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_DOWN.id
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            sideways += AccessibilityNodeInfo.AccessibilityAction.ACTION_PAGE_LEFT.id
            sideways += AccessibilityNodeInfo.AccessibilityAction.ACTION_PAGE_RIGHT.id
            vertical += AccessibilityNodeInfo.AccessibilityAction.ACTION_PAGE_UP.id
            vertical += AccessibilityNodeInfo.AccessibilityAction.ACTION_PAGE_DOWN.id
        }
        return ids.any { it in sideways } && ids.none { it in vertical }
    }

    private fun isVideoPagerNode(node: AccessibilityNodeInfo): Boolean {
        if (isHorizontalScroller(node)) return false
        val r = Rect()
        node.getBoundsInScreen(r)
        val childHeights = (0 until minOf(node.childCount, 4)).mapNotNull { i ->
            node.getChild(i)?.let { c ->
                val cr = Rect()
                c.getBoundsInScreen(cr)
                c.recycle()
                cr.height()
            }
        }.filter { it > 0 }
        return ShortForm.isVideoPager(r.height(), resources.displayMetrics.heightPixels, childHeights)
    }

    private fun isVideoPagerOnScreen(pkg: String): Boolean {
        val root = try { getAppRoot(pkg) } catch (_: Exception) { null } ?: return isVideoPagerActive
        return try {
            findVideoPager(root, 0)?.also { it.recycle() } != null
        } catch (_: Exception) {
            isVideoPagerActive
        } finally {
            root.recycle()
        }
    }

    /** Returns the full-screen vertical video pager under [node] (caller recycles it), or null. */
    private fun findVideoPager(node: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
        if (node.isScrollable && isVideoPagerNode(node)) return AccessibilityNodeInfo.obtain(node)
        if (depth >= 14) return null
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            try {
                findVideoPager(child, depth + 1)?.let { return it }
            } finally {
                child.recycle()
            }
        }
        return null
    }

    private fun schedulePagerSettle(pkg: String) {
        pagerSettleRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            val sig = readPagerSignature(pkg) ?: return@Runnable
            if (sig == currentPagerSignature) return@Runnable
            val isFirst = currentPagerSignature == null
            currentPagerSignature = sig
            if (visitedPagerPages.add(sig) && !isFirst) {
                Log.i(TAG, "Video pager: new page in $pkg (visited=${visitedPagerPages.size})")
                scheduleOverlayUpdate(dataManager.addSingleScrollReel(resources.displayMetrics.heightPixels, pkg))
            }
        }
        pagerSettleRunnable = runnable
        mainHandler.postDelayed(runnable, PAGER_SETTLE_MS)
    }

    /** Text identity of the page filling the video pager now, or null while mid-swipe / not on a pager. */
    private fun readPagerSignature(pkg: String): String? {
        val root = try { getAppRoot(pkg) } catch (_: Exception) { null } ?: return null
        val pager = try { findVideoPager(root, 0) } finally { root.recycle() } ?: return null
        try {
            val pr = Rect()
            pager.getBoundsInScreen(pr)
            for (i in 0 until pager.childCount) {
                val page = pager.getChild(i) ?: continue
                try {
                    val r = Rect()
                    page.getBoundsInScreen(r)
                    if (r.height() < pr.height() * 0.95f) continue
                    val texts = mutableListOf<String>()
                    collectStableTexts(page, texts, 0)
                    return texts.joinToString("|").ifEmpty { null }
                } finally {
                    page.recycle()
                }
            }
            return null
        } finally {
            pager.recycle()
        }
    }

    /** Collects a page's text and descriptions, skipping counters and timers that change while it plays. */
    private fun collectStableTexts(node: AccessibilityNodeInfo, out: MutableList<String>, depth: Int) {
        if (out.size >= 12 || depth > 10) return
        for (raw in listOf(node.text, node.contentDescription)) {
            val t = raw?.toString()?.trim().orEmpty()
            if (t.isNotEmpty() && !VOLATILE_TEXT.matches(t)) out += t
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectStableTexts(child, out, depth + 1)
            child.recycle()
        }
    }

    private fun handleWindowStateChanged(packageName: String, event: AccessibilityEvent) {
        // 1. If explicitly a launcher or unmonitored app, immediately dismiss overlay
        if (isLauncherPackage(packageName) || (!isIgnoredPackage(packageName) && !dataManager.isPackageMonitored(packageName))) {
            currentForegroundPackage = packageName
            if (isUsageTimerRunning) {
                isUsageTimerRunning = false
                usageTimerHandler.removeCallbacks(usageTimerRunnable)
            }
            dismissAllOverlays()
            return
        }

        // 2. Determine actual foreground non-PiP application window
        val activePkg = getActiveForegroundPackage()
        if (activePkg != null && !isIgnoredPackage(activePkg) && (isLauncherPackage(activePkg) || !dataManager.isPackageMonitored(activePkg))) {
            currentForegroundPackage = activePkg
            if (isUsageTimerRunning) {
                isUsageTimerRunning = false
                usageTimerHandler.removeCallbacks(usageTimerRunnable)
            }
            dismissAllOverlays()
            return
        }

        // 3. If monitored app is in PiP while outside, dismiss overlay
        if (isAppInPictureInPicture(packageName) && (activePkg == null || (!isIgnoredPackage(activePkg) && !dataManager.isPackageMonitored(activePkg)))) {
            dismissAllOverlays()
            return
        }

        val targetPackage = if (activePkg != null && dataManager.isPackageMonitored(activePkg)) activePkg else packageName
        if (!isIgnoredPackage(targetPackage) && !dataManager.isPackageMonitored(targetPackage)) {
            currentForegroundPackage = targetPackage
            if (isUsageTimerRunning) {
                isUsageTimerRunning = false
                usageTimerHandler.removeCallbacks(usageTimerRunnable)
            }
            overlayManager.hideOverlay()
            overlayManager.hideReelsMask()
            return
        }

        if (targetPackage != null && dataManager.isHideShortFormButtonEnabled(targetPackage)) {
            scheduleShortFormButtonCheck()
        } else {
            overlayManager.hideReelsMask()
        }

        if (targetPackage != currentForegroundPackage) {
            currentForegroundPackage = targetPackage
            lastInstagramIndex = -1
            maxInstagramIndex = -1
            lastYouTubeIndex = -1
            lastSnapchatIndex = -1
            lastFacebookIndex = -1
            lastGenericIndex = -1
            isVideoPagerActive = false
            videoPagerMisses = 0
            browserShortKey = null
            browserFeedPkg = null
            lastFeedScrollKey = null
            visitedBrowserShorts.clear()
            pagerSettleRunnable?.let { mainHandler.removeCallbacks(it) }
            pagerSettleRunnable = null
            currentPagerSignature = null
            visitedPagerPages.clear()
            lastDiscreteSwipeTs = 0L
            if (targetPackage != ScrollDataManager.PKG_INSTAGRAM) {
                isInstagramReelsCurrentlyActive = false
                isInstagramDmCurrentlyActive = false
                currentInstagramReelSignature = null
                visitedInstagramReels.clear()
            }
            if (targetPackage != ScrollDataManager.PKG_SNAPCHAT) {
                isSnapchatSpotlightCurrentlyActive = false
            }
            if (targetPackage != ScrollDataManager.PKG_YOUTUBE) {
                isYouTubeShortsCurrentlyActive = false
                currentYouTubeShortSignature = null
                visitedYouTubeShorts.clear()
                ytShortsSettleRunnable?.let { mainHandler.removeCallbacks(it) }
                ytShortsSettleRunnable = null
            }
            lastWindowSwitchTs = System.currentTimeMillis()
        }

        // Monitored packages: Instagram, YouTube, Snapchat, Facebook
        if (dataManager.isPackageMonitored(targetPackage)) {
            dataManager.checkAndPerformMidnightReset()

            if (!isUsageTimerRunning) {
                isUsageTimerRunning = true
                usageTimerHandler.postDelayed(usageTimerRunnable, 1000)
            }

            val screenHeight = resources.displayMetrics.heightPixels
            val dropPercentage = dataManager.getDropPercentage(screenHeight, targetPackage)
            if (dropPercentage <= 0.0001f) {
                overlayManager.hideOverlay()
            } else {
                // Position statically on resume/window switch; never animate down from 0.
                // Apps with non-video screens only get the curtain on their short-form surface.
                if (isShortFormSurfaceActive(targetPackage)) {
                    overlayManager.showOrUpdateOverlay(dropPercentage)
                } else {
                    overlayManager.hideOverlay()
                }
            }
            return
        } else {
            if (isUsageTimerRunning) {
                isUsageTimerRunning = false
                usageTimerHandler.removeCallbacks(usageTimerRunnable)
            }
        }

        // Check for clone / dual-space profile tampering
        if (isCloneOrMultiUserApp(targetPackage)) {
            if (!dataManager.isMaintenanceModeActive() &&
                (dataManager.isChildModeEnabled || dataManager.isGuardianLockEnabled)
            ) {
                val now = System.currentTimeMillis()
                if (now - lastProtectionTriggerTs >= 800L) {
                    lastProtectionTriggerTs = now
                    GuardianAlertManager.sendAlert(applicationContext, GuardianAlertManager.EVENT_PROFILE_TAMPER, targetPackage)
                    val intent = if (dataManager.isGuardianLockEnabled) {
                        Intent(this, GuardianUnlockActivity::class.java)
                    } else {
                        Intent(this, BreathingFrictionActivity::class.java)
                    }.apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    }
                    startActivity(intent)
                }
            }
            overlayManager.hideOverlay()
            return
        }

        // Check for Settings uninstall/force-stop protection
        if (isSettingsOrInstaller(targetPackage)) {
            checkAndApplyUninstallProtection(targetPackage)
            overlayManager.hideOverlay()
            return
        }

        // Outside monitored apps: hide overlay
        overlayManager.hideOverlay()
    }



    private fun handleViewScrolled(packageName: String, event: AccessibilityEvent) {

        if (!dataManager.isPackageMonitored(packageName)) return
        // Browsers count new video URLs (refreshShortFormSurface); page scrolls count only on a whole-feed site.
        if (ScrollDataManager.canonicalPackage(packageName) == ScrollDataManager.PKG_BROWSERS && browserFeedPkg == null) return



        // Ignore spurious layout restoration or transition scroll events immediately after resuming app

        if (System.currentTimeMillis() - lastWindowSwitchTs < RESUME_SCROLL_GRACE_PERIOD_MS) {

            Log.i(TAG, "Scroll ignored: Inside resume grace period ($packageName)")

            return

        }



        val source = event.source



        try {

            // STRICT TARGET FILTERING:

            // Only 3 places pull the curtain down:

            // 1. Instagram Home Feed (downward scroll)

            // 2. Instagram Reels (swiping reels)

            // 3. YouTube Shorts (swiping shorts)

            // Everything else (comments, DMs, story creation/gallery, explore, profile, YouTube homepage) is ignored!

            val isAllowed = when (ScrollDataManager.canonicalPackage(packageName)) {

                ScrollDataManager.PKG_INSTAGRAM -> isInstagramTargetScroll(source)

                ScrollDataManager.PKG_YOUTUBE -> isYouTubeShortsScroll(source)

                ScrollDataManager.PKG_SNAPCHAT -> isSnapchatSpotlightScroll(source)

                ScrollDataManager.PKG_FACEBOOK -> isFacebookReelsScroll(source)

                // TikTok is all short video: any tall vertical scroller that isn't the comments sheet.
                ScrollDataManager.PKG_TIKTOK -> source != null && !isCommentScroll(source) && isTallScroller(source)

                ScrollDataManager.PKG_REDDIT, ScrollDataManager.PKG_X -> {
                    val isFeedScroller = source != null && !isCommentScroll(source) && !isHorizontalScroller(source) && isTallScroller(source)
                    // Whole feed on: every vertical scroll counts below like Instagram's home feed.
                    if (isFeedScroller && dataManager.isWholeFeedEnabled(packageName)) true
                    else {
                        if (isFeedScroller && (isVideoPagerActive || isVideoPagerOnScreen(packageName))) {
                            schedulePagerSettle(packageName)
                        }
                        return
                    }
                }

                // Browsers count new video URLs (refreshShortFormSurface); page scrolls count only on a
                // reddit.com / x.com page whose whole-feed rule is on.
                ScrollDataManager.PKG_BROWSERS -> browserFeedPkg != null && source != null &&
                    !isHorizontalScroller(source) && isTallScroller(source)

                else -> false

            }



            if (!isAllowed) {
                if (packageName == ScrollDataManager.PKG_YOUTUBE && !dataManager.isYouTubeAllVideosEnabled) {
                    if (overlayManager.isAttached() && !isYouTubeShortsActive()) {
                        overlayManager.hideOverlay()
                    }
                }
                Log.i(TAG, "Scroll ignored: Not on allowed target screen (pkg=$packageName)")
                return
            }



            // Scroll deltas are API 28+; on Android 8 they would throw NoSuchMethodError and kill the service.
            // Pagers still advance via fromIndex there.
            val hasDeltas = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

            val deltaX = if (hasDeltas) event.scrollDeltaX else 0

            val deltaY = if (hasDeltas) event.scrollDeltaY else 0



            // Filter out horizontal swipes (e.g. story carousels, tab swiping)

            if (Math.abs(deltaX) > Math.abs(deltaY) && Math.abs(deltaX) > 20) {

                if (packageName == ScrollDataManager.PKG_SNAPCHAT) {

                    // For Snapchat: horizontal swipe between tabs (Camera <-> Chat <-> Stories <-> Spotlight)

                    mainHandler.postDelayed({

                        val isSpotlight = isSnapchatSpotlightActive()

                        val screenHeight = resources.displayMetrics.heightPixels

                        val drop = dataManager.getDropPercentage(screenHeight, ScrollDataManager.PKG_SNAPCHAT)

                        if (isSpotlight && drop > 0.0001f) {

                            overlayManager.showOrUpdateOverlay(drop)

                        } else {

                            overlayManager.hideOverlay()

                        }

                    }, 150L)

                }

                return

            }



            fun updatePkgIndex(idx: Int) {

                when (packageName) {

                    ScrollDataManager.PKG_INSTAGRAM -> lastInstagramIndex = idx

                    ScrollDataManager.PKG_YOUTUBE -> lastYouTubeIndex = idx

                    ScrollDataManager.PKG_SNAPCHAT -> lastSnapchatIndex = idx

                    ScrollDataManager.PKG_FACEBOOK, ScrollDataManager.PKG_FACEBOOK_LITE -> lastFacebookIndex = idx

                    else -> lastGenericIndex = idx

                }

            }



            fun getPkgIndex(): Int {

                return when (packageName) {

                    ScrollDataManager.PKG_INSTAGRAM -> lastInstagramIndex

                    ScrollDataManager.PKG_YOUTUBE -> lastYouTubeIndex

                    ScrollDataManager.PKG_SNAPCHAT -> lastSnapchatIndex

                    ScrollDataManager.PKG_FACEBOOK, ScrollDataManager.PKG_FACEBOOK_LITE -> lastFacebookIndex

                    else -> lastGenericIndex

                }

            }



            val screenHeight = resources.displayMetrics.heightPixels

            val fromIndex = event.fromIndex



            val lastIndex = getPkgIndex()

            val isInstagramHomeFeed = packageName == ScrollDataManager.PKG_INSTAGRAM && !isInstagramReels(source)
            if (packageName == ScrollDataManager.PKG_INSTAGRAM) {
                if (isInstagramDmScroll(source)) {
                    isInstagramDmCurrentlyActive = true
                    isInstagramReelsCurrentlyActive = false
                    overlayManager.hideOverlay()
                    return
                }
                isInstagramDmCurrentlyActive = false
                if (isInstagramHomeFeed) {
                    isInstagramReelsCurrentlyActive = false
                    currentInstagramReelSignature = null
                } else {
                    isInstagramReelsCurrentlyActive = true
                }
            }
            val isYouTubeShorts = packageName == ScrollDataManager.PKG_YOUTUBE && isYouTubeShortsScroll(source)
            val isContinuousFeed = isInstagramHomeFeed ||
                ScrollDataManager.canonicalPackage(packageName) in SURFACE_CHECKED_APPS // whole-feed Reddit / X / sites

            // Standard scroll semantics: forward swipe up is positive deltaY, backward swipe down is negative deltaY
            var effectiveDeltaY = deltaY
            // Reddit's and X's Compose feeds report no delta (-1), only a scroll position. That position is an
            // estimate that re-bases by 1000-2400px either way while items load (seen on device), so a step counts
            // only if it is frame-sized and continues a forward run; scrolling up never counts.
            val canonicalPkg = ScrollDataManager.canonicalPackage(packageName)
            if ((canonicalPkg == ScrollDataManager.PKG_REDDIT || canonicalPkg == ScrollDataManager.PKG_X) && deltaY == -1) {
                val feedKey = "$packageName|${source?.viewIdResourceName}"
                val previous = if (feedKey == lastFeedScrollKey) lastFeedScrollY else -1
                if (feedKey != lastFeedScrollKey) lastFeedDirection = 0
                lastFeedScrollKey = feedKey
                lastFeedScrollY = event.scrollY
                val step = event.scrollY - previous
                if (previous < 0 || step == 0 || Math.abs(step) > resources.displayMetrics.heightPixels * 0.4f) return
                val wasForward = lastFeedDirection >= 0
                lastFeedDirection = if (step > 0) 1 else -1
                if (step < 0 || !wasForward) return
                effectiveDeltaY = step
            }

            val now = System.currentTimeMillis()

            if (packageName == ScrollDataManager.PKG_YOUTUBE) {
                Log.w(TAG, "YT_SCROLL: dy=$deltaY, dx=$deltaX, from=$fromIndex, to=${event.toIndex}, isShorts=$isYouTubeShorts, lastIndex=$lastIndex, srcId=${source?.viewIdResourceName}")
            }

            // YOUTUBE SHORTS: deltaY is unusable here. Logcat on-device proved the net deltaY across a
            // full swipe-settle sequence always sums to exactly 0, whether or not the page actually
            // changed, because the RecyclerView's own scroll offset returns to its snapped baseline either
            // way. Instead, once the fling settles, read the active Short's content-description signature
            // (channel handle + title) and compare it against what we've already seen this session.
            if (isYouTubeShorts) {
                ytShortsSettleRunnable?.let { mainHandler.removeCallbacks(it) }
                val runnable = Runnable {
                    val root = try { getAppRoot(ScrollDataManager.PKG_YOUTUBE) } catch (_: Exception) { null }
                    val newSig = try { getYouTubeShortSignature(root) } finally { root?.recycle() }
                    if (newSig == null || newSig == currentYouTubeShortSignature) {
                        Log.d(TAG, "YouTube Shorts: same short or signature unavailable, no-op (sig=$newSig)")
                    } else if (currentYouTubeShortSignature == null) {
                        // First Short seen in this Shorts session: seed without penalizing or dropping curtain
                        currentYouTubeShortSignature = newSig
                        visitedYouTubeShorts.add(newSig)
                        Log.i(TAG, "YouTube Shorts: Initial Short seeded without scroll penalty (sig=$newSig)")
                    } else {
                        currentYouTubeShortSignature = newSig
                        if (visitedYouTubeShorts.contains(newSig)) {
                            Log.i(TAG, "YouTube Shorts: Short already visited (no curtain drop) (sig=$newSig)")
                        } else {
                            visitedYouTubeShorts.add(newSig)
                            val height = resources.displayMetrics.heightPixels
                            val pixelsToAdd = height * 0.85f
                            Log.i(TAG, "YouTube Shorts: NEW short reached! (+$pixelsToAdd px, visited=${visitedYouTubeShorts.size}, sig=$newSig)")
                            val newDropPercentage = dataManager.addScrollPixels(pixelsToAdd, height, packageName)
                            scheduleOverlayUpdate(newDropPercentage)
                        }
                    }
                }
                ytShortsSettleRunnable = runnable
                mainHandler.postDelayed(runnable, YT_SHORTS_SETTLE_WINDOW_MS)
                return
            }

            // 1. PULL-TO-REFRESH ON INSTAGRAM REELS:
            // When user pulls down at the top reel (lastInstagramIndex <= 0 && fromIndex <= 0),
            // effectiveDeltaY is negative (< -5).
            // Backward navigation from reel 2 -> 1 (where lastInstagramIndex > 0) is NEVER a refresh!
            if (packageName == ScrollDataManager.PKG_INSTAGRAM && effectiveDeltaY < -5 &&
                now - lastDiscreteSwipeTs >= DISCRETE_SWIPE_DEBOUNCE_MS &&
                now - lastUpwardScrollTs >= UPWARD_SCROLL_COOLDOWN_MS) {
                val entryId = getEntryName(source)
                val cls = source?.className?.toString()?.lowercase() ?: ""
                val isExplicitRefresh = entryId.contains("refresh") || entryId.contains("swipe") ||
                                        cls.contains("refresh") || cls.contains("swipe")
                val isReels = isInstagramReels(source)
                val isAtTopReel = lastInstagramIndex <= 0 && (fromIndex == 0 || fromIndex == -1) && isReels

                if (isReels && (isExplicitRefresh || isAtTopReel)) {
                    Log.i(TAG, "Pull-to-refresh on Instagram Reels (dy=$deltaY, eff=$effectiveDeltaY, idx=$fromIndex)")
                    triggerInstagramReelRefresh("Pull-to-refresh on Reels (dy=$deltaY)")
                    return
                }
            }

            // 2. DISCRETE REEL DEBOUNCE & SETTLE REBOUND PROTECTION:
            // For discrete pagers (YouTube Shorts, Instagram Reels, Snapchat Spotlight), once a forward swipe
            // triggers a reel advance, snap-settle fling animations emit intra-swipe slices and rebound deltas
            // within DISCRETE_SWIPE_DEBOUNCE_MS (350ms). Ignore them so they don't count extra reels or trigger upward cooldown.
            if (!isContinuousFeed && now - lastDiscreteSwipeTs < DISCRETE_SWIPE_DEBOUNCE_MS) {
                Log.d(TAG, "Scroll ignored: Intra-swipe or settle rebound from recent forward swipe (dy=$deltaY, eff=$effectiveDeltaY)")
                return
            }

            // 3. CRITICAL: SCROLLING UP (backwards/swipe to previous watched content) MUST NEVER PULL CURTAIN DOWN!
            if (effectiveDeltaY < -40) {
                lastUpwardScrollTs = now
                Log.i(TAG, "Scroll ignored: User scrolled UP / backward (dy=$deltaY, eff=$effectiveDeltaY)")
                if (fromIndex >= 0) {
                    updatePkgIndex(fromIndex)
                }
                return
            }

            // 4. CRITICAL: SETTLE / REBOUND ANIMATION PROTECTION AFTER BACKWARD SWIPE
            // When user scrolls backward, settle animations emit opposite rebound deltas 100-300ms later.
            // This must NEVER be treated as a forward scroll!
            if (now - lastUpwardScrollTs < UPWARD_SCROLL_COOLDOWN_MS) {
                Log.i(TAG, "Scroll ignored: Rebound/settle from recent upward swipe (dy=$deltaY, eff=$effectiveDeltaY, dt=${now - lastUpwardScrollTs}ms)")
                return
            }

            val pixelsToAdd: Float
            if (isContinuousFeed) {
                // Continuous scrolling on Feed: add actual finger scroll distance
                if (effectiveDeltaY > 15) {
                    pixelsToAdd = effectiveDeltaY.toFloat()
                    if (fromIndex >= 0) {
                        updatePkgIndex(fromIndex)
                    }
                } else {
                    return
                }
            } else {
                // Discrete pagers with adapter index (Instagram Reels, Facebook Reels)
                if (fromIndex >= 0) {
                    if (lastIndex < 0) {
                        updatePkgIndex(fromIndex)
                        if (packageName == ScrollDataManager.PKG_INSTAGRAM && maxInstagramIndex < fromIndex) {
                            maxInstagramIndex = fromIndex
                        }
                        return
                    } else if (fromIndex > lastIndex) {
                        updatePkgIndex(fromIndex)
                        if (packageName == ScrollDataManager.PKG_INSTAGRAM) {
                            if (fromIndex > maxInstagramIndex) {
                                maxInstagramIndex = fromIndex
                                lastDiscreteSwipeTs = now
                                pixelsToAdd = screenHeight * 0.85f
                                Log.i(TAG, "New reel reached on $packageName ($lastIndex -> $fromIndex, max=$maxInstagramIndex, +$pixelsToAdd px)")
                            } else {
                                Log.i(TAG, "Reel already visited on $packageName ($fromIndex <= max $maxInstagramIndex, no curtain drop)")
                                return
                            }
                        } else {
                            lastDiscreteSwipeTs = now
                            pixelsToAdd = screenHeight * 0.85f
                            Log.i(TAG, "Reel page advanced on $packageName ($lastIndex -> $fromIndex, +$pixelsToAdd px)")
                        }
                    } else if (fromIndex < lastIndex) {
                        updatePkgIndex(fromIndex)
                        Log.i(TAG, "Scroll ignored: Backward page navigation on $packageName ($lastIndex -> $fromIndex)")
                        return
                    } else {
                        return
                    }
                } else {
                    // Pager without adapter index (Snapchat Spotlight)
                    if (effectiveDeltaY > 30) {
                        if (now - lastDiscreteSwipeTs > DISCRETE_SWIPE_DEBOUNCE_MS) {
                            lastDiscreteSwipeTs = now
                            pixelsToAdd = screenHeight * 0.85f
                            Log.i(TAG, "Discrete swipe gesture on $packageName (+$pixelsToAdd px, dy=$deltaY)")
                        } else {
                            return
                        }
                    } else {
                        return
                    }
                }
            }

            Log.i(TAG, "Forward scroll applied on $packageName: +$pixelsToAdd px (dy=$deltaY, eff=$effectiveDeltaY, dx=$deltaX)")

            val newDropPercentage = dataManager.addScrollPixels(pixelsToAdd, screenHeight, packageName)

            scheduleOverlayUpdate(newDropPercentage)

        } finally {

            source?.recycle()

        }

    }



    private fun handleViewClicked(packageName: String, event: AccessibilityEvent) {

        if (!dataManager.isPackageMonitored(packageName)) return

        if (dataManager.isHideShortFormButtonEnabled(packageName)) {
            scheduleShortFormButtonCheck()
        }

        val source = event.source ?: return

        val viewId = source.viewIdResourceName?.lowercase() ?: ""

        val contentDesc = event.contentDescription?.toString()?.lowercase() ?: ""

        val text = source.text?.toString()?.lowercase() ?: ""



        // 1. Instagram Reels tab navigation:
        // Entering Reels from another tab sets index to 0 with no curtain drop.
        // Re-clicking Reels tab while already in Reels refreshes the feed (+1 Reel).
        if (packageName == ScrollDataManager.PKG_INSTAGRAM) {
            val entryId = getEntryName(source)
            if (entryId.contains("clips_tab") || viewId.contains("clips_tab") || contentDesc == "reels") {
                val parent = try { source.parent } catch (_: Exception) { null }
                val isTabSelected = try {
                    source.isSelected || (parent?.isSelected == true)
                } finally {
                    parent?.recycle()
                }
                val root = try { getAppRoot(ScrollDataManager.PKG_INSTAGRAM) } catch (_: Exception) { null }
                val wasAlreadyInReels = try {
                    if (root != null) {
                        isTabSelected || isInstagramReelsActiveInWindow(root)
                    } else {
                        isTabSelected || isInstagramReelsCurrentlyActive
                    }
                } finally {
                    root?.recycle()
                }
                if (wasAlreadyInReels) {
                    Log.i(TAG, "Reels tab re-clicked while already in Reels -> +1 Reel")
                    triggerInstagramReelRefresh("Reels tab re-clicked")
                } else {
                    isInstagramReelsCurrentlyActive = true
                    lastInstagramIndex = 0
                    maxInstagramIndex = 0
                    currentInstagramReelSignature = null
                    Log.i(TAG, "Navigated to Reels tab (index set to 0, no curtain drop)")
                }
            } else if (entryId.contains("direct") || contentDesc.contains("message")) {
                isInstagramDmCurrentlyActive = true
                isInstagramReelsCurrentlyActive = false
                overlayManager.hideOverlay()
            } else if (entryId.contains("feed_tab") || entryId.contains("search_tab") ||
                       entryId.contains("profile_tab") || entryId.contains("creation_tab") ||
                       entryId.contains("news_tab")) {
                isInstagramDmCurrentlyActive = false
                isInstagramReelsCurrentlyActive = false
                currentInstagramReelSignature = null
            }
            return
        }

        // 2. Snapchat tab navigation -> show curtain strictly on Spotlight (Reels), hide everywhere else

        if (packageName == ScrollDataManager.PKG_SNAPCHAT) {

            val entryId = getEntryName(source)

            val desc = contentDesc.ifEmpty { source.contentDescription?.toString()?.lowercase() ?: "" }

            val isSpotlightTap = entryId.contains("spotlight") || desc.contains("spotlight") || desc.contains("reels")

            val isOtherSnapchatTab = entryId.contains("camera") || entryId.contains("chat") || entryId.contains("map") ||

                                     entryId.contains("stories") || entryId.contains("friend") ||

                                     desc.contains("camera") || desc.contains("chat") || desc.contains("map") || desc.contains("stories")



            if (isSpotlightTap) {
                isSnapchatSpotlightCurrentlyActive = true
                lastSnapchatIndex = 0
                val screenHeight = resources.displayMetrics.heightPixels
                val dropPercentage = dataManager.getDropPercentage(screenHeight, ScrollDataManager.PKG_SNAPCHAT)
                if (dropPercentage > 0.0001f) {
                    overlayManager.showOrUpdateOverlay(dropPercentage)
                }
            } else if (isOtherSnapchatTab) {
                isSnapchatSpotlightCurrentlyActive = false
                overlayManager.hideOverlay()
            }

            return

        }



        // 3. Facebook Reels tab tap -> seed index

        if (packageName == ScrollDataManager.PKG_FACEBOOK || packageName == ScrollDataManager.PKG_FACEBOOK_LITE) {

            if (viewId.contains("reels") || contentDesc.contains("reels")) {

                lastFacebookIndex = 0

            }

            return

        }



        if (packageName != ScrollDataManager.PKG_YOUTUBE) return

        val entryId = getEntryName(source)
        val desc = contentDesc.ifEmpty { source.contentDescription?.toString()?.lowercase() ?: "" }
        val txt = text.ifEmpty { source.text?.toString()?.lowercase() ?: "" }

        val isShortsTap = entryId.contains("shorts") || desc.contains("shorts") || txt.contains("shorts") || desc.contains("play short")
        val isOtherYouTubeTab = entryId.contains("home") || desc.contains("home") || txt == "home" ||
                                desc.contains("subscriptions") || txt == "subscriptions" ||
                                desc.contains("you") || txt == "you" || desc.contains("library") ||
                                desc.contains("create") || txt == "create"

        if (isShortsTap) {
            isYouTubeShortsCurrentlyActive = true
            lastYouTubeIndex = 0
            currentYouTubeShortSignature = null
            visitedYouTubeShorts.clear()
            val screenHeight = resources.displayMetrics.heightPixels
            val dropPercentage = dataManager.getDropPercentage(screenHeight, ScrollDataManager.PKG_YOUTUBE)
            if (dropPercentage > 0.0001f) {
                overlayManager.showOrUpdateOverlay(dropPercentage)
            }
            return
        } else if (isOtherYouTubeTab && !dataManager.isYouTubeAllVideosEnabled) {
            isYouTubeShortsCurrentlyActive = false
            overlayManager.hideOverlay()
            return
        }

        try {



            // Detect if clicked view is a "Next" / "Skip" button

            val isNextButton = viewId.contains("next") ||

                               contentDesc.contains("next") ||

                               text.contains("next") ||

                               viewId.contains("skip")



            if (!isNextButton) return



            val inShorts = isYouTubeShortsScroll(source)

            if (!inShorts) return



            // Verify if it is in the YouTube Shorts miniplayer or player container

            if (isMiniplayerOrShortsNext(source)) {

                Log.i(TAG, "YouTube Shorts / miniplayer Next button clicked -> +1 Reel")

                val screenHeight = resources.displayMetrics.heightPixels

                val newDropPercentage = dataManager.addSingleScrollReel(screenHeight, ScrollDataManager.PKG_YOUTUBE)



                overlayManager.showOrUpdateOverlay(newDropPercentage)

            }

        } catch (e: Exception) {

            Log.e(TAG, "Error handling view click: ${e.message}")

        } finally {

            source.recycle()

        }

    }



    private fun isMiniplayerOrShortsNext(sourceNode: AccessibilityNodeInfo): Boolean {

        var current: AccessibilityNodeInfo? = sourceNode

        var depth = 0

        var isMatch = false



        while (current != null && depth < 10) {

            val id = current.viewIdResourceName?.lowercase() ?: ""

            val cls = current.className?.toString()?.lowercase() ?: ""



            if (id.contains("miniplayer") ||

                id.contains("mini_player") ||

                id.contains("modern_miniplayer") ||

                id.contains("reel") ||

                id.contains("shorts") ||

                cls.contains("miniplayer") ||

                cls.contains("reel")) {

                isMatch = true

                if (current != sourceNode) current.recycle()

                break

            }



            val parent = current.parent

            if (current != sourceNode) current.recycle()

            current = parent

            depth++

        }



        if (isMatch) return true



        val root = rootInActiveWindow ?: return false

        try {

            val miniplayerNodes = root.findAccessibilityNodeInfosByViewId("com.google.android.youtube:id/miniplayer_container")

                .plus(root.findAccessibilityNodeInfosByViewId("com.google.android.youtube:id/modern_miniplayer"))

                .plus(root.findAccessibilityNodeInfosByViewId("com.google.android.youtube:id/mini_player"))

            if (miniplayerNodes.isNotEmpty()) {

                for (n in miniplayerNodes) n.recycle()

                return true

            }

        } catch (_: Exception) {}



        return false

    }



    private fun isYouTubeMiniplayerActive(rootNode: AccessibilityNodeInfo?): Boolean {

        if (rootNode == null) return false

        try {

            val miniplayers = rootNode.findAccessibilityNodeInfosByViewId("com.google.android.youtube:id/miniplayer_container")

                .plus(rootNode.findAccessibilityNodeInfosByViewId("com.google.android.youtube:id/modern_miniplayer"))

                .plus(rootNode.findAccessibilityNodeInfosByViewId("com.google.android.youtube:id/mini_player"))

            if (miniplayers.isNotEmpty()) {

                for (n in miniplayers) n.recycle()

                return true

            }

        } catch (_: Exception) {}

        return false

    }



    private fun isSettingsOrInstaller(pkg: String): Boolean {

        val lower = pkg.lowercase()

        return lower.contains("settings") ||

               lower.contains("packageinstaller") ||

               lower.contains("permissioncontroller") ||

               lower == PKG_VENDING ||

               lower == "android"

    }



    private var lastProtectionTriggerTs = 0L

    private var pendingProtectionPkg: String? = null

    private var isProtectionCheckScheduled = false

    private val protectionCheckRunnable = Runnable {
        isProtectionCheckScheduled = false
        pendingProtectionPkg?.let { checkAndApplyUninstallProtection(it) }
    }



    /**

     * Fast in-memory extraction of visible texts from an accessibility hierarchy.

     * Completes in < 1ms without multiple IPC round trips.

     */

    private fun extractVisibleTexts(node: AccessibilityNodeInfo?, outList: MutableList<String>, depth: Int) {
        if (node == null || depth > 15 || outList.size >= 100) return

        node.text?.toString()?.trim()?.let {
            if (it.isNotEmpty()) outList.add(it.lowercase())
        }
        node.contentDescription?.toString()?.trim()?.let {
            if (it.isNotEmpty()) outList.add(it.lowercase())
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            extractVisibleTexts(child, outList, depth + 1)
            child.recycle()
        }
    }

    internal fun isClawseSettingsTarget(
        rootNode: AccessibilityNodeInfo,
        screenTexts: List<String>,
        appLabel: String,
        myPkg: String
    ): Boolean {
        // 1. Device admin deactivation prompt: check if prompt specifically mentions Clawse
        val hasAdminDeactivate = screenTexts.any {
            it.contains("deactivate this device admin") ||
            it.contains("deactivate and uninstall") ||
            it.contains("administrador de dispositivos")
        }
        if (hasAdminDeactivate) {
            return screenTexts.any {
                it.contains("clawse") || it.contains("clawback") ||
                it.contains(myPkg) || (appLabel.isNotEmpty() && it.contains(appLabel))
            }
        }

        // 2. In App Info: check the primary entity header title
        val titleIds = listOf(
            "com.android.settings:id/entity_header_title",
            "com.android.settings:id/app_title",
            "android:id/title"
        )
        for (id in titleIds) {
            val titleNodes = rootNode.findAccessibilityNodeInfosByViewId(id)
            if (titleNodes.isNotEmpty()) {
                val titleText = titleNodes[0].text?.toString()?.trim()?.lowercase() ?: ""
                for (node in titleNodes) node.recycle()
                if (titleText.isNotEmpty()) {
                    val isClawseTitle = titleText.contains("clawse") ||
                                       titleText.contains("clawback") ||
                                       (appLabel.isNotEmpty() && titleText == appLabel)
                    return isClawseTitle
                }
            }
        }

        // 3. In Compose-based Settings (e.g. Nothing OS / Android 14 SpaActivity):
        // The first text above the action buttons (Uninstall, Force stop) is the app name.
        // If that app name is not Clawse (e.g. "Brave", "WhatsApp", etc.), reject immediately!
        val actionIdx = screenTexts.indexOfFirst {
            it == "uninstall" || it == "desinstalar" || it == "force stop" || it == "archive"
        }
        if (actionIdx > 0) {
            val candidateTitle = screenTexts[actionIdx - 1]
            val isClawseTitle = candidateTitle.contains("clawse") ||
                               candidateTitle.contains("clawback") ||
                               (appLabel.isNotEmpty() && candidateTitle == appLabel)
            if (isClawseTitle) return true
            // If candidate title is clearly another app (e.g. "brave", "youtube"):
            if (candidateTitle.isNotEmpty() && candidateTitle != "app info") {
                return false
            }
        }

        // 4. Explicit package name in version details at bottom of page
        val hasExplicitPkg = screenTexts.any { it.contains(myPkg) }
        val hasExplicitLabel = screenTexts.any {
            it == "clawse" || it == "clawback" || (appLabel.isNotEmpty() && it == appLabel)
        }
        return hasExplicitPkg || hasExplicitLabel
    }

    internal fun isTamperingUninstallTarget(
        screenTexts: List<String>,
        appLabel: String,
        myPkg: String,
        lastTargetedApp: String,
        lastTargetedTs: Long,
        now: Long
    ): Boolean {
        val hasUninstallPrompt = screenTexts.any { text ->
            UNINSTALL_PROMPTS.any { prompt -> text.contains(prompt) } ||
            text.contains("uninstall") || text.contains("desinstalar")
        }
        if (!hasUninstallPrompt) return false

        val hasExplicitClawse = screenTexts.any { text ->
            text.contains("clawse") || text.contains("clawback") ||
            text.contains(myPkg) || (appLabel.isNotEmpty() && text.contains(appLabel))
        }

        // Check if dialog explicitly names ANOTHER app (e.g. "Do you want to uninstall Brave?")
        val namesOtherApp = screenTexts.any { text ->
            (text.contains("uninstall ") || text.contains("desinstalar ")) &&
            !text.contains("clawse") && !text.contains("clawback") &&
            (appLabel.isEmpty() || !text.contains(appLabel)) &&
            !text.contains("this app") && !text.contains("esta app") &&
            !text.contains("app?")
        }
        if (namesOtherApp) return false

        val isLauncherTargeted = lastTargetedApp == "clawse" && (now - lastTargetedTs) < 15000L
        return hasExplicitClawse || isLauncherTargeted
    }



    /**

     * Checks if the screen represents a first-time setup / permission-granting flow

     * so that the user is not blocked while initially enabling Clawse in Settings.

     */

    private fun isSetupPermissionFlow(rootNode: AccessibilityNodeInfo): Boolean {

        try {

            val setupPhrases = listOf(
                "allow clawse", "use clawse", "activate this device admin app",
                "display over other apps", "appear on top", "allow display over other apps",
                "permit drawing over other apps", "all clawse notifications"
            )

            for (phrase in setupPhrases) {

                val nodes = rootNode.findAccessibilityNodeInfosByText(phrase)
                // Text search is a substring match: "Deactivate this device admin app" must not pass as setup.
                val isSetup = nodes.any {
                    val label = (it.text ?: it.contentDescription)?.toString() ?: return@any false
                    !label.contains("deactivate", ignoreCase = true)
                }
                for (n in nodes) n.recycle()
                if (isSetup) return true

            }

            return false

        } catch (_: Exception) {

            return false

        }

    }



    /**

     * Intercepts uninstallation, force-stop, data clearing, device admin deactivation,

     * and accessibility disabling across Android Settings, Package Installer, and Google Play Store.

     * 

     * Defense Rules:

     * 1. If maintenance mode is active (granted via PIN or 60s breathing timer), user has 5m unhindered access.

     * 2. If Guardian Lock is active, requires parent / accountability partner PIN via GuardianUnlockActivity.

     * 3. If Guardian Lock is not active, enforces a 60-second cooling-off period via BreathingFrictionActivity.

     */

    private fun checkAndApplyUninstallProtection(eventPkg: String) {
        val myPkg = applicationContext.packageName
        if (eventPkg == myPkg) return
        if (dataManager.isMaintenanceModeActive()) return
        if (!dataManager.isChildModeEnabled && !dataManager.isGuardianLockEnabled && !dataManager.isInitialSetupDone) return
        if (isStrictWithoutPin() && ScrollDataManager.isUninstallWindowOpen()) return

        val now = System.currentTimeMillis()
        if (now - lastProtectionTriggerTs < 800L) return

        val rootNode = rootInActiveWindow ?: return
        try {
            val lowerPkg = eventPkg.lowercase()
            val isPackageInstaller = lowerPkg.contains("packageinstaller") ||
                                    lowerPkg.contains("permissioncontroller")
            val isSettings = lowerPkg.contains("settings")
            val isPlayStore = lowerPkg == PKG_VENDING

            // Only inside Settings: ignore if this is initial accessibility/admin setup
            if (isSettings && isSetupPermissionFlow(rootNode)) {
                return
            }

            // Extract visible texts from the active window in a single fast traversal (< 1ms)
            val screenTexts = mutableListOf<String>()
            extractVisibleTexts(rootNode, screenTexts, 0)

            val appLabel = try {
                applicationInfo.loadLabel(packageManager).toString().lowercase()
            } catch (_: Exception) { "clawse" }

            var isTamperingTarget = false

            if (isPackageInstaller || lowerPkg == "android") {
                if (isTamperingUninstallTarget(
                        screenTexts = screenTexts,
                        appLabel = appLabel,
                        myPkg = myPkg,
                        lastTargetedApp = lastTargetedLauncherApp,
                        lastTargetedTs = lastTargetedLauncherAppTs,
                        now = now
                    )) {
                    isTamperingTarget = true
                }
            } else if (isSettings && isOwnActiveAdminPage(rootNode)) {
                isTamperingTarget = true
            } else if (isSettings) {
                // In Settings: detect if user opened App Info or Storage specifically for Clawse!
                val hasForceStopOrClear = screenTexts.any { text ->
                    text.contains("force stop") || text.contains("forzar detención") ||
                    text.contains("arrêt forcé") || text.contains("beenden erzwingen") ||
                    text.contains("clear storage") || text.contains("clear data") ||
                    text.contains("delete data") || text.contains("clear cache") ||
                    text.contains("borrar datos") || text.contains("effacer les données") ||
                    text.contains("speicherinhalt löschen")
                }

                val hasAppAction = screenTexts.any { text ->
                    text.contains("uninstall") || text.contains("desinstalar") ||
                    text.contains("disable") || text.contains("inhabilitar") ||
                    text.contains("storage & cache") || text.contains("almacenamiento")
                }

                val hasDestructivePrompt = screenTexts.any { text ->
                    UNINSTALL_PROMPTS.any { prompt -> text.contains(prompt) } ||
                    text.contains("misbehave") ||
                    text.contains("delete app data") ||
                    text.contains("permanently delete") ||
                    text.contains("deactivate this device admin") ||
                    text.contains("deactivate and uninstall") ||
                    text.contains("stop clawse") ||
                    text.contains("turn off clawse")
                }

                if (hasForceStopOrClear || hasAppAction || hasDestructivePrompt) {
                    if (isClawseSettingsTarget(rootNode, screenTexts, appLabel, myPkg)) {
                        isTamperingTarget = true
                    }
                }
            } else if (isPlayStore) {
                // In Google Play Store: do NOT intercept the store details page where [Open] and [Uninstall] are shown side-by-side.
                // Only intercept when the user actually taps [Uninstall] and Play Store shows the confirmation dialog.
                val hasUninstallConfirmation = screenTexts.any { text ->
                    UNINSTALL_PROMPTS.any { prompt -> text.contains(prompt) } ||
                    text.contains("uninstall this app") ||
                    text.contains("uninstall clawse") ||
                    text.contains("desinstalar esta app") ||
                    text.contains("desinstalar clawse")
                }
                val hasExplicitClawse = screenTexts.any { text ->
                    text.contains("clawse") || text.contains("clawback") ||
                    text.contains(myPkg) || (appLabel.isNotEmpty() && text.contains(appLabel))
                }
                val isLauncherTargeted = lastTargetedLauncherApp == "clawse" && (now - lastTargetedLauncherAppTs) < 15000L
                if (hasUninstallConfirmation && (hasExplicitClawse || isLauncherTargeted)) {
                    isTamperingTarget = true
                }
            }

            if (!isTamperingTarget) return
            lastProtectionTriggerTs = now

            val isForceStopOrClear = screenTexts.any { text ->
                text.contains("force stop") || text.contains("forzar detención") ||
                text.contains("arrêt forcé") || text.contains("beenden erzwingen") ||
                text.contains("clear storage") || text.contains("clear data") ||
                text.contains("delete data") || text.contains("clear cache") ||
                text.contains("misbehave")
            }

            val eventType = if (isForceStopOrClear) GuardianAlertManager.EVENT_FORCE_STOP_ATTEMPT else GuardianAlertManager.EVENT_UNINSTALL_ATTEMPT
            val eventDetails = if (isForceStopOrClear) "Force stop or data clear attempt intercepted in $eventPkg" else "Uninstall or tamper attempt intercepted in $eventPkg"

            GuardianAlertManager.sendAlert(
                applicationContext,
                eventType,
                eventDetails
            )

            // Immediately dismiss dialog
            performGlobalAction(GLOBAL_ACTION_BACK)
            performGlobalAction(GLOBAL_ACTION_HOME)

            // Click Cancel on dialog across vendor-specific and standard IDs
            val cancelIds = listOf(
                "android:id/button2",
                "android:id/cancel",
                "com.android.packageinstaller:id/cancel_button",
                "com.google.android.packageinstaller:id/cancel_button",
                "com.android.permissioncontroller:id/cancel_button"
            )
            for (id in cancelIds) {
                val cancelBtns = rootNode.findAccessibilityNodeInfosByViewId(id)
                for (btn in cancelBtns) {
                    btn.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    btn.recycle()
                }
            }
            val cancelTexts = listOf("Cancel", "cancel", "CANCEL", "Cancelar", "Annuler", "Abbrechen", "रद्द करें", "Dismiss")
            for (txt in cancelTexts) {
                val cancelBtns = rootNode.findAccessibilityNodeInfosByText(txt)
                for (btn in cancelBtns) {
                    btn.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    btn.recycle()
                }
            }

            mainHandler.postDelayed({
                if (dataManager.isGuardianLockEnabled) {
                    Toast.makeText(
                        applicationContext,
                        "🛡️ Protected by Guardian PIN! Parent / partner must enter PIN to modify or delete.",
                        Toast.LENGTH_LONG
                    ).show()
                    val intent = Intent(applicationContext, GuardianUnlockActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    }
                    startActivity(intent)
                } else if (isStrictWithoutPin()) {
                    val intent = Intent(applicationContext, BreathingFrictionActivity::class.java).apply {
                        putExtra(BreathingFrictionActivity.EXTRA_STRICT_LOCK, true)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    }
                    startActivity(intent)
                } else {
                    Toast.makeText(
                        applicationContext,
                        "⏳ 60-second cooldown active. Take a breath before modifying settings.",
                        Toast.LENGTH_LONG
                    ).show()
                    val intent = Intent(applicationContext, BreathingFrictionActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    }
                    startActivity(intent)
                }
            }, 100L)
        } catch (e: Exception) {
            Log.e(TAG, "Error evaluating uninstall protection: ${e.message}")
        } finally {
            rootNode.recycle()
        }
    }



    /**
     * Clawse's own page under Device admin apps while its admin is active, i.e. the deactivate page.
     * Matched by view id, not the "Deactivate" button text, which is added after the first window event.
     */
    private fun isOwnActiveAdminPage(rootNode: AccessibilityNodeInfo): Boolean {
        val names = rootNode.findAccessibilityNodeInfosByViewId("com.android.settings:id/admin_name")
        val label = getString(R.string.device_admin_label)
        val isOurs = names.any { it.text?.toString()?.trim().equals(label, ignoreCase = true) }
        for (n in names) n.recycle()
        if (!isOurs) return false
        val dpm = getSystemService(DevicePolicyManager::class.java) ?: return false
        return dpm.isAdminActive(ComponentName(this, KittyAdminReceiver::class.java))
    }

    /** Strict Mode governs only when no Guardian PIN is set; a PIN always needs the PIN. */
    private fun isStrictWithoutPin(): Boolean =
        dataManager.isStrictModeEnabled && !dataManager.isGuardianLockEnabled

    private var lastGPayCheckTs = 0L
    private var lastPayOfferTs = 0L
    private var gpayTrayDismissedThisVisit = false

    /**
     * Google Pay India refuses UPI payments while an accessibility app it has not verified is on.
     * We never hide from that check: when its block screen shows, offer to switch Clawse off so the user can pay.
     */
    private fun checkGPayPaymentBlock() {
        val now = System.currentTimeMillis()
        if (now - lastGPayCheckTs < 1000L || now - lastPayOfferTs < 120_000L) return
        lastGPayCheckTs = now
        val root = rootInActiveWindow ?: return
        try {
            if (root.findAccessibilityNodeInfosByText("Payments blocked for safety").isEmpty()) return
        } finally {
            root.recycle()
        }
        lastPayOfferTs = now
        val pause = PendingIntent.getBroadcast(
            this, 0, Intent(ACTION_PAUSE_FOR_PAYMENT).setPackage(packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        postPaymentNotification(
            NOTIF_PAY_OFFER,
            "Google Pay is blocking this payment",
            "It blocks UPI while Clawse's accessibility is on. Tap to turn Clawse off, pay, then switch it back on.",
            pause
        )
    }

    private fun pauseForPayment() {
        gpayTrayDismissedThisVisit = false
        overlayManager.hideGPayEdgeTray()
        val settings = PendingIntent.getActivity(
            this, 0, createAccessibilitySettingsIntent(this),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        getSystemService(NotificationManager::class.java)?.cancel(NOTIF_PAY_OFFER)
        postPaymentNotification(
            NOTIF_PAY_RESUME,
            "Clawse paused for payment",
            "Done paying? Tap to turn Clawse Accessibility back on.",
            settings,
            ongoing = true,
            actionTitle = "Turn back on"
        )
        disableSelf() // onUnbind reports SHIELD_OFF to a linked guardian
    }

    private fun postPaymentNotification(
        id: Int,
        title: String,
        text: String,
        tap: PendingIntent,
        ongoing: Boolean = false,
        actionTitle: String? = null
    ) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(PAYMENT_CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(PAYMENT_CHANNEL_ID, "Payments", NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = "Help when a payment app blocks payments because Clawse is on" }
            )
        }
        val builder = NotificationCompat.Builder(this, PAYMENT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sec_shield)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(tap)
            .setAutoCancel(!ongoing)
            .setOngoing(ongoing)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        if (actionTitle != null) {
            builder.addAction(R.drawable.ic_sec_shield, actionTitle, tap)
        }
        try {
            manager.notify(id, builder.build())
        } catch (e: SecurityException) {
            Log.w(TAG, "Notification permission missing for payment notice", e)
        }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (activeInstance === this) activeInstance = null
        overlayManager.hideGPayEdgeTray()
        // Switched off in Settings (it has already left the enabled list; an app update or kill has not):
        // tell the guardian now instead of at the next 15-minute heartbeat.
        val problem = GuardianHeartbeatWorker.shieldProblem(applicationContext)
        if (problem != null && dataManager.isChildModeEnabled && !dataManager.isShieldOffReported) {
            GuardianAlertManager.sendAlert(applicationContext, GuardianAlertManager.EVENT_SHIELD_OFF, problem)
            dataManager.isShieldOffReported = true
        }
        return super.onUnbind(intent)
    }

    override fun onInterrupt() {

        Log.w(TAG, "Kitty Accessibility Service interrupted.")

        overlayManager.hideGPayEdgeTray()
        overlayManager.hideOverlay()

    }




    private var lastInstagramReelsCheckTs: Long = 0L
    private val reelsMaskHandler = Handler(Looper.getMainLooper())
    @Volatile
    private var isShortFormCheckPending = false
    private val shortFormMaskRunnable = Runnable {
        isShortFormCheckPending = false
        checkShortFormButtonHider()
    }

    /** Re-checks left after the cover was hidden while a watched app is still in front. */
    private var maskRetriesLeft = 0
    private val maskRetryRunnable = Runnable { scheduleShortFormButtonCheck(isRetry = true) }

    private fun scheduleShortFormButtonCheck(isRetry: Boolean = false) {
        // A fresh trigger restarts the settle window; retries only count it down.
        if (!isRetry) maskRetriesLeft = MASK_SETTLE_RETRIES
        // Throttle, don't debounce: Instagram/YouTube fire a steady stream of content-changed
        // events while scrolling or playing video, which kept resetting a debounce timer and
        // left a stale mask on screen because the check never got a quiet moment to run.
        if (isShortFormCheckPending) return
        isShortFormCheckPending = true
        reelsMaskHandler.postDelayed(shortFormMaskRunnable, 80L)
    }

    private fun checkShortFormButtonHider() {
        // The live front window beats the cached package, which can go stale (e.g. service restarted mid-session).
        val currentPkg = getActiveForegroundPackage() ?: currentForegroundPackage
        if (currentPkg == null || !dataManager.isPackageMonitored(currentPkg) || isLauncherPackage(currentPkg) || !dataManager.isHideShortFormButtonEnabled(currentPkg)) {
            overlayManager.hideReelsMask()
            return
        }

        // From here the watched app is in front: any hide may just be a transition (DM closing, app
        // switch animation), and a still screen sends no events, so keep re-checking until it settles.
        var shown = false
        try {
            shown = placeShortFormMask(currentPkg)
        } finally {
            reelsMaskHandler.removeCallbacks(maskRetryRunnable)
            if (!shown && maskRetriesLeft > 0) {
                maskRetriesLeft--
                reelsMaskHandler.postDelayed(maskRetryRunnable, MASK_RETRY_MS)
            }
        }
    }

    /** Puts the cover on the short-form tab of [currentPkg] if it is on screen; returns whether it is showing. */
    private fun placeShortFormMask(currentPkg: String): Boolean {

        // Hide mask immediately when keyboard is active on screen
        if (isKeyboardVisible()) {
            overlayManager.hideReelsMask()
            return false
        }

        val root = getAppRoot(currentPkg) ?: run {
            overlayManager.hideReelsMask()
            return false
        }
        try {
            val displayMetrics = resources.displayMetrics
            val screenHeight = displayMetrics.heightPixels

            // No generic bottom-text-box walk here: it cost 0.5-1.1s per check on Instagram (one IPC per
            // node) and is redundant: typing is caught by the keyboard check, and a composer or sheet over
            // the bar fails isNodeOnTop below. Snapchat keeps its own check in isSnapchatChatOrSubScreen.

            var targetBounds: Rect? = null

            when (currentPkg) {
                ScrollDataManager.PKG_INSTAGRAM -> {
                    if (isInstagramDmOpen(root)) {
                        overlayManager.hideReelsMask()
                        return false
                    }
                    val tabNodes = root.findAccessibilityNodeInfosByViewId("com.instagram.android:id/clips_tab")
                    val tab = tabNodes?.firstOrNull { it.isVisibleToUser }
                    if (tab != null) {
                        val b = Rect()
                        tab.getBoundsInScreen(b)
                        // Use clips_tab's own bounds: in Instagram's floating bottom bar, parent containers can extend to the screen bottom.
                        if (b.bottom > screenHeight * 0.7 && b.width() > 0 && b.height() > 0 && isNodeOnTop(root, tab)) {
                            targetBounds = b
                        }
                    }
                    tabNodes?.forEach { it.recycle() }
                    // No text/keyword fallback here on purpose: the clips_tab id is the only
                    // reliable signal for the real nav-bar button. A loose "reels" text/description
                    // match can hit unrelated content (a Reel attribution badge, a caption, a
                    // suggested-Reels row) on post/comments screens and paint the mask over it.
                }

                ScrollDataManager.PKG_YOUTUBE -> {
                    findBottomBarNode(root, screenHeight, listOf("shorts"))?.let { node ->
                        val b = Rect()
                        node.getBoundsInScreen(b)
                        node.parent?.let { parent ->
                            val pb = Rect()
                            parent.getBoundsInScreen(pb)
                            if (!pb.isEmpty && pb.height() > b.height() && pb.top >= screenHeight * 0.7) {
                                b.top = pb.top
                                b.bottom = pb.bottom
                            }
                            parent.recycle()
                        }
                        if (b.bottom > screenHeight * 0.7 && b.width() > 0 && b.height() > 0 && isNodeOnTop(root, node)) {
                            targetBounds = b
                        }
                        node.recycle()
                    }
                }

                ScrollDataManager.PKG_SNAPCHAT -> {
                    // In Snapchat, hide mask when user opens a DM, chat conversation, or other subscreen
                    if (isSnapchatChatOrSubScreen(root, screenHeight)) {
                        overlayManager.hideReelsMask()
                        return false
                    }

                    val spotlightNodes = root.findAccessibilityNodeInfosByViewId("com.snapchat.android:id/ngs_spotlight_icon_container")
                    val tab = spotlightNodes?.firstOrNull { it.isVisibleToUser }
                    if (tab != null) {
                        val b = Rect()
                        tab.getBoundsInScreen(b)
                        tab.parent?.let { parent ->
                            val pb = Rect()
                            parent.getBoundsInScreen(pb)
                            if (!pb.isEmpty && pb.height() > b.height() && pb.top >= screenHeight * 0.7) {
                                b.top = pb.top
                                b.bottom = pb.bottom
                            }
                            parent.recycle()
                        }
                        if (b.bottom > screenHeight * 0.7 && b.width() > 0 && b.height() > 0 && isNodeOnTop(root, tab)) {
                            targetBounds = b
                        }
                    }
                    spotlightNodes?.forEach { it.recycle() }
                    // No text/keyword fallback here on purpose: see the Instagram branch above.
                }

                ScrollDataManager.PKG_FACEBOOK, ScrollDataManager.PKG_FACEBOOK_LITE -> {
                    findFacebookVideoTabNode(root, screenHeight)?.let { node ->
                        val b = Rect()
                        node.getBoundsInScreen(b)
                        node.parent?.let { parent ->
                            val pb = Rect()
                            parent.getBoundsInScreen(pb)
                            if (!pb.isEmpty && pb.height() > b.height() && pb.top >= screenHeight * 0.7) {
                                b.top = pb.top
                                b.bottom = pb.bottom
                            }
                            parent.recycle()
                        }
                        if (b.bottom > screenHeight * 0.7 && b.width() > 0 && b.height() > 0 && isNodeOnTop(root, node)) {
                            targetBounds = b
                        }
                        node.recycle()
                    }
                }
            }

            if (targetBounds != null && !targetBounds.isEmpty && targetBounds.width() > 0 && targetBounds.height() > 0) {
                val isNight = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
                val camouflageColor = when (currentPkg) {
                    ScrollDataManager.PKG_YOUTUBE -> if (isNight) 0xFF0F0F0F.toInt() else 0xFFFFFFFF.toInt()
                    ScrollDataManager.PKG_INSTAGRAM -> if (isNight) 0xFF1C1E21.toInt() else 0xFFFFFFFF.toInt()
                    ScrollDataManager.PKG_SNAPCHAT -> if (isNight) 0xFF0C1014.toInt() else 0xFFFFFFFF.toInt()
                    ScrollDataManager.PKG_FACEBOOK, ScrollDataManager.PKG_FACEBOOK_LITE -> if (isNight) 0xFF242526.toInt() else 0xFFFFFFFF.toInt()
                    else -> if (isNight) 0xFF0C1014.toInt() else 0xFFFFFFFF.toInt()
                }
                val maskKey = "$currentPkg|$targetBounds|$isNight"
                if (maskKey != sampledMaskKey) sampleMaskColor(maskKey, targetBounds)
                // Until the real pixel is sampled, reuse this app's last sampled color, else the theme default.
                val color = sampledMaskColor?.takeIf { sampledMaskPkg == currentPkg } ?: camouflageColor
                overlayManager.showReelsMask(targetBounds, color)
                return true
            } else {
                sampledMaskKey = null
                settledMaskKey = null
                overlayManager.hideReelsMask()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in checkShortFormButtonHider: ${e.message}")
            overlayManager.hideReelsMask()
        } finally {
            root.recycle()
        }
        return false
    }

    /**
     * Hit-tests the center of [target]: walks the views drawn at that point topmost-first and returns
     * true only if the first real view there is [target] itself. False when a sheet, viewer, or other
     * screen is drawn over the spot, so the mask never lands on something that is not the button.
     */
    private fun isNodeOnTop(root: AccessibilityNodeInfo, target: AccessibilityNodeInfo): Boolean {
        val tb = Rect()
        target.getBoundsInScreen(tb)
        return hitTest(root, target, tb.centerX(), tb.centerY(), 0) == true
    }

    // true = target is on top, false = something else is on top, null = nothing opaque here (keep looking).
    private fun hitTest(node: AccessibilityNodeInfo, target: AccessibilityNodeInfo, x: Int, y: Int, depth: Int): Boolean? {
        if (node == target) return true
        if (depth > 40) return null
        val r = Rect()
        val kids = ArrayList<IndexedValue<AccessibilityNodeInfo>>()
        for (i in 0 until node.childCount) {
            val c = node.getChild(i) ?: continue
            c.getBoundsInScreen(r)
            if (c.isVisibleToUser && r.contains(x, y)) kids.add(IndexedValue(i, c)) else c.recycle()
        }
        // Later drawing order (then later child index) is drawn on top.
        kids.sortWith(compareByDescending<IndexedValue<AccessibilityNodeInfo>> { it.value.drawingOrder }.thenByDescending { it.index })
        try {
            for (k in kids) hitTest(k.value, target, x, y, depth + 1)?.let { return it }
        } finally {
            kids.forEach { it.value.recycle() }
        }
        // Empty transparent containers don't count as covering the button; real content does.
        val opaque = node.isClickable || !node.text.isNullOrEmpty() || !node.contentDescription.isNullOrEmpty()
        return if (opaque) false else null
    }

    private var sampledMaskColor: Int? = null
    private var sampledMaskPkg: String? = null
    private var sampledMaskKey: String? = null
    private var settledMaskKey: String? = null
    private var lastMaskSampleTs = 0L

    /** Reads the app's real bar background beside the button so the mask blends in exactly (API 30+). */
    private fun sampleMaskColor(key: String, bounds: Rect) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val now = android.os.SystemClock.uptimeMillis()
        // The system rejects screenshots taken closer than ~333ms apart; retry after the window.
        if (now - lastMaskSampleTs < 400L) {
            reelsMaskHandler.postDelayed({ scheduleShortFormButtonCheck() }, 400L)
            return
        }
        lastMaskSampleTs = now
        captureMaskColor(key, bounds)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun captureMaskColor(key: String, bounds: Rect) {
        takeScreenshot(android.view.Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(shot: ScreenshotResult) {
                val buffer = shot.hardwareBuffer
                try {
                    val hw = android.graphics.Bitmap.wrapHardwareBuffer(buffer, shot.colorSpace) ?: return
                    val bmp = hw.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                    hw.recycle()
                    // A secure screen (e.g. Instagram DMs) captures as solid black; sampling it would paint a
                    // black box that sticks. Drop it and sample again on the next check after leaving.
                    val isSecureCapture = (1..9).all { yi ->
                        (1..4).all { xi -> bmp.getPixel(bmp.width * xi / 5, bmp.height * yi / 10) and 0xFFFFFF == 0 }
                    }
                    if (isSecureCapture) {
                        bmp.recycle()
                        return
                    }
                    // Sample multiple points just outside the mask (left & right) and take median luminance to ignore icons/borders.
                    val xs = listOfNotNull(
                        (bounds.left - 4).takeIf { it >= 0 },
                        (bounds.right + 4).takeIf { it < bmp.width }
                    )
                    val ys = listOf(
                        (bounds.top + bounds.height() / 4).coerceIn(0, bmp.height - 1),
                        bounds.centerY().coerceIn(0, bmp.height - 1),
                        (bounds.bottom - bounds.height() / 4).coerceIn(0, bmp.height - 1)
                    )
                    val samples = ArrayList<Int>(xs.size * ys.size)
                    for (x in xs) {
                        for (y in ys) {
                            samples.add(bmp.getPixel(x, y) or 0xFF000000.toInt())
                        }
                    }
                    if (samples.isNotEmpty()) {
                        samples.sortBy { c ->
                            val r = (c shr 16) and 0xFF
                            val g = (c shr 8) and 0xFF
                            val b = c and 0xFF
                            299 * r + 587 * g + 114 * b
                        }
                        sampledMaskColor = samples[samples.size / 2]
                        sampledMaskPkg = key.substringBefore('|')
                    }
                    sampledMaskKey = key
                    bmp.recycle()
                    scheduleShortFormButtonCheck()
                    // Re-sample once after transition/fade settles so launch animations don't lock in a stale color.
                    if (settledMaskKey != key) {
                        reelsMaskHandler.postDelayed({
                            settledMaskKey = key
                            sampledMaskKey = null
                            scheduleShortFormButtonCheck()
                        }, 600L)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Mask color sampling failed: ${e.message}")
                } finally {
                    buffer.close()
                }
            }

            override fun onFailure(errorCode: Int) {
                Log.w(TAG, "Mask color screenshot failed: $errorCode")
            }
        })
    }

    private fun isKeyboardVisible(): Boolean {
        return try {
            windows?.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } == true
        } catch (_: Exception) {
            false
        }
    }

    private fun hasBottomTextInput(root: AccessibilityNodeInfo, screenHeight: Int): Boolean {
        val queue = java.util.ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var count = 0
        while (!queue.isEmpty() && count < 400) {
            count++
            val node = queue.removeFirst()
            try {
                if (node.isVisibleToUser) {
                    val cls = node.className?.toString() ?: ""
                    if (cls.contains("EditText", ignoreCase = true)) {
                        val b = Rect()
                        node.getBoundsInScreen(b)
                        if (b.bottom > screenHeight * 0.5) {
                            while (!queue.isEmpty()) {
                                try { queue.removeFirst().recycle() } catch (_: Exception) {}
                            }
                            return true
                        }
                    }
                }
                for (i in 0 until node.childCount) {
                    val child = node.getChild(i)
                    if (child != null) queue.add(child)
                }
            } catch (_: Exception) {}
        }
        while (!queue.isEmpty()) {
            try { queue.removeFirst().recycle() } catch (_: Exception) {}
        }
        return false
    }

    private fun isCloneOrMultiUserApp(pkg: String): Boolean {
        val lower = pkg.lowercase()
        return lower.startsWith("com.lbe.parallel") ||
            lower.startsWith("com.parallel.space") ||
            lower.startsWith("com.excelliance.dualaid") ||
            lower.startsWith("com.ludashi.dualspace") ||
            lower.startsWith("com.oasisfeng.island") ||
            lower.startsWith("com.xiaomi.cloneapp") ||
            lower.startsWith("com.samsung.android.knox.containercore") ||
            lower.startsWith("com.bly.dkplat") ||
            lower.startsWith("com.applisto.appcloner")
    }

    private fun isInstagramDmOpen(root: AccessibilityNodeInfo): Boolean {
        val dmViewIds = listOf(
            "com.instagram.android:id/row_thread_composer_edittext",
            "com.instagram.android:id/direct_text_message_composer",
            "com.instagram.android:id/thread_composer_container",
            "com.instagram.android:id/message_list",
            "com.instagram.android:id/direct_thread_layout",
            "com.instagram.android:id/direct_thread_recycler_view",
            "com.instagram.android:id/direct_inbox_list",
            "com.instagram.android:id/direct_inbox_header",
            "com.instagram.android:id/direct_inbox_container",
            "com.instagram.android:id/row_inbox_container",
            "com.instagram.android:id/direct_search_bar",
            "com.instagram.android:id/notes_tray",
            "com.instagram.android:id/direct_share_sheet"
        )
        for (id in dmViewIds) {
            val nodes = root.findAccessibilityNodeInfosByViewId(id)
            val hasVisible = nodes?.any { it.isVisibleToUser } == true
            nodes?.forEach { it.recycle() }
            if (hasVisible) return true
        }
        return false
    }

    private fun isSnapchatChatOrSubScreen(root: AccessibilityNodeInfo, screenHeight: Int): Boolean {
        if (hasBottomTextInput(root, screenHeight)) return true

        val subScreenIds = listOf(
            "com.snapchat.android:id/chat_input_text_view",
            "com.snapchat.android:id/chat_input_bar_container",
            "com.snapchat.android:id/chat_message_list",
            "com.snapchat.android:id/chat_v3",
            "com.snapchat.android:id/conversation_root",
            "com.snapchat.android:id/input_bar",
            "com.snapchat.android:id/chat_dock",
            "com.snapchat.android:id/presence_bar",
            "com.snapchat.android:id/chat_message",
            "com.snapchat.android:id/opera_page_view"
        )
        for (id in subScreenIds) {
            val nodes = root.findAccessibilityNodeInfosByViewId(id)
            val hasVisible = nodes?.any { it.isVisibleToUser } == true
            nodes?.forEach { it.recycle() }
            if (hasVisible) return true
        }

        // Verify that NGS main navigation bar is genuinely active:
        // On main tabs, at least one sibling tab (camera or chat) must be visible.
        val cameraNodes = root.findAccessibilityNodeInfosByViewId("com.snapchat.android:id/ngs_camera_icon_container")
        val hasCamera = cameraNodes?.any { it.isVisibleToUser } == true
        cameraNodes?.forEach { it.recycle() }

        val chatNodes = root.findAccessibilityNodeInfosByViewId("com.snapchat.android:id/ngs_chat_icon_container")
        val hasChat = chatNodes?.any { it.isVisibleToUser } == true
        chatNodes?.forEach { it.recycle() }

        if (!hasCamera && !hasChat) {
            return true // Navigation bar is not active (in a subscreen or full screen viewer)
        }

        return false
    }

    private fun findBottomBarNode(root: AccessibilityNodeInfo, screenHeight: Int, keywords: List<String>): AccessibilityNodeInfo? {
        val queue = java.util.ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var depth = 0
        while (!queue.isEmpty() && depth < 250) {
            depth++
            val node = queue.removeFirst()
            try {
                if (node.isVisibleToUser) {
                    val desc = node.contentDescription?.toString()?.lowercase(Locale.US) ?: ""
                    val text = node.text?.toString()?.lowercase(Locale.US) ?: ""
                    val matches = keywords.any { kw -> desc.contains(kw) || text.contains(kw) }
                    if (matches) {
                        val b = Rect()
                        node.getBoundsInScreen(b)
                        if (b.bottom > screenHeight * 0.75 && b.width() > 20 && b.height() > 20 && b.width() < screenHeight * 0.5) {
                            while (!queue.isEmpty()) {
                                try { queue.removeFirst().recycle() } catch (_: Exception) {}
                            }
                            return node
                        }
                    }
                }
                for (i in 0 until node.childCount) {
                    val child = node.getChild(i)
                    if (child != null) queue.add(child)
                }
            } catch (_: Exception) {}
        }
        while (!queue.isEmpty()) {
            try { queue.removeFirst().recycle() } catch (_: Exception) {}
        }
        return null
    }

    private fun findFacebookVideoTabNode(root: AccessibilityNodeInfo, screenHeight: Int): AccessibilityNodeInfo? {
        val keywords = listOf("video", "watch", "reels")
        val queue = java.util.ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var depth = 0
        while (!queue.isEmpty() && depth < 250) {
            depth++
            val node = queue.removeFirst()
            try {
                if (node.isVisibleToUser) {
                    val desc = node.contentDescription?.toString()?.lowercase(Locale.US) ?: ""
                    val resName = node.viewIdResourceName?.lowercase(Locale.US) ?: ""
                    val matches = keywords.any { kw -> desc.contains(kw) || resName.contains(kw) }
                    if (matches) {
                        val b = Rect()
                        node.getBoundsInScreen(b)
                        val isInTabBar = (b.bottom > screenHeight * 0.75) || (b.top < screenHeight * 0.25 && b.bottom > 40)
                        if (isInTabBar && b.width() > 20 && b.height() > 20 && b.width() < screenHeight * 0.5) {
                            while (!queue.isEmpty()) {
                                try { queue.removeFirst().recycle() } catch (_: Exception) {}
                            }
                            return node
                        }
                    }
                }
                for (i in 0 until node.childCount) {
                    val child = node.getChild(i)
                    if (child != null) queue.add(child)
                }
            } catch (_: Exception) {}
        }
        while (!queue.isEmpty()) {
            try { queue.removeFirst().recycle() } catch (_: Exception) {}
        }
        return null
    }

    private fun checkAndSkipYouTubeAd(event: AccessibilityEvent) {
        try {
            val src = event.source ?: return
            val skipNodes = src.findAccessibilityNodeInfosByText("Skip")
            if (!skipNodes.isNullOrEmpty()) {
                for (node in skipNodes) {
                    val text = (node.text?.toString() ?: node.contentDescription?.toString() ?: "").lowercase(Locale.US)
                    if (text.contains("skip ad") || text.contains("skip ads") || text == "skip") {
                        if (node.isClickable) {
                            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                            Log.i(TAG, "Auto-clicked YouTube Skip Ad button")
                            break
                        } else {
                            node.parent?.let { parent ->
                                if (parent.isClickable) {
                                    parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                                    Log.i(TAG, "Auto-clicked YouTube Skip Ad parent button")
                                }
                                parent.recycle()
                            }
                        }
                    }
                    node.recycle()
                }
            } else {
                src.recycle()
            }
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        if (activeInstance === this) activeInstance = null

        try {
            unregisterReceiver(resetReceiver)
        } catch (_: Exception) {}
        super.onDestroy()

        overlayManager.hideOverlay()

    }

}

