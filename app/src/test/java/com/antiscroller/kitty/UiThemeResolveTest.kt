package com.antiscroller.kitty

import com.antiscroller.kitty.data.ScrollDataManager
import com.antiscroller.kitty.data.ScrollDataManager.Companion.resolveUiTheme
import com.antiscroller.kitty.widget.ClawseWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiThemeResolveTest {

    @Test
    fun unsetAndSoftClayResolveToSoftClayRegardlessOfSystemDark() {
        assertEquals(ScrollDataManager.UI_THEME_SOFT_CLAY, resolveUiTheme(null, systemDark = false))
        assertEquals(ScrollDataManager.UI_THEME_SOFT_CLAY, resolveUiTheme(null, systemDark = true))
        assertEquals(ScrollDataManager.UI_THEME_SOFT_CLAY, resolveUiTheme(ScrollDataManager.UI_THEME_SOFT_CLAY, systemDark = false))
        assertEquals(ScrollDataManager.UI_THEME_SOFT_CLAY, resolveUiTheme(ScrollDataManager.UI_THEME_SOFT_CLAY, systemDark = true))
    }

    @Test
    fun legacyCalmChoiceFollowsThePhone() {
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
    fun themePredicatesDistinguishSoftClayAndCalm() {
        assertTrue(ScrollDataManager.isSoftClay(ScrollDataManager.UI_THEME_SOFT_CLAY))
        assertFalse(ScrollDataManager.isSoftClay(ScrollDataManager.UI_THEME_CALM_LIGHT))
        assertTrue(ScrollDataManager.isCalm(ScrollDataManager.UI_THEME_CALM_LIGHT))
        assertTrue(ScrollDataManager.isCalm(ScrollDataManager.UI_THEME_CALM_DARK))
        assertFalse(ScrollDataManager.isCalm(ScrollDataManager.UI_THEME_SOFT_CLAY))
        assertFalse(ScrollDataManager.isCalm(ScrollDataManager.UI_THEME_LIGHT))
        assertFalse(ScrollDataManager.isCalm(ScrollDataManager.UI_THEME_DARK))
    }

    @Test
    fun widgetThemeMatchesStoredChoiceAndSystemMode() {
        assertEquals(ClawseWidgetProvider.WidgetTheme.SOFT_CLAY, ClawseWidgetProvider.resolveWidgetTheme(null, false))
        assertEquals(ClawseWidgetProvider.WidgetTheme.SOFT_CLAY, ClawseWidgetProvider.resolveWidgetTheme(ScrollDataManager.UI_THEME_SOFT_CLAY, true))
        assertEquals(ClawseWidgetProvider.WidgetTheme.PEARL_LIGHT, ClawseWidgetProvider.resolveWidgetTheme(ScrollDataManager.UI_THEME_CALM_LIGHT, true))
        assertEquals(ClawseWidgetProvider.WidgetTheme.PEARL_DARK, ClawseWidgetProvider.resolveWidgetTheme(ScrollDataManager.UI_THEME_CALM_DARK, false))
        assertEquals(ClawseWidgetProvider.WidgetTheme.PEARL_LIGHT, ClawseWidgetProvider.resolveWidgetTheme(ScrollDataManager.UI_THEME_CALM, false))
        assertEquals(ClawseWidgetProvider.WidgetTheme.PEARL_DARK, ClawseWidgetProvider.resolveWidgetTheme(ScrollDataManager.UI_THEME_CALM, true))
    }

    @Test
    fun widgetCatTileMapsAllNineCats() {
        assertEquals(R.drawable.bg_widget_clay_cat_peach, ClawseWidgetProvider.catTileBgRes(ScrollDataManager.THEME_GINGER))
        assertEquals(R.drawable.bg_widget_clay_cat_butter, ClawseWidgetProvider.catTileBgRes(ScrollDataManager.THEME_CASPER))
        assertEquals(R.drawable.bg_widget_clay_cat_lav, ClawseWidgetProvider.catTileBgRes(ScrollDataManager.THEME_TABBY))
        assertEquals(R.drawable.bg_widget_clay_cat_butter, ClawseWidgetProvider.catTileBgRes(ScrollDataManager.THEME_SATURN))
        assertEquals(R.drawable.bg_widget_clay_cat_mint, ClawseWidgetProvider.catTileBgRes(ScrollDataManager.THEME_ROLEX))
        assertEquals(R.drawable.bg_widget_clay_cat_peach, ClawseWidgetProvider.catTileBgRes(ScrollDataManager.THEME_SALMON))
        assertEquals(R.drawable.bg_widget_clay_cat_rose, ClawseWidgetProvider.catTileBgRes(ScrollDataManager.THEME_KATRINA))
        assertEquals(R.drawable.bg_widget_clay_cat_mint, ClawseWidgetProvider.catTileBgRes(ScrollDataManager.THEME_TONI))
        assertEquals(R.drawable.bg_widget_clay_cat_cyan, ClawseWidgetProvider.catTileBgRes(ScrollDataManager.THEME_CYPHER))
    }
}
