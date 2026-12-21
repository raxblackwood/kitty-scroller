package com.antiscroller.kitty

import com.antiscroller.kitty.data.ScrollDataManager
import com.antiscroller.kitty.ui.pearl.GuardianEdgeMorphMath
import com.antiscroller.kitty.ui.pearl.TopModeMorphMath
import com.antiscroller.kitty.widget.ClawseWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardianModeLogicTest {

    @Test
    fun edgeMorphMathGrowsMonotonicallyFromRestToFullScreen() {
        val w = 1080f
        val h = 2400f
        val d = 3f

        val rest = GuardianEdgeMorphMath.compute(w, h, d, 0f)
        val mid = GuardianEdgeMorphMath.compute(w, h, d, 0.5f)
        val full = GuardianEdgeMorphMath.compute(w, h, d, 1f)

        assertEquals(52f * d, rest.bumpW, 0.1f)
        assertEquals(66f * d, rest.halfH, 0.1f)
        assertEquals(26f * d, rest.filletR, 0.1f)

        assertTrue("mid bumpW must expand past rest", mid.bumpW > rest.bumpW)
        assertTrue("mid cornerR must balloon past rest", mid.cornerR > rest.cornerR)

        assertTrue("full bumpW must cover screen width", full.bumpW >= w)
        assertTrue("full halfH must cover half height", full.halfH >= h * 0.5f)
        assertEquals(0f, full.filletR, 0.1f)
    }

    @Test
    fun incomingTrayScaleAppearsDuringForwardMorphTailOnly() {
        assertEquals(0f, GuardianEdgeMorphMath.incomingTrayScale(0.9f, morphingForward = false), 0.001f)
        assertEquals(0f, GuardianEdgeMorphMath.incomingTrayScale(0f, morphingForward = true), 0.001f)
        assertEquals(0f, GuardianEdgeMorphMath.incomingTrayScale(0.62f, morphingForward = true), 0.001f)

        val tailStart = GuardianEdgeMorphMath.incomingTrayScale(0.75f, morphingForward = true)
        val tailMid = GuardianEdgeMorphMath.incomingTrayScale(0.88f, morphingForward = true)
        val tailEnd = GuardianEdgeMorphMath.incomingTrayScale(1f, morphingForward = true)

        assertTrue("incoming tray starts opening past 0.62", tailStart > 0f)
        assertTrue("incoming tray grows monotonically", tailMid > tailStart && tailEnd >= tailMid)
        assertEquals(1f, tailEnd, 0.001f)
    }

    @Test
    fun holidayPassFlagDefaultsFalseAndHandlesNullOrInvalid() {
        assertFalse(ScrollDataManager.parseGuardianHolidayPass(null))
        assertFalse(ScrollDataManager.parseGuardianHolidayPass(""))
        assertFalse(ScrollDataManager.parseGuardianHolidayPass("not-json"))
    }

    @Test
    fun cachedPairedChildHandlesNullBlankAndInvalidInputs() {
        assertNull(ScrollDataManager.parseCachedPairedChild(null))
        assertNull(ScrollDataManager.parseCachedPairedChild(""))
        assertNull(ScrollDataManager.parseCachedPairedChild("   "))
        assertNull(ScrollDataManager.parseCachedPairedChild("not-json"))
    }

    @Test
    fun guardianPinSyncHandlesNullBlankAndInvalidInputs() {
        assertNull(ScrollDataManager.parseGuardianPinSync(null))
        assertNull(ScrollDataManager.parseGuardianPinSync(""))
        assertNull(ScrollDataManager.parseGuardianPinSync("   "))
        assertNull(ScrollDataManager.parseGuardianPinSync("not-json"))
        assertFalse(ScrollDataManager.hasAppRules(null))
        assertFalse(ScrollDataManager.hasAppRules(""))
        assertFalse(ScrollDataManager.hasAppRules("   "))
        assertFalse(ScrollDataManager.hasAppRules("not-json"))
    }

    @Test
    fun widgetShowsGuardianDualOnlyWhenSubscribedAndCodeMatches() {
        val child = ScrollDataManager.CachedPairedChild(
            code = "ABCD1234",
            deviceName = "Pixel",
            todayScrollCount = 12,
            dailyLimit = 25,
            isReelsAllowed = false,
            isOffline = false
        )
        assertFalse(ClawseWidgetProvider.shouldShowGuardianDual(false, setOf("ABCD1234"), child))
        assertFalse(ClawseWidgetProvider.shouldShowGuardianDual(true, setOf("ABCD1234"), null))
        assertFalse(ClawseWidgetProvider.shouldShowGuardianDual(true, setOf("OTHER999"), child))
        assertTrue(ClawseWidgetProvider.shouldShowGuardianDual(true, setOf("ABCD1234"), child))
    }

    @Test
    fun gamesBlockingRecognizesKnownGamePackages() {
        assertTrue(ScrollDataManager.PKG_GAMES in ScrollDataManager.MONITORED_APPS)
        assertTrue(ScrollDataManager.isKnownGamePackage("com.roblox.client"))
        assertTrue(ScrollDataManager.isKnownGamePackage("com.supercell.clashroyale"))
        assertFalse(ScrollDataManager.isKnownGamePackage("com.instagram.android"))
    }

    @Test
    fun gamesDropPercentageStaysUnobstructedUntilZero() {
        assertEquals(0f, ScrollDataManager.gamesDropPercentage(0L, 45), 0.001f)
        assertEquals(0f, ScrollDataManager.gamesDropPercentage(44 * 60L + 59L, 45), 0.001f)
        assertEquals(1f, ScrollDataManager.gamesDropPercentage(45 * 60L, 45), 0.001f)
        assertEquals(1f, ScrollDataManager.gamesDropPercentage(60 * 60L, 45), 0.001f)
        assertEquals(1f, ScrollDataManager.gamesDropPercentage(0L, 0), 0.001f)

        // +10m grace unlocks today beyond base cap; tomorrow's debt deducts it cleanly.
        assertEquals(0f, ScrollDataManager.gamesDropPercentage(45 * 60L, 45, graceBonusSec = 10 * 60L), 0.001f)
        assertEquals(1f, ScrollDataManager.gamesDropPercentage(55 * 60L, 45, graceBonusSec = 10 * 60L), 0.001f)
        assertEquals(35 * 60L, ScrollDataManager.effectiveGameLimitSeconds(45, graceBonusSec = 0L, debtSec = 10 * 60L))
    }

    @Test
    fun topModeMorphIsFlatAtRestAndExpandsCleanly() {
        val w = 1080f
        val h = 2400f
        val d = 3f

        val rest = TopModeMorphMath.compute(w, h, d, 0f)
        assertFalse("Filter must be off at rest for crisp flat capsule", rest.useGooFilter)
        assertEquals(0f, rest.blurStd, 0.001f)
        assertEquals("Droplet must be flush with capsule at rest (zero droop)", rest.pill.y, rest.drop.y, 0.01f)
        assertEquals(rest.pill.h, rest.drop.h, 0.01f)
        assertEquals(0f, rest.incomingAlpha, 0.001f)
        assertEquals(1f, rest.capsuleContentAlpha, 0.001f)

        val mid = TopModeMorphMath.compute(w, h, d, 0.35f)
        assertTrue("Goo filter must activate during liquid pull", mid.useGooFilter)
        assertTrue("Droplet must extend downward during pull", mid.drop.y + mid.drop.h > mid.pill.y + mid.pill.h)
        assertTrue("Droplet preview should be visible mid-stretch", mid.previewAlpha > 0f)

        val full = TopModeMorphMath.compute(w, h, d, 1f)
        assertFalse("Filter must turn off once portal fills screen", full.useGooFilter)
        assertTrue("Portal must cover screen width", full.drop.w >= w)
        assertTrue("Portal must cover screen height", full.drop.h >= h)
        assertEquals(1f, full.incomingAlpha, 0.001f)
    }
}
