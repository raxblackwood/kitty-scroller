package com.antiscroller.kitty

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * The Clawse (calm) home screen and sheets are inflated and then bound through the Sticker Pop
 * (light) ViewBinding classes, so each calm layout must keep every view id, with the same view type,
 * as its light original. A missing id would crash default-theme users at launch.
 */
class CalmLayoutParityTest {

    private val layoutDir = File("src/main/res/layout")

    private fun idsToTypes(name: String): Map<String, String> {
        val xml = File(layoutDir, name).readText()
        val tag = Regex("""<([A-Za-z0-9_.]+)\b([^<>]*)>""")
        val id = Regex("""android:id="@\+id/(\w+)"""")
        return tag.findAll(xml).mapNotNull { m ->
            id.find(m.groupValues[2])?.let { it.groupValues[1] to m.groupValues[1] }
        }.toMap()
    }

    private fun assertParity(light: String, calm: String) {
        val expected = idsToTypes(light)
        val actual = idsToTypes(calm)
        assertEquals("$calm must keep every id and view type of $light", expected, actual)
    }

    @Test
    fun homeScreenKeepsEveryLightId() = assertParity("activity_main_light.xml", "activity_main_calm.xml")

    @Test
    fun menuSheetKeepsEveryLightId() = assertParity("sheet_main_menu_light.xml", "sheet_main_menu_calm.xml")

    @Test
    fun catDrawerKeepsEveryLightId() = assertParity("sheet_cat_drawer_light.xml", "sheet_cat_drawer_calm.xml")
}
