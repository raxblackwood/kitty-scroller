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
import com.antiscroller.kitty.widget.ClawseWidgetProvider

/**
 * Manages daily scroll distance, limits, target apps, kitty themes,
 * automatic midnight resets, and Parent / Accountability Partner Security PIN control.
 */
class ScrollDataManager(private val context: Context) {

    data class CachedPairedChild(
        val code: String,
        val deviceName: String,
        val todayScrollCount: Int,
        val dailyLimit: Int,
        val isReelsAllowed: Boolean,
        val isOffline: Boolean
    )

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

    // Posted, never called inline: the first call can happen inside the constructor (midnight reset).
    private val widgetRefresh = Runnable { ClawseWidgetProvider.refresh(context) }

    private fun notifyWidget() {
        saveHandler.removeCallbacks(widgetRefresh)
        saveHandler.post(widgetRefresh)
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
        private const val KEY_STRICT_MODE = "strict_mode_enabled"
        private const val KEY_STRICT_MODE_OFFERED = "strict_mode_offered"

        /** Strict Mode lets Clawse be removed only from 5:50 to 6:00 AM. */
        private const val UNINSTALL_WINDOW_START = 5 * 60 + 50
        private const val UNINSTALL_WINDOW_END = 6 * 60

        fun isUninstallWindowOpen(minuteOfDay: Int): Boolean = minuteOfDay in UNINSTALL_WINDOW_START until UNINSTALL_WINDOW_END

        fun isUninstallWindowOpen(): Boolean {
            val now = java.util.Calendar.getInstance()
            return isUninstallWindowOpen(now.get(java.util.Calendar.HOUR_OF_DAY) * 60 + now.get(java.util.Calendar.MINUTE))
        }


        // Anti-Impulse Cooling-Off Keys
        private const val KEY_PENDING_MAX_SCROLLS = "pending_max_scrolls"
        private const val KEY_PENDING_DISABLE_INSTA = "pending_disable_insta"
        private const val KEY_PENDING_DISABLE_YOUTUBE = "pending_disable_youtube"
        private const val KEY_PENDING_DISABLE_SNAPCHAT = "pending_disable_snapchat"
        private const val KEY_PENDING_DISABLE_FACEBOOK = "pending_disable_facebook"

        // Flip to true to re-enable paid Guardian Mode, 1-host limit, and Unlimited upgrade pop-up.
        const val GUARDIAN_PAYWALL_ENABLED = false

        // Play Store In-App Purchases & Parental Subscriptions
        private const val KEY_COSMETIC_PACK_UNLOCKED = "cosmetic_pack_unlocked"
        private const val KEY_PARENTAL_SUBSCRIBED = "parental_control_subscribed"
        private const val KEY_PARENTAL_UNLIMITED = "parental_unlimited_subscribed"
        private const val KEY_ACCOUNT_COSMETIC_UNLOCKED = "account_cosmetic_pack_unlocked"
        private const val KEY_ACCOUNT_PARENTAL_SUBSCRIBED = "account_parental_subscribed"
        private const val KEY_ACCOUNT_PARENTAL_UNLIMITED = "account_parental_unlimited"
        private const val KEY_PROMO_KEY = "promo_key"
        private const val KEY_LAST_PAYWALL_PROMPT_TS = "last_paywall_prompt_ts"
        private const val KEY_HAS_SKIPPED_FIRST_PAYWALL = "has_skipped_first_paywall"
        private const val KEY_CHILD_MODE_ENABLED = "child_mode_enabled"
        private const val KEY_GUARDIAN_ENDPOINT = "guardian_alert_endpoint"
        private const val KEY_CHILD_DEVICE_NAME = "child_device_name"
        private const val KEY_ACCOUNT_DISPLAY_NAME = "account_display_name"
        private const val KEY_LAST_HEARTBEAT_TS = "last_heartbeat_timestamp"
        private const val KEY_GUARDIAN_LINK_CODE = "guardian_link_code"
        private const val KEY_LAST_GUARDIAN_RESET_AT = "last_guardian_reset_at"
        private const val KEY_GUARDIAN_MODE_CODES = "guardian_mode_link_codes"
        private const val KEY_LAST_LIMIT_ALERT_DATE = "last_limit_alert_date"
        private const val KEY_APP_RULES = "app_limit_rules_json"
        private const val KEY_HIDE_REELS_BUTTON = "hide_reels_button_enabled"
        private const val KEY_PENDING_DISABLE_HIDE_REELS = "pending_disable_hide_reels"
        private const val KEY_PENDING_DISABLE_HIDE_REELS_AT = "pending_disable_hide_reels_at"
        private const val KEY_AUTO_SKIP_ADS = "auto_skip_ads_enabled"
        private const val KEY_GUARDIAN_HOLIDAY_PASS = "guardian_holiday_pass_active"
        private const val KEY_JSON_HOLIDAY_PASS = "_holidayPass"
        private const val KEY_JSON_GUARDIAN_PIN_HASH = "_guardianPinHash"
        private const val KEY_JSON_GUARDIAN_PIN_SALT = "_guardianPinSalt"
        private const val KEY_CACHED_PAIRED_CHILD = "cached_paired_child_json"

        const val THEME_GINGER = "ginger"
        const val THEME_TABBY = "tabby"
        const val THEME_ROLEX = "rolex"
        const val THEME_SALMON = "salmon"
        const val THEME_KATRINA = "katrina"
        const val THEME_TONI = "toni"
        const val THEME_CYPHER = "cypher"

        // Overall App UI Theme (Soft Clay White default vs Pearl Light/Dark & legacy themes)
        const val UI_THEME_SOFT_CLAY = "soft_clay"
        /** Legacy value from the first Clawse build: follows the phone's dark mode. */
        const val UI_THEME_CALM = "calm"
        const val UI_THEME_CALM_LIGHT = "calm_light"
        const val UI_THEME_CALM_DARK = "calm_dark"
        const val UI_THEME_LIGHT = "light"
        const val UI_THEME_DARK = "dark"
        const val UI_THEME_PIXEL = "pixel"
        private const val KEY_UI_THEME = "key_ui_theme_mode"

        /** True when Soft Clay White (Light-only) theme is active. */
        fun isSoftClay(theme: String): Boolean = theme == UI_THEME_SOFT_CLAY

        /** Both Pearl themes share the calm layouts and colours; only day or night differs. */
        fun isCalm(theme: String): Boolean = theme == UI_THEME_CALM_LIGHT || theme == UI_THEME_CALM_DARK

        /** The theme to show for a stored choice. Unset defaults to Soft Clay (Light-only); "calm" follows the phone; "pixel" is 8-Bit Arcade. */
        fun resolveUiTheme(stored: String?, systemDark: Boolean): String = when (stored) {
            null, UI_THEME_SOFT_CLAY -> UI_THEME_SOFT_CLAY
            UI_THEME_CALM -> if (systemDark) UI_THEME_CALM_DARK else UI_THEME_CALM_LIGHT
            UI_THEME_PIXEL -> UI_THEME_DARK
            else -> stored
        }

        // Backward compatibility mappings
        const val THEME_ORANGE = "orange"
        const val THEME_BLACK = "black"

        const val DEFAULT_MAX_SCROLLS = 25
        private const val HISTORY_RETENTION_DAYS = 60
        private const val KEY_PIN_FAIL_COUNT = "guardian_pin_fail_count"
        private const val KEY_PIN_LOCKED_UNTIL = "guardian_pin_locked_until"
        private const val PIN_MAX_ATTEMPTS = 5
        private const val PIN_LOCKOUT_MS = 60_000L
        private const val PIN_LOCKOUT_MAX_MS = 24 * 60 * 60_000L
        private const val KEY_PIN_LOCKOUT_COUNT = "guardian_pin_lockout_count"
        private const val KEY_SHIELD_OFF_REPORTED = "guardian_shield_off_reported"
        private const val KEY_INSTANT_OFF_GRACE = "new_apps_instant_off_grace"
        // Apps added in 1.0.84; the first time each is switched off it skips the 24h cooling-off,
        // so nobody is stuck for a day on an app they were auto-enrolled into by the update.
        private val INSTANT_OFF_SEED = setOf(PKG_TIKTOK, PKG_REDDIT, PKG_X, PKG_BROWSERS, PKG_GAMES)

        /** 1 min, then doubling per lockout up to a day: guessing a 4-digit PIN stops being practical. */
        fun pinLockoutMs(previousLockouts: Int): Long =
            (PIN_LOCKOUT_MS shl previousLockouts.coerceIn(0, 20)).coerceAtMost(PIN_LOCKOUT_MAX_MS)
        const val PKG_INSTAGRAM = "com.instagram.android"
        const val PKG_YOUTUBE = "com.google.android.youtube"
        const val PKG_SNAPCHAT = "com.snapchat.android"
        const val PKG_FACEBOOK = "com.facebook.katana"
        const val PKG_FACEBOOK_LITE = "com.facebook.lite"
        const val PKG_TIKTOK = "com.zhiliaoapp.musically"
        const val PKG_REDDIT = "com.reddit.frontpage"
        const val PKG_X = "com.twitter.android"
        /** Pseudo package: every browser in [ShortForm.BROWSER_URL_BARS] shares this one rule. */
        const val PKG_BROWSERS = "browsers"
        /** Pseudo package: every installed Android game (`CATEGORY_GAME` / `FLAG_IS_GAME`) shares this one rule. */
        const val PKG_GAMES = "games"

        /** Every app (or app group) Clawse can curtain, in display order. */
        val MONITORED_APPS = listOf(PKG_INSTAGRAM, PKG_YOUTUBE, PKG_SNAPCHAT, PKG_FACEBOOK, PKG_TIKTOK, PKG_REDDIT, PKG_X, PKG_BROWSERS, PKG_GAMES)

        val APP_NAMES = mapOf(
            PKG_INSTAGRAM to "Instagram", PKG_YOUTUBE to "YouTube", PKG_SNAPCHAT to "Snapchat",
            PKG_FACEBOOK to "Facebook", PKG_TIKTOK to "TikTok", PKG_REDDIT to "Reddit",
            PKG_X to "X", PKG_BROWSERS to "Browsers", PKG_GAMES to "Games"
        )

        private val GAME_PACKAGE_PREFIXES = listOf(
            "com.roblox.", "com.supercell.", "com.dts.freefire", "com.tencent.ig",
            "com.pubg.", "com.mojang.minecraft", "com.garena.", "com.mobile.legends",
            "com.miHoYo.", "com.activision.callofduty", "com.kiloo.subwaysurf",
            "com.king.candycrush", "com.ea.game.", "com.gameloft.", "com.riotgames.",
            "com.epicgames.", "com.innersloth.", "com.nianticlabs.", "com.miniclip.", "com.playrix."
        )

        fun isKnownGamePackage(packageName: String): Boolean =
            GAME_PACKAGE_PREFIXES.any { packageName.startsWith(it) }

        fun effectiveGameLimitSeconds(baseMinutes: Int, graceBonusSec: Long, debtSec: Long): Long {
            if (baseMinutes <= 0) return 0L
            return (baseMinutes * 60L + graceBonusSec - debtSec).coerceAtLeast(0L)
        }

        /**
         * Time-bound games never show a partial curtain mid-game:
         * returns `0f` while time remains and `1f` (full-screen lock) once time runs out or cap is 0.
         */
        fun gamesDropPercentage(usedSeconds: Long, limitMinutes: Int, graceBonusSec: Long = 0L, debtSec: Long = 0L): Float {
            val effectiveSec = effectiveGameLimitSeconds(limitMinutes, graceBonusSec, debtSec)
            if (effectiveSec <= 0L) return 1.0f
            return if (usedSeconds >= effectiveSec) 1.0f else 0f
        }

        private val PACKAGE_ALIASES = mapOf(
            PKG_FACEBOOK_LITE to PKG_FACEBOOK,
            "com.ss.android.ugc.trill" to PKG_TIKTOK,       // TikTok in Asia
            "com.zhiliaoapp.musically.go" to PKG_TIKTOK,    // TikTok Lite
            "com.ss.android.ugc.tiktok.lite" to PKG_TIKTOK
        ) + ShortForm.BROWSER_URL_BARS.keys.associateWith { PKG_BROWSERS }

        /** Maps app variants (Lite builds, regional builds, each browser) to the rule they share. */
        fun canonicalPackage(packageName: String): String = PACKAGE_ALIASES[packageName] ?: packageName

        private const val KEY_DOWNTIMES = "downtime_windows_json"
        private const val KEY_STREAK_CURRENT = "streak_current_days"
        private const val KEY_STREAK_BEST = "streak_best_days"
        private const val KEY_LIMIT_HIT_TODAY = "limit_hit_today"
        private const val KEY_LOAN_THEME = "loaned_theme"
        private const val KEY_LOAN_EXPIRES = "loaned_theme_expires_ts"
        private const val KEY_LOAN_PREV_THEME = "loaned_theme_previous"
        private const val KEY_LOAN_NEXT_INDEX = "loaned_theme_next_index"
        private const val KEY_UNLOCKED_STREAK_THEMES = "unlocked_streak_themes"
        private const val KEY_LAST_STREAK_UNLOCK_THEME = "last_streak_unlock_theme"
        private const val KEY_GAME_GRACE_DATE = "game_grace_used_date"
        private const val KEY_GAME_GRACE_BONUS_SEC = "game_grace_bonus_seconds"
        private const val KEY_GAME_DEBT_TODAY_SEC = "game_debt_today_seconds"
        private const val KEY_GAME_DEBT_TOMORROW_SEC = "game_debt_tomorrow_seconds"
        const val LOAN_DAYS = 7
        const val GAME_GRACE_MINUTES = 10
        const val STREAK_DAYS_FOR_SKIN = 15
        const val STREAK_MAX_REELS = 15
        const val STREAK_MAX_GAME_MINUTES = 15
        /** Premium cats unlockable by 15-day streaks, in order. */
        val LOANABLE_THEMES = listOf(THEME_TABBY, THEME_ROLEX, THEME_SALMON, THEME_KATRINA, THEME_TONI, THEME_CYPHER)

        /** True when a day stayed strictly under 15 reels and 15 minutes of gameplay. */
        fun isCleanStreakDay(reelsCount: Int, gameUsageSeconds: Long): Boolean =
            reelsCount < STREAK_MAX_REELS && gameUsageSeconds < STREAK_MAX_GAME_MINUTES * 60L

        /** Every 15 clean days in a row permanently unlocks a locked skin. */
        fun isStreakMilestone(days: Int): Boolean = days > 0 && days % STREAK_DAYS_FOR_SKIN == 0

        /** Streak after midnight closes [lastDay]: gap days with no data count as clean. */
        fun nextStreak(current: Int, lastDayHitLimit: Boolean, gapDays: Int): Int =
            (if (lastDayHitLimit) 0 else current + 1) + gapDays.coerceAtLeast(0)

        fun parseGuardianHolidayPass(appLimitsJson: String?): Boolean {
            if (appLimitsJson.isNullOrBlank()) return false
            return try {
                JSONObject(appLimitsJson).optBoolean(KEY_JSON_HOLIDAY_PASS, false)
            } catch (_: Exception) {
                false
            }
        }

        fun parseGuardianPinSync(appLimitsJson: String?): Pair<String, String>? {
            if (appLimitsJson.isNullOrBlank()) return null
            return try {
                val obj = JSONObject(appLimitsJson)
                val hash = obj.optString(KEY_JSON_GUARDIAN_PIN_HASH, "").trim()
                val salt = obj.optString(KEY_JSON_GUARDIAN_PIN_SALT, "").trim()
                if (hash.isNotEmpty() && salt.isNotEmpty()) hash to salt else null
            } catch (_: Exception) {
                null
            }
        }

        fun hasAppRules(appLimitsJson: String?): Boolean {
            if (appLimitsJson.isNullOrBlank()) return false
            return try {
                val obj = JSONObject(appLimitsJson)
                MONITORED_APPS.any { obj.has(it) }
            } catch (_: Exception) {
                false
            }
        }

        fun mergeGuardianMeta(
            baseRulesJson: String,
            existingRemoteJson: String? = null,
            holidayPass: Boolean? = null,
            pinHash: String? = null,
            pinSalt: String? = null
        ): String {
            val seed = when {
                baseRulesJson.isNotBlank() -> baseRulesJson
                !existingRemoteJson.isNullOrBlank() -> existingRemoteJson
                else -> "{}"
            }
            val obj = try { JSONObject(seed) } catch (_: Exception) { JSONObject() }
            val existingObj = try {
                if (!existingRemoteJson.isNullOrBlank()) JSONObject(existingRemoteJson) else null
            } catch (_: Exception) { null }

            val resolvedHoliday = holidayPass
                ?: if (obj.has(KEY_JSON_HOLIDAY_PASS)) obj.optBoolean(KEY_JSON_HOLIDAY_PASS, false)
                else existingObj?.optBoolean(KEY_JSON_HOLIDAY_PASS, false) ?: false
            if (resolvedHoliday || obj.has(KEY_JSON_HOLIDAY_PASS) || existingObj?.has(KEY_JSON_HOLIDAY_PASS) == true) {
                obj.put(KEY_JSON_HOLIDAY_PASS, resolvedHoliday)
            }

            val resolvedHash = pinHash ?: obj.optString(KEY_JSON_GUARDIAN_PIN_HASH, "").ifBlank {
                existingObj?.optString(KEY_JSON_GUARDIAN_PIN_HASH, "").orEmpty()
            }
            val resolvedSalt = pinSalt ?: obj.optString(KEY_JSON_GUARDIAN_PIN_SALT, "").ifBlank {
                existingObj?.optString(KEY_JSON_GUARDIAN_PIN_SALT, "").orEmpty()
            }
            if (resolvedHash.isNotEmpty() && resolvedSalt.isNotEmpty()) {
                obj.put(KEY_JSON_GUARDIAN_PIN_HASH, resolvedHash)
                obj.put(KEY_JSON_GUARDIAN_PIN_SALT, resolvedSalt)
            }
            return obj.toString()
        }

        fun withGuardianHolidayPass(appLimitsJson: String?, fallbackJson: String, allowed: Boolean): String =
            mergeGuardianMeta(
                baseRulesJson = if (!appLimitsJson.isNullOrBlank()) appLimitsJson else fallbackJson,
                existingRemoteJson = appLimitsJson ?: fallbackJson,
                holidayPass = allowed
            )

        fun parseCachedPairedChild(raw: String?): CachedPairedChild? {
            if (raw.isNullOrBlank()) return null
            return try {
                val obj = JSONObject(raw)
                val code = obj.optString("code", "").trim()
                if (code.isEmpty()) return null
                CachedPairedChild(
                    code = code,
                    deviceName = obj.optString("deviceName", ""),
                    todayScrollCount = obj.optInt("todayScrollCount", 0),
                    dailyLimit = obj.optInt("dailyLimit", 0),
                    isReelsAllowed = obj.optBoolean("isReelsAllowed", false),
                    isOffline = obj.optBoolean("isOffline", false)
                )
            } catch (_: Exception) {
                null
            }
        }

        fun encodeCachedPairedChild(cached: CachedPairedChild): String = JSONObject().apply {
            put("code", cached.code)
            put("deviceName", cached.deviceName)
            put("todayScrollCount", cached.todayScrollCount)
            put("dailyLimit", cached.dailyLimit)
            put("isReelsAllowed", cached.isReelsAllowed)
            put("isOffline", cached.isOffline)
        }.toString()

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

    private fun getTodayDateString(): String = dateFormat.format(Date())

    /**
     * Checks if a new day has arrived. If so, automatically resets daily scroll count to 0
     * and applies any scheduled anti-impulse cooling-off adjustments.
     */
    fun checkAndPerformMidnightReset(): Boolean {
        val today = getTodayDateString()
        val lastDate = prefs.getString(KEY_LAST_DATE, "") ?: ""
        // Clock moved backwards: not a new day. Otherwise setting the date back and forth reset the
        // count and earned a streak day on every hop.
        if (lastDate.isNotEmpty() && today < lastDate) return false
        if (today != lastDate) {
            if (lastDate.isNotEmpty()) {
                val prevCount = prefs.getInt(KEY_SCROLL_COUNT, 0)
                val prevLimit = prefs.getInt(KEY_MAX_SCROLLS, DEFAULT_MAX_SCROLLS)
                val prevGameSeconds = getAppUsageSeconds(PKG_GAMES)
                recordHistoryEntry(lastDate, prevCount, prevLimit)
                closeStreakDay(lastDate, today, prevCount, prevGameSeconds)
            }
            inMemoryScrollCount = 0
            inMemoryAccumulatedPx = 0f
            val editor = prefs.edit()
                .putString(KEY_LAST_DATE, today)
                .putInt(KEY_SCROLL_COUNT, 0)
                .putFloat(KEY_ACCUMULATED_PX, 0f)
                .putLong(KEY_GAME_GRACE_BONUS_SEC, 0L)
                .putLong(KEY_GAME_DEBT_TODAY_SEC, prefs.getLong(KEY_GAME_DEBT_TOMORROW_SEC, 0L))
                .putLong(KEY_GAME_DEBT_TOMORROW_SEC, 0L)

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
            for (pkg in MONITORED_APPS) {
                val key = pendingDisableKey(pkg)
                if (!prefs.getBoolean(key, false)) continue
                editor.remove(key)
                legacyTargetKey(pkg)?.let { editor.putBoolean(it, false) }
                currentRules[pkg] = (currentRules[pkg] ?: getDefaultAppRule(pkg)).copy(isEnabled = false)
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
            editor.putString(KEY_DOWNTIMES, serializeDowntimes(downtimes.filterNot { it.removeAtMidnight }))

            editor.apply()
            resetAppUsage()
            notifyWidget()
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
            val clamped = value.coerceAtLeast(5) // same floor the change-limit dialog enforces
            inMemoryMaxScrolls = clamped
            prefs.edit().putInt(KEY_MAX_SCROLLS, clamped).apply()
        }

    /** The cap actually enforced today. */
    val effectiveDailyLimit: Int
        get() = maxDailyScrolls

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
        val canonical = canonicalPackage(packageName)
        // Only the original four have a tab button to mask; TikTok is all video and the rest have none.
        if (canonical !in MONITORED_APPS.take(4)) return false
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

    /** Reddit / X: count scrolling anywhere in the feed (app and site), not just the full-screen video player. */
    fun isWholeFeedEnabled(pkg: String): Boolean = prefs.getBoolean("whole_feed_${canonicalPackage(pkg)}", false)

    fun setWholeFeedEnabled(pkg: String, enabled: Boolean) =
        prefs.edit().putBoolean("whole_feed_${canonicalPackage(pkg)}", enabled).apply()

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

    /** Self-chosen lock: uninstall, force stop and admin removal only open 5:50-6:00 AM. */
    var isStrictModeEnabled: Boolean
        get() = prefs.getBoolean(KEY_STRICT_MODE, false)
        set(value) = prefs.edit().putBoolean(KEY_STRICT_MODE, value).apply()

    /** Set once the first-setup Strict Mode offer has been shown, so it never nags again. */
    var isStrictModeOffered: Boolean
        get() = prefs.getBoolean(KEY_STRICT_MODE_OFFERED, false)
        set(value) = prefs.edit().putBoolean(KEY_STRICT_MODE_OFFERED, value).apply()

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

    private fun pendingDisableKey(canonical: String): String = when (canonical) {
        PKG_INSTAGRAM -> KEY_PENDING_DISABLE_INSTA
        PKG_YOUTUBE -> KEY_PENDING_DISABLE_YOUTUBE
        PKG_SNAPCHAT -> KEY_PENDING_DISABLE_SNAPCHAT
        PKG_FACEBOOK -> KEY_PENDING_DISABLE_FACEBOOK
        else -> "pending_disable_$canonical"
    }

    /** The pre-rules on/off flag the original four apps still mirror; newer apps live only in their rule. */
    private fun legacyTargetKey(canonical: String): String? = when (canonical) {
        PKG_INSTAGRAM -> KEY_TARGET_INSTA
        PKG_YOUTUBE -> KEY_TARGET_YOUTUBE
        PKG_SNAPCHAT -> KEY_TARGET_SNAPCHAT
        PKG_FACEBOOK -> KEY_TARGET_FACEBOOK
        else -> null
    }

    fun isAppPendingDisable(packageName: String): Boolean =
        prefs.getBoolean(pendingDisableKey(canonicalPackage(packageName)), false)

    fun setAppPendingDisable(packageName: String, pending: Boolean) {
        prefs.edit().putBoolean(pendingDisableKey(canonicalPackage(packageName)), pending).apply()
    }

    private val gamePackageCache = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    fun isGamePackage(packageName: String): Boolean {
        if (packageName == PKG_GAMES) return true
        if (packageName == context.packageName || PACKAGE_ALIASES.containsKey(packageName)) return false
        return gamePackageCache.getOrPut(packageName) {
            if (isKnownGamePackage(packageName)) return@getOrPut true
            try {
                val info = context.packageManager.getApplicationInfo(packageName, 0)
                info.category == android.content.pm.ApplicationInfo.CATEGORY_GAME ||
                    (info.flags and android.content.pm.ApplicationInfo.FLAG_IS_GAME) != 0
            } catch (_: Exception) {
                false
            }
        }
    }

    fun resolveCanonicalPackage(packageName: String): String {
        val aliased = canonicalPackage(packageName)
        if (aliased != packageName) return aliased
        return if (aliased !in MONITORED_APPS && isGamePackage(aliased)) PKG_GAMES else aliased
    }

    fun setAppMonitoredImmediate(packageName: String, enabled: Boolean) {
        val canonical = resolveCanonicalPackage(packageName)
        legacyTargetKey(canonical)?.let { prefs.edit().putBoolean(it, enabled).apply() }
        val rule = (getAllAppRules()[canonical] ?: getDefaultAppRule(canonical)).copy(isEnabled = enabled)
        saveAppRule(rule)
        setAppPendingDisable(canonical, false)
    }

    var kittyTheme: String
        get() {
            val stored = prefs.getString(KEY_KITTY_THEME, THEME_GINGER) ?: THEME_GINGER
            // A lent cat goes back when its loan ends; return to the cat the user had before it.
            val saved = if (stored.equals(prefs.getString(KEY_LOAN_THEME, null), ignoreCase = true) && !isThemeUnlocked(stored)) {
                prefs.getString(KEY_LOAN_PREV_THEME, THEME_GINGER) ?: THEME_GINGER
            } else stored
            return when (saved.lowercase()) {
                THEME_BLACK, THEME_TABBY -> THEME_TABBY
                THEME_ROLEX -> THEME_ROLEX
                THEME_SALMON -> THEME_SALMON
                THEME_KATRINA -> THEME_KATRINA
                THEME_TONI -> THEME_TONI
                THEME_CYPHER -> THEME_CYPHER
                else -> THEME_GINGER
            }
        }
        set(value) {
            prefs.edit().putString(KEY_KITTY_THEME, value).apply()
            notifyWidget()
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
        get() = prefs.getBoolean(KEY_COSMETIC_PACK_UNLOCKED, false) ||
            prefs.getBoolean(KEY_ACCOUNT_COSMETIC_UNLOCKED, false) ||
            isPromoUnlocked
        set(value) {
            prefs.edit().putBoolean(KEY_COSMETIC_PACK_UNLOCKED, value).apply()
        }

    val unlockedStreakThemes: Set<String>
        get() = prefs.getStringSet(KEY_UNLOCKED_STREAK_THEMES, emptySet())?.toSet() ?: emptySet()

    val lastStreakUnlockedTheme: String?
        get() = prefs.getString(KEY_LAST_STREAK_UNLOCK_THEME, null)?.takeIf { it.isNotBlank() }

    fun isThemeUnlocked(theme: String): Boolean {
        val lower = theme.lowercase()
        return when (lower) {
            THEME_GINGER, THEME_ORANGE -> true
            else -> isCosmeticPackUnlocked ||
                lower in unlockedStreakThemes.map { it.lowercase() } ||
                lower.equals(loanedTheme, ignoreCase = true)
        }
    }

    /** Raw stored paid Guardian entitlement (ignores [GUARDIAN_PAYWALL_ENABLED]). */
    val hasPaidParentalSubscription: Boolean
        get() = prefs.getBoolean(KEY_PARENTAL_SUBSCRIBED, false) ||
            prefs.getBoolean(KEY_ACCOUNT_PARENTAL_SUBSCRIBED, false) ||
            hasPaidParentalUnlimited ||
            isPromoUnlocked

    /** Raw stored paid Unlimited hosts entitlement (ignores [GUARDIAN_PAYWALL_ENABLED]). */
    val hasPaidParentalUnlimited: Boolean
        get() = prefs.getBoolean(KEY_PARENTAL_UNLIMITED, false) ||
            prefs.getBoolean(KEY_ACCOUNT_PARENTAL_UNLIMITED, false) ||
            isPromoUnlocked

    var isParentalSubscribed: Boolean
        get() = !GUARDIAN_PAYWALL_ENABLED || hasPaidParentalSubscription
        set(value) {
            prefs.edit().putBoolean(KEY_PARENTAL_SUBSCRIBED, value).apply()
        }

    var isParentalUnlimited: Boolean
        get() = !GUARDIAN_PAYWALL_ENABLED || hasPaidParentalUnlimited
        set(value) {
            prefs.edit().putBoolean(KEY_PARENTAL_UNLIMITED, value).apply()
        }

    fun setAccountEntitlements(cosmetic: Boolean, parental: Boolean, unlimited: Boolean) {
        prefs.edit()
            .putBoolean(KEY_ACCOUNT_COSMETIC_UNLOCKED, cosmetic)
            .putBoolean(KEY_ACCOUNT_PARENTAL_SUBSCRIBED, parental || unlimited)
            .putBoolean(KEY_ACCOUNT_PARENTAL_UNLIMITED, unlimited)
            .apply()
    }

    fun clearAccountEntitlements() {
        prefs.edit()
            .remove(KEY_ACCOUNT_COSMETIC_UNLOCKED)
            .remove(KEY_ACCOUNT_PARENTAL_SUBSCRIBED)
            .remove(KEY_ACCOUNT_PARENTAL_UNLIMITED)
            .apply()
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

    /** True once the user's very first app launch has passed without showing the unprompted paywall. */
    var hasSkippedFirstPaywallPrompt: Boolean
        get() = prefs.getBoolean(KEY_HAS_SKIPPED_FIRST_PAYWALL, false)
        set(value) = prefs.edit().putBoolean(KEY_HAS_SKIPPED_FIRST_PAYWALL, value).apply()

    var isChildModeEnabled: Boolean
        get() = prefs.getBoolean(KEY_CHILD_MODE_ENABLED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_CHILD_MODE_ENABLED, value).apply()
        }

    var isGuardianHolidayPassActive: Boolean
        get() = prefs.getBoolean(KEY_GUARDIAN_HOLIDAY_PASS, false)
        set(value) {
            prefs.edit().putBoolean(KEY_GUARDIAN_HOLIDAY_PASS, value).apply()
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

    var accountDisplayName: String
        get() = prefs.getString(KEY_ACCOUNT_DISPLAY_NAME, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_ACCOUNT_DISPLAY_NAME, value.trim()).apply()
        }

    var lastHeartbeatTimestamp: Long
        get() = prefs.getLong(KEY_LAST_HEARTBEAT_TS, 0L)
        set(value) {
            prefs.edit().putLong(KEY_LAST_HEARTBEAT_TS, value).apply()
        }

    /** Firebase pairing code linking this child phone to a guardian phone (empty if not paired). */
    /** Server time of the last guardian "reset today" this phone handled, so each request applies once. */
    var lastGuardianResetAt: Long
        get() = prefs.getLong(KEY_LAST_GUARDIAN_RESET_AT, 0L)
        set(value) {
            prefs.edit().putLong(KEY_LAST_GUARDIAN_RESET_AT, value).apply()
        }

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

    fun saveCachedPairedChild(
        code: String,
        deviceName: String,
        todayScrollCount: Int,
        dailyLimit: Int,
        isReelsAllowed: Boolean,
        isOffline: Boolean
    ) {
        val encoded = encodeCachedPairedChild(
            CachedPairedChild(code, deviceName, todayScrollCount, dailyLimit, isReelsAllowed, isOffline)
        )
        prefs.edit().putString(KEY_CACHED_PAIRED_CHILD, encoded).apply()
        notifyWidget()
    }

    fun loadCachedPairedChild(): CachedPairedChild? =
        parseCachedPairedChild(prefs.getString(KEY_CACHED_PAIRED_CHILD, null))

    fun clearCachedPairedChild() {
        prefs.edit().remove(KEY_CACHED_PAIRED_CHILD).apply()
        notifyWidget()
    }

    // ==========================================
    // PARENT / ACCOUNTABILITY PARTNER PIN GUARD
    // ==========================================

    val isGuardianLockEnabled: Boolean
        get() {
            migrateLegacyPlaintextPin()
            return prefs.getString(KEY_GUARDIAN_PIN_HASH, "")?.isNotEmpty() == true
        }

    val guardianPinHash: String
        get() {
            migrateLegacyPlaintextPin()
            return prefs.getString(KEY_GUARDIAN_PIN_HASH, "") ?: ""
        }

    val guardianPinSalt: String
        get() {
            migrateLegacyPlaintextPin()
            return prefs.getString(KEY_GUARDIAN_PIN_SALT, "") ?: ""
        }

    fun importGuardianPinHash(hash: String, salt: String) {
        if (hash.isBlank() || salt.isBlank()) return
        prefs.edit()
            .putString(KEY_GUARDIAN_PIN_SALT, salt)
            .putString(KEY_GUARDIAN_PIN_HASH, hash)
            .remove(KEY_GUARDIAN_PIN)
            .apply()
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
            prefs.edit().remove(KEY_PIN_FAIL_COUNT).remove(KEY_PIN_LOCKOUT_COUNT).apply()
            return true
        }
        val fails = prefs.getInt(KEY_PIN_FAIL_COUNT, 0) + 1
        if (fails >= PIN_MAX_ATTEMPTS) {
            val lockouts = prefs.getInt(KEY_PIN_LOCKOUT_COUNT, 0)
            val lockMs = pinLockoutMs(lockouts)
            prefs.edit()
                .remove(KEY_PIN_FAIL_COUNT)
                .putInt(KEY_PIN_LOCKOUT_COUNT, lockouts + 1)
                .putLong(KEY_PIN_LOCKED_UNTIL, System.currentTimeMillis() + lockMs)
                .apply()
            val minutes = lockMs / 60_000L
            GuardianAlertManager.sendAlert(
                context, GuardianAlertManager.EVENT_PIN_LOCKOUT,
                if (minutes >= 60) "${minutes / 60} h" else "$minutes min"
            )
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

    /** Loosening a limit needs the guardian: a PIN is set, or this phone is linked as a child. */
    fun isLooseningLocked(): Boolean =
        (isGuardianLockEnabled || isChildModeEnabled) && !isMaintenanceModeActive()

    /** Set once the guardian has been told the shield is off, so the 15-minute heartbeat doesn't repeat it. */
    var isShieldOffReported: Boolean
        get() = prefs.getBoolean(KEY_SHIELD_OFF_REPORTED, false)
        set(value) = prefs.edit().putBoolean(KEY_SHIELD_OFF_REPORTED, value).apply()

    private var instantOffGraceCache: Set<String>? = null
    private fun instantOffGrace(): Set<String> {
        instantOffGraceCache?.let { return it }
        val set = if (prefs.contains(KEY_INSTANT_OFF_GRACE)) {
            prefs.getStringSet(KEY_INSTANT_OFF_GRACE, emptySet())!!.toSet()
        } else {
            prefs.edit().putStringSet(KEY_INSTANT_OFF_GRACE, INSTANT_OFF_SEED).apply()
            INSTANT_OFF_SEED
        }
        instantOffGraceCache = set
        return set
    }

    /** True while [packageName] still has its one-time instant turn-off (never cooled off before). */
    fun canTurnOffInstantly(packageName: String): Boolean =
        canonicalPackage(packageName) in instantOffGrace()

    fun consumeInstantOff(packageName: String) {
        val next = instantOffGrace() - canonicalPackage(packageName)
        instantOffGraceCache = next
        prefs.edit().putStringSet(KEY_INSTANT_OFF_GRACE, next).apply()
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
            notifyWidget()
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
        notifyWidget()
        return getDropPercentage(screenHeightPx, packageName)
    }

    fun getDropPercentage(screenHeightPx: Int = 0, packageName: String? = null): Float {
        if (isChildModeEnabled && isGuardianHolidayPassActive) return 0f
        if (packageName != null) {
            val canonicalPkg = resolveCanonicalPackage(packageName)
            if (!isPackageMonitored(canonicalPkg)) {
                return 0f
            }
            // 0. Global downtime (bedtime, study hours) -> curtain fully down on every monitored app.
            if (isInDowntime()) return 1.0f

            val rule = getAppRule(canonicalPkg)

            // 1. Outside scheduled active hours -> curtain locked down completely!
            if (rule.scheduleEnabled && !rule.isWithinActiveHours()) {
                return 1.0f
            }

            // 2. Time-based mode (Games stay 100% unobstructed until time hits 0, then full-screen lock!)
            if (rule.mode == AppRule.MODE_TIME) {
                val usedSeconds = getAppUsageSeconds(canonicalPkg)
                if (canonicalPkg == PKG_GAMES) {
                    val drop = gamesDropPercentage(
                        usedSeconds = usedSeconds,
                        limitMinutes = rule.timeLimitMinutes,
                        graceBonusSec = gameGraceBonusSecondsToday,
                        debtSec = gameDebtSecondsToday
                    )
                    return if (drop >= 1.0f) markLimitHit(1.0f) else 0f
                }
                if (rule.timeLimitMinutes <= 0) return markLimitHit(1.0f)
                val totalAllowedSeconds = (rule.timeLimitMinutes.coerceAtLeast(1) * 60).toFloat()
                return markLimitHit((usedSeconds.toFloat() / totalAllowedSeconds).coerceIn(0f, 1f))
            }

            // 3. Reels mode: one shared daily reel count against the one global limit.
            return markLimitHit(globalReelFraction(screenHeightPx))
        }

        return globalReelFraction(screenHeightPx)
    }

    private fun globalReelFraction(screenHeightPx: Int): Float {
        val fractionOfCurrentReel = if (screenHeightPx > 0 && inMemoryAccumulatedPx > 0f) {
            inMemoryAccumulatedPx / screenHeightPx.toFloat()
        } else 0f
        val totalEffectiveReels = inMemoryScrollCount.coerceAtLeast(0) + fractionOfCurrentReel
        return (totalEffectiveReels / maxDailyScrolls.coerceAtLeast(1)).coerceIn(0f, 1f)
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
        if (isChildModeEnabled && isGuardianHolidayPassActive) return
        if (guardianLinkCode.isEmpty() && guardianAlertEndpoint.isEmpty()) return
        // Reel count against the global cap, or any app's curtain closing from use (time mode, per-app limits).
        if (inMemoryScrollCount >= inMemoryMaxScrolls || isLimitHitToday) {
            val todayStr = getTodayDateString()
            val lastAlertDate = prefs.getString(KEY_LAST_LIMIT_ALERT_DATE, "") ?: ""
            if (lastAlertDate != todayStr) {
                prefs.edit().putString(KEY_LAST_LIMIT_ALERT_DATE, todayStr).apply()
                syncTelemetryIfLinked(force = true)
                GuardianAlertManager.sendAlert(
                    context,
                    GuardianAlertManager.EVENT_LIMIT_REACHED,
                    if (inMemoryScrollCount >= inMemoryMaxScrolls) "$inMemoryScrollCount / $inMemoryMaxScrolls" else ""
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
        notifyWidget()
        try {
            CatPurrSoundManager.getInstance(context).resetStages()
        } catch (_: Exception) {}
    }

    fun isPackageMonitored(packageName: String): Boolean {
        val canonical = resolveCanonicalPackage(packageName)
        return canonical in MONITORED_APPS && getAppRule(canonical).isEnabled
    }

    // ==========================================
    // PER-APP RULES & TIME FOUNDATIONS
    // ==========================================

    data class AppRule(
        val packageName: String,
        val isEnabled: Boolean = true,
        val mode: String = MODE_REELS, // "reels" or "time"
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

        fun isWithinActiveHours(now: Calendar = Calendar.getInstance()): Boolean =
            !scheduleEnabled || Downtime(startHour * 60 + startMinute, endHour * 60 + endMinute).isActive(now)
    }

    val gameGraceBonusSecondsToday: Long
        get() = prefs.getLong(KEY_GAME_GRACE_BONUS_SEC, 0L)

    val gameDebtSecondsToday: Long
        get() = prefs.getLong(KEY_GAME_DEBT_TODAY_SEC, 0L)

    fun effectiveGameLimitSecondsToday(): Long =
        effectiveGameLimitSeconds(getAppRule(PKG_GAMES).timeLimitMinutes, gameGraceBonusSecondsToday, gameDebtSecondsToday)

    fun canUseGameGraceToday(): Boolean =
        prefs.getString(KEY_GAME_GRACE_DATE, "") != getTodayDateString()

    /** Grants a one-time +10 minute grace today and deducts it from tomorrow's game budget. */
    fun useGameGrace10Min(): Boolean {
        if (!canUseGameGraceToday()) return false
        val rule = getAppRule(PKG_GAMES)
        if (!rule.isEnabled || rule.timeLimitMinutes <= 0) return false
        val bonusSec = GAME_GRACE_MINUTES * 60L
        prefs.edit()
            .putString(KEY_GAME_GRACE_DATE, getTodayDateString())
            .putLong(KEY_GAME_GRACE_BONUS_SEC, bonusSec)
            .putLong(KEY_GAME_DEBT_TOMORROW_SEC, bonusSec)
            .apply()
        return true
    }

    fun getAppUsageSeconds(packageName: String): Long {
        val canonical = resolveCanonicalPackage(packageName)
        return appUsageSecondsMap.getOrPut(canonical) {
            prefs.getLong("usage_sec_$canonical", 0L)
        }
    }

    fun addAppUsageSeconds(packageName: String, seconds: Long = 1): Long {
        val canonical = resolveCanonicalPackage(packageName)
        val current = getAppUsageSeconds(canonical) + seconds
        appUsageSecondsMap[canonical] = current
        prefs.edit().putLong("usage_sec_$canonical", current).apply()
        return current
    }

    /** Zeroes today's reels: stored counts here, and the accessibility service's live session via broadcast. */
    fun resetToday() {
        resetDailyCount()
        resetAppUsage()
        context.sendBroadcast(
            android.content.Intent(com.antiscroller.kitty.service.KittyAccessibilityService.ACTION_RESET_REELS)
                .setPackage(context.packageName)
        )
    }

    fun resetAppUsage() {
        appUsageSecondsMap.clear()
        val editor = prefs.edit()
        MONITORED_APPS.forEach { editor.remove("usage_sec_$it") }
        editor.apply()
    }

    fun getDefaultAppRule(packageName: String): AppRule {
        val canonical = canonicalPackage(packageName)
        if (canonical == PKG_GAMES) {
            return AppRule(
                packageName = canonical,
                isEnabled = false,
                mode = AppRule.MODE_TIME,
                timeLimitMinutes = 0,
                scheduleEnabled = false,
                startHour = 8,
                startMinute = 0,
                endHour = 22,
                endMinute = 0
            )
        }
        val isMonitored = legacyTargetKey(canonical)?.let { prefs.getBoolean(it, true) } ?: (canonical in MONITORED_APPS)
        return AppRule(
            packageName = canonical,
            isEnabled = isMonitored,
            mode = AppRule.MODE_REELS,
            timeLimitMinutes = 30,
            scheduleEnabled = false,
            startHour = 8,
            startMinute = 0,
            endHour = 22,
            endMinute = 0
        )
    }

    fun getAllAppRules(): Map<String, AppRule> = parseAppRules(prefs.getString(KEY_APP_RULES, null) ?: "")

    private fun defaultAllAppRules(): Map<String, AppRule> {
        return MONITORED_APPS.associateWith {
            getDefaultAppRule(it)
        }
    }

    fun getAppRule(packageName: String): AppRule {
        val canonical = resolveCanonicalPackage(packageName)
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
            val packages = MONITORED_APPS
            for (pkg in packages) {
                if (obj.has(pkg)) {
                    val pObj = obj.getJSONObject(pkg)
                    map[pkg] = AppRule(
                        packageName = pkg,
                        isEnabled = pObj.optBoolean("isEnabled", true),
                        mode = pObj.optString("mode", AppRule.MODE_REELS),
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


    // ==========================================
    // SCHEDULED DOWNTIME (bedtime, study hours)
    // ==========================================

    var downtimes: List<Downtime>
        get() = try {
            val arr = org.json.JSONArray(prefs.getString(KEY_DOWNTIMES, "[]") ?: "[]")
            (0 until arr.length()).map { i ->
                arr.getJSONObject(i).let {
                    Downtime(it.getInt("start"), it.getInt("end"), it.optInt("days", Downtime.ALL_DAYS), it.optBoolean("removeAtMidnight"))
                }
            }
        } catch (_: Exception) { emptyList() }
        set(value) {
            prefs.edit().putString(KEY_DOWNTIMES, serializeDowntimes(value)).apply()
            notifyWidget()
        }

    fun parseDowntimes(json: String): List<Downtime> = try {
        val arr = org.json.JSONArray(json)
        (0 until arr.length()).map { i ->
            arr.getJSONObject(i).let {
                Downtime(it.getInt("start"), it.getInt("end"), it.optInt("days", Downtime.ALL_DAYS), it.optBoolean("removeAtMidnight"))
            }
        }
    } catch (_: Exception) { emptyList() }

    fun exportDowntimesJson(): String = serializeDowntimes(downtimes)

    /** Guardian-pushed downtimes replace the child's list wholesale (guardian owns them). */
    fun importDowntimesJson(json: String) {
        if (json.isEmpty()) return
        downtimes = parseDowntimes(json)
    }

    fun serializeDowntimes(value: List<Downtime>): String {
        val arr = org.json.JSONArray()
        value.forEach {
            arr.put(JSONObject().put("start", it.startMinute).put("end", it.endMinute).put("days", it.days).put("removeAtMidnight", it.removeAtMidnight))
        }
        return arr.toString()
    }

    fun isInDowntime(now: Calendar = Calendar.getInstance()): Boolean = downtimes.any { it.isActive(now) }

    // ==========================================
    // STREAK & EARNED CAT LOANS
    // ==========================================

    /** Clean days in a row: days on which no monitored app's curtain closed fully from use. */
    val currentStreak: Int get() = prefs.getInt(KEY_STREAK_CURRENT, 0)
    val bestStreak: Int get() = prefs.getInt(KEY_STREAK_BEST, 0)
    val isLimitHitToday: Boolean get() = prefs.getBoolean(KEY_LIMIT_HIT_TODAY, false)

    @Volatile
    private var limitHitCache: Boolean? = null

    /** Records that today's curtain closed from use (downtime and schedules don't count). */
    private fun markLimitHit(drop: Float): Float {
        if (drop >= 1f && limitHitCache != true) {
            limitHitCache = true
            prefs.edit().putBoolean(KEY_LIMIT_HIT_TODAY, true).apply()
            checkAndDispatchLimitAlert()
        }
        return drop
    }

    private fun closeStreakDay(lastDate: String, today: String, prevReelsCount: Int, prevGameSeconds: Long) {
        val gapDays = try {
            // Rounded so a 23 h or 25 h DST day still counts as one day.
            Math.round((dateFormat.parse(today)!!.time - dateFormat.parse(lastDate)!!.time) / 86_400_000.0).toInt() - 1
        } catch (_: Exception) { 0 }
        val failedDay = !isCleanStreakDay(prevReelsCount, prevGameSeconds)
        // With the clock set by hand, jumping the date forward must not earn streak days (or skins).
        val autoTime = Settings.Global.getInt(context.contentResolver, Settings.Global.AUTO_TIME, 1) == 1
        val streak = if (autoTime) nextStreak(currentStreak, failedDay, gapDays) else if (failedDay) 0 else currentStreak
        limitHitCache = false
        prefs.edit()
            .putInt(KEY_STREAK_CURRENT, streak)
            .putInt(KEY_STREAK_BEST, maxOf(streak, bestStreak))
            .putBoolean(KEY_LIMIT_HIT_TODAY, false)
            .apply()
        if (isStreakMilestone(streak)) unlockNextStreakSkin()
    }

    /** The premium cat currently on loan, or null. */
    val loanedTheme: String?
        get() = prefs.getString(KEY_LOAN_THEME, null)
            ?.takeIf { System.currentTimeMillis() < prefs.getLong(KEY_LOAN_EXPIRES, 0L) }

    val loanExpiresAt: Long get() = prefs.getLong(KEY_LOAN_EXPIRES, 0L)

    /** Permanently unlocks the next locked skin when a 15-day clean streak milestone is reached. */
    private fun unlockNextStreakSkin() {
        val currentUnlocked = unlockedStreakThemes.map { it.lowercase() }.toMutableSet()
        val next = LOANABLE_THEMES.firstOrNull { !isThemeUnlocked(it) && it.lowercase() !in currentUnlocked } ?: return
        currentUnlocked.add(next)
        prefs.edit()
            .putStringSet(KEY_UNLOCKED_STREAK_THEMES, currentUnlocked)
            .putString(KEY_LAST_STREAK_UNLOCK_THEME, next)
            .putString(KEY_KITTY_THEME, next)
            .apply()
    }

    fun getStoredUiThemeRaw(): String? = prefs.getString(KEY_UI_THEME, null)

    fun getUiTheme(): String {
        val night = context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
        return resolveUiTheme(prefs.getString(KEY_UI_THEME, null), night == android.content.res.Configuration.UI_MODE_NIGHT_YES)
    }

    fun setUiTheme(theme: String) {
        prefs.edit().putString(KEY_UI_THEME, theme).apply()
        notifyWidget()
    }

    // Last in the class on purpose: the midnight reset can lend a cat, which reads lazy properties
    // (promoDeviceId) and caches declared above; an earlier init would see them uninitialised.
    init {
        checkAndPerformMidnightReset()
        inMemoryScrollCount = prefs.getInt(KEY_SCROLL_COUNT, 0)
        inMemoryAccumulatedPx = prefs.getFloat(KEY_ACCUMULATED_PX, 0f)
        inMemoryMaxScrolls = prefs.getInt(KEY_MAX_SCROLLS, DEFAULT_MAX_SCROLLS)
    }
}
