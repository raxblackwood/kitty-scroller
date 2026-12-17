package com.antiscroller.kitty.ui

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import com.antiscroller.kitty.R
import com.antiscroller.kitty.data.ScrollDataManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * The layout for the active UI theme. Clawse ("calm") loads the "_calm" twin of a light layout; the twin
 * keeps the light layout's view ids and types, so the existing view code and bindings work unchanged.
 */
fun themedLayout(context: Context, light: Int, dark: Int): Int =
    when (ScrollDataManager.getInstance(context).getUiTheme()) {
        ScrollDataManager.UI_THEME_CALM_LIGHT, ScrollDataManager.UI_THEME_CALM_DARK -> calmTwin(context, light)
        ScrollDataManager.UI_THEME_DARK -> dark
        else -> light
    }

private fun calmTwin(context: Context, light: Int): Int {
    val res = context.resources
    val twin = res.getIdentifier(res.getResourceEntryName(light).replace("_light", "_calm"), "layout", context.packageName)
    return if (twin != 0) twin else light
}

/**
 * Pins the app's day or night resources to the chosen theme: Clawse Light is always day and Clawse Dark always night,
 * whatever the phone is set to. The other themes keep following the phone (they use no night resources).
 */
fun applyThemeNightMode(context: Context) {
    val raw = ScrollDataManager.getInstance(context).getStoredUiThemeRaw()
    AppCompatDelegate.setDefaultNightMode(
        when (raw) {
            ScrollDataManager.UI_THEME_CALM_LIGHT, ScrollDataManager.UI_THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            ScrollDataManager.UI_THEME_CALM_DARK, ScrollDataManager.UI_THEME_DARK, ScrollDataManager.UI_THEME_PIXEL -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
    )
}

/** The Clawse twin of a Sticker Pop colour or drawable (same name with "sticker" swapped for "calm"); other themes get the id back. */
fun calmSkin(context: Context, id: Int): Int {
    if (!ScrollDataManager.isCalm(ScrollDataManager.getInstance(context).getUiTheme())) return id
    val res = context.resources
    val twin = res.getIdentifier(res.getResourceEntryName(id).replace("sticker", "calm"), res.getResourceTypeName(id), context.packageName)
    return if (twin != 0) twin else id
}

fun Context.themedDialog(): MaterialAlertDialogBuilder {
    val theme = ScrollDataManager.getInstance(this).getUiTheme()
    val overlay = when {
        ScrollDataManager.isCalm(theme) -> R.style.ThemeOverlay_Clawse_Dialog_Calm
        theme == ScrollDataManager.UI_THEME_DARK -> R.style.ThemeOverlay_Clawse_Dialog_Pixel
        else -> R.style.ThemeOverlay_Clawse_Dialog_Light
    }
    return MaterialAlertDialogBuilder(this, overlay)
}
