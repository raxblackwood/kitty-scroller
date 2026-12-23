package com.antiscroller.kitty

import com.antiscroller.kitty.service.KittyAccessibilityService.Companion.pickShortSignature
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YouTubeShortSignatureTest {

    @Test
    fun channelIdentifiesTheShort() {
        // Labels as read from a Short on device (2026-12-23).
        val screen = listOf("like this video along with 1.7 million other people", "Go to channel @FreezingHusky", "Search")
        assertEquals("Go to channel @FreezingHusky", pickShortSignature(screen))
    }

    @Test
    fun genericLabelsAreNotASignature() {
        assertNull(pickShortSignature(listOf("Search", "Shorts", "0 minutes 0 seconds of 0 minutes 7 seconds")))
    }
}
