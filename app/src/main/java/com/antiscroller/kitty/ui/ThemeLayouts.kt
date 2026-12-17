package com.antiscroller.kitty.ui

import android.content.Context
import com.antiscroller.kitty.data.ScrollDataManager

/**
 * The layout for the active UI theme. Clawse ("calm") loads the "_calm" twin of a light layout; the twin
 * keeps the light layout's view ids and types, so the existing view code and bindings work unchanged.
 */
fun themedLayout(context: Context, light: Int, dark: Int): Int =
    when (ScrollDataManager.getInstance(context).getUiTheme()) {
        ScrollDataManager.UI_THEME_CALM -> calmTwin(context, light)
        ScrollDataManager.UI_THEME_DARK -> dark
        else -> light
    }

private fun calmTwin(context: Context, light: Int): Int {
    val res = context.resources
    val twin = res.getIdentifier(res.getResourceEntryName(light).replace("_light", "_calm"), "layout", context.packageName)
    return if (twin != 0) twin else light
}
