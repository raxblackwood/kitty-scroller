package com.antiscroller.kitty

import com.antiscroller.kitty.data.Downtime
import com.antiscroller.kitty.data.ScrollDataManager
import com.antiscroller.kitty.data.ShortForm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ShortFormAndDowntimeTest {

    @Test
    fun shortFormUrlsAreRecognisedPerVideo() {
        assertEquals("youtube.com/shorts/OJWUZS2GXCU", ShortForm.shortFormKey("m.youtube.com/shorts/OJWUZS2GXCU"))
        assertEquals("youtube.com/shorts/abc", ShortForm.shortFormKey("https://www.youtube.com/shorts/abc?feature=share"))
        assertEquals("instagram.com/reel/C1x", ShortForm.shortFormKey("instagram.com/reel/C1x/"))
        assertEquals("instagram.com/reels/C2y", ShortForm.shortFormKey("https://www.instagram.com/reels/C2y/"))
        assertEquals("facebook.com/reel/123", ShortForm.shortFormKey("m.facebook.com/reel/123"))
        assertEquals("tiktok.com/@cat/video/9", ShortForm.shortFormKey("https://www.tiktok.com/@cat/video/9"))
        assertEquals("snapchat.com/spotlight/x1", ShortForm.shortFormKey("snapchat.com/spotlight/x1"))
    }

    @Test
    fun redditAndXSitesMapToTheirApps() {
        assertEquals(ScrollDataManager.PKG_REDDIT, ShortForm.feedSite("reddit.com"))
        assertEquals(ScrollDataManager.PKG_REDDIT, ShortForm.feedSite("https://www.reddit.com/r/pics/"))
        assertEquals(ScrollDataManager.PKG_REDDIT, ShortForm.feedSite("old.reddit.com/r/all"))
        assertEquals(ScrollDataManager.PKG_X, ShortForm.feedSite("x.com/home"))
        assertEquals(ScrollDataManager.PKG_X, ShortForm.feedSite("https://mobile.twitter.com/someone/status/1"))
        assertNull(ShortForm.feedSite("notreddit.com"))
        assertNull(ShortForm.feedSite("x.company.com"))
        assertNull(ShortForm.feedSite("google.com/search?q=reddit.com"))
        assertNull(ShortForm.feedSite(null))
    }

    @Test
    fun otherUrlsAreNotShortForm() {
        assertNull(ShortForm.shortFormKey("m.youtube.com/watch?v=abc"))
        assertNull(ShortForm.shortFormKey("youtube.com/shortsfan"))
        assertNull(ShortForm.shortFormKey("nottiktok.com/video/1"))
        assertNull(ShortForm.shortFormKey("google.com/search?q=youtube.com/shorts/abc"))
        assertNull(ShortForm.shortFormKey("instagram.com/explore"))
        assertNull(ShortForm.shortFormKey(""))
        assertNull(ShortForm.shortFormKey(null))
    }

    @Test
    fun sectionPagesAreSurfacesButNotVideos() {
        val section = ShortForm.shortFormKey("m.youtube.com/shorts")!!
        assertFalse(ShortForm.isVideoKey(section))
        assertTrue(ShortForm.isVideoKey(ShortForm.shortFormKey("m.youtube.com/shorts/abc")!!))
        assertFalse(ShortForm.isVideoKey(ShortForm.shortFormKey("tiktok.com")!!))
    }

    @Test
    fun videoPagerShapeNeedsOneFullPage() {
        // Settled short-video pager: one page fills the scroller.
        assertTrue(ShortForm.isVideoPager(2200, 2400, listOf(2200)))
        // Mid-swipe: two half pages -> not yet.
        assertFalse(ShortForm.isVideoPager(2200, 2400, listOf(1200, 1000)))
        // Text feed: many short items.
        assertFalse(ShortForm.isVideoPager(2000, 2400, listOf(400, 500, 300, 600)))
        // Small embedded carousel.
        assertFalse(ShortForm.isVideoPager(600, 2400, listOf(600)))
    }

    private fun at(day: Int, hour: Int, minute: Int): Calendar = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_WEEK, day)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
    }

    @Test
    fun overnightDowntimeBelongsToTheDayItStarts() {
        // Bedtime 22:00 - 07:00 on weekdays (Mon..Fri nights).
        val bedtime = Downtime(22 * 60, 7 * 60, Downtime.WEEKDAYS)
        assertTrue(bedtime.isActive(at(Calendar.MONDAY, 23, 0)))
        assertTrue(bedtime.isActive(at(Calendar.TUESDAY, 6, 59)))
        assertFalse(bedtime.isActive(at(Calendar.TUESDAY, 7, 0)))
        assertFalse(bedtime.isActive(at(Calendar.MONDAY, 21, 59)))
        // Friday night runs into Saturday morning; Saturday night is off.
        assertTrue(bedtime.isActive(at(Calendar.SATURDAY, 3, 0)))
        assertFalse(bedtime.isActive(at(Calendar.SATURDAY, 23, 0)))
        // Sunday early morning belongs to Saturday night, which is off.
        assertFalse(bedtime.isActive(at(Calendar.SUNDAY, 3, 0)))
        // Monday early morning belongs to Sunday night, which is off.
        assertFalse(bedtime.isActive(at(Calendar.MONDAY, 3, 0)))
    }

    @Test
    fun sameDayDowntime() {
        val study = Downtime(16 * 60, 18 * 60)
        assertTrue(study.isActive(at(Calendar.SUNDAY, 16, 0)))
        assertFalse(study.isActive(at(Calendar.SUNDAY, 18, 0)))
        assertFalse(Downtime(600, 600).isActive(at(Calendar.MONDAY, 10, 0)))
    }

    @Test
    fun appRuleActiveHoursStillWorkOvernight() {
        val rule = ScrollDataManager.AppRule("p", scheduleEnabled = true, startHour = 21, endHour = 7)
        assertTrue(rule.isWithinActiveHours(at(Calendar.WEDNESDAY, 23, 30)))
        assertFalse(rule.isWithinActiveHours(at(Calendar.WEDNESDAY, 12, 0)))
    }

    @Test
    fun streakRules() {
        assertEquals(5, ScrollDataManager.nextStreak(4, lastDayHitLimit = false, gapDays = 0))
        assertEquals(0, ScrollDataManager.nextStreak(4, lastDayHitLimit = true, gapDays = 0))
        // Days with no data at all count as clean.
        assertEquals(7, ScrollDataManager.nextStreak(4, lastDayHitLimit = false, gapDays = 2))
        // Clock moved backwards: never negative.
        assertEquals(5, ScrollDataManager.nextStreak(4, lastDayHitLimit = false, gapDays = -3))
        assertTrue(ScrollDataManager.isCleanStreakDay(14, 14 * 60L + 59L))
        assertFalse(ScrollDataManager.isCleanStreakDay(15, 0L))
        assertFalse(ScrollDataManager.isCleanStreakDay(0, 15 * 60L))
        assertTrue(listOf(15, 30, 45, 60, 90).all { ScrollDataManager.isStreakMilestone(it) })
        assertFalse(listOf(0, 1, 3, 7, 14, 29, 31).any { ScrollDataManager.isStreakMilestone(it) })
    }

    @Test
    fun pinLockoutEscalatesToADay() {
        assertEquals(60_000L, ScrollDataManager.pinLockoutMs(0))
        assertEquals(120_000L, ScrollDataManager.pinLockoutMs(1))
        assertEquals(16 * 60_000L, ScrollDataManager.pinLockoutMs(4))
        assertEquals(24 * 60 * 60_000L, ScrollDataManager.pinLockoutMs(11))
        assertEquals(24 * 60 * 60_000L, ScrollDataManager.pinLockoutMs(500))
    }

    @Test
    fun appVariantsShareOneRule() {
        assertEquals(ScrollDataManager.PKG_FACEBOOK, ScrollDataManager.canonicalPackage("com.facebook.lite"))
        assertEquals(ScrollDataManager.PKG_TIKTOK, ScrollDataManager.canonicalPackage("com.ss.android.ugc.trill"))
        assertEquals(ScrollDataManager.PKG_BROWSERS, ScrollDataManager.canonicalPackage("com.android.chrome"))
        assertEquals(ScrollDataManager.PKG_BROWSERS, ScrollDataManager.canonicalPackage("com.brave.browser"))
        assertEquals("com.whatsapp", ScrollDataManager.canonicalPackage("com.whatsapp"))
    }
}
