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
        ScrollDataManager.UI_THEME_SOFT_CLAY,
        ScrollDataManager.UI_THEME_CALM_LIGHT,
        ScrollDataManager.UI_THEME_CALM_DARK -> calmTwin(light)
        ScrollDataManager.UI_THEME_DARK -> dark
        else -> light
    }

/** Static mapping keeps *_calm layouts reachable under release resource shrinking. */
private fun calmTwin(light: Int): Int = when (light) {
    R.layout.dialog_guardian_role_light -> R.layout.dialog_guardian_role_calm
    R.layout.dialog_change_limit_light -> R.layout.dialog_change_limit_calm
    R.layout.dialog_app_rule_config_light -> R.layout.dialog_app_rule_config_calm
    R.layout.dialog_onboarding_light -> R.layout.dialog_onboarding_calm
    R.layout.item_onboarding_slide_light -> R.layout.item_onboarding_slide_calm
    R.layout.dialog_initial_setup_light -> R.layout.dialog_initial_setup_calm
    R.layout.activity_breathing_friction_light -> R.layout.activity_breathing_friction_calm
    R.layout.dialog_paywall_light -> R.layout.dialog_paywall_calm
    R.layout.dialog_redeem_promo_light -> R.layout.dialog_redeem_promo_calm
    R.layout.dialog_progress_history_light -> R.layout.dialog_progress_history_calm
    else -> light
}

/**
 * Pins the app's day or night resources to the chosen theme: Soft Clay and Pearl Light are always day,
 * Pearl Dark always night, and "calm" (Match phone) follows the system setting.
 */
fun applyThemeNightMode(context: Context) {
    val raw = ScrollDataManager.getInstance(context).getStoredUiThemeRaw()
    AppCompatDelegate.setDefaultNightMode(
        when (raw) {
            null,
            ScrollDataManager.UI_THEME_SOFT_CLAY,
            ScrollDataManager.UI_THEME_CALM_LIGHT,
            ScrollDataManager.UI_THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            ScrollDataManager.UI_THEME_CALM_DARK,
            ScrollDataManager.UI_THEME_DARK,
            ScrollDataManager.UI_THEME_PIXEL -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
    )
}

/** The Clawse twin of a Sticker Pop colour or drawable; other themes get the id back. */
fun calmSkin(context: Context, id: Int): Int {
    val active = ScrollDataManager.getInstance(context).getUiTheme()
    if (!ScrollDataManager.isCalm(active) && !ScrollDataManager.isSoftClay(active)) return id
    return when (id) {
        R.color.sticker_bg -> R.color.calm_bg
        R.drawable.bg_sticker_card_paper -> R.drawable.bg_calm_card_paper
        R.color.sticker_ink_muted -> R.color.calm_ink_muted
        R.drawable.bg_sticker_card_mint -> R.drawable.bg_calm_card_mint
        R.color.sticker_ink -> R.color.calm_ink
        else -> id
    }
}

fun Context.themedDialog(): MaterialAlertDialogBuilder {
    val theme = ScrollDataManager.getInstance(this).getUiTheme()
    val overlay = when {
        ScrollDataManager.isCalm(theme) || ScrollDataManager.isSoftClay(theme) -> R.style.ThemeOverlay_Clawse_Dialog_Calm
        theme == ScrollDataManager.UI_THEME_DARK -> R.style.ThemeOverlay_Clawse_Dialog_Pixel
        else -> R.style.ThemeOverlay_Clawse_Dialog_Light
    }
    return MaterialAlertDialogBuilder(this, overlay)
}
