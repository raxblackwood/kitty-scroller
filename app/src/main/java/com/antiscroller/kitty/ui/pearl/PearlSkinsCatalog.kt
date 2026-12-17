package com.antiscroller.kitty.ui.pearl

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import androidx.core.graphics.ColorUtils
import com.antiscroller.kitty.R
import com.antiscroller.kitty.data.ScrollDataManager

data class PearlSkinInfo(
    val themeKey: String,
    val displayName: String,
    val tagline: String,
    val loafRes: Int,
    val glowColor: Int
)

object PearlSkinsCatalog {

    val ALL_SKINS: List<PearlSkinInfo> = listOf(
        PearlSkinInfo(
            themeKey = ScrollDataManager.THEME_GINGER,
            displayName = "Ginger",
            tagline = "Classic orange loaf. Loves naps, hates reels.",
            loafRes = R.drawable.kitty_ginger_loaf,
            glowColor = 0xFFF6C98B.toInt()
        ),
        PearlSkinInfo(
            themeKey = ScrollDataManager.THEME_CASPER,
            displayName = "Casper",
            tagline = "Quietly haunts your feed to guard your limits.",
            loafRes = R.drawable.kitty_casper_loaf,
            glowColor = 0xFFB8CCF2.toInt()
        ),
        PearlSkinInfo(
            themeKey = ScrollDataManager.THEME_TABBY,
            displayName = "Tabby",
            tagline = "Dark slate guardian. Silent, watchful, and strict.",
            loafRes = R.drawable.kitty_tabby_loaf,
            glowColor = 0xFF9AA3B2.toInt()
        ),
        PearlSkinInfo(
            themeKey = ScrollDataManager.THEME_SATURN,
            displayName = "Saturn",
            tagline = "Pull-up champion doing reps on your feed.",
            loafRes = R.drawable.kitty_saturn_loaf,
            glowColor = 0xFFF2B723.toInt()
        ),
        PearlSkinInfo(
            themeKey = ScrollDataManager.THEME_ROLEX,
            displayName = "Rolex",
            tagline = "Checking the time so you don't scroll past midnight.",
            loafRes = R.drawable.kitty_rolex_loaf,
            glowColor = 0xFF6AD6A5.toInt()
        ),
        PearlSkinInfo(
            themeKey = ScrollDataManager.THEME_SALMON,
            displayName = "Salmon",
            tagline = "Fishy alibi to break infinite reels.",
            loafRes = R.drawable.kitty_salmon_loaf,
            glowColor = 0xFFF69B8B.toInt()
        ),
        PearlSkinInfo(
            themeKey = ScrollDataManager.THEME_KATRINA,
            displayName = "Katrina",
            tagline = "Feisty calico knocking phones out of doomscrolls.",
            loafRes = R.drawable.kitty_katrina_loaf,
            glowColor = 0xFFF08FBF.toInt()
        ),
        PearlSkinInfo(
            themeKey = ScrollDataManager.THEME_TONI,
            displayName = "Toni",
            tagline = "Stealth ninja cat slicing reels in silence.",
            loafRes = R.drawable.kitty_toni_loaf,
            glowColor = 0xFFA4E663.toInt()
        ),
        PearlSkinInfo(
            themeKey = ScrollDataManager.THEME_CYPHER,
            displayName = "Cypher",
            tagline = "Cyber calico hacking into your scrolling loop.",
            loafRes = R.drawable.kitty_cypher_loaf,
            glowColor = 0xFF6FE0AE.toInt()
        )
    )

    fun byTheme(theme: String): PearlSkinInfo =
        ALL_SKINS.firstOrNull { it.themeKey.equals(theme, ignoreCase = true) } ?: ALL_SKINS.first()

    fun indexOf(theme: String): Int =
        ALL_SKINS.indexOfFirst { it.themeKey.equals(theme, ignoreCase = true) }.coerceAtLeast(0)

    /** Builds the liquid-glass radial glow card background matching the reference board in day or night. */
    fun createGlowCardDrawable(context: Context, glowColor: Int): GradientDrawable {
        val d = context.resources.displayMetrics.density
        val isNight = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val center = if (isNight) {
            ColorUtils.setAlphaComponent(glowColor, 0x70)
        } else {
            ColorUtils.setAlphaComponent(glowColor, 0xAA)
        }
        val mid = if (isNight) Color.parseColor("#B825242B") else Color.parseColor("#8CFFFFFF")
        val edge = if (isNight) Color.parseColor("#E61C1B21") else Color.parseColor("#E0FFFFFF")
        val border = if (isNight) Color.parseColor("#4A4856") else Color.parseColor("#F2FFFFFF")

        return GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(center, mid, edge)
        ).apply {
            gradientType = GradientDrawable.RADIAL_GRADIENT
            setGradientCenter(0.5f, 0.42f)
            gradientRadius = 260f * d
            cornerRadius = 30f * d
            setStroke((1.2f * d).toInt().coerceAtLeast(1), border)
        }
    }
}
