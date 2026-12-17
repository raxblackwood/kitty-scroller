package com.antiscroller.kitty.data

import java.util.Calendar

/** Pure tables and matchers for short-form surfaces, kept free of Android types so they unit-test on the JVM. */
object ShortForm {

    /** Address-bar view id (without the "pkg:id/" prefix) of each browser whose URL we can read. */
    val BROWSER_URL_BARS = mapOf(
        "com.android.chrome" to "url_bar",
        "com.chrome.beta" to "url_bar",
        "com.chrome.dev" to "url_bar",
        "com.brave.browser" to "url_bar",
        "com.microsoft.emmx" to "url_bar",
        "com.vivaldi.browser" to "url_bar",
        "com.kiwibrowser.browser" to "url_bar",
        "com.sec.android.app.sbrowser" to "location_bar_edit_text",
        "org.mozilla.firefox" to "mozac_browser_toolbar_url_view",
        "org.mozilla.firefox_beta" to "mozac_browser_toolbar_url_view",
        "com.opera.browser" to "url_field",
        "com.duckduckgo.mobile.android" to "omnibarTextInput",
    )

    private val SHORT_FORM_URL = Regex(
        """^(?:https?://)?(?:[a-z0-9-]+\.)*(youtube\.com/shorts|instagram\.com/reels?|facebook\.com/reels?|tiktok\.com|snapchat\.com/spotlight)(?=[/?#]|$)([^?#\s]*)""",
        RegexOption.IGNORE_CASE
    )

    /**
     * One key per short-form page ("youtube.com/shorts/abc"), or null for any other URL. A bare section
     * page ("youtube.com/shorts") still returns a key, but [isVideoKey] is false for it: it redirects to
     * the first video, which must not be counted twice.
     */
    fun shortFormKey(url: String?): String? {
        val m = SHORT_FORM_URL.find(url?.trim() ?: return null) ?: return null
        return m.groupValues[1].lowercase() + m.groupValues[2].trimEnd('/')
    }

    private val FEED_SITE = Regex(
        """^(?:https?://)?(?:[a-z0-9-]+\.)*(reddit\.com|x\.com|twitter\.com)(?=[/?#:]|$)""",
        RegexOption.IGNORE_CASE
    )

    /** The app whose whole-feed rule covers this site ("com.reddit.frontpage" / "com.twitter.android"), or null. */
    fun feedSite(url: String?): String? =
        when (url?.let { FEED_SITE.find(it.trim()) }?.groupValues?.get(1)?.lowercase()) {
            "reddit.com" -> "com.reddit.frontpage"
            "x.com", "twitter.com" -> "com.twitter.android"
            else -> null
        }

    fun isVideoKey(key: String): Boolean =
        SHORT_FORM_URL.find(key)?.let { key.length > it.groupValues[1].length } ?: false

    /**
     * A vertical scroller whose visible page fills it: the shape of a short-video feed, never of a
     * text feed. Mid-swipe frames (two half pages) fail on purpose; the settled frame passes.
     */
    fun isVideoPager(nodeHeight: Int, screenHeight: Int, childHeights: List<Int>): Boolean =
        screenHeight > 0 && nodeHeight >= screenHeight * 0.6f &&
            childHeights.size in 1..3 && childHeights.max() >= nodeHeight * 0.95f
}

/**
 * A recurring window (minutes after midnight) on the given days, during which every monitored
 * short-form surface is fully curtained. An overnight window belongs to the day it starts on.
 */
data class Downtime(
    val startMinute: Int,
    val endMinute: Int,
    val days: Int = ALL_DAYS,
    /** Removal waits for midnight, like switching an app off: no deleting bedtime at 21:59. */
    val removeAtMidnight: Boolean = false
) {

    fun isActive(now: Calendar = Calendar.getInstance()): Boolean {
        val minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val day = now.get(Calendar.DAY_OF_WEEK)
        val today = (days and dayBit(day)) != 0
        val yesterday = (days and dayBit(if (day == Calendar.SUNDAY) Calendar.SATURDAY else day - 1)) != 0
        return if (startMinute <= endMinute) {
            today && minute >= startMinute && minute < endMinute
        } else {
            (today && minute >= startMinute) || (yesterday && minute < endMinute)
        }
    }

    companion object {
        const val ALL_DAYS = 0b1111111
        const val WEEKDAYS = 0b0111110 // Mon..Fri; bit 0 is Sunday (Calendar.SUNDAY == 1)
        const val WEEKENDS = 0b1000001 // Sat + Sun

        fun dayBit(calendarDay: Int) = 1 shl (calendarDay - 1)
    }
}
