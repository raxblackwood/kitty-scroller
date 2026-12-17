package com.antiscroller.kitty

import com.antiscroller.kitty.ui.KittyCurtainView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CurtainPreviewSizeTest {

    // Sprite width / height for every breed, as used by the curtain view
    private val aspects = listOf(0.540f, 0.549f, 0.574f, 0.589f, 588f / 587f, 393f / 1066f)

    @Test
    fun everyCatFitsTheSharedBoxOnAnyScreenDensity() {
        for (density in listOf(2f, 2.625f, 3f, 3.5f)) {
            for (aspect in aspects) {
                val (w, h) = KittyCurtainView.previewCatSize(aspect, density)
                assertTrue("height at aspect $aspect", h <= 150f * density + 0.01f)
                assertTrue("width at aspect $aspect", w <= 96f * density + 0.01f)
                assertEquals("aspect is kept", aspect, w / h, 0.001f)
            }
        }
    }

    @Test
    fun tallCatsAllShareTheSameHeightAndTheSquareOneIsShorter() {
        val density = 3f
        val tall = listOf(0.540f, 0.549f, 0.574f, 0.589f, 393f / 1066f).map { KittyCurtainView.previewCatSize(it, density).second }
        assertTrue("tall cats share a height", tall.all { it == tall.first() })
        assertTrue("the square pose is shorter", KittyCurtainView.previewCatSize(588f / 587f, density).second < tall.first())
    }

    @Test
    fun theSameCatIsTheSameDpSizeOnEveryDensity() {
        val a = KittyCurtainView.previewCatSize(0.540f, 2f).second / 2f
        val b = KittyCurtainView.previewCatSize(0.540f, 3.5f).second / 3.5f
        assertEquals(a, b, 0.01f)
    }
}
