package com.antiscroller.kitty.data

import android.content.Context
import com.antiscroller.kitty.audio.CatPurrSoundManager
import com.antiscroller.kitty.guardian.GuardianAlertManager
import com.antiscroller.kitty.guardian.GuardianLinkManager
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.util.Log
import org.json.JSONObject
import java.util.Calendar
import android.provider.Settings
import com.antiscroller.kitty.billing.PromoKey

/**
 * Manages daily scroll distance, limits, target apps, kitty themes,
 * automatic midnight resets, and Parent / Accountability Partner Security PIN control.
 */
class ScrollDataManager(private val context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var inMemoryScrollCount: Int = -1
    @Volatile
    private var inMemoryAccumulatedPx: Float = -1f
    @Volatile
    private var inMemoryMaxScrolls: Int = -1

    private val saveHandler = Handler(Looper.getMainLooper())
    private val saveRunnable = Runnable {
        prefs.edit()
            .putFloat(KEY_ACCUMULATED_PX, inMemoryAccumulatedPx)
            .putInt(KEY_SCROLL_COUNT, inMemoryScrollCount)
            .apply()
        recordHistoryEntry(getTodayDateString(), inMemoryScrollCount, inMemoryMaxScrolls)
    }

    private fun scheduleDebouncedSave() {
        saveHandler.removeCallbacks(saveRunnable)
        saveHandler.postDelayed(saveRunnable, 500)
    }

    companion object {
        private const val PREFS_NAME = "anti_scroller_prefs"
        private const val KEY_SCROLL_COUNT = "daily_scroll_count"
        private const val KEY_ACCUMULATED_PX = "accumulated_scroll_px"
        private const val KEY_MAX_SCROLLS = "max_daily_scrolls"
        private const val KEY_LAST_DATE = "last_active_date"
        private const val KEY_SMART_FRICTION = "smart_friction_enabled"
        private const val KEY_TARGET_INSTA = "target_instagram"
        private const val KEY_TARGET_YOUTUBE = "target_youtube"
        private const val KEY_YOUTUBE_ALL_VIDEOS = "youtube_all_videos"
        private const val KEY_TARGET_SNAPCHAT = "target_snapchat"
        private const val KEY_TARGET_FACEBOOK = "target_facebook"
        private const val KEY_KITTY_THEME = "kitty_theme"
        private const val KEY_GUARDIAN_PIN = "guardian_pin"
        private const val KEY_GUARDIAN_PIN_HASH = "guardian_pin_hash"
        private const val KEY_GUARDIAN_PIN_SALT = "guardian_pin_salt"
        private const val KEY_MAINTENANCE_EXPIRES = "maintenance_expires_ts"
        private const val KEY_INITIAL_SETUP_DONE = "initial_setup_done"
        private const val KEY_DAILY_HISTORY = "daily_history_records"
        private const val KEY_PURR_SOUND_ENABLED = "cat_purr_sound_enabled"


        // Anti-Impulse Cooling-Off Keys
        private const val KEY_PENDING_MAX_SCROLLS = "pending_max_scrolls"
        private const val KEY_PENDING_DISABLE_INSTA = "pending_disable_insta"
        private const val KEY_PENDING_DISABLE_YOUTUBE = "pending_disable_youtube"
        private const val KEY_PENDING_DISABLE_SNAPCHAT = "pending_disable_snapchat"
        private const val KEY_PENDING_DISABLE_FACEBOOK = "pending_disable_facebook"

        // Play Store In-App Purchases & Parental Subscriptions
        private const val KEY_COSMETIC_PACK_UNLOCKED = "cosmetic_pack_unlocked"
        private const val KEY_PARENTAL_SUBSCRIBED = "parental_control_subscribed"
        private const val KEY_PROMO_KEY = "promo_key"
        private const val KEY_LAST_PAYWALL_PROMPT_TS = "last_paywall_prompt_ts"
        private const val KEY_CHILD_MODE_ENABLED = "child_mode_enabled"
        private const val KEY_GUARDIAN_ENDPOINT = "guardian_alert_endpoint"
        private const val KEY_CHILD_DEVICE_NAME = "child_device_name"
        private const val KEY_LAST_HEARTBEAT_TS = "last_heartbeat_timestamp"
        private const val KEY_GUARDIAN_LINK_CODE = "guardian_link_code"
        private const val KEY_GUARDIAN_MODE_CODES = "guardian_mode_link_codes"
        private const val KEY_LAST_LIMIT_ALERT_DATE = "last_limit_alert_date"
        private const val KEY_APP_RULES = "app_limit_rules_json"
        private const val KEY_HIDE_REELS_BUTTON = "hide_reels_button_enabled"
        private const val KEY_PENDING_DISABLE_HIDE_REELS = "pending_disable_hide_reels"
        private const val KEY_PENDING_DISABLE_HIDE_REELS_AT = "pending_disable_hide_reels_at"
        private const val KEY_AUTO_SKIP_ADS = "auto_skip_ads_enabled"
        private const val KEY_BONUS_GRANTS_TODAY = "bonus_reel_grants_today"
        private const val KEY_BONUS_ADS_PROGRESS = "bonus_ads_toward_next_grant"
        const val BONUS_REELS_PER_GRANT = 10

        const val THEME_GINGER = "ginger"
        const val THEME_TABBY = "tabby"
        const val THEME_SATURN = "saturn"
        const val THEME_ROLEX = "rolex"
        const val THEME_SALMON = "salmon"
        const val THEME_KATRINA = "katrina"
        const val THEME_CASPER = "casper"
        const val THEME_TONI = "toni"
        const val THEME_CYPHER = "cypher"

        // Overall App UI Theme (Light Sticker Pop vs Dark OLED)
        const val UI_THEME_LIGHT = "light"
        const val UI_THEME_DARK = "dark"
        const val UI_THEME_PIXEL = "pixel"
        private const val KEY_UI_THEME = "key_ui_theme_mode"

        // Backward compatibility mappings
        const val THEME_ORANGE = "orange"
        const val THEME_BLACK = "black"

        const val DEFAULT_MAX_SCROLLS = 25
        private const val HISTORY_RETENTION_DAYS = 60
        private const val KEY_PIN_FAIL_COUNT = "guardian_pin_fail_count"
        private const val KEY_PIN_LOCKED_UNTIL = "guardian_pin_locked_until"
        private const val PIN_MAX_ATTEMPTS = 5
        private const val PIN_LOCKOUT_MS = 60_000L
        const val PKG_INSTAGRAM = "com.instagram.android"
        const val PKG_YOUTUBE = "com.google.android.youtube"
        const val PKG_SNAPCHAT = "com.snapchat.android"
        const val PKG_FACEBOOK = "com.facebook.katana"
        const val PKG_FACEBOOK_LITE = "com.facebook.lite"

        @Volatile
        private var instance: ScrollDataManager? = null

        fun getInstance(context: Context): ScrollDataManager {
            return instance ?: synchronized(this) {
                instance ?: ScrollDataManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val appUsageSecondsMap = java.util.concurrent.ConcurrentHashMap<String, Long>()

    init {
        checkAndPerformMidnightReset()
        inMemoryScrollCount = prefs.getInt(KEY_SCROLL_COUNT, 0)
        inMemoryAccumulatedPx = prefs.getFloat(KEY_ACCUMULATED_PX, 0f)
        inMemoryMaxScrolls = prefs.getInt(KEY_MAX_SCROLLS, DEFAULT_MAX_SCROLLS)
    }

    private fun getTodayDateString(): String = dateFormat.format(Date())

    /**
     * Checks if a new day has arrived. If so, automatically resets daily scroll count to 0
     * and applies any scheduled anti-impulse cooling-off adjustments.
     */
    fun checkAndPerformMidnightReset(): Boolean {
        val today = getTodayDateString()
        val lastDate = prefs.getString(KEY_LAST_DATE, "") ?: ""
        if (today != lastDate) {
            if (lastDate.isNotEmpty()) {
                val prevCount = prefs.getInt(KEY_SCROLL_COUNT, 0)
                val prevLimit = prefs.getInt(KEY_MAX_SCROLLS, DEFAULT_MAX_SCROLLS)
                recordHistoryEntry(lastDate, prevCount, prevLimit)
            }
            inMemoryScrollCount = 0
            inMemoryAccumulatedPx = 0f
            val editor = prefs.edit()
                .putString(KEY_LAST_DATE, today)
                .putInt(KEY_SCROLL_COUNT, 0)
                .putFloat(KEY_ACCUMULATED_PX, 0f)
                .remove(KEY_BONUS_GRANTS_TODAY)
                .remove(KEY_BONUS_ADS_PROGRESS)

            // Apply any pending limit increase scheduled during cooling-off
            val pendingCap = prefs.getInt(KEY_PENDING_MAX_SCROLLS, 0)
            if (pendingCap > 0) {
                inMemoryMaxScrolls = pendingCap
                editor.putInt(KEY_MAX_SCROLLS, pendingCap)
                editor.remove(KEY_PENDING_MAX_SCROLLS)
            }

            // Apply any pending app monitoring unhooks scheduled during cooling-off
            val currentRules = getAllAppRules().toMutableMap()
            var rulesModified = false
            if (prefs.getBoolean(KEY_PENDING_DISABLE_INSTA, false)) {
                editor.putBoolean(KEY_TARGET_INSTA, false)
                editor.remove(KEY_PENDING_DISABLE_INSTA)
                currentRules[PKG_INSTAGRAM] = (currentRules[PKG_INSTAGRAM] ?: getDefaultAppRule(PKG_INSTAGRAM)).copy(isEnabled = false)
                rulesModified = true
            }
            if (prefs.getBoolean(KEY_PENDING_DISABLE_YOUTUBE, false)) {
                editor.putBoolean(KEY_TARGET_YOUTUBE, false)
                editor.remove(KEY_PENDING_DISABLE_YOUTUBE)
                currentRules[PKG_YOUTUBE] = (currentRules[PKG_YOUTUBE] ?: getDefaultAppRule(PKG_YOUTUBE)).copy(isEnabled = false)
                rulesModified = true
            }
            if (prefs.getBoolean(KEY_PENDING_DISABLE_SNAPCHAT, false)) {
                editor.putBoolean(KEY_TARGET_SNAPCHAT, false)
                editor.remove(KEY_PENDING_DISABLE_SNAPCHAT)
                currentRules[PKG_SNAPCHAT] = (currentRules[PKG_SNAPCHAT] ?: getDefaultAppRule(PKG_SNAPCHAT)).copy(isEnabled = false)
                rulesModified = true
            }
            if (prefs.getBoolean(KEY_PENDING_DISABLE_FACEBOOK, false)) {
                editor.putBoolean(KEY_TARGET_FACEBOOK, false)
                editor.remove(KEY_PENDING_DISABLE_FACEBOOK)
                currentRules[PKG_FACEBOOK] = (currentRules[PKG_FACEBOOK] ?: getDefaultAppRule(PKG_FACEBOOK)).copy(isEnabled = false)
                rulesModified = true
            }
            if (prefs.getBoolean(KEY_PENDING_DISABLE_HIDE_REELS, false)) {
                editor.putBoolean(KEY_HIDE_REELS_BUTTON, false)
                editor.remove(KEY_PENDING_DISABLE_HIDE_REELS)
                editor.remove(KEY_PENDING_DISABLE_HIDE_REELS_AT)
            }
            if (rulesModified) {
                editor.putString(KEY_APP_RULES, serializeAppRules(currentRules))
            }

            editor.apply()
            resetAppUsage()
            return true
        }
        return false
    }

    var dailyScrollCount: Int
        get() {
            checkAndPerformMidnightReset()
            if (inMemoryScrollCount < 0) {
                inMemoryScrollCount = prefs.getInt(KEY_SCROLL_COUNT, 0)
            }
            return inMemoryScrollCount
        }
        set(value) {
            inMemoryScrollCount = value
            prefs.edit().putInt(KEY_SCROLL_COUNT, value).apply()
        }

    var accumulatedPx: Float
        get() {
            checkAndPerformMidnightReset()
            if (inMemoryAccumulatedPx < 0f) {
                inMemoryAccumulatedPx = prefs.getFloat(KEY_ACCUMULATED_PX, 0f)
            }
            return inMemoryAccumulatedPx
        }
        set(value) {
            inMemoryAccumulatedPx = value
            prefs.edit().putFloat(KEY_ACCUMULATED_PX, value).apply()
        }

    var maxDailyScrolls: Int
        get() {
            if (inMemoryMaxScrolls <= 0) {
                inMemoryMaxScrolls = prefs.getInt(KEY_MAX_SCROLLS, DEFAULT_MAX_SCROLLS)
            }
            return inMemoryMaxScrolls
        }
        set(value) {
            val clamped = value.coerceAtLeast(10)
            inMemoryMaxScrolls = clamped
            prefs.edit().putInt(KEY_MAX_SCROLLS, clamped).apply()
        }

    // ==========================================
    // AD-EARNED BONUS REELS (today only)
    // ==========================================

    /** Extra reels earned today by watching rewarded ads; added on top of every reel limit. */
    val bonusReelsToday: Int
        get() = prefs.getInt(KEY_BONUS_GRANTS_TODAY, 0) * BONUS_REELS_PER_GRANT

    /** The Nth bonus of the day costs N ads: 1 ad, then 2, then 3, ... */
    val bonusAdsNeededForNext: Int
        get() = prefs.getInt(KEY_BONUS_GRANTS_TODAY, 0) + 1

    val bonusAdsWatchedTowardNext: Int
        get() = prefs.getInt(KEY_BONUS_ADS_PROGRESS, 0)

    /** The cap actually enforced today: the user's limit plus today's ad bonus. */
    val effectiveDailyLimit: Int
        get() = maxDailyScrolls + bonusReelsToday

    /** Counts one finished rewarded ad. Returns true when it completed a +10 grant. */
    @Synchronized
    fun recordBonusAdWatched(): Boolean {
        checkAndPerformMidnightReset()
        val grants = prefs.getInt(KEY_BONUS_GRANTS_TODAY, 0)
        val watched = prefs.getInt(KEY_BONUS_ADS_PROGRESS, 0) + 1
        if (watched < grants + 1) {
            prefs.edit().putInt(KEY_BONUS_ADS_PROGRESS, watched).apply()
            return false
        }
        prefs.edit().putInt(KEY_BONUS_GRANTS_TODAY, grants + 1).putInt(KEY_BONUS_ADS_PROGRESS, 0).apply()
        // The curtain is about to retract, so let the purr stages play again on the way back down.
        try { CatPurrSoundManager.getInstance(context).resetStages() } catch (_: Exception) {}
        return true
    }

    var isSmartFrictionEnabled: Boolean
        get() = prefs.getBoolean(KEY_SMART_FRICTION, true)
        set(value) {
            prefs.edit().putBoolean(KEY_SMART_FRICTION, value).apply()
        }

    var isPendingDisableHideReels: Boolean
        get() = prefs.getBoolean(KEY_PENDING_DISABLE_HIDE_REELS, false)
        set(value) = prefs.edit().putBoolean(KEY_PENDING_DISABLE_HIDE_REELS, value).apply()

    var pendingDisableHideReelsAt: Long
        get() = prefs.getLong(KEY_PENDING_DISABLE_HIDE_REELS_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_PENDING_DISABLE_HIDE_REELS_AT, value).apply()

    var isHideReelsButtonEnabled: Boolean
        get() {
            if (isPendingDisableHideReels) {
                val unlockAt = pendingDisableHideReelsAt
                if (unlockAt > 0 && System.currentTimeMillis() >= unlockAt) {
                    prefs.edit()
                        .putBoolean(KEY_HIDE_REELS_BUTTON, false)
                        .remove(KEY_PENDING_DISABLE_HIDE_REELS)
                        .remove(KEY_PENDING_DISABLE_HIDE_REELS_AT)
                        .apply()
                    return false
                }
            }
            return prefs.getBoolean(KEY_HIDE_REELS_BUTTON, true)
        }
        set(value) = prefs.edit().putBoolean(KEY_HIDE_REELS_BUTTON, value).apply()

    fun isHideShortFormButtonEnabled(packageName: String?): Boolean {
        if (packageName == null) return false
        val canonical = if (packageName == PKG_FACEBOOK_LITE) PKG_FACEBOOK else packageName
        val rule = getAppRule(canonical)
        return isHideReelsButtonEnabled || rule.hideReelsButton
    }

    var isAutoSkipAdsEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_SKIP_ADS, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_SKIP_ADS, value).apply()

    var isInstagramMonitored: Boolean
        get() = prefs.getBoolean(KEY_TARGET_INSTA, true)
        set(value) {
            prefs.edit().putBoolean(KEY_TARGET_INSTA, value).apply()
        }

    var isYouTubeMonitored: Boolean
        get() = prefs.getBoolean(KEY_TARGET_YOUTUBE, true)
        set(value) {
            prefs.edit().putBoolean(KEY_TARGET_YOUTUBE, value).apply()
        }

    var isYouTubeAllVideosEnabled: Boolean
        get() = prefs.getBoolean(KEY_YOUTUBE_ALL_VIDEOS, false)
        set(value) {
            prefs.edit().putBoolean(KEY_YOUTUBE_ALL_VIDEOS, value).apply()
        }

    var isSnapchatMonitored: Boolean
        get() = prefs.getBoolean(KEY_TARGET_SNAPCHAT, true)
        set(value) {
            prefs.edit().putBoolean(KEY_TARGET_SNAPCHAT, value).apply()
        }

    var isFacebookMonitored: Boolean
        get() = prefs.getBoolean(KEY_TARGET_FACEBOOK, true)
        set(value) {
            prefs.edit().putBoolean(KEY_TARGET_FACEBOOK, value).apply()
        }

    var isPurrSoundEnabled: Boolean
        get() = prefs.getBoolean(KEY_PURR_SOUND_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_PURR_SOUND_ENABLED, value).apply()
        }

    var pendingMaxDailyScrolls: Int
        get() = prefs.getInt(KEY_PENDING_MAX_SCROLLS, 0)
        set(value) {
            if (value <= 0) {
                prefs.edit().remove(KEY_PENDING_MAX_SCROLLS).apply()
            } else {
                prefs.edit().putInt(KEY_PENDING_MAX_SCROLLS, value).apply()
            }
        }

    var pendingDisableInstagram: Boolean
        get() = prefs.getBoolean(KEY_PENDING_DISABLE_INSTA, false)
        set(value) {
            prefs.edit().putBoolean(KEY_PENDING_DISABLE_INSTA, value).apply()
        }

    var pendingDisableYouTube: Boolean
        get() = prefs.getBoolean(KEY_PENDING_DISABLE_YOUTUBE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_PENDING_DISABLE_YOUTUBE, value).apply()
        }

    var pendingDisableSnapchat: Boolean
        get() = prefs.getBoolean(KEY_PENDING_DISABLE_SNAPCHAT, false)
        set(value) {
            prefs.edit().putBoolean(KEY_PENDING_DISABLE_SNAPCHAT, value).apply()
        }

    var pendingDisableFacebook: Boolean
        get() = prefs.getBoolean(KEY_PENDING_DISABLE_FACEBOOK, false)
        set(value) {
            prefs.edit().putBoolean(KEY_PENDING_DISABLE_FACEBOOK, value).apply()
        }

    fun isAppPendingDisable(packageName: String): Boolean {
        val canonical = if (packageName == PKG_FACEBOOK_LITE) PKG_FACEBOOK else packageName
        return when (canonical) {
            PKG_INSTAGRAM -> pendingDisableInstagram
            PKG_YOUTUBE -> pendingDisableYouTube
            PKG_SNAPCHAT -> pendingDisableSnapchat
            PKG_FACEBOOK -> pendingDisableFacebook
            else -> false
        }
    }

    fun setAppPendingDisable(packageName: String, pending: Boolean) {
        val canonical = if (packageName == PKG_FACEBOOK_LITE) PKG_FACEBOOK else packageName
        when (canonical) {
            PKG_INSTAGRAM -> pendingDisableInstagram = pending
            PKG_YOUTUBE -> pendingDisableYouTube = pending
            PKG_SNAPCHAT -> pendingDisableSnapchat = pending
            PKG_FACEBOOK -> pendingDisableFacebook = pending
        }
    }

    fun setAppMonitoredImmediate(packageName: String, enabled: Boolean) {
        val canonical = if (packageName == PKG_FACEBOOK_LITE) PKG_FACEBOOK else packageName
        when (canonical) {
            PKG_INSTAGRAM -> isInstagramMonitored = enabled
            PKG_YOUTUBE -> isYouTubeMonitored = enabled
            PKG_SNAPCHAT -> isSnapchatMonitored = enabled
            PKG_FACEBOOK -> isFacebookMonitored = enabled
        }
        val rule = (getAllAppRules()[canonical] ?: getDefaultAppRule(canonical)).copy(isEnabled = enabled)
        saveAppRule(rule)
        setAppPendingDisable(canonical, false)
    }

    var kittyTheme: String
        get() {
            val saved = prefs.getString(KEY_KITTY_THEME, THEME_GINGER) ?: THEME_GINGER
            return when (saved.lowercase()) {
                THEME_BLACK, THEME_TABBY -> THEME_TABBY
                THEME_SATURN -> THEME_SATURN
                THEME_ROLEX -> THEME_ROLEX
                THEME_SALMON -> THEME_SALMON
                THEME_KATRINA -> THEME_KATRINA
                THEME_CASPER -> THEME_CASPER
                THEME_TONI -> THEME_TONI
                THEME_CYPHER -> THEME_CYPHER
                else -> THEME_GINGER
            }
        }
        set(value) {
            prefs.edit().putString(KEY_KITTY_THEME, value).apply()
        }

    var isInitialSetupDone: Boolean
        get() = prefs.getBoolean(KEY_INITIAL_SETUP_DONE, false)
        set(value) = prefs.edit().putBoolean(KEY_INITIAL_SETUP_DONE, value).apply()

    var isOnboardingCompleted: Boolean
        get() = prefs.getBoolean("onboarding_completed", false)
        set(value) = prefs.edit().putBoolean("onboarding_completed", value).apply()

    // ==========================================
    // COSMETIC PACK & PARENTAL CONTROL BILLING
    // ==========================================

    var isCosmeticPackUnlocked: Boolean
        get() = prefs.getBoolean(KEY_COSMETIC_PACK_UNLOCKED, false) || isPromoUnlocked
        set(value) {
            prefs.edit().putBoolean(KEY_COSMETIC_PACK_UNLOCKED, value).apply()
        }

    fun isThemeUnlocked(theme: String): Boolean {
        return when (theme.lowercase()) {
            THEME_GINGER, THEME_ORANGE, THEME_CASPER -> true
            else -> isCosmeticPackUnlocked
        }
    }

    var isParentalSubscribed: Boolean
        get() = prefs.getBoolean(KEY_PARENTAL_SUBSCRIBED, false) || isPromoUnlocked
        set(value) {
            prefs.edit().putBoolean(KEY_PARENTAL_SUBSCRIBED, value).apply()
        }

    // Promo (PRO_PROMO) lives in its own key, ORed into the getters above, so Play Billing's
    // sync (which writes the purchase flags to false when Play owns nothing) can never revoke it.

    /** Stable 8-char ID promo keys are locked to. ANDROID_ID is per signing key, so it survives reinstalls. */
    val promoDeviceId: String by lazy {
        PromoKey.deviceIdFrom(Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "")
    }

    @Volatile
    private var promoUnlockedCache: Boolean? = null

    /** Re-verified against this device, so a prefs file copied from another phone unlocks nothing. */
    val isPromoUnlocked: Boolean
        get() = promoUnlockedCache ?: (prefs.getString(KEY_PROMO_KEY, null)
            ?.let { PromoKey.isValid(it, promoDeviceId) } == true).also { promoUnlockedCache = it }

    fun redeemPromoKey(key: String): Boolean {
        if (!PromoKey.isValid(key, promoDeviceId)) return false
        prefs.edit().putString(KEY_PROMO_KEY, key.trim()).apply()
        promoUnlockedCache = true
        return true
    }

    /** Timestamp the premium paywall was last shown unprompted (on app open), 0 if never. */
    var lastPaywallPromptTs: Long
        get() = prefs.getLong(KEY_LAST_PAYWALL_PROMPT_TS, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_PAYWALL_PROMPT_TS, value).apply()

    var isChildModeEnabled: Boolean
        get() = prefs.getBoolean(KEY_CHILD_MODE_ENABLED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_CHILD_MODE_ENABLED, value).apply()
        }

    var guardianAlertEndpoint: String
        get() = prefs.getString(KEY_GUARDIAN_ENDPOINT, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_GUARDIAN_ENDPOINT, value.trim()).apply()
        }

    var childDeviceName: String
        get() = prefs.getString(KEY_CHILD_DEVICE_NAME, android.os.Build.MODEL) ?: android.os.Build.MODEL
        set(value) {
            prefs.edit().putString(KEY_CHILD_DEVICE_NAME, value.trim()).apply()
        }

    var lastHeartbeatTimestamp: Long
        get() = prefs.getLong(KEY_LAST_HEARTBEAT_TS, 0L)
        set(value) {
            prefs.edit().putLong(KEY_LAST_HEARTBEAT_TS, value).apply()
        }

    /** Firebase pairing code linking this child phone to a guardian phone (empty if not paired). */
    var guardianLinkCode: String
        get() = prefs.getString(KEY_GUARDIAN_LINK_CODE, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_GUARDIAN_LINK_CODE, value.trim()).apply()
        }

    /** Pairing codes of child phones this phone receives guardian alerts for. */
    var guardianModeLinkCodes: Set<String>
        get() = prefs.getStringSet(KEY_GUARDIAN_MODE_CODES, emptySet())?.toSet() ?: emptySet()
        set(value) {
            prefs.edit().putStringSet(KEY_GUARDIAN_MODE_CODES, value).apply()
        }

    // ==========================================
    // PARENT / ACCOUNTABILITY PARTNER PIN GUARD
    // ==========================================

    val isGuardianLockEnabled: Boolean
        get() {
            migrateLegacyPlaintextPin()
            return prefs.getString(KEY_GUARDIAN_PIN_HASH, "")?.isNotEmpty() == true
        }

    /** One-time upgrade path: hashes any PIN set before this version stored it in plaintext. */
    private fun migrateLegacyPlaintextPin() {
        val legacyPin = prefs.getString(KEY_GUARDIAN_PIN, "") ?: ""
        if (legacyPin.isNotEmpty() && prefs.getString(KEY_GUARDIAN_PIN_HASH, "").isNullOrEmpty()) {
            setGuardianPin(legacyPin)
        }
    }

    /** Hashes a PIN with the given salt (SHA-256) so the PIN is never stored in plaintext. */
    private fun hashPin(pin: String, salt: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        digest.update(salt.toByteArray(Charsets.UTF_8))
        val hashBytes = digest.digest(pin.toByteArray(Charsets.UTF_8))
        return hashBytes.joinToString("") { "%02x".format(it) }
    }

    fun setGuardianPin(pin: String) {
        val trimmed = pin.trim()
        val salt = java.security.SecureRandom().let { rng ->
            val bytes = ByteArray(16)
            rng.nextBytes(bytes)
            bytes.joinToString("") { "%02x".format(it) }
        }
        prefs.edit()
            .putString(KEY_GUARDIAN_PIN_SALT, salt)
            .putString(KEY_GUARDIAN_PIN_HASH, hashPin(trimmed, salt))
            .remove(KEY_GUARDIAN_PIN)
            .apply()
    }

    fun removeGuardianPin(pin: String): Boolean {
        if (verifyPin(pin)) {
            prefs.edit()
                .remove(KEY_GUARDIAN_PIN_HASH)
                .remove(KEY_GUARDIAN_PIN_SALT)
                .remove(KEY_MAINTENANCE_EXPIRES)
                .apply()
            return true
        }
        return false
    }

    fun verifyPin(inputPin: String): Boolean {
        migrateLegacyPlaintextPin()
        val storedHash = prefs.getString(KEY_GUARDIAN_PIN_HASH, "") ?: ""
        if (storedHash.isEmpty()) return true
        // A 4-digit PIN falls to unlimited guessing: lock out for a minute after 5 wrong tries
        if (getPinLockoutRemainingSeconds() > 0) return false
        val salt = prefs.getString(KEY_GUARDIAN_PIN_SALT, "") ?: ""
        if (storedHash == hashPin(inputPin.trim(), salt)) {
            prefs.edit().remove(KEY_PIN_FAIL_COUNT).apply()
            return true
        }
        val fails = prefs.getInt(KEY_PIN_FAIL_COUNT, 0) + 1
        if (fails >= PIN_MAX_ATTEMPTS) {
            prefs.edit()
                .remove(KEY_PIN_FAIL_COUNT)
                .putLong(KEY_PIN_LOCKED_UNTIL, System.currentTimeMillis() + PIN_LOCKOUT_MS)
                .apply()
        } else {
            prefs.edit().putInt(KEY_PIN_FAIL_COUNT, fails).apply()
        }
        return false
    }

    fun getPinLockoutRemainingSeconds(): Long {
        val remainingMs = prefs.getLong(KEY_PIN_LOCKED_UNTIL, 0L) - System.currentTimeMillis()
        return if (remainingMs > 0) (remainingMs + 999) / 1000 else 0L
    }

    /**
     * When unlocked with PIN, grants maintenance mode for 5 minutes.
     */
    fun unlockMaintenance(minutes: Int = 5) {
        val expiresAt = System.currentTimeMillis() + (minutes * 60 * 1000L)
        prefs.edit().putLong(KEY_MAINTENANCE_EXPIRES, expiresAt).apply()
    }

    fun lockMaintenanceNow() {
        prefs.edit().remove(KEY_MAINTENANCE_EXPIRES).apply()
    }

    fun isMaintenanceModeActive(): Boolean {
        val expiresAt = prefs.getLong(KEY_MAINTENANCE_EXPIRES, 0L)
        return System.currentTimeMillis() < expiresAt
    }

    fun getRemainingMaintenanceSeconds(): Long {
        val expiresAt = prefs.getLong(KEY_MAINTENANCE_EXPIRES, 0L)
        val remaining = (expiresAt - System.currentTimeMillis()) / 1000L
        return remaining.coerceAtLeast(0L)
    }

    // ==========================================
    // SCROLL DISTANCE ACCUMULATOR
    // ==========================================

    /**
     * Adds vertical scroll distance in pixels.
     * Every screenHeight pixels scrolled accumulates to 1 full Reel unit.
     */
    @Synchronized
    fun addScrollPixels(pixels: Float, screenHeightPx: Int, packageName: String? = null): Float {
        checkAndPerformMidnightReset()
        if (screenHeightPx <= 0) return getDropPercentage(packageName = packageName)

        var currentAcc = inMemoryAccumulatedPx + pixels
        var reelsToAdd = 0

        while (currentAcc >= screenHeightPx) {
            currentAcc -= screenHeightPx
            reelsToAdd++
        }

        inMemoryAccumulatedPx = currentAcc
        inMemoryScrollCount += reelsToAdd

        if (reelsToAdd > 0) {
            saveHandler.removeCallbacks(saveRunnable)
            prefs.edit()
                .putFloat(KEY_ACCUMULATED_PX, currentAcc)
                .putInt(KEY_SCROLL_COUNT, inMemoryScrollCount)
                .apply()
            checkAndDispatchLimitAlert()
            syncTelemetryIfLinked()
        } else {
            scheduleDebouncedSave()
        }

        return getDropPercentage(screenHeightPx, packageName)
    }

    /**
     * Adds 1 full reel unit directly (e.g. when tapping "Next" on YouTube Shorts miniplayer).
     */
    @Synchronized
    fun addSingleScrollReel(screenHeightPx: Int = 0, packageName: String? = null): Float {
        checkAndPerformMidnightReset()
        inMemoryScrollCount += 1
        saveHandler.removeCallbacks(saveRunnable)
        prefs.edit()
            .putInt(KEY_SCROLL_COUNT, inMemoryScrollCount)
            .apply()
        checkAndDispatchLimitAlert()
        syncTelemetryIfLinked()
        return getDropPercentage(screenHeightPx, packageName)
    }

    fun getDropPercentage(screenHeightPx: Int = 0, packageName: String? = null): Float {
        if (packageName != null) {
            val canonicalPkg = if (packageName == PKG_FACEBOOK_LITE) PKG_FACEBOOK else packageName
            if (!isPackageMonitored(canonicalPkg)) {
                return 0f
            }
            val rule = getAppRule(canonicalPkg)

            // 1. Outside scheduled active hours -> curtain locked down completely!
            if (rule.scheduleEnabled && !rule.isWithinActiveHours()) {
                return 1.0f
            }

            // 2. Time-based mode
            if (rule.mode == AppRule.MODE_TIME) {
                val usedSeconds = getAppUsageSeconds(canonicalPkg)
                val totalAllowedSeconds = (rule.timeLimitMinutes.coerceAtLeast(1) * 60).toFloat()
                return (usedSeconds.toFloat() / totalAllowedSeconds).coerceIn(0f, 1f)
            }

            // 3. Reels mode with per-app limit
            val count = inMemoryScrollCount.coerceAtLeast(0)
            val max = (rule.reelLimit + bonusReelsToday).coerceAtLeast(1)
            val fractionOfCurrentReel = if (screenHeightPx > 0 && inMemoryAccumulatedPx > 0f) {
                inMemoryAccumulatedPx / screenHeightPx.toFloat()
            } else 0f
            val totalEffectiveReels = count.toFloat() + fractionOfCurrentReel
            return (totalEffectiveReels / max.toFloat()).coerceIn(0f, 1f)
        }

        val count = inMemoryScrollCount.coerceAtLeast(0)
        val max = (inMemoryMaxScrolls + bonusReelsToday).coerceAtLeast(1)

        val fractionOfCurrentReel = if (screenHeightPx > 0 && inMemoryAccumulatedPx > 0f) {
            inMemoryAccumulatedPx / screenHeightPx.toFloat()
        } else 0f

        val totalEffectiveReels = count.toFloat() + fractionOfCurrentReel
        return (totalEffectiveReels / max.toFloat()).coerceIn(0f, 1f)
    }


    private var lastTelemetrySyncTime = 0L

    fun syncTelemetryIfLinked(force: Boolean = false) {
        if (guardianLinkCode.isEmpty()) return
        val now = System.currentTimeMillis()
        if (!force && now - lastTelemetrySyncTime < 10_000L) return
        lastTelemetrySyncTime = now
        GuardianLinkManager.syncChildScrollTelemetry(context, inMemoryScrollCount, inMemoryMaxScrolls)
    }

    fun checkAndDispatchLimitAlert() {
        if (guardianLinkCode.isEmpty() && guardianAlertEndpoint.isEmpty()) return
        if (inMemoryScrollCount >= inMemoryMaxScrolls + bonusReelsToday) {
            val todayStr = getTodayDateString()
            val lastAlertDate = prefs.getString(KEY_LAST_LIMIT_ALERT_DATE, "") ?: ""
            if (lastAlertDate != todayStr) {
                prefs.edit().putString(KEY_LAST_LIMIT_ALERT_DATE, todayStr).apply()
                syncTelemetryIfLinked(force = true)
                GuardianAlertManager.sendAlert(
                    context,
                    GuardianAlertManager.EVENT_LIMIT_REACHED,
                    "$inMemoryScrollCount / $inMemoryMaxScrolls"
                )
            }
        }
    }

    fun isLimitReached(): Boolean {
        return dailyScrollCount >= effectiveDailyLimit
    }

    fun resetDailyCount() {
        inMemoryScrollCount = 0
        inMemoryAccumulatedPx = 0f
        saveHandler.removeCallbacks(saveRunnable)
        prefs.edit()
            .putInt(KEY_SCROLL_COUNT, 0)
            .putFloat(KEY_ACCUMULATED_PX, 0f)
            .apply()
        try {
            CatPurrSoundManager.getInstance(context).resetStages()
        } catch (_: Exception) {}
    }

    fun isPackageMonitored(packageName: String): Boolean {
        val canonical = if (packageName == PKG_FACEBOOK_LITE) PKG_FACEBOOK else packageName
        if (canonical != PKG_INSTAGRAM && canonical != PKG_YOUTUBE &&
            canonical != PKG_SNAPCHAT && canonical != PKG_FACEBOOK) {
            return false
        }
        val rule = getAppRule(canonical)
        return rule.isEnabled
    }

    // ==========================================
    // PER-APP RULES & TIME FOUNDATIONS
    // ==========================================

    data class AppRule(
        val packageName: String,
        val isEnabled: Boolean = true,
        val mode: String = MODE_REELS, // "reels" or "time"
        val reelLimit: Int = 25,
        val timeLimitMinutes: Int = 30,
        val scheduleEnabled: Boolean = false,
        val startHour: Int = 8,
        val startMinute: Int = 0,
        val endHour: Int = 22,
        val endMinute: Int = 0,
        val hideReelsButton: Boolean = false,
        val autoSkipAds: Boolean = true
    ) {
        companion object {
            const val MODE_REELS = "reels"
            const val MODE_TIME = "time"
        }

        fun isWithinActiveHours(now: Calendar = Calendar.getInstance()): Boolean {
            if (!scheduleEnabled) return true
            val currentMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
            val startMinutes = startHour * 60 + startMinute
            val endMinutes = endHour * 60 + endMinute

            return if (startMinutes <= endMinutes) {
                currentMinutes in startMinutes until endMinutes
            } else {
                // Overnight window (e.g. 21:00 to 07:00)
                currentMinutes >= startMinutes || currentMinutes < endMinutes
            }
        }
    }

    fun getAppUsageSeconds(packageName: String): Long {
        val canonical = if (packageName == PKG_FACEBOOK_LITE) PKG_FACEBOOK else packageName
        return appUsageSecondsMap.getOrPut(canonical) {
            prefs.getLong("usage_sec_$canonical", 0L)
        }
    }

    fun addAppUsageSeconds(packageName: String, seconds: Long = 1): Long {
        val canonical = if (packageName == PKG_FACEBOOK_LITE) PKG_FACEBOOK else packageName
        val current = getAppUsageSeconds(canonical) + seconds
        appUsageSecondsMap[canonical] = current
        prefs.edit().putLong("usage_sec_$canonical", current).apply()
        return current
    }

    fun resetAppUsage() {
        appUsageSecondsMap.clear()
        prefs.edit()
            .remove("usage_sec_$PKG_INSTAGRAM")
            .remove("usage_sec_$PKG_YOUTUBE")
            .remove("usage_sec_$PKG_SNAPCHAT")
            .remove("usage_sec_$PKG_FACEBOOK")
            .remove("usage_sec_$PKG_FACEBOOK_LITE")
            .apply()
    }

    fun getDefaultAppRule(packageName: String): AppRule {
        val canonical = if (packageName == PKG_FACEBOOK_LITE) PKG_FACEBOOK else packageName
        val isMonitored = when (canonical) {
            PKG_INSTAGRAM -> isInstagramMonitored
            PKG_YOUTUBE -> isYouTubeMonitored
            PKG_SNAPCHAT -> isSnapchatMonitored
            PKG_FACEBOOK -> isFacebookMonitored
            else -> false
        }
        return AppRule(
            packageName = canonical,
            isEnabled = isMonitored,
            mode = AppRule.MODE_REELS,
            reelLimit = maxDailyScrolls,
            timeLimitMinutes = 30,
            scheduleEnabled = false,
            startHour = 8,
            startMinute = 0,
            endHour = 22,
            endMinute = 0
        )
    }

    fun getAllAppRules(): Map<String, AppRule> {
        val jsonStr = prefs.getString(KEY_APP_RULES, null) ?: return defaultAllAppRules()
        return try {
            val obj = JSONObject(jsonStr)
            val map = mutableMapOf<String, AppRule>()
            val packages = listOf(PKG_INSTAGRAM, PKG_YOUTUBE, PKG_SNAPCHAT, PKG_FACEBOOK)
            for (pkg in packages) {
                if (obj.has(pkg)) {
                    val pObj = obj.getJSONObject(pkg)
                    map[pkg] = AppRule(
                        packageName = pkg,
                        isEnabled = pObj.optBoolean("isEnabled", true),
                        mode = pObj.optString("mode", AppRule.MODE_REELS),
                        reelLimit = pObj.optInt("reelLimit", maxDailyScrolls),
                        timeLimitMinutes = pObj.optInt("timeLimitMinutes", 30),
                        scheduleEnabled = pObj.optBoolean("scheduleEnabled", false),
                        startHour = pObj.optInt("startHour", 8),
                        startMinute = pObj.optInt("startMinute", 0),
                        endHour = pObj.optInt("endHour", 22),
                        endMinute = pObj.optInt("endMinute", 0),
                        hideReelsButton = pObj.optBoolean("hideReelsButton", false),
                        autoSkipAds = pObj.optBoolean("autoSkipAds", true)
                    )
                } else {
                    map[pkg] = getDefaultAppRule(pkg)
                }
            }
            map
        } catch (_: Exception) {
            defaultAllAppRules()
        }
    }

    private fun defaultAllAppRules(): Map<String, AppRule> {
        return listOf(PKG_INSTAGRAM, PKG_YOUTUBE, PKG_SNAPCHAT, PKG_FACEBOOK).associateWith {
            getDefaultAppRule(it)
        }
    }

    fun getAppRule(packageName: String): AppRule {
        val canonical = if (packageName == PKG_FACEBOOK_LITE) PKG_FACEBOOK else packageName
        val rules = getAllAppRules()
        return rules[canonical] ?: getDefaultAppRule(canonical)
    }

    fun saveAppRule(rule: AppRule) {
        val current = getAllAppRules().toMutableMap()
        current[rule.packageName] = rule
        saveAllAppRules(current)
    }

    fun serializeAppRules(rules: Map<String, AppRule>): String {
        val obj = JSONObject()
        for ((pkg, rule) in rules) {
            val rObj = JSONObject().apply {
                put("isEnabled", rule.isEnabled)
                put("mode", rule.mode)
                put("reelLimit", rule.reelLimit)
                put("timeLimitMinutes", rule.timeLimitMinutes)
                put("scheduleEnabled", rule.scheduleEnabled)
                put("startHour", rule.startHour)
                put("startMinute", rule.startMinute)
                put("endHour", rule.endHour)
                put("endMinute", rule.endMinute)
                put("hideReelsButton", rule.hideReelsButton)
                put("autoSkipAds", rule.autoSkipAds)
            }
            obj.put(pkg, rObj)
        }
        return obj.toString()
    }

    fun parseAppRules(jsonStr: String): Map<String, AppRule> {
        val map = defaultAllAppRules().toMutableMap()
        if (jsonStr.isEmpty()) return map
        try {
            val obj = JSONObject(jsonStr)
            val packages = listOf(PKG_INSTAGRAM, PKG_YOUTUBE, PKG_SNAPCHAT, PKG_FACEBOOK)
            for (pkg in packages) {
                if (obj.has(pkg)) {
                    val pObj = obj.getJSONObject(pkg)
                    map[pkg] = AppRule(
                        packageName = pkg,
                        isEnabled = pObj.optBoolean("isEnabled", true),
                        mode = pObj.optString("mode", AppRule.MODE_REELS),
                        reelLimit = pObj.optInt("reelLimit", maxDailyScrolls),
                        timeLimitMinutes = pObj.optInt("timeLimitMinutes", 30),
                        scheduleEnabled = pObj.optBoolean("scheduleEnabled", false),
                        startHour = pObj.optInt("startHour", 8),
                        startMinute = pObj.optInt("startMinute", 0),
                        endHour = pObj.optInt("endHour", 22),
                        endMinute = pObj.optInt("endMinute", 0),
                        hideReelsButton = pObj.optBoolean("hideReelsButton", false),
                        autoSkipAds = pObj.optBoolean("autoSkipAds", true)
                    )
                }
            }
        } catch (e: Exception) {
            Log.e("ScrollDataManager", "Failed to parse app rules JSON: ${e.message}")
        }
        return map
    }

    fun saveAllAppRules(rules: Map<String, AppRule>) {
        val jsonStr = serializeAppRules(rules)
        prefs.edit().putString(KEY_APP_RULES, jsonStr).apply()

        // Sync monitored booleans for compatibility
        rules[PKG_INSTAGRAM]?.let { isInstagramMonitored = it.isEnabled }
        rules[PKG_YOUTUBE]?.let { isYouTubeMonitored = it.isEnabled }
        rules[PKG_SNAPCHAT]?.let { isSnapchatMonitored = it.isEnabled }
        rules[PKG_FACEBOOK]?.let { isFacebookMonitored = it.isEnabled }
    }

    fun exportAppRulesJson(): String {
        return prefs.getString(KEY_APP_RULES, "") ?: ""
    }

    fun importAppRulesJson(jsonStr: String) {
        if (jsonStr.isEmpty()) return
        val map = parseAppRules(jsonStr)
        if (map.isNotEmpty()) {
            saveAllAppRules(map)
        }
    }

    data class DailyHistoryItem(
        val dateString: String,
        val displayDate: String,
        val dayOfWeek: String,
        val count: Int,
        val limit: Int,
        val isToday: Boolean = false
    ) {
        val isOverLimit: Boolean get() = count >= limit
        val percentage: Float get() = if (limit > 0) (count.toFloat() / limit).coerceIn(0f, 1f) else 0f
    }

    private fun recordHistoryEntry(date: String, count: Int, limit: Int) {
        try {
            val jsonStr = prefs.getString(KEY_DAILY_HISTORY, "{}") ?: "{}"
            val jsonObj = JSONObject(jsonStr)
            val entryObj = JSONObject().apply {
                put("count", count)
                put("limit", limit)
            }
            jsonObj.put(date, entryObj)
            // Rewritten every 500ms while scrolling, so keep it bounded (UI shows at most 14 days)
            val cutoff = dateFormat.format(Date(System.currentTimeMillis() - HISTORY_RETENTION_DAYS * 86_400_000L))
            jsonObj.keys().asSequence().filter { it < cutoff }.toList().forEach { jsonObj.remove(it) }
            prefs.edit().putString(KEY_DAILY_HISTORY, jsonObj.toString()).apply()
        } catch (e: Exception) {
            Log.e("ScrollDataManager", "Error saving daily history: ${e.message}")
        }
    }

    fun getDailyHistory(daysToFetch: Int = 14): List<DailyHistoryItem> {
        checkAndPerformMidnightReset()
        val todayStr = getTodayDateString()
        recordHistoryEntry(todayStr, inMemoryScrollCount.coerceAtLeast(0), maxDailyScrolls)

        val jsonStr = prefs.getString(KEY_DAILY_HISTORY, "{}") ?: "{}"
        val jsonObj = try { JSONObject(jsonStr) } catch (_: Exception) { JSONObject() }

        val result = mutableListOf<DailyHistoryItem>()
        val calendar = Calendar.getInstance()
        val displayFormat = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
        val dayOfWeekFormat = SimpleDateFormat("EEEE", Locale.getDefault())

        for (i in 0 until daysToFetch) {
            val date = calendar.time
            val dStr = dateFormat.format(date)
            val isToday = (i == 0)
            val displayDate = when (i) {
                0 -> "Today"
                1 -> "Yesterday"
                else -> displayFormat.format(date)
            }
            val dayOfWeek = if (isToday) "Today" else dayOfWeekFormat.format(date)

            var count = 0
            var limit = maxDailyScrolls

            if (jsonObj.has(dStr)) {
                val dayObj = jsonObj.getJSONObject(dStr)
                count = dayObj.optInt("count", 0)
                limit = dayObj.optInt("limit", maxDailyScrolls)
            } else if (isToday) {
                count = inMemoryScrollCount.coerceAtLeast(0)
                limit = maxDailyScrolls
            }

            result.add(
                DailyHistoryItem(
                    dateString = dStr,
                    displayDate = displayDate,
                    dayOfWeek = dayOfWeek,
                    count = count,
                    limit = limit,
                    isToday = isToday
                )
            )

            calendar.add(Calendar.DAY_OF_YEAR, -1)
        }
        return result
    }


    fun getUiTheme(): String {
        val theme = prefs.getString(KEY_UI_THEME, UI_THEME_LIGHT) ?: UI_THEME_LIGHT
        if (theme == UI_THEME_PIXEL) return UI_THEME_DARK
        return theme
    }

    fun setUiTheme(theme: String) {
        prefs.edit().putString(KEY_UI_THEME, theme).apply()
    }
}