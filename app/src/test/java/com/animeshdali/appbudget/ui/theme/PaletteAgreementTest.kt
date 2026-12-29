// Checks that the two copies of the palette still agree.
// Input  is Color.kt and res/values/colors.xml, read from the source tree.
// Output is a failure naming any colour that differs between them.
//
// The app's own screen reads the palette as Compose Color values in Color.kt. The overlay
// window, the system bars and the launcher icon are plain Android resources and have to read
// it from colors.xml. Neither can read the other, so the values are written twice. This test
// is what keeps the two in step: change one and it says which other file to change.
package com.animeshdali.appbudget.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PaletteAgreementTest {

    // The pairs that must match: the Kotlin value's name, and the resource's name.
    private val pairs = listOf(
        "Ink1" to "ink1",
        "Ink2" to "ink2",
        "Ink5" to "ink5",
        "Cream" to "cream",
        "Stone" to "stone",
        "Terracotta" to "terracotta",
        "OnTerracotta" to "on_terracotta",
    )

    // Function that finds a file in the source tree, whatever directory the tests run from.
    // Gradle runs them from the module directory, but that is a default rather than a promise.
    // Variables:
    // relative is the path below app/src/main.
    // Returns the file.
    private fun source(relative: String): File {
        var dir = File("").absoluteFile
        repeat(4) {
            val candidate = File(dir, "app/src/main/$relative")
            if (candidate.isFile) return candidate
            val sibling = File(dir, "src/main/$relative")
            if (sibling.isFile) return sibling
            dir = dir.parentFile ?: return@repeat
        }
        throw AssertionError("Could not find app/src/main/$relative from ${File("").absolutePath}")
    }

    // Function that reads the hex values out of Color.kt, keyed by the value's name.
    private fun kotlinColors(): Map<String, String> {
        val text = source("java/com/animeshdali/appbudget/ui/theme/Color.kt").readText()
        val pattern = Regex("""val\s+(\w+)\s*=\s*Color\(0x([0-9A-Fa-f]{8})\)""")
        return pattern.findAll(text).associate { it.groupValues[1] to it.groupValues[2].uppercase() }
    }

    // Function that reads the hex values out of colors.xml, keyed by the resource's name.
    private fun resourceColors(): Map<String, String> {
        val text = source("res/values/colors.xml").readText()
        val pattern = Regex("""<color\s+name="([\w_]+)"\s*>#([0-9A-Fa-f]{8})</color>""")
        return pattern.findAll(text).associate { it.groupValues[1] to it.groupValues[2].uppercase() }
    }

    @Test
    fun `every shared colour has the same value in both files`() {
        val kotlin = kotlinColors()
        val resources = resourceColors()

        for ((kotlinName, resourceName) in pairs) {
            val a = kotlin[kotlinName]
            val b = resources[resourceName]
            assertTrue(
                "Color.kt has no value named $kotlinName. Found: ${kotlin.keys.sorted()}",
                a != null,
            )
            assertTrue(
                "colors.xml has no colour named $resourceName. Found: ${resources.keys.sorted()}",
                b != null,
            )
            assertEquals(
                "$kotlinName in Color.kt and @color/$resourceName in colors.xml must match. " +
                    "Change both, or the overlay and the app's screen stop looking like one product.",
                a,
                b,
            )
        }
    }

    @Test
    fun `colors xml holds nothing the app screen does not also define`() {
        // A colour in the resources with no counterpart is a value that will drift unnoticed,
        // because nothing in the Compose theme would ever show it was wrong.
        val paired = pairs.map { it.second }.toSet()
        val stray = resourceColors().keys - paired
        assertTrue(
            "colors.xml defines $stray, which this test does not pair with anything in " +
                "Color.kt. Add the pair above, or take the colour out.",
            stray.isEmpty(),
        )
    }
}
