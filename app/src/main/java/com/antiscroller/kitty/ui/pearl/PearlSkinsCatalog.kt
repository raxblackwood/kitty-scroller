package com.antiscroller.kitty.ui.pearl

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import androidx.core.graphics.ColorUtils
import com.antiscroller.kitty.R
import com.antiscroller.kitty.data.ScrollDataManager

data class PearlSkinInfo(
    val themeKey: String,
    val displayName: String,
    val tagline: String,
    val loafRes: Int,
    val glowColor: Int,
    val clayStageColor: Int,
    val clayTileColor: Int
)

object PearlSkinsCatalog {

    val ALL_SKINS: List<PearlSkinInfo> = listOf(
        PearlSkinInfo(
            themeKey = ScrollDataManager.THEME_GINGER,
            displayName = "Ginger",
            tagline = "Classic orange loaf. Loves naps, hates reels.",
            loafRes = R.drawable.kitty_ginger_loaf,
            glowColor = 0xFFF6C98B.toInt(),
            clayStageColor = 0xFFF7E3D7.toInt(),
            clayTileColor = 0xFFCBE8EB.toInt()
        ),
        PearlSkinInfo(
            themeKey = ScrollDataManager.THEME_CASPER,
            displayName = "Casper",
            tagline = "Quietly haunts your feed to guard your limits.",
            loafRes = R.drawable.kitty_casper_loaf,
            glowColor = 0xFFB8CCF2.toInt(),
            clayStageColor = 0xFFF5EED2.toInt(),
            clayTileColor = 0xFFF5EED2.toInt()
        ),
        PearlSkinInfo(
            themeKey = ScrollDataManager.THEME_TABBY,
            displayName = "Tabby",
            tagline = "Dark slate guardian. Silent, watchful, and strict.",
            loafRes = R.drawable.kitty_tabby_loaf,
            glowColor = 0xFF9AA3B2.toInt(),
            clayStageColor = 0xFFE5E4F8.toInt(),
            clayTileColor = 0xFFE5E4F8.toInt()
        ),
        PearlSkinInfo(
            themeKey = ScrollDataManager.THEME_SATURN,
            displayName = "Saturn",
            tagline = "Pull-up champion doing reps on your feed.",
            loafRes = R.drawable.kitty_saturn_loaf,
            glowColor = 0xFFF2B723.toInt(),
            clayStageColor = 0xFFF5EED2.toInt(),
            clayTileColor = 0xFFF5EED2.toInt()
        ),
        PearlSkinInfo(
            themeKey = ScrollDataManager.THEME_ROLEX,
            displayName = "Rolex",
            tagline = "Checking the time so you don't scroll past midnight.",
            loafRes = R.drawable.kitty_rolex_loaf,
            glowColor = 0xFF6AD6A5.toInt(),
            clayStageColor = 0xFFD5EFE2.toInt(),
            clayTileColor = 0xFFD5EFE2.toInt()
        ),
        PearlSkinInfo(
            themeKey = ScrollDataManager.THEME_SALMON,
            displayName = "Salmon",
            tagline = "Fishy alibi to break infinite reels.",
            loafRes = R.drawable.kitty_salmon_loaf,
            glowColor = 0xFFF69B8B.toInt(),
            clayStageColor = 0xFFF7E3D7.toInt(),
            clayTileColor = 0xFFF7E3D7.toInt()
        ),
        PearlSkinInfo(
            themeKey = ScrollDataManager.THEME_KATRINA,
            displayName = "Katrina",
            tagline = "Feisty calico knocking phones out of doomscrolls.",
            loafRes = R.drawable.kitty_katrina_loaf,
            glowColor = 0xFFF08FBF.toInt(),
            clayStageColor = 0xFFF7DCE9.toInt(),
            clayTileColor = 0xFFF7DCE9.toInt()
        ),
        PearlSkinInfo(
            themeKey = ScrollDataManager.THEME_TONI,
            displayName = "Toni",
            tagline = "Stealth ninja cat slicing reels in silence.",
            loafRes = R.drawable.kitty_toni_loaf,
            glowColor = 0xFFA4E663.toInt(),
            clayStageColor = 0xFFD5EFE2.toInt(),
            clayTileColor = 0xFFD5EFE2.toInt()
        ),
        PearlSkinInfo(
            themeKey = ScrollDataManager.THEME_CYPHER,
            displayName = "Cypher",
            tagline = "Cyber calico hacking into your scrolling loop.",
            loafRes = R.drawable.kitty_cypher_loaf,
            glowColor = 0xFF6FE0AE.toInt(),
            clayStageColor = 0xFFCBE8EB.toInt(),
            clayTileColor = 0xFFCBE8EB.toInt()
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

    /** Builds a plush 3-layer pastel clay stage card matching the Soft Clay theme. */
    fun createClayStageDrawable(context: Context, pastelColor: Int): Drawable {
        val d = context.resources.displayMetrics.density
        val outerLip = GradientDrawable().apply {
            setColor(0x1418273A)
            cornerRadius = 26f * d
        }
        val specular = GradientDrawable().apply {
            setColor(0xEBFFFFFF.toInt())
            cornerRadius = 26f * d
        }
        val topTint = ColorUtils.blendARGB(pastelColor, Color.WHITE, 0.25f)
        val bottomTint = ColorUtils.blendARGB(pastelColor, 0xFF18273A.toInt(), 0.04f)
        val fill = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(topTint, bottomTint)
        ).apply {
            cornerRadius = 25f * d
        }
        return LayerDrawable(arrayOf(outerLip, specular, fill)).apply {
            val lipPx = (2f * d).toInt().coerceAtLeast(1)
            val topPx = (1.5f * d).toInt().coerceAtLeast(1)
            val sidePx = (1f * d).toInt().coerceAtLeast(1)
            setLayerInset(1, 0, 0, 0, lipPx)
            setLayerInset(2, sidePx, topPx, sidePx, lipPx)
        }
    }

    /** Builds a soft pastel tile for the 3x3 All 9 cats drawer in Soft Clay mode. */
    fun createClaySkinTileDrawable(context: Context, pastelColor: Int, selected: Boolean): Drawable {
        val d = context.resources.displayMetrics.density
        return GradientDrawable().apply {
            setColor(pastelColor)
            cornerRadius = 16f * d
            if (selected) {
                setStroke((2f * d).toInt().coerceAtLeast(2), Color.parseColor("#2E9FA2"))
            } else {
                setStroke((1f * d).toInt().coerceAtLeast(1), 0x80FFFFFF.toInt())
            }
        }
    }
}
