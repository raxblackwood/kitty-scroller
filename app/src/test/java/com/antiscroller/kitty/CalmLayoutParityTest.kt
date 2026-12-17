package com.antiscroller.kitty

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Clawse (calm) layouts are inflated and then bound through the Sticker Pop (light) code, so each
 * "_calm" layout must keep every view id, with the same view type, as its "_light" original. A missing id
 * would crash default-theme users when that screen opens.
 */
class CalmLayoutParityTest {

    private val layoutDir = File("src/main/res/layout")

    private fun idsToTypes(file: File): Map<String, String> {
        val tag = Regex("""<([A-Za-z0-9_.]+)\b([^<>]*)>""")
        val id = Regex("""android:id="@\+id/(\w+)"""")
        return tag.findAll(file.readText()).mapNotNull { m ->
            id.find(m.groupValues[2])?.let { it.groupValues[1] to m.groupValues[1] }
        }.toMap()
    }

    @Test
    fun everyCalmLayoutKeepsEveryLightId() {
        val calmFiles = layoutDir.listFiles { f -> f.name.endsWith("_calm.xml") }.orEmpty()
        assertTrue("expected calm layouts in $layoutDir", calmFiles.size >= 10)
        for (calm in calmFiles.sortedBy { it.name }) {
            val light = File(layoutDir, calm.name.removeSuffix("_calm.xml") + "_light.xml")
            assertTrue("${calm.name} needs a ${light.name} original", light.exists())
            assertEquals("${calm.name} must keep every id and view type of ${light.name}", idsToTypes(light), idsToTypes(calm))
        }
    }
}
