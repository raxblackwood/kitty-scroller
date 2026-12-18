package com.antiscroller.kitty

import com.antiscroller.kitty.data.ScrollDataManager
import com.antiscroller.kitty.ui.pearl.GuardianEdgeMorphMath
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
}
