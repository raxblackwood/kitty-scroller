package com.antiscroller.kitty.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.view.View
import android.widget.RemoteViews
import com.antiscroller.kitty.MainActivity
import com.antiscroller.kitty.R
import com.antiscroller.kitty.data.ScrollDataManager
import com.antiscroller.kitty.ui.pearl.PearlSkinsCatalog

/**
 * Home-screen widget: theme-aware card (Soft Clay White default, Pearl Light, or Pearl Dark)
 * displaying today's cat loaf, reels used against the daily cap, status badge, and streak.
 */
class ClawseWidgetProvider : AppWidgetProvider() {

    enum class WidgetTheme { SOFT_CLAY, PEARL_LIGHT, PEARL_DARK }

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val views = render(context)
        appWidgetIds.forEach { manager.updateAppWidget(it, views) }
    }

    companion object {
        /** Redraws every placed widget; a no-op when none is on the home screen. */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, ClawseWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val views = render(context)
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        fun resolveWidgetTheme(storedRaw: String?, systemDark: Boolean): WidgetTheme = when (storedRaw) {
            null, ScrollDataManager.UI_THEME_SOFT_CLAY -> WidgetTheme.SOFT_CLAY
            ScrollDataManager.UI_THEME_CALM_LIGHT, ScrollDataManager.UI_THEME_LIGHT -> WidgetTheme.PEARL_LIGHT
            ScrollDataManager.UI_THEME_CALM_DARK, ScrollDataManager.UI_THEME_DARK, ScrollDataManager.UI_THEME_PIXEL -> WidgetTheme.PEARL_DARK
            ScrollDataManager.UI_THEME_CALM -> if (systemDark) WidgetTheme.PEARL_DARK else WidgetTheme.PEARL_LIGHT
            else -> WidgetTheme.SOFT_CLAY
        }

        fun catTileBgRes(kittyTheme: String): Int = when (kittyTheme.lowercase()) {
            ScrollDataManager.THEME_GINGER, ScrollDataManager.THEME_ORANGE, ScrollDataManager.THEME_SALMON -> R.drawable.bg_widget_clay_cat_peach
            ScrollDataManager.THEME_CASPER, ScrollDataManager.THEME_SATURN -> R.drawable.bg_widget_clay_cat_butter
            ScrollDataManager.THEME_TABBY, ScrollDataManager.THEME_BLACK -> R.drawable.bg_widget_clay_cat_lav
            ScrollDataManager.THEME_ROLEX, ScrollDataManager.THEME_TONI -> R.drawable.bg_widget_clay_cat_mint
            ScrollDataManager.THEME_KATRINA -> R.drawable.bg_widget_clay_cat_rose
            ScrollDataManager.THEME_CYPHER -> R.drawable.bg_widget_clay_cat_cyan
            else -> R.drawable.bg_widget_clay_cat_peach
        }

        fun loafRes(theme: String): Int = when (theme) {
            ScrollDataManager.THEME_TABBY, ScrollDataManager.THEME_BLACK -> R.drawable.kitty_tabby_loaf
            ScrollDataManager.THEME_SATURN -> R.drawable.kitty_saturn_loaf
            ScrollDataManager.THEME_ROLEX -> R.drawable.kitty_rolex_loaf
            ScrollDataManager.THEME_SALMON -> R.drawable.kitty_salmon_loaf
            ScrollDataManager.THEME_KATRINA -> R.drawable.kitty_katrina_loaf
            ScrollDataManager.THEME_CASPER -> R.drawable.kitty_casper_loaf
            ScrollDataManager.THEME_TONI -> R.drawable.kitty_toni_loaf
            ScrollDataManager.THEME_CYPHER -> R.drawable.kitty_cypher_loaf
            else -> R.drawable.kitty_ginger_loaf
        }

        fun shouldShowGuardianDual(
            isParentalSubscribed: Boolean,
            guardianCodes: Set<String>,
            cachedChild: ScrollDataManager.CachedPairedChild?
        ): Boolean = isParentalSubscribed && cachedChild != null && cachedChild.code in guardianCodes

        private fun render(context: Context): RemoteViews {
            val dm = ScrollDataManager.getInstance(context)
            val count = dm.dailyScrollCount
            val cap = dm.effectiveDailyLimit.coerceAtLeast(1)
            val systemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val widgetTheme = resolveWidgetTheme(dm.getStoredUiThemeRaw(), systemDark)

            val layoutRes = when (widgetTheme) {
                WidgetTheme.SOFT_CLAY -> R.layout.widget_clawse
                WidgetTheme.PEARL_LIGHT -> R.layout.widget_clawse_pearl_light
                WidgetTheme.PEARL_DARK -> R.layout.widget_clawse_pearl_dark
            }
            val views = RemoteViews(context.packageName, layoutRes)

            if (widgetTheme == WidgetTheme.SOFT_CLAY) {
                views.setInt(R.id.widgetCatBox, "setBackgroundResource", catTileBgRes(dm.kittyTheme))
            }
            views.setImageViewResource(R.id.widgetCat, loafRes(dm.kittyTheme))

            val cachedChild = dm.loadCachedPairedChild()
            val dual = shouldShowGuardianDual(dm.isParentalSubscribed, dm.guardianModeLinkCodes, cachedChild)
            if (dual && cachedChild != null) {
                views.setViewVisibility(R.id.widgetSingleBody, View.GONE)
                views.setViewVisibility(R.id.widgetGuardianDualBody, View.VISIBLE)

                views.setTextViewText(R.id.widgetDualYouCount, "$count")
                views.setTextViewText(R.id.widgetDualYouCap, "/ $cap")
                views.setProgressBar(R.id.widgetDualYouProgress, cap, count.coerceAtMost(cap), false)

                val childShort = cachedChild.deviceName.split(" ").firstOrNull().orEmpty().ifEmpty { "Child" }
                val kidLabel = when {
                    cachedChild.isOffline -> "$childShort · Offline"
                    cachedChild.isReelsAllowed -> "$childShort · Off"
                    else -> childShort
                }
                val childCap = cachedChild.dailyLimit.takeIf { it > 0 } ?: 25
                val childCount = cachedChild.todayScrollCount.coerceAtLeast(0)
                views.setTextViewText(R.id.widgetDualKidLabel, kidLabel)
                views.setTextViewText(R.id.widgetDualKidCount, "$childCount")
                views.setTextViewText(R.id.widgetDualKidCap, "/ $childCap")
                views.setProgressBar(R.id.widgetDualKidProgress, childCap, childCount.coerceAtMost(childCap), false)

                views.setContentDescription(
                    R.id.widgetRoot,
                    "Clawse: You $count of $cap, $childShort $childCount of $childCap reels today."
                )
            } else {
                views.setViewVisibility(R.id.widgetSingleBody, View.VISIBLE)
                views.setViewVisibility(R.id.widgetGuardianDualBody, View.GONE)
                views.setTextViewText(R.id.widgetCount, "$count")
                views.setTextViewText(R.id.widgetCap, "/ $cap")
                views.setProgressBar(R.id.widgetProgress, cap, count.coerceAtMost(cap), false)

                val isDowntime = dm.isInDowntime()
                val isWarn = isDowntime || count >= cap
                val badgeText = when {
                    isDowntime -> "Downtime"
                    count >= cap -> "Limit"
                    else -> PearlSkinsCatalog.byTheme(dm.kittyTheme).displayName
                }
                views.setTextViewText(R.id.widgetBadge, badgeText)

                val (badgeBg, badgeInk) = when (widgetTheme) {
                    WidgetTheme.SOFT_CLAY -> if (isWarn) {
                        R.drawable.bg_widget_badge_clay_warn to 0xFF473B10.toInt()
                    } else {
                        R.drawable.bg_widget_badge_clay_ok to 0xFF184E35.toInt()
                    }
                    WidgetTheme.PEARL_LIGHT -> if (isWarn) {
                        R.drawable.bg_widget_badge_pearl_light_warn to 0xFF8A5A00.toInt()
                    } else {
                        R.drawable.bg_widget_badge_pearl_light_ok to 0xFF1B6B3A.toInt()
                    }
                    WidgetTheme.PEARL_DARK -> if (isWarn) {
                        R.drawable.bg_widget_badge_dark_warn to 0xFFF4C56A.toInt()
                    } else {
                        R.drawable.bg_widget_badge_dark_ok to 0xFF7AE0A8.toInt()
                    }
                }
                views.setInt(R.id.widgetBadge, "setBackgroundResource", badgeBg)
                views.setTextColor(R.id.widgetBadge, badgeInk)

                val line = statusLine(dm)
                views.setTextViewText(R.id.widgetStreak, line)
                views.setContentDescription(R.id.widgetRoot, "Clawse: $count of $cap reels today. $line")
            }

            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widgetRoot, open)
            return views
        }

        private fun statusLine(dm: ScrollDataManager): String {
            val loan = dm.loanedTheme
            return when {
                dm.isInDowntime() -> "Downtime on"
                loan != null -> {
                    val days = ((dm.loanExpiresAt - System.currentTimeMillis()) / 86_400_000L + 1).coerceAtLeast(1)
                    "${loan.replaceFirstChar { it.uppercase() }} for $days more day${if (days == 1L) "" else "s"}"
                }
                dm.currentStreak > 0 -> "${dm.currentStreak}-day streak"
                else -> "Start a streak today"
            }
        }
    }
}
