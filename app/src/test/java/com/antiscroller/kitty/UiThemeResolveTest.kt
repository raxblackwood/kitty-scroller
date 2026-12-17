package com.antiscroller.kitty

import com.antiscroller.kitty.data.ScrollDataManager
import com.antiscroller.kitty.data.ScrollDataManager.Companion.resolveUiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiThemeResolveTest {

    @Test
    fun unsetAndLegacyChoiceFollowThePhone() {
        assertEquals(ScrollDataManager.UI_THEME_CALM_LIGHT, resolveUiTheme(null, systemDark = false))
        assertEquals(ScrollDataManager.UI_THEME_CALM_DARK, resolveUiTheme(null, systemDark = true))
        assertEquals(ScrollDataManager.UI_THEME_CALM_DARK, resolveUiTheme(ScrollDataManager.UI_THEME_CALM, systemDark = true))
        assertEquals(ScrollDataManager.UI_THEME_CALM_LIGHT, resolveUiTheme(ScrollDataManager.UI_THEME_CALM, systemDark = false))
    }

    @Test
    fun anExplicitChoiceIgnoresThePhone() {
        for (dark in listOf(true, false)) {
            assertEquals(ScrollDataManager.UI_THEME_CALM_LIGHT, resolveUiTheme(ScrollDataManager.UI_THEME_CALM_LIGHT, dark))
            assertEquals(ScrollDataManager.UI_THEME_CALM_DARK, resolveUiTheme(ScrollDataManager.UI_THEME_CALM_DARK, dark))
            assertEquals(ScrollDataManager.UI_THEME_LIGHT, resolveUiTheme(ScrollDataManager.UI_THEME_LIGHT, dark))
            assertEquals(ScrollDataManager.UI_THEME_DARK, resolveUiTheme(ScrollDataManager.UI_THEME_DARK, dark))
        }
    }

    @Test
    fun storedPixelIsEightBitArcade() {
        assertEquals(ScrollDataManager.UI_THEME_DARK, resolveUiTheme(ScrollDataManager.UI_THEME_PIXEL, systemDark = false))
    }

    @Test
    fun onlyTheTwoClawseThemesAreCalm() {
        assertTrue(ScrollDataManager.isCalm(ScrollDataManager.UI_THEME_CALM_LIGHT))
        assertTrue(ScrollDataManager.isCalm(ScrollDataManager.UI_THEME_CALM_DARK))
        assertFalse(ScrollDataManager.isCalm(ScrollDataManager.UI_THEME_LIGHT))
        assertFalse(ScrollDataManager.isCalm(ScrollDataManager.UI_THEME_DARK))
    }
}
