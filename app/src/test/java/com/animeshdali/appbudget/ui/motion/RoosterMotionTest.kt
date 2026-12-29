// Checks the rooster's movement and its place on the screen.
// Input  is none; the scrolls are written out below.
// Output is a pass or a failure per case.
//
// Usage: gradle :app:test
package com.animeshdali.appbudget.ui.motion

import com.animeshdali.appbudget.ui.sound.Noise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RoosterMotionTest {

    private val frame = 1f / 60f

    // Function that runs the bird for a while with nothing changing, and returns every pose.
    private fun RoosterMotion.run(
        seconds: Float, cover: Float = 0f, travel: Float = 0f, speed: Float = 0f,
        mood: RoosterMood = RoosterMood.AWAKE, from: Double = 0.0,
    ): List<RoosterPose> = (0 until (seconds / frame).toInt()).map {
        step(frame, from + it * frame, cover, travel, speed, mood)
    }

    @Test
    fun `left alone it moves, but the pole and wings do not`() {
        val poses = RoosterMotion().run(12f)
        assertTrue("it cocks its head", poses.map { it.headRoll }.distinct().size > 20)
        assertTrue("it blinks", poses.any { it.blink > 0.8f })
        assertTrue(poses.all { it.sway == 0f && it.wing == 0f && it.beak == 0f })
    }

    @Test
    fun `its eyes do not always agree`() {
        assertTrue(RoosterMotion().run(12f).any { abs(it.gazeNearUp - it.gazeFarUp) > 0.2f })
    }

    @Test
    fun `it cranes as the page comes up, then ducks, then stands up again behind it`() {
        assertEquals(0f, RoosterMotion.neckFor(0f), 1e-6f)
        assertTrue(RoosterMotion.neckFor(0.38f) > 0.15f)
        assertTrue(RoosterMotion.neckFor(0.70f) < -0.25f)
        assertEquals(0f, RoosterMotion.neckFor(1f), 1e-5f)
    }

    @Test
    fun `once behind the page it turns to face the viewer`() {
        val pose = RoosterMotion().run(4f, cover = 1f, travel = 1.5f).last()
        assertEquals(-1.5f, pose.yaw + pose.headYaw, 0.06f)
    }

    @Test
    fun `a slow scroll does not startle it and a flick does`() {
        assertTrue(RoosterMotion().run(1f, speed = 1f).all { it.wing == 0f })
        val motion = RoosterMotion()
        val flick = motion.run(0.25f, speed = 5f)
        assertTrue(flick.any { it.wing > 0.4f } && flick.any { it.beak > 0.9f })
        assertTrue("the pole is bent", flick.any { abs(it.sway) > 0.05f })
        assertTrue(motion.busy)
    }

    @Test
    fun `it settles again after a flick`() {
        val motion = RoosterMotion()
        motion.run(0.25f, speed = 5f)
        val after = motion.run(6f, from = 0.25).last()
        assertEquals(0f, after.sway, 0.01f)
        assertEquals(0f, after.wing, 0f)
        assertFalse(motion.busy)
    }

    @Test
    fun `a long gap or a wild speed never throws it off`() {
        val motion = RoosterMotion()
        for (i in 0 until 400) {
            val speed = if (i % 2 == 0) 900f else -900f
            val pose = motion.step(5f, i * 5.0, (i % 11) / 10f, i % 3f, speed, RoosterMood.AWAKE)
            for (v in listOf(pose.yaw, pose.headYaw, pose.sway, pose.stretch, pose.flare, pose.wing)) {
                assertTrue("$i: $pose", abs(v) < 4f)
            }
        }
    }

    @Test
    fun `out of time it does not blink, and dozing its eyes are half shut`() {
        assertTrue(RoosterMotion().run(12f, mood = RoosterMood.STARING).all { it.blink < 0.3f })
        assertTrue(RoosterMotion().run(12f, mood = RoosterMood.DOZING).all { it.blink >= 0.6f })
    }

    @Test
    fun `parked, it still follows the finger`() {
        val top = RoosterMotion.still(0f, 0f, RoosterMood.AWAKE)
        assertEquals(top, RoosterMotion.still(0f, 0f, RoosterMood.AWAKE))
        assertTrue(RoosterMotion.still(0.38f, 0.1f, RoosterMood.AWAKE).stretch > top.stretch)
    }

    // ---- being touched ---------------------------------------------------------------------

    // Function that runs the bird for a while with the same thing being felt throughout.
    private fun RoosterMotion.feel(
        seconds: Float, senses: RoosterSenses = RoosterSenses(), from: Double = 20.0,
        mood: RoosterMood = RoosterMood.AWAKE,
    ): List<RoosterPose> = (0 until (seconds / frame).toInt()).map {
        step(frame, from + it * frame, 0f, 0f, 0f, mood, senses)
    }

    private fun at(x: Float, y: Float) = RoosterSenses(watching = true, lookX = x, lookY = y)

    @Test
    fun `it turns its head to a finger, whichever side it is on`() {
        val left = RoosterMotion().feel(1f, at(-1.5f, 0f)).last()
        val right = RoosterMotion().feel(1f, at(1.5f, 0f)).last()
        // Facing right is 0 and facing left is minus pi.
        assertTrue(left.yaw + left.headYaw < -2f)
        assertTrue(right.yaw + right.headYaw > -0.8f)
    }

    @Test
    fun `it looks up at a finger above it and down at one below`() {
        assertTrue(RoosterMotion().feel(1f, at(0f, 1f)).last().headPitch > 0.4f)
        assertTrue(RoosterMotion().feel(1f, at(0f, -1f)).last().headPitch < -0.4f)
    }

    @Test
    fun `it keeps its eyes open to watch, even from a doze`() {
        val poses = RoosterMotion().feel(6f, at(1f, 0f), mood = RoosterMood.DOZING)
        assertTrue(poses.drop(60).all { it.blink < 0.2f })
    }

    @Test
    fun `it never jumps when a finger arrives or leaves`() {
        val motion = RoosterMotion()
        val poses = motion.feel(1f) + motion.feel(1f, at(-1.5f, -1f), 21.0) + motion.feel(2f, from = 22.0)
        // The quickest thing it does is snap its head round, which takes a tenth of a second.
        poses.zipWithNext { a, b -> assertTrue(abs(a.headYaw - b.headYaw) < 0.35f) }
    }

    @Test
    fun `a poke in one eye shuts that eye and not the other`() {
        val motion = RoosterMotion()
        assertEquals(Noise.SQUEAK, motion.poke(RoosterPart.FAR_EYE))
        val pose = motion.feel(0.1f).last()
        assertEquals(1f, pose.winceFar, 0f)
        assertEquals(0f, pose.winceNear, 0f)
        assertEquals(0f, motion.feel(2f).last().winceFar, 0f)
    }

    @Test
    fun `stroking shuts its eyes, and they open again after`() {
        val motion = RoosterMotion()
        assertTrue(motion.feel(1.5f, at(0f, -0.4f).copy(petting = true)).last().blink > 0.9f)
        // Read well after, and at a moment with no ordinary blink in it.
        assertTrue(motion.feel(3f, from = 21.5).minOf { it.blink } < 0.15f)
    }

    @Test
    fun `the pole follows a pull, never past its limit, and swings back through the middle`() {
        val motion = RoosterMotion()
        val held = motion.feel(0.6f, at(1f, 0f).copy(pull = 50f))
        assertTrue(held.last().sway > 0.35f && held.all { it.sway <= 0.42f })
        val after = motion.feel(4f, from = 20.6)
        assertTrue("it twangs", after.minOf { it.sway } < -0.15f)
        assertEquals(0f, after.last().sway, 0.02f)
    }

    @Test
    fun `pestered, it turns its back, takes no notice, and gets over it`() {
        val motion = RoosterMotion()
        repeat(4) { assertTrue(motion.poke(RoosterPart.BODY) != null) }
        assertFalse(motion.sulking)
        motion.poke(RoosterPart.BODY)
        assertTrue(motion.sulking)
        val back = motion.feel(2f, at(-1f, 0f)).last()
        // Facing the viewer is minus a quarter turn, so its back is a quarter turn the other way.
        assertTrue(back.yaw + back.headYaw > 1f)
        assertEquals(null, motion.poke(RoosterPart.NEAR_EYE))
        val later = motion.feel(8f, from = 22.0).last()
        assertFalse(motion.sulking)
        assertEquals(RoosterPose.REST_YAW, later.yaw, 0.05f)
    }

    @Test
    fun `a tap now and then never makes it sulk, and a tap beside it is nothing`() {
        val motion = RoosterMotion()
        repeat(20) {
            motion.poke(RoosterPart.BODY)
            motion.feel(3f)
            assertFalse(motion.sulking)
        }
        assertEquals(null, RoosterMotion().poke(null))
    }

    @Test
    fun `it leans to the higher side when the phone is tipped, and puts its wings out`() {
        val little = RoosterMotion().feel(3f, RoosterSenses(lean = 0.3f)).last()
        assertTrue(little.sway > 0.04f && little.wing == 0f)
        val lots = RoosterMotion().feel(3f, RoosterSenses(lean = -0.9f)).last()
        assertTrue(lots.sway < -0.15f && lots.wing > 0.2f)
    }

    // ---- the stage -------------------------------------------------------------------------

    private fun stage(scrolled: Float, w: Float = 1080f, h: Float = 2000f, s: Float = 600f) =
        RoosterStage(w, h, s, (s - scrolled).coerceAtLeast(0f), scrolled)

    @Test
    fun `the page covers the stage by degrees`() {
        assertEquals(0f, stage(0f).cover, 0f)
        assertEquals(0.5f, stage(300f).cover, 1e-6f)
        assertEquals(1f, stage(5_000f).cover, 0f)
    }

    @Test
    fun `at rest the pole's top is above the page and the crown is on the screen`() {
        for (s in listOf(110f, 300f, 600f)) {
            val f = stage(0f, s = s).frame()
            assertTrue(f.poleTopY < s)
            assertTrue("crown", f.poleTopY - 2.2f * f.unit > 0f)
        }
    }

    @Test
    fun `it does not start to grow until the page has wholly covered it`() {
        // The stage is at most 0.27 of the screen and the title takes some, so by the time
        // the bird moves at all the page's edge has passed the top.
        assertEquals(stage(0f).frame(), stage(600f).frame())
        assertTrue(stage(2_500f).frame().unit > stage(0f).frame().unit * 1.5f)
    }

    @Test
    fun `behind the page it starts unseen and never passes the readable limit`() {
        assertEquals(0f, stage(0f).wash, 0f)
        var scrolled = 0f
        while (scrolled < 8_000f) {
            assertTrue(stage(scrolled).wash <= RoosterStage.WASH)
            scrolled += 40f
        }
        assertEquals(RoosterStage.WASH, stage(8_000f).wash, 1e-6f)
    }

    @Test
    fun `on a narrow stage the whole bird still fits across`() {
        val f = RoosterStage(400f, 900f, 900f, 900f, 0f).frame()
        assertTrue("tail", f.centreX - 1.25f * f.unit > -0.25f * f.unit)
        assertTrue("head", f.centreX + 0.60f * f.unit < 400f)
    }

    @Test
    fun `a screen with no size is not divided by`() {
        val none = RoosterStage(0f, 0f, 0f, 0f, 0f)
        assertEquals(0f, none.travel, 0f)
        assertEquals(1f, none.cover, 0f)
        assertFalse(none.frame().unit.isNaN())
    }
}
