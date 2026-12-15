package com.antiscroller.kitty.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.antiscroller.kitty.MainActivity
import com.antiscroller.kitty.R
import com.antiscroller.kitty.data.ScrollDataManager

/**
 * Home-screen widget: today's cat, reels used against the cap, and the clean-day streak (or the
 * cat currently on loan). Refreshed by [ScrollDataManager] when the count, day or cat changes.
 */
class ClawseWidgetProvider : AppWidgetProvider() {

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

        private fun render(context: Context): RemoteViews {
            val dm = ScrollDataManager.getInstance(context)
            val count = dm.dailyScrollCount
            val cap = dm.effectiveDailyLimit.coerceAtLeast(1)
            val views = RemoteViews(context.packageName, R.layout.widget_clawse)
            views.setImageViewResource(R.id.widgetCat, loafRes(dm.kittyTheme))
            views.setTextViewText(R.id.widgetCount, "$count")
            views.setTextViewText(R.id.widgetCap, "/ $cap reels")
            views.setProgressBar(R.id.widgetProgress, cap, count.coerceAtMost(cap), false)
            views.setTextViewText(R.id.widgetStreak, statusLine(dm))
            views.setContentDescription(R.id.widgetRoot, "Clawse: $count of $cap reels today. ${statusLine(dm)}")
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
                dm.isInDowntime() -> "🌙 Downtime on"
                loan != null -> {
                    val days = ((dm.loanExpiresAt - System.currentTimeMillis()) / 86_400_000L + 1).coerceAtLeast(1)
                    "🎁 ${loan.replaceFirstChar { it.uppercase() }} for ${days} more day${if (days == 1L) "" else "s"}"
                }
                dm.currentStreak > 0 -> "🔥 ${dm.currentStreak}-day streak"
                else -> "🔥 Start a streak today"
            }
        }
    }
}
