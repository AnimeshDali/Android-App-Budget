// Checks the ring's geometry and its projection.
// Input  is fabricated: no Android, no Compose, no screen.
// Output is a pass or a failure. Nothing is written.
//
// The backdrop is the one moving thing on the screen, so its arithmetic is held to the
// same standard as the budget arithmetic: every claim the file's comments make is a test
// here, including the ones that only matter when a caller passes something silly.
//
// Usage: in the repository root
//   ./gradlew :app:test --tests '*DepthFieldTest'
package com.animeshdali.appbudget.ui.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt

class DepthFieldTest {

    private val major = 1.0f
    private val minor = 0.08f   // what DepthBackdrop ships

    private fun placed(
        spin: Float = 0f,
        tilt: Float = 0f,
        camera: Float = 3.2f,
        count: Int = 190,
    ) = DepthField.project(
        points = DepthField.ring(count, major, minor),
        spinRadians = spin,
        tiltRadians = tilt,
        cameraDistance = camera,
        focalLength = 2.4f,
        widthPx = 1080f,
        heightPx = 2400f,
        baseRadiusPx = 3f,
        nearAlpha = 1.0f,
        farAlpha = 0.45f,
    )

    // ---- the ring itself ----------------------------------------------------------------

    @Test
    fun `every point lies on the torus`() {
        // The defining property: the distance from the ring's circle, measured in the plane
        // that contains the point, is exactly the tube's radius. If the trigonometry were
        // wrong this is what would drift.
        for (p in DepthField.ring(500, major, minor)) {
            val fromAxis = sqrt(p.x * p.x + p.z * p.z)
            val offRing = sqrt((fromAxis - major) * (fromAxis - major) + p.y * p.y)
            assertEquals(minor.toDouble(), offRing.toDouble(), 1e-5)
        }
    }

    @Test
    fun `the points are spread around the ring rather than bunched`() {
        // Twelve equal sectors; an even spread puts a sixth of the points in no one sector.
        val counts = IntArray(12)
        for (p in DepthField.ring(480, major, minor)) {
            var angle = kotlin.math.atan2(p.z.toDouble(), p.x.toDouble())
            if (angle < 0) angle += 2 * PI
            counts[(angle / (2 * PI) * 12).toInt().coerceAtMost(11)]++
        }
        for (c in counts) {
            assertTrue("one sector holds $c of 480 points", c in 20..60)
        }
    }

