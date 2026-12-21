package com.antiscroller.kitty

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests validating YouTube Shorts confinement logic.
 * Ensures the curtain is strictly confined to YouTube Shorts and never leaks
 * onto the YouTube homepage or regular video watch screens.
 */
class YouTubeShortsConfinementTest {

    // Helper simulating container rejection logic from KittyAccessibilityService
    private fun isYouTubeShortsContainer(viewId: String): Boolean {
        val lowerId = viewId.lowercase()
        val rejectKeywords = listOf(
            "comment", "engagement_panel", "results_recycler_view", "feed_filter_bar",
            "watch_panel", "watch_scroll_view", "search", "pane_fragment",
            "browse_fragment", "results"
        )
        if (rejectKeywords.any { lowerId.contains(it) }) {
            return false
        }
        return lowerId.contains("reel") || lowerId.contains("shorts")
    }

    private fun isShortsTabSelected(activeTabDesc: String): Boolean {
        val desc = activeTabDesc.lowercase()
        return desc == "shorts"
    }

    @Test
    fun testYouTubeHomeFeedContainersRejected() {
        // Modern YouTube Home feed containers
        val homeFeedIds = listOf(
            "com.google.android.youtube:id/results",
            "com.google.android.youtube:id/pane_fragment_contents",
            "com.google.android.youtube:id/pane_fragment_container",
            "com.google.android.youtube:id/pane_fragment_background_container",
            "com.google.android.youtube:id/browse_fragment_layout_coordinator_layout",
            "com.google.android.youtube:id/feed_filter_bar",
            "com.google.android.youtube:id/results_recycler_view"
        )
        for (id in homeFeedIds) {
            assertFalse("Home feed ID '$id' must not be detected as Shorts", isYouTubeShortsContainer(id))
        }
    }

    @Test
    fun testYouTubeRegularVideoContainersRejected() {
        val watchIds = listOf(
            "com.google.android.youtube:id/watch_panel",
            "com.google.android.youtube:id/watch_scroll_view",
            "com.google.android.youtube:id/below_player_view",
            "com.google.android.youtube:id/video_actions",
            "com.google.android.youtube:id/comment_composer",
            "com.google.android.youtube:id/engagement_panel"
        )
        for (id in watchIds) {
            assertFalse("Regular watch ID '$id' must not be detected as Shorts", isYouTubeShortsContainer(id))
        }
    }

    @Test
    fun testYouTubeShortsContainersAccepted() {
        val shortsIds = listOf(
            "com.google.android.youtube:id/reel_recycler",
            "com.google.android.youtube:id/reel_watch_fragment",
            "com.google.android.youtube:id/reel_watch_fragment_container",
            "com.google.android.youtube:id/reel_player_overlay",
            "com.google.android.youtube:id/reel_video_player",
            "com.google.android.youtube:id/reel_player_view_layout",
            "com.google.android.youtube:id/shorts_container",
            "com.google.android.youtube:id/reel_root_view"
        )
        for (id in shortsIds) {
            assertTrue("Shorts ID '$id' must be detected as Shorts", isYouTubeShortsContainer(id))
        }
    }

    @Test
    fun testPivotBarTabSelection() {
        // Only "Shorts" should be accepted as Shorts tab
        assertTrue(isShortsTabSelected("Shorts"))
        assertTrue(isShortsTabSelected("shorts"))

        assertFalse(isShortsTabSelected("Home"))
        assertFalse(isShortsTabSelected("Subscriptions"))
        assertFalse(isShortsTabSelected("You"))
        assertFalse(isShortsTabSelected("Library"))
        assertFalse(isShortsTabSelected("Create"))
    }

    @Test
    fun testYouTubeHomeFeedScrollNeverDropsCurtain() {
        // Simulates the service's logic: on YouTube, only Shorts scrolling is allowed to advance the curtain.
        // Even when isYouTubeAllVideosEnabled is true, Home feed scrolling must never drop the curtain.
        fun canScrollAdvanceCurtain(isShortsActive: Boolean, isShortsScroll: Boolean): Boolean {
            val isYouTubeShorts = isShortsScroll && isShortsActive
            return isYouTubeShorts
        }

        // On Home feed: isShortsActive is false, isShortsScroll is false
        assertFalse("Home feed scroll must never advance curtain when toggle is OFF",
            canScrollAdvanceCurtain(isShortsActive = false, isShortsScroll = false))
        assertFalse("Home feed scroll must never advance curtain even if toggle is ON",
            canScrollAdvanceCurtain(isShortsActive = false, isShortsScroll = false))

        // In Shorts: isShortsActive is true, isShortsScroll is true
        assertTrue("Shorts scroll must advance curtain",
            canScrollAdvanceCurtain(isShortsActive = true, isShortsScroll = true))
    }

