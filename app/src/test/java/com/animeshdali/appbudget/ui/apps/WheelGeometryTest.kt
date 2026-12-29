// Checks the wheel's transform.
// Input  is fabricated positions. No Android, no Compose, no screen.
// Output is a pass or a failure.
//
// Usage: in the repository root
//   ./gradlew :app:test --tests '*WheelGeometryTest'
package com.animeshdali.appbudget.ui.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WheelGeometryTest {

    private val width = 1080f
    private val centre = 540f

    private fun at(x: Float) = WheelGeometry.tile(x, centre, width)

    @Test
    fun `the tile in the middle is face on, full size and solid`() {
        val t = at(centre)
        assertEquals(0.0, t.rotationY.toDouble(), 1e-4)
        assertEquals(1.0, t.scale.toDouble(), 1e-4)
        assertEquals(1.0, t.alpha.toDouble(), 1e-4)
        assertEquals(0.0, t.distance.toDouble(), 1e-4)
    }

    @Test
    fun `a tile on the right turns its right edge away`() {
        assertTrue(at(centre + 200f).rotationY < 0f)
    }

    @Test
    fun `a tile on the left turns the other way`() {
        assertTrue(at(centre - 200f).rotationY > 0f)
    }

    @Test
    fun `the two sides are mirror images`() {
        val left = at(centre - 300f)
        val right = at(centre + 300f)
        assertEquals(-left.rotationY.toDouble(), right.rotationY.toDouble(), 1e-4)
        assertEquals(left.scale.toDouble(), right.scale.toDouble(), 1e-4)
        assertEquals(left.alpha.toDouble(), right.alpha.toDouble(), 1e-4)
    }

    @Test
    fun `a tile at the edge is turned as far as it goes`() {
        assertEquals(
            -WheelGeometry.MAX_ROTATION_DEGREES.toDouble(),
            at(width).rotationY.toDouble(),
            1e-4,
        )
    }

    @Test
    fun `a tile dragged past the edge is not turned any further`() {
        // Without the clamp a tile part way off the strip keeps turning until it is a line,
        // and then turns back to front.
        assertEquals(at(width).rotationY.toDouble(), at(width * 3f).rotationY.toDouble(), 1e-4)
        assertTrue(at(width * 3f).scale > 0f)
        assertTrue(at(-width * 3f).alpha > 0f)
    }

    @Test
    fun `it falls off smoothly rather than in steps`() {
        var previous = at(centre)
        for (step in 1..20) {
            val next = at(centre + step * 27f)
            assertTrue("scale rose at step $step", next.scale <= previous.scale + 1e-5f)
            assertTrue("alpha rose at step $step", next.alpha <= previous.alpha + 1e-5f)
            previous = next
        }
    }

    @Test
    fun `every tile stays visible and the right way round`() {
        var x = -width
        while (x <= width * 2f) {
            val t = at(x)
            assertTrue("scale ${t.scale}", t.scale in 0.5f..1f)
            assertTrue("alpha ${t.alpha}", t.alpha in 0.2f..1f)
            assertTrue("rotation ${t.rotationY}", kotlin.math.abs(t.rotationY) <= 60f)
            x += 37f
        }
    }

    @Test
    fun `a strip that has not been measured yet draws flat tiles`() {
        val t = WheelGeometry.tile(0f, 0f, 0f)
        assertEquals(1.0, t.scale.toDouble(), 1e-4)
        assertEquals(0.0, t.rotationY.toDouble(), 1e-4)
    }
}
