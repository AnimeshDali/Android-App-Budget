// Checks the danphe's shape: that it is complete, that it lands where it is put, and that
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

class DanpheTest {

    // Each paint is a plain, different colour, so a test can tell the parts apart.
    private val paint = DanphePaint(
        velvet = 0xFF604090.toInt(),
        green = 0xFF00C000.toInt(),
        red = 0xFF6A4096.toInt(),
        orange = 0xFF6F4099.toInt(),
        yellow = 0xFF74409C.toInt(),
        teal = 0xFF79409F.toInt(),
        blue = 0xFF7E40A2.toInt(),
        violet = 0xFF8340A5.toInt(),
        magenta = 0xFF8840A8.toInt(),
        flight = 0xFF8D40AB.toInt(),
        copper = 0xFF9240AE.toInt(),
        copperPale = 0xFF9740B1.toInt(),
        skin = 0xFF9C40B4.toInt(),
        horn = 0xFFA140B7.toInt(),
        leg = 0xFFA640BA.toInt(),
        bark = 0xFFAB40BD.toInt(),
        moss = 0xFFB040C0.toInt(),
        eyeWhite = 0xFFFFFFFF.toInt(),
        iris = 0xFFBA40C6.toInt(),
        eyeDark = 0xFF101010.toInt(),
        ink = 0xFF010203.toInt(),
    )
    private val frame = DanpheFrame(centreX = 500f, poleTopY = 800f, unit = 300f)

    private fun built(pose: DanphePose = DanphePose()) = Danphe(paint).apply { build(pose, frame) }

    // Function that finds the bounds of everything drawn, as left, top, right, bottom.
    private fun Danphe.bounds(): FloatArray {
        val b = floatArrayOf(1e9f, 1e9f, -1e9f, -1e9f)
        for (i in 0 until triangles * 3) {
            b[0] = minOf(b[0], corners[i * 2]); b[2] = maxOf(b[2], corners[i * 2])
            b[1] = minOf(b[1], corners[i * 2 + 1]); b[3] = maxOf(b[3], corners[i * 2 + 1])
        }
        return b
    }

    // Function that finds how high the highest green corner is: the end of the crest.
    private fun Danphe.crestTop(): Float {
        var top = 1e9f
        for (i in 0 until triangles * 3) {
            val c = colours[i]
            val green = (c shr 8) and 255
            if (green > 70 && (c shr 16) and 255 < green / 2 && c and 255 < green / 2) top = minOf(top, corners[i * 2 + 1])
        }
        return top
    }

    private val poses: List<DanphePose> = buildList {
        for (yaw in listOf(-3f, -1.5f, -0.3f, 0f, 1.2f, 3f)) {
            for (stretch in listOf(-0.6f, 0f, 0.32f)) {
                add(DanphePose(yaw = yaw, stretch = stretch))
                add(DanphePose(yaw = yaw, stretch = stretch, sway = 0.42f, wing = 1.2f, flare = 1.1f, beak = 1f, blink = 1f))
            }
        }
    }

    @Test
    fun `every corner is a real place and every colour is solid, in every pose`() {
        val danphe = Danphe(paint)
        for (pose in poses) {
            danphe.build(pose, frame)
            for (i in 0 until danphe.triangles * 6) {
                assertFalse("corner $i in $pose", danphe.corners[i].isNaN() || danphe.corners[i].isInfinite())
            }
            for (i in 0 until danphe.triangles * 3) {
                assertEquals("colour $i in $pose", 255, danphe.colours[i] ushr 24)
            }
        }
    }

    @Test
    fun `no pose runs out of room for its triangles`() {
        val danphe = Danphe(paint)
        for (pose in poses) {
            danphe.build(pose, frame)
            assertTrue("only ${danphe.triangles} in $pose", danphe.triangles > 5_000)
            assertTrue("full at ${danphe.triangles} in $pose", danphe.triangles < danphe.colours.size / 3)
        }
    }

    @Test
    fun `the same pose is drawn the same way every time`() {
        val a = built()
        val b = built(DanphePose(yaw = 1f)).apply { build(DanphePose(), frame) }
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
    fun `both eyes, the crest and the ink are all there`() {
        val r = built()
        val seen = r.colours.take(r.triangles * 3).toSet()
        assertTrue("ink", 0xFF010203.toInt() in seen)
        assertTrue("pupils", 0xFF101010.toInt() in seen)
        assertTrue("crest", r.crestTop() < 800f - 1.5f * 300f)
    }

    @Test
    fun `craning lifts the head and ducking lowers it`() {
        val rest = built().crestTop()
        assertTrue(built(DanphePose(stretch = 0.3f)).crestTop() < rest - 20f)
        assertTrue(built(DanphePose(stretch = -0.4f)).crestTop() > rest + 40f)
    }

    @Test
    fun `flapping brings out feathers that are otherwise not drawn`() {
        assertTrue(built(DanphePose(wing = 1f)).triangles > built().triangles + 300)
    }

    @Test
    fun `the head is where it says it is, and a touch there finds it`() {
        val r = built(DanphePose(headRoll = 0f, headYaw = -0.3f))
        assertTrue(r.headAtY < 800f - 1.3f * 300f)
        // Straight below the head is neck, then body. Far away is nothing.
        assertEquals(DanphePart.NECK, r.partAt(r.headAtX, r.headAtY + 0.42f * 300f, 0f))
        assertEquals(DanphePart.BODY, r.partAt(500f, 800f - 0.45f * 300f, 0f))
        assertEquals(null, r.partAt(-900f, -900f, 40f))
    }

    @Test
    fun `an eye can be found where its white is drawn, in every turn of the head`() {
        val r = Danphe(paint)
        for (headYaw in listOf(-1.4f, -1f, -0.5f)) {
            r.build(DanphePose(headYaw = headYaw, headRoll = 0f), frame)
            val found = HashSet<DanphePart?>()
            for (i in 0 until r.triangles * 3) {
                // The pupils are the only things painted in this colour.
                if (r.colours[i] == paint.eyeDark) found += r.partAt(r.corners[i * 2], r.corners[i * 2 + 1], 0f)
            }
            assertEquals("$headYaw", setOf(DanphePart.NEAR_EYE, DanphePart.FAR_EYE), found)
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