    @Test
    fun `the same call draws the same ring twice`() {
        assertEquals(DepthField.ring(64, major, minor), DepthField.ring(64, major, minor))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a tube wider than the ring is refused`() {
        DepthField.ring(10, majorRadius = 0.5f, minorRadius = 0.9f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `an empty ring is refused`() {
        DepthField.ring(0, major, minor)
    }

    // ---- the projection -------------------------------------------------------------------

    @Test
    fun `no point is lost in projection`() {
        assertEquals(190, placed().size)
    }

    @Test
    fun `the farthest point is drawn first`() {
        val out = placed(tilt = 0.5f)
        for (i in 1 until out.size) {
            assertTrue(
                "point $i is nearer than the one before it",
                out[i].depth <= out[i - 1].depth + 1e-6f,
            )
        }
    }

    @Test
    fun `a full turn leaves the ring where it started`() {
        val none = placed(spin = 0f)
        val full = placed(spin = (2 * PI).toFloat())
        for (i in none.indices) {
            assertEquals(none[i].x.toDouble(), full[i].x.toDouble(), 1e-2)
            assertEquals(none[i].y.toDouble(), full[i].y.toDouble(), 1e-2)
        }
    }

    @Test
    fun `a quarter turn moves it`() {
        // The opposite check, so the one above cannot pass by the ring never moving at all.
        val none = placed(spin = 0f)
        val quarter = placed(spin = (PI / 2).toFloat())
        val moved = none.indices.count { abs(none[it].x - quarter[it].x) > 1f }
        assertTrue("only $moved of ${none.size} points moved", moved > none.size / 2)
    }

    @Test
    fun `pulling the camera back shrinks the ring`() {
        val near = placed(camera = 3.0f)
        val far = placed(camera = 6.0f)
        assertTrue(spread(far) < spread(near))
    }

    @Test
    fun `a near point is bigger and brighter than a far one`() {
        val out = placed(tilt = 0.6f)
        val nearest = out.last()
        val farthest = out.first()
        assertTrue("near radius ${nearest.radius} vs far ${farthest.radius}", nearest.radius > farthest.radius)
        assertTrue("near alpha ${nearest.alpha} vs far ${farthest.alpha}", nearest.alpha > farthest.alpha)
    }

    @Test
    fun `every point is drawable`() {
        // A radius of zero or less, or an alpha outside 0 to 1, would be rejected by the
        // canvas or would quietly draw nothing.
        for (p in placed(spin = 1.1f, tilt = 0.7f)) {
            assertTrue("radius ${p.radius}", p.radius > 0f && p.radius.isFinite())
            assertTrue("alpha ${p.alpha}", p.alpha in 0f..1f)
            assertTrue("x ${p.x}", p.x.isFinite())
            assertTrue("y ${p.y}", p.y.isFinite())
            assertTrue("depth ${p.depth}", p.depth in 0f..1f)
        }
    }

    @Test
    fun `a camera placed inside the ring is pulled clear of it`() {
        // The guard in project(). Without it the division goes through zero and the points
        // fly off to infinity, which is a crash rather than a design fault.
        for (p in placed(camera = 0f, tilt = 0.9f)) {
            assertTrue("x ${p.x}", p.x.isFinite())
            assertTrue("radius ${p.radius}", p.radius > 0f && p.radius.isFinite())
        }
    }

    @Test
    fun `tilting opens the ring from a band into a circle`() {
        // The ring lies flat, so with no tilt it is seen edge on and reads as a shallow
        // band. Leaning it towards the viewer opens it until it is round. This is what
        // makes a scroll read as an object turning rather than as a picture zooming.
        // Measured with the tube the backdrop ships: 0.101 tall per wide at no tilt, 1.003 at
        // a quarter turn.
        val edgeOn = placed(tilt = 0f)
        val faceOn = placed(tilt = (PI / 2).toFloat())
        assertTrue("edge on is ${ratio(edgeOn)} tall per wide", ratio(edgeOn) < 0.20f)
        assertTrue("face on is ${ratio(faceOn)} tall per wide", ratio(faceOn) > 0.90f)
    }

    @Test
    fun `the ring opens steadily rather than jumping`() {
        var previous = ratio(placed(tilt = 0f))
        for (step in 1..12) {
            val next = ratio(placed(tilt = step * 0.13f))
            assertTrue("it narrowed at step $step", next >= previous - 1e-4f)
            previous = next
        }
    }

    @Test
    fun `the ring stays around the middle of the canvas`() {
        // Not exactly on the middle: perspective spreads the near half of the ring further
        // than the far half, so the drawn shape sits a little below centre. Measured over a
        // sweep of every spin and tilt the backdrop uses, the worst case is 5px of 1080
        // across and 77px of 2400 down. The point of the test is that it never wanders off
        // into a corner.
        for (spin in 0..7) {
            for (tilt in 0..5) {
                val out = placed(spin = spin * 0.8f, tilt = 0.2f + tilt * 0.2f)
                val midX = (out.minOf { it.x } + out.maxOf { it.x }) / 2f
                val midY = (out.minOf { it.y } + out.maxOf { it.y }) / 2f
                assertEquals("across, at spin $spin tilt $tilt", 540.0, midX.toDouble(), 24.0)
                assertEquals("down, at spin $spin tilt $tilt", 1200.0, midY.toDouble(), 120.0)
            }
        }
    }

    @Test
    fun `the projection is deterministic`() {
        assertEquals(placed(spin = 0.77f, tilt = 0.33f), placed(spin = 0.77f, tilt = 0.33f))
    }

    @Test
    fun `two different phases draw different pictures`() {
        // So an idle drift that is wired up wrongly, and never advances, fails here.
        assertNotEquals(placed(spin = 0.0f), placed(spin = 0.9f))
    }

    // Function that measures how far the drawn points reach across the canvas.
    private fun spread(out: List<PlacedPoint>): Float = out.maxOf { it.x } - out.minOf { it.x }

    // Function that measures the drawn ring's height against its width.
    private fun ratio(out: List<PlacedPoint>): Float =
        (out.maxOf { it.y } - out.minOf { it.y }) / (out.maxOf { it.x } - out.minOf { it.x })
}
