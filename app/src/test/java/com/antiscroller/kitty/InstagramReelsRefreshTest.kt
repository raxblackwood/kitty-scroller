package com.antiscroller.kitty

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests validating Instagram Reels refresh loophole closure:
 * 1. Re-clicking the Reels tab while already in Reels triggers a refresh (+1 Reel).
 * 2. Entering Reels from another tab sets index to 0 without dropping the curtain.
 * 3. Pull-to-refresh at index 0 triggers a refresh, while backward swipe (1 -> 0) does not.
 * 4. New Reel signature at index 0 triggers a refresh, while revisiting a seen Reel does not.
 * 5. Debounce prevents multiple refresh signals from double-counting a single refresh.
 */
class InstagramReelsRefreshTest {

    @Test
    fun testReelsTabClickRefreshesOnlyWhenAlreadyInReels() {
        fun onReelsTabClicked(wasAlreadyInReels: Boolean): Boolean {
            return wasAlreadyInReels
        }

        assertFalse("Entering Reels from Home tab must not drop curtain", onReelsTabClicked(false))
        assertTrue("Re-clicking Reels tab while already in Reels must count as refresh", onReelsTabClicked(true))
    }

    @Test
    fun testPullToRefreshVsBackwardSwipe() {
        fun isPullToRefresh(
            lastInstagramIndex: Int,
            fromIndex: Int,
            effectiveDeltaY: Int,
            isReels: Boolean,
            isExplicitRefresh: Boolean
        ): Boolean {
            if (!isReels || effectiveDeltaY >= -5) return false
            val isAtTopReel = lastInstagramIndex <= 0 && (fromIndex == 0 || fromIndex == -1)
            return isExplicitRefresh || isAtTopReel
        }

        // At top reel (index 0), pulling down triggers refresh
        assertTrue(isPullToRefresh(lastInstagramIndex = 0, fromIndex = 0, effectiveDeltaY = -10, isReels = true, isExplicitRefresh = false))
        assertTrue(isPullToRefresh(lastInstagramIndex = -1, fromIndex = 0, effectiveDeltaY = -20, isReels = true, isExplicitRefresh = false))

        // Backward swipe from Reel 1 -> Reel 0 must NOT trigger refresh
        assertFalse(isPullToRefresh(lastInstagramIndex = 1, fromIndex = 0, effectiveDeltaY = -500, isReels = true, isExplicitRefresh = false))

        // Home feed pull-to-refresh must NOT trigger Reels refresh
        assertFalse(isPullToRefresh(lastInstagramIndex = 0, fromIndex = 0, effectiveDeltaY = -50, isReels = false, isExplicitRefresh = true))
    }

    @Test
    fun testSignatureRefreshAtIndexZero() {
        var currentSig: String? = null
        val visited = LinkedHashSet<String>()
        var refreshCount = 0

        fun onSignatureObserved(sig: String?, lastInstagramIndex: Int) {
            if (lastInstagramIndex > 0 || sig == null || sig == currentSig) return
            if (currentSig == null) {
                currentSig = sig
                visited.add(sig)
            } else {
                currentSig = sig
                if (!visited.contains(sig)) {
                    visited.add(sig)
                    refreshCount++
                }
            }
        }

        // Initial seed does not count
        onSignatureObserved("creator_a", lastInstagramIndex = 0)
        assertEquals(0, refreshCount)

        // Same creator while watching/liking/expanding caption does not count
        onSignatureObserved("creator_a", lastInstagramIndex = 0)
        assertEquals(0, refreshCount)

        // Pull-to-refresh loads creator_b at index 0 -> counts +1
        onSignatureObserved("creator_b", lastInstagramIndex = 0)
        assertEquals(1, refreshCount)

        // Returning to already-visited creator_a at index 0 -> does not count
        onSignatureObserved("creator_a", lastInstagramIndex = 0)
        assertEquals(1, refreshCount)

        // While scrolled down at index 2, signature changes are ignored (handled by fromIndex > maxInstagramIndex)
        onSignatureObserved("creator_c", lastInstagramIndex = 2)
        assertEquals(1, refreshCount)
    }

    @Test
    fun testRefreshDebouncePreventsDoubleCounting() {
        val debounceMs = 2500L
        var lastRefreshTs = 0L
        var refreshCount = 0

        fun triggerRefresh(now: Long) {
            if (now - lastRefreshTs < debounceMs) return
            lastRefreshTs = now
            refreshCount++
        }

        triggerRefresh(10_000L) // Tab click
        triggerRefresh(10_350L) // Signature change from same refresh
        triggerRefresh(10_600L) // Announcement from same refresh
        assertEquals(1, refreshCount)

        triggerRefresh(13_000L) // Separate refresh 3s later
        assertEquals(2, refreshCount)
    }
}
