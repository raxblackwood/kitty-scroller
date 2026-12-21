package com.antiscroller.kitty.ui.pearl

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.antiscroller.kitty.R
import com.antiscroller.kitty.databinding.ActivityMainPearlBinding

/**
 * Applies Soft Clay White (Light-only) porcelain surfaces, Figtree typography weights,
 * and tinted ambient elevation without altering Pearl Light/Dark defaults.
 */
object PearlSoftClayStyler {

    private const val CLAY_AMBIENT_SHADOW = 0x2418273A
    private const val CLAY_SPOT_SHADOW = 0x1A18273A

    fun applySoftShadow(view: View, elevationDp: Float) {
        val d = view.resources.displayMetrics.density
        view.elevation = elevationDp * d
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            view.outlineAmbientShadowColor = CLAY_AMBIENT_SHADOW
            view.outlineSpotShadowColor = CLAY_SPOT_SHADOW
        }
    }

    fun applyTypography(context: Context, root: View) {
        val regular = ResourcesCompat.getFont(context, R.font.figtree_regular) ?: return
        val medium = ResourcesCompat.getFont(context, R.font.figtree_medium) ?: regular
        val semibold = ResourcesCompat.getFont(context, R.font.figtree_semibold) ?: medium
        applyTypographyRecursive(root, regular, medium, semibold)
    }

    private fun applyTypographyRecursive(
        view: View,
        regular: Typeface,
        medium: Typeface,
        semibold: Typeface
    ) {
        when (view) {
            is PearlWeekBarView -> view.softClayMode = true
            is PearlCircularLimitView -> view.softClayMode = true
            is PearlToggleView -> view.onClaySurface = true
            is TextView -> {
                val id = view.id
                when (id) {
                    R.id.tvScrollCount, R.id.tvReelLimitNumber, R.id.tvGuardianChildCount, R.id.tvGamesHeroValue -> {
                        view.setTypeface(medium, Typeface.NORMAL)
                    }
                    R.id.tvSkinNameMonospace -> {
                        view.setTypeface(semibold, Typeface.NORMAL)
                        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
                        view.letterSpacing = -0.02f
                    }
                    R.id.tvHomeCatStatus,
                    R.id.tvGuardianLiveChip,
                    R.id.tvGuardianChildPill,
                    R.id.tvGuardianGuardToggleLabel,
                    R.id.tvGuardianSwipeUpLabel,
                    R.id.tvSkinBadge,
                    R.id.tvMenuReelLimitValue,
                    R.id.tvMenuThemeValue,
                    R.id.tvMenuPurrValue,
                    R.id.tvSwipeUpLabel,
                    R.id.tvSwipeDownLabel -> {
                        view.setTypeface(medium, Typeface.NORMAL)
                    }
                    else -> {
                        val isBold = view.typeface?.isBold == true
                        view.setTypeface(if (isBold) semibold else regular, Typeface.NORMAL)
                    }
                }
            }
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                applyTypographyRecursive(view.getChildAt(i), regular, medium, semibold)
            }
        }
    }

    fun styleRootChrome(activity: Activity, binding: ActivityMainPearlBinding) {
        val d = activity.resources.displayMetrics.density
        val ink = ContextCompat.getColor(activity, R.color.clay_ink)
        val soft = ContextCompat.getColor(activity, R.color.clay_ink_soft)
        val faint = ContextCompat.getColor(activity, R.color.clay_ink_faint)

        // Page porcelain canvas across all layers
        binding.pearlRoot.setBackgroundResource(R.drawable.bg_clay_page)
        binding.layerHome.setBackgroundResource(R.drawable.bg_clay_page)
        binding.layerGamesHome.setBackgroundResource(R.drawable.bg_clay_page)
        binding.layerGuardianHome.setBackgroundResource(R.drawable.bg_clay_page)
        binding.layerModes.setBackgroundResource(R.drawable.bg_clay_page)
        binding.layerSkins.setBackgroundResource(R.drawable.bg_clay_page)
        binding.layerSubPage.setBackgroundResource(R.drawable.bg_clay_page)

        // Home brand lockup + cat loaf pill
        binding.ivHomeBrandIcon.visibility = View.VISIBLE
        (binding.ivHomeBrandIcon.drawable as? BitmapDrawable)?.isFilterBitmap = false
        applySoftShadow(binding.ivHomeBrandIcon, 3f)
        binding.tvHomeBrandTitle.setTextColor(soft)
        applySoftShadow(binding.badgeHeaderStatus, 2.5f)
        binding.bannerAccessibilityFix.setBackgroundResource(R.drawable.bg_clay_pill_bad)
        applySoftShadow(binding.bannerAccessibilityFix, 3f)
        binding.btnAccessibilityFixNow.setBackgroundResource(R.drawable.bg_clay_btn_primary)
        binding.btnAccessibilityFixNow.setTextColor(Color.WHITE)

        // Guardian Home brand lockup + capsule + bars + swipe pill
        binding.ivGuardianBrandIcon.visibility = View.VISIBLE
        (binding.ivGuardianBrandIcon.drawable as? BitmapDrawable)?.isFilterBitmap = false
        applySoftShadow(binding.ivGuardianBrandIcon, 3f)
        binding.tvGuardianBrandTitle.setTextColor(soft)
        binding.badgeGuardianHeaderStatus.let { applySoftShadow(it, 2.5f) }
        applySoftShadow(binding.pillGuardianChildName, 3f)
        applySoftShadow(binding.pillGuardianGuardToggle, 3f)
        binding.toggleGuardianGuard.onClaySurface = true
        binding.tvGuardianChildCount.setTextColor(ink)
        binding.tvGuardianChildSub.setTextColor(faint)
        binding.guardianWeekBars.softClayMode = true
        binding.tvGuardianWeekTitle.setTextColor(faint)
        binding.tvGuardianLastSeen.setTextColor(faint)

        binding.pillHomeCatCompanion.visibility = View.VISIBLE
        applySoftShadow(binding.pillHomeCatCompanion, 3f)
        binding.tvScrollCount.setTextColor(ink)
        binding.tvScrollSubtitle.setTextColor(faint)

        // Games Time-Bound Home Soft Clay surfaces
        binding.tvGamesBrandTitle.setTextColor(soft)
        applySoftShadow(binding.badgeGamesHeaderStatus, 2.5f)
        applySoftShadow(binding.pillGamesStatus, 3f)
        binding.tvGamesHeroValue.setTextColor(ink)
        binding.tvGamesHeroSubtitle.setTextColor(faint)
        binding.tvGamesFootnote.setTextColor(faint)
        binding.btnGamesSetCap.setBackgroundResource(R.drawable.bg_clay_card)
        binding.btnGamesSetCap.setTextColor(ink)
        applySoftShadow(binding.btnGamesSetCap, 4f)
        binding.btnGamesToggleBlock.setBackgroundResource(R.drawable.bg_clay_btn_primary)
        binding.btnGamesToggleBlock.setTextColor(Color.WHITE)
        applySoftShadow(binding.btnGamesToggleBlock, 4f)
        binding.btnGamesGrace10m.setBackgroundResource(R.drawable.bg_clay_pill_warn)
        binding.btnGamesGrace10m.setTextColor(ContextCompat.getColor(activity, R.color.clay_butter_ink))
        applySoftShadow(binding.btnGamesGrace10m, 3f)
        binding.tvGamesSwipeUpLabel.setTextColor(soft)

        // Home "This week" minimal bars directly on porcelain canvas (no box, no recessed wells)
        binding.homeBarsContainer.background = null
        binding.homeBarsContainer.setPadding(0, 0, 0, 0)
        binding.homeBarsContainer.elevation = 0f
        binding.homeWeekBars.softClayMode = true
        binding.tvHomeStreakMini.setTextColor(faint)

        // Swipe up / down unboxed rhythmic cues (no pill border or shadow)
        val cyan = ContextCompat.getColorStateList(activity, R.color.clay_cyan_accent)
        binding.btnSwipeUpModesHint.background = null
        binding.btnSwipeUpModesHint.elevation = 0f
        binding.ivSwipeUpChevronTop.imageTintList = cyan
        binding.ivSwipeUpChevronBottom.imageTintList = cyan
        binding.tvSwipeUpLabel.setTextColor(soft)

        binding.btnGuardianSwipeUpModesHint.background = null
        binding.btnGuardianSwipeUpModesHint.elevation = 0f
        binding.ivGuardianSwipeUpChevronTop.imageTintList = cyan
        binding.ivGuardianSwipeUpChevronBottom.imageTintList = cyan
        binding.tvGuardianSwipeUpLabel.setTextColor(soft)

        binding.btnSwipeDownHomeHint.background = null
        binding.btnSwipeDownHomeHint.elevation = 0f
        binding.ivSwipeDownChevronTop.imageTintList = cyan
        binding.ivSwipeDownChevronBottom.imageTintList = cyan
        binding.tvSwipeDownLabel.setTextColor(soft)

        // Modes header + monochrome floating Settings popover
        binding.tvModesTitle.setTextColor(ink)
        binding.btnModesSettingsGear.setBackgroundResource(R.drawable.bg_clay_circle_btn)
        binding.btnModesSettingsGear.imageTintList = ContextCompat.getColorStateList(activity, R.color.clay_ink)
        applySoftShadow(binding.btnModesSettingsGear, 3f)

        binding.cardSettingsPopover.setBackgroundResource(R.drawable.bg_clay_popover)
        applySoftShadow(binding.cardSettingsPopover, 12f)
        binding.tvMenuReelLimitValue.setTextColor(faint)
        binding.tvMenuThemeValue.setTextColor(faint)
        binding.tvMenuPurrValue.setTextColor(faint)

        // Skins chrome: recessed curtain window + bottom equip clay pill + dark primary "+"
        binding.btnSkinsBack.setBackgroundResource(R.drawable.bg_clay_circle_btn)
        binding.btnSkinsBack.imageTintList = ContextCompat.getColorStateList(activity, R.color.clay_ink)
        applySoftShadow(binding.btnSkinsBack, 3f)

        binding.skinCurtainFrame.setBackgroundResource(R.drawable.bg_clay_recess)
        val framePad = (4f * d).toInt()
        binding.skinCurtainFrame.setPadding(framePad, framePad, framePad, 0)
        binding.skinCurtainPreview.cornerRadius = 15f * d

        binding.tvSkinNameMonospace.setTextColor(ink)
        binding.tvSkinTagline.setTextColor(soft)
        binding.tvSkinCounter.setTextColor(faint)

        binding.skinEquipBar.setBackgroundResource(R.drawable.bg_clay_equip_bar)
        applySoftShadow(binding.skinEquipBar, 6f)
        binding.btnSkinEquip.setTextColor(ink)
        binding.btnSkinsDrawerPlus.setBackgroundResource(R.drawable.bg_clay_btn_primary)
        binding.btnSkinsDrawerPlus.imageTintList = ContextCompat.getColorStateList(activity, android.R.color.white)

        binding.sheetAllSkins.setBackgroundResource(R.drawable.bg_clay_sheet)
        binding.btnUnlockAllSkinsChip.setBackgroundResource(R.drawable.bg_clay_pill_warn)
        binding.btnUnlockAllSkinsChip.setTextColor(ContextCompat.getColor(activity, R.color.clay_butter_ink))

        // Sub-page back button & title
        binding.btnSubPageBack.setBackgroundResource(R.drawable.bg_clay_circle_btn)
        binding.btnSubPageBack.imageTintList = ContextCompat.getColorStateList(activity, R.color.clay_ink)
        applySoftShadow(binding.btnSubPageBack, 3f)
        binding.tvSubPageTitle.setTextColor(ink)

        applyTypography(activity, binding.pearlRoot)
    }

    fun styleInflatedSubPage(activity: Activity, root: View) {
        root.findViewById<View?>(R.id.btnLimitMinus)?.apply {
            setBackgroundResource(R.drawable.bg_clay_circle_btn)
            applySoftShadow(this, 3f)
        }
        root.findViewById<View?>(R.id.btnLimitPlus)?.apply {
            setBackgroundResource(R.drawable.bg_clay_circle_btn)
            applySoftShadow(this, 3f)
        }
        root.findViewById<TextView?>(R.id.btnReelLimitSave)?.apply {
            setBackgroundResource(R.drawable.bg_clay_btn_primary)
            setTextColor(Color.WHITE)
            applySoftShadow(this, 4f)
        }
        root.findViewById<View?>(R.id.cardHistoryStreak)?.apply {
            setBackgroundResource(R.drawable.bg_clay_tile_mint)
            applySoftShadow(this, 5f)
        }
        root.findViewById<View?>(R.id.historyBarsChart)?.let { chart ->
            (chart.parent as? View)?.apply {
                setBackgroundResource(R.drawable.bg_clay_card)
                applySoftShadow(this, 5f)
            }
        }
        root.findViewById<View?>(R.id.tvHistoryBestDay)?.let { bestTv ->
            (bestTv.parent as? View)?.apply {
                setBackgroundResource(R.drawable.bg_clay_card)
                applySoftShadow(this, 5f)
            }
        }
        root.findViewById<View?>(R.id.howGlowCard)?.apply {
            setBackgroundResource(R.drawable.bg_clay_card)
            applySoftShadow(this, 6f)
        }
        root.findViewById<ViewGroup?>(R.id.btnHowGotIt)?.apply {
            setBackgroundResource(R.drawable.bg_clay_equip_bar)
            (getChildAt(1) as? View)?.setBackgroundResource(R.drawable.bg_clay_btn_primary)
            applySoftShadow(this, 6f)
        }
        root.findViewById<ViewGroup?>(R.id.btnAppDetailSave)?.apply {
            setBackgroundResource(R.drawable.bg_clay_equip_bar)
            (getChildAt(1) as? View)?.setBackgroundResource(R.drawable.bg_clay_btn_primary)
            applySoftShadow(this, 6f)
        }
        applyTypography(activity, root)
    }

    fun styleInflatedSheet(activity: Activity, root: View) {
        val sheetIds = intArrayOf(R.id.sheetStrictBody, R.id.sheetGuardianBody, R.id.sheetDowntimeBody)
        for (id in sheetIds) {
            root.findViewById<View?>(id)?.setBackgroundResource(R.drawable.bg_clay_sheet)
        }
        applyTypography(activity, root)
    }

    fun styleModesIconBubble(activity: Activity, iconView: ImageView) {
        iconView.setBackgroundResource(R.drawable.bg_clay_icon_bubble)
        applySoftShadow(iconView, 2f)
    }
}
