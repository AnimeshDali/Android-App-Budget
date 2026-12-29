// Checks that text stays readable, with and without the bird painted behind it.
// Input  is the palette in Color.kt and the wash strength in RoosterStage.
// Output is a failure naming the pair that fell below 4.5:1 and what it measured.
//
// Behind the page, the bird is drawn at RoosterStage.WASH. Rather than check each of its
// paints and every shade the light makes of them, this checks the two colours that no paint
// can go beyond, pure white behind light text and pure black behind dark text.
package com.animeshdali.appbudget.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.animeshdali.appbudget.ui.motion.RoosterStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class WashContrastTest {

    private fun luminance(c: Color): Double {
        fun channel(v: Float): Double = if (v <= 0.03928f) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        return 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    }

    private fun ratio(a: Color, b: Color): Double {
        val x = luminance(a)
        val y = luminance(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    private fun washed(page: Color, paint: Color): Color {
        val a = RoosterStage.WASH
        return Color(
            page.red + (paint.red - page.red) * a,
            page.green + (paint.green - page.green) * a,
            page.blue + (paint.blue - page.blue) * a,
        )
    }

    private val darkText = mapOf("Chalk" to Chalk, "Mist" to Mist, "Ochre" to Ochre, "Comb" to Comb)
    private val lightText = mapOf(
        "SlateText" to SlateText, "SlateTextDim" to SlateTextDim, "OchreDeep" to OchreDeep, "CombDeep" to CombDeep,
    )

    private fun check(text: Map<String, Color>, behind: Color, where: String) {
        for ((name, colour) in text) {
            val r = ratio(colour, behind)
            assertTrue("$name $where is %.2f:1".format(r), r >= 4.5)
        }
    }

    @Test
    fun `the ratio is worked out correctly`() {
        assertEquals(21.0, ratio(Color.White, Color.Black), 0.01)
    }

    @Test
    fun `text is readable on the page and on the hero`() {
        check(darkText, Slate1, "on the dark page")
        check(darkText, Slate2, "on the dark hero")
        check(lightText, Paper1, "on the light page")
        check(lightText, Paper3, "on the light hero")
    }

    @Test
    fun `text is readable over the bird, whatever it is painted`() {
        check(darkText, washed(Slate1, Color.White), "over white paint")
        check(lightText, washed(Paper1, Color.Black), "over black paint")
    }

    @Test
    fun `what is written on a button is readable, from the light top of it to the dark foot`() {
        for ((text, face, lip) in listOf(
            Triple(OnOchre, ButtonOrange, ButtonOrangeLip), Triple(Chalk, ButtonTeal, ButtonTealLip),
        )) {
            for (behind in listOf(lerp(face, Color.White, 0.12f), face, lerp(face, lip, 0.28f))) {
                assertTrue("%.2f:1".format(ratio(text, behind)), ratio(text, behind) >= 4.5)
            }
        }
    }

    @Test
    fun `text is readable on the accent`() {
        assertTrue(ratio(OnOchre, Ochre) >= 4.5)
        assertTrue(ratio(OnComb, Comb) >= 4.5)
        assertTrue(ratio(Paper0, OchreDeep) >= 4.5)
        assertTrue(ratio(Paper0, CombDeep) >= 4.5)
        assertTrue(ratio(Chalk, OchreDim) >= 4.5)
        assertTrue(ratio(OchreDeep, OchrePale) >= 4.5)
    }
}
