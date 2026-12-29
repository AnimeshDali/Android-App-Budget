// Checks the rooster's shape: that it is complete, that it lands where it is put, and that
// no pose the app can ask for breaks it.
// Input  is none; the poses are written out below.
// Output is a pass or a failure per case.
//
// Usage: gradle :app:test
package com.animeshdali.appbudget.ui.motion

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoosterTest {

    // Each paint is a plain, different colour, so a test can tell the parts apart.
    private val paint = RoosterPaint(
        featherDeep = 0xFF000080.toInt(), featherMid = 0xFF000090.toInt(),
        featherPale = 0xFF0000A0.toInt(), featherMint = 0xFF0000B0.toInt(),
        body = 0xFFFFFF00.toInt(), bodyShade = 0xFFFFD000.toInt(), comb = 0xFFFF0000.toInt(),
        pole = 0xFF808080.toInt(), twine = 0xFF606060.toInt(),
        eyeWhite = 0xFFFFFFFF.toInt(), eyeDark = 0xFF101010.toInt(), ink = 0xFF010203.toInt(),
    )
    private val frame = RoosterFrame(centreX = 500f, poleTopY = 800f, unit = 300f)

    private fun built(pose: RoosterPose = RoosterPose()) = Rooster(paint).apply { build(pose, frame) }

    // Function that finds the bounds of everything drawn, as left, top, right, bottom.
    private fun Rooster.bounds(): FloatArray {
        val b = floatArrayOf(1e9f, 1e9f, -1e9f, -1e9f)
        for (i in 0 until triangles * 3) {
            b[0] = minOf(b[0], corners[i * 2]); b[2] = maxOf(b[2], corners[i * 2])
            b[1] = minOf(b[1], corners[i * 2 + 1]); b[3] = maxOf(b[3], corners[i * 2 + 1])
        }
        return b
    }

    // Function that finds how high the highest corner of a purely red patch is: the comb.
    private fun Rooster.combTop(): Float {
        var top = 1e9f
        for (i in 0 until triangles * 3) {
            val c = colours[i]
            val red = (c shr 16) and 255
            if (red > 90 && (c shr 8) and 255 < red / 3 && c and 255 < red / 3) top = minOf(top, corners[i * 2 + 1])
        }
        return top
    }

    private val poses: List<RoosterPose> = buildList {
        for (yaw in listOf(-3f, -1.5f, -0.3f, 0f, 1.2f, 3f)) {
            for (stretch in listOf(-0.6f, 0f, 0.32f)) {
                add(RoosterPose(yaw = yaw, stretch = stretch))
                add(RoosterPose(yaw = yaw, stretch = stretch, sway = 0.42f, wing = 1.2f, flare = 1.1f, beak = 1f, blink = 1f))
            }
        }
    }

    @Test
    fun `every corner is a real place and every colour is solid, in every pose`() {
        val rooster = Rooster(paint)
        for (pose in poses) {
            rooster.build(pose, frame)
            for (i in 0 until rooster.triangles * 6) {
                assertFalse("corner $i in $pose", rooster.corners[i].isNaN() || rooster.corners[i].isInfinite())
            }
            for (i in 0 until rooster.triangles * 3) {
                assertEquals("colour $i in $pose", 255, rooster.colours[i] ushr 24)
            }
        }
    }

    @Test
    fun `no pose runs out of room for its triangles`() {
        val rooster = Rooster(paint)
        for (pose in poses) {
            rooster.build(pose, frame)
            assertTrue("only ${rooster.triangles} in $pose", rooster.triangles > 5_000)
            assertTrue("full at ${rooster.triangles} in $pose", rooster.triangles < rooster.colours.size / 3)
        }
    }

    @Test
    fun `the same pose is drawn the same way every time`() {
        val a = built()
        val b = built(RoosterPose(yaw = 1f)).apply { build(RoosterPose(), frame) }
        assertEquals(a.triangles, b.triangles)
        assertArrayEquals(a.corners.copyOf(a.triangles * 6), b.corners.copyOf(b.triangles * 6), 0f)
    }

    @Test
    fun `it stands on the pole, with the crown where the stage expects it`() {
        val b = built().bounds()
        // The stage leaves 2.28 units above the top of the pole and the crown must fit there.
        assertTrue("crown at ${b[1]}", b[1] > 800f - 2.28f * 300f && b[1] < 800f - 1.6f * 300f)
        assertTrue("the pole runs well off the bottom", b[3] > 800f + 5f * 300f)
    }

    @Test
    fun `both eyes, the comb and the ink are all there`() {
        val r = built()
        val seen = r.colours.take(r.triangles * 3).toSet()
        assertTrue("ink", 0xFF010203.toInt() in seen)
        assertTrue("pupils", 0xFF101010.toInt() in seen)
        assertTrue("comb", r.combTop() < 800f - 1.5f * 300f)
    }

    @Test
    fun `craning lifts the head and ducking lowers it`() {
        val rest = built().combTop()
        assertTrue(built(RoosterPose(stretch = 0.3f)).combTop() < rest - 20f)
        assertTrue(built(RoosterPose(stretch = -0.4f)).combTop() > rest + 40f)
    }

    @Test
    fun `flapping brings out feathers that are otherwise not drawn`() {
        assertTrue(built(RoosterPose(wing = 1f)).triangles > built().triangles + 300)
    }

    @Test
    fun `the head is where it says it is, and a touch there finds it`() {
        val r = built(RoosterPose(headRoll = 0f, headYaw = -0.3f))
        assertTrue(r.headAtY < 800f - 1.3f * 300f)
        // Straight below the head is neck, then body. Far away is nothing.
        assertEquals(RoosterPart.NECK, r.partAt(r.headAtX, r.headAtY + 0.42f * 300f, 0f))
        assertEquals(RoosterPart.BODY, r.partAt(500f, 800f - 0.45f * 300f, 0f))
        assertEquals(null, r.partAt(-900f, -900f, 40f))
    }

    @Test
    fun `an eye can be found where its white is drawn, in every turn of the head`() {
        val r = Rooster(paint)
        for (headYaw in listOf(-1.4f, -1f, -0.5f)) {
            r.build(RoosterPose(headYaw = headYaw, headRoll = 0f), frame)
            val found = HashSet<RoosterPart?>()
            for (i in 0 until r.triangles * 3) {
                // The pupils are the only things painted in this colour.
                if (r.colours[i] == paint.eyeDark) found += r.partAt(r.corners[i * 2], r.corners[i * 2 + 1], 0f)
            }
            assertEquals("$headYaw", setOf(RoosterPart.NEAR_EYE, RoosterPart.FAR_EYE), found)
        }
    }

    @Test
    fun `slack lets a near miss count, and only a near one`() {
        val r = built()
        var x = r.headAtX
        while (r.partAt(x, r.headAtY, 0f) != null) x += 1f
        assertTrue(r.partAt(x + 10f, r.headAtY, 20f) != null)
        assertEquals(null, r.partAt(x + 40f, r.headAtY, 20f))
    }

    @Test
    fun `the quick sine agrees with the exact one`() {
        var a = -20f
        while (a < 20f) {
            assertEquals(kotlin.math.sin(a.toDouble()).toFloat(), sin(a), 2e-4f)
            assertEquals(kotlin.math.cos(a.toDouble()).toFloat(), cos(a), 2e-4f)
            a += 0.0137f
        }
    }
}
