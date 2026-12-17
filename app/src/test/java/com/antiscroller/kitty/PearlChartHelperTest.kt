package com.antiscroller.kitty

import com.antiscroller.kitty.data.ScrollDataManager
import com.antiscroller.kitty.ui.KittyCurtainView
import com.antiscroller.kitty.ui.pearl.PearlCameraWheelMath
import com.antiscroller.kitty.ui.pearl.PearlChartHelper
import com.antiscroller.kitty.ui.pearl.PearlCircularLimitMath
import com.antiscroller.kitty.ui.pearl.PearlSkinsCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class PearlChartHelperTest {

    @Test
    fun weekSlotsAlignMondayToSundayWithTodayHighlighted() {
        val thursday = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 17, 12, 0, 0)
        }
        val history = listOf(
            ScrollDataManager.DailyHistoryItem("2026-12-17", "Today", "Thursday", 12, 25, isToday = true),
            ScrollDataManager.DailyHistoryItem("2026-12-14", "Mon, Dec 14", "Monday", 18, 25, isToday = false)
        )
        val slots = PearlChartHelper.buildWeekSlots(history, defaultLimit = 25, today = thursday)
        assertEquals(7, slots.size)
        assertEquals(listOf("M", "T", "W", "T", "F", "S", "S"), slots.map { it.label })
        assertEquals(18, slots[0].count)
        assertEquals(12, slots[3].count)
        assertTrue(slots[3].isToday)
        assertEquals(1, slots.count { it.isToday })
    }

    @Test
    fun catalogIncludesAllNineClawseCats() {
        val expected = setOf(
            ScrollDataManager.THEME_GINGER,
            ScrollDataManager.THEME_CASPER,
            ScrollDataManager.THEME_TABBY,
            ScrollDataManager.THEME_SATURN,
            ScrollDataManager.THEME_ROLEX,
            ScrollDataManager.THEME_SALMON,
            ScrollDataManager.THEME_KATRINA,
            ScrollDataManager.THEME_TONI,
            ScrollDataManager.THEME_CYPHER
        )
        assertEquals(9, PearlSkinsCatalog.ALL_SKINS.size)
        assertEquals(expected, PearlSkinsCatalog.ALL_SKINS.map { it.themeKey }.toSet())
    }

    @Test
    fun circularLimitMathMapsAndClampsBetweenFiveAnd250() {
        assertEquals(0f, PearlCircularLimitMath.valueToSweepDegrees(5), 0.01f)
        assertEquals(360f, PearlCircularLimitMath.valueToSweepDegrees(250), 0.01f)
        assertEquals(5, PearlCircularLimitMath.angleToValue(0f))
        assertEquals(250, PearlCircularLimitMath.angleToValue(360f))
        assertEquals(128, PearlCircularLimitMath.angleToValue(180f))

        // Dragging clockwise across 12 o'clock clamps at 1f instead of wrapping to 0f
        assertEquals(1.0f, PearlCircularLimitMath.stepFraction(350f, 10f, 0.99f), 0.001f)
        // Dragging counter-clockwise across 12 o'clock clamps at 0f instead of wrapping to 1f
        assertEquals(0.0f, PearlCircularLimitMath.stepFraction(10f, 350f, 0.01f), 0.001f)
    }

    @Test
    fun normalizedPreviewCatsShareEqualVisibleHeightAcrossAllBreeds() {
        val breeds = listOf(
            (628f / 1162f) to (987f / 1162f),
            (605f / 1162f) to (987f / 1162f),
            (588f / 587f) to 1.0f,
            (280f / 475f) to (441f / 475f),
            (280f / 510f) to (465f / 510f),
            (280f / 510f) to (469f / 510f),
            (219f / 310f) to (273f / 310f),
            (850f / 1482f) to (1481f / 1482f),
            (393f / 1066f) to (1065f / 1066f)
        )
        val density = 3f
        val expectedVisiblePx = 136f * density
        breeds.forEach { (aspect, visFrac) ->
            val (w, h) = KittyCurtainView.previewNormalizedCatSize(aspect, visFrac, density)
            assertEquals(expectedVisiblePx, h * visFrac, 0.05f)
            assertEquals(aspect, w / h, 0.001f)
        }
    }

    @Test
    fun cameraWheelCurvePeaksAtCenterAndTapersSymmetrically() {
        assertEquals(0f, PearlCameraWheelMath.arcOffsetY(0f, 18f), 0.001f)
        assertEquals(
            PearlCameraWheelMath.arcOffsetY(-0.5f, 18f),
            PearlCameraWheelMath.arcOffsetY(0.5f, 18f),
            0.001f
        )
        assertEquals(1.0f, PearlCameraWheelMath.depthScale(0f), 0.001f)
        assertEquals(1.0f, PearlCameraWheelMath.depthAlpha(0f), 0.001f)
        assertTrue(PearlCameraWheelMath.depthScale(2f) < PearlCameraWheelMath.depthScale(0.5f))
        assertTrue(PearlCameraWheelMath.depthAlpha(2.5f) < PearlCameraWheelMath.depthAlpha(0.5f))
    }
}