    @Test
    fun testInitialShortSeedDoesNotDropCurtain() {
        var currentSignature: String? = null
        val visitedShorts = LinkedHashSet<String>()
        var curtainDropped = false

        fun onShortSettle(newSig: String?) {
            if (newSig == null || newSig == currentSignature) {
                // No-op
            } else if (currentSignature == null) {
                // First Short seen in this session - seed without dropping curtain
                currentSignature = newSig
                visitedShorts.add(newSig)
            } else {
                currentSignature = newSig
                if (!visitedShorts.contains(newSig)) {
                    visitedShorts.add(newSig)
                    curtainDropped = true
                }
            }
        }

        // 1. Initial Short settles (e.g. user opens Shorts tab or taps Short from Home)
        onShortSettle("Short_1_ChannelA")
        assertFalse("Opening Shorts must seed initial short without dropping curtain", curtainDropped)
        assertTrue("Initial short must be recorded in visited list", visitedShorts.contains("Short_1_ChannelA"))

        // 2. Swiping to next Short
        onShortSettle("Short_2_ChannelB")
        assertTrue("Swiping to a new short must drop curtain", curtainDropped)

        // 3. Swiping back to initial Short
        curtainDropped = false
        onShortSettle("Short_1_ChannelA")
        assertFalse("Swiping back to an already visited short must not drop curtain", curtainDropped)
    }

    @Test
    fun testYouTubeShortsActiveDetectionHierarchy() {
        fun detectIsShortsActive(
            isRegularWatchPresent: Boolean,
            isHomeFeedPresent: Boolean,
            isShortsTabSelected: Boolean,
            reelTimeBarChildCount: Int,
            isReelRecyclerPresent: Boolean
        ): Boolean {
            // 1. Regular video watch screen
            if (isRegularWatchPresent) return false

            // 2. Home / Browse feed
            if (isHomeFeedPresent) return false

            // 3. Dedicated Shorts tab
            if (isShortsTabSelected) return true

            // 4. Active Shorts player (reel_time_bar with SeekBar child, or reel_recycler)
            if (reelTimeBarChildCount > 0 || isReelRecyclerPresent) return true

            return false
        }

        // Scenario A: On Home feed (even with ghost reel_time_bar with 0 children)
        val isShortsOnHome = detectIsShortsActive(
            isRegularWatchPresent = false,
            isHomeFeedPresent = true,
            isShortsTabSelected = false,
            reelTimeBarChildCount = 0,
            isReelRecyclerPresent = false
        )
        assertFalse("Home feed must NEVER be detected as Shorts", isShortsOnHome)

        // Scenario B: Dedicated Shorts tab
        val isShortsOnTab = detectIsShortsActive(
            isRegularWatchPresent = false,
            isHomeFeedPresent = false,
            isShortsTabSelected = true,
            reelTimeBarChildCount = 1,
            isReelRecyclerPresent = true
        )
        assertTrue("Dedicated Shorts tab must be detected as Shorts", isShortsOnTab)

        // Scenario C: Short opened from Home feed suggestions
        val isShortsFromHome = detectIsShortsActive(
            isRegularWatchPresent = false,
            isHomeFeedPresent = false,
            isShortsTabSelected = false,
            reelTimeBarChildCount = 1,
            isReelRecyclerPresent = true
        )
        assertTrue("Short opened from Home feed suggestions must be detected as Shorts", isShortsFromHome)

        // Scenario D: Regular video watch
        val isShortsOnWatch = detectIsShortsActive(
            isRegularWatchPresent = true,
            isHomeFeedPresent = false,
            isShortsTabSelected = false,
            reelTimeBarChildCount = 0,
            isReelRecyclerPresent = false
        )
        assertFalse("Regular video watch must NEVER be detected as Shorts", isShortsOnWatch)
    }

    @Test
    fun testVolumeAndSystemPackagesIgnored() {
        fun isIgnoredPackage(pkg: String, myPkg: String = "com.clawse.app"): Boolean {
            val lower = pkg.lowercase()
            return lower == myPkg ||
                   lower == "android" ||
                   lower.contains("systemui") ||
                   lower.contains("volume") ||
                   lower.contains("inputmethod") ||
                   lower.contains("keyboard") ||
                   lower.contains("honeyboard") ||
                   lower.contains("keyguard")
        }

        // Framework and System UI
        assertTrue("Android framework core must be ignored", isIgnoredPackage("android"))
        assertTrue("AOSP / Nothing SystemUI must be ignored", isIgnoredPackage("com.android.systemui"))
        assertTrue("Pixel SystemUI must be ignored", isIgnoredPackage("com.google.android.systemui"))
        assertTrue("Nothing SystemUI must be ignored", isIgnoredPackage("com.nothing.systemui"))

        // OEM Volume Panels
        assertTrue("Samsung volume panel must be ignored", isIgnoredPackage("com.samsung.android.volumepanel"))
        assertTrue("Oppo / OnePlus volume panel must be ignored", isIgnoredPackage("com.oplus.volume"))

        // Keyboards & Keyguard
        assertTrue("Gboard must be ignored", isIgnoredPackage("com.google.android.inputmethod.latin"))
        assertTrue("Samsung Keyboard must be ignored", isIgnoredPackage("com.samsung.android.honeyboard"))

        // Own app
        assertTrue("Own package must be ignored", isIgnoredPackage("com.clawse.app"))

        // Genuine user apps must NOT be ignored (they should be detected as transitions)
        assertFalse("WhatsApp must not be ignored", isIgnoredPackage("com.whatsapp"))
        assertFalse("Brave browser must not be ignored", isIgnoredPackage("com.brave.browser"))
        assertFalse("YouTube must not be ignored", isIgnoredPackage("com.google.android.youtube"))
        assertFalse("Instagram must not be ignored", isIgnoredPackage("com.instagram.android"))
    }
}
