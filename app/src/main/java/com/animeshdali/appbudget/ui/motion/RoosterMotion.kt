// Decides how the rooster is standing from one moment to the next.
// Input  is the time, how far the screen has been scrolled, how fast, and the bird's mood.
// Output is a RoosterPose for Rooster to draw.
//
// Plain Kotlin with no Android in it, so the movement is unit tested on the JVM.
//
// Left alone, the bird breathes, blinks, cocks its head in sudden jerks and lets its eyes
// wander separately. Scrolling is a different kind of movement altogether:
//   Step 1: as the page rises over it, it cranes its neck to keep watching.
//   Step 2: when the page reaches its chin, it ducks.
//   Step 3: once it is behind the page, it turns round to look at the viewer.
// A fast flick also bends the pole like a spring, and the bird flaps and squawks.
//
// Usage: called from RoosterBackdrop.kt
//   val motion = RoosterMotion()
//   val pose = motion.step(seconds, clock, cover, travel, speed, mood)
//   val parked = RoosterMotion.still(cover, travel, mood)
package com.animeshdali.appbudget.ui.motion

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// What the bird makes of the budget.
// DOZING: the limits are off, or it is outside the hours they cover.
// AWAKE: there is time left.
// STARING: there is none.
enum class RoosterMood { DOZING, AWAKE, STARING }

class RoosterMotion {

    // A value on a spring. speed is how quickly it answers and grip how soon it settles:
    // below 1 it overshoots first.
    private class Sprung(private val speed: Float, private val grip: Float, var at: Float) {
        var moving = 0f
        fun step(dt: Float, target: Float, push: Float = 0f) {
            moving += (speed * speed * (target - at) - 2f * grip * speed * moving + push) * dt
            at += moving * dt
        }
    }

    private val pole = Sprung(speed = 8.5f, grip = 0.16f, at = 0f)
    private val neck = Sprung(speed = 13f, grip = 0.42f, at = 0f)
    private val turn = Sprung(speed = 5f, grip = 0.85f, at = RoosterPose.REST_YAW)
    private val tail = Sprung(speed = 9f, grip = 0.40f, at = 0f)
    private var fluster = 0f

    // Whether anything beyond the idle movement is still going on. While it is not, the
    // screen can be drawn less often.
    val busy: Boolean
        get() = fluster > 0.02f || abs(pole.moving) > 0.03f || abs(neck.moving) > 0.03f ||
            abs(turn.moving) > 0.03f

    // Function that startles the bird, for when it is tapped.
    fun startle() {
        fluster = 1f
        pole.moving += 0.9f
    }

    // Function that moves everything on and reports the new pose.
    // Variables:
    // seconds is how long it has been since the last step.
    // clock is a running time in seconds, which the idle movement is read from.
    // cover is how much of the bird the page has risen over, 0 to 1.
    // travel is how far the page has been scrolled, in screenfuls.
    // speed is how fast it is being scrolled, in screenfuls a second, positive going down.
    // mood is what the bird makes of the budget.
    // Returns the pose.
    fun step(
        seconds: Float, clock: Double, cover: Float, travel: Float, speed: Float, mood: RoosterMood,
    ): RoosterPose {
        // GUARD: a long gap between frames would throw a spring off for good, so time is
        // capped, and cut into steps small enough for the stiffest spring to be steady.
        var left = seconds.coerceIn(0f, 0.10f)
        val push = speed.coerceIn(-6f, 6f)
        fluster = max(fluster, ((abs(push) - 1.8f) / 2.2f).coerceIn(0f, 1f))
        while (left > 0f) {
            val dt = min(left, 1f / 120f)
            pole.step(dt, 0f, push * 2.6f)
            neck.step(dt, neckFor(cover))
            turn.step(dt, yawFor(travel, mood))
            tail.step(dt, max(fluster * 0.9f, 0.30f * smooth(cover)))
            fluster = max(0f, fluster - 0.9f * dt)
            left -= dt
        }

        // Step 1: the idle movement, which is only a matter of what time it is.
        val calm = mood != RoosterMood.DOZING
        val pace = if (calm) 2.4 else 7.0
        val slot = floor(clock / pace).toInt()
        val snap = smooth((((clock / pace) - slot) * pace / 0.16).toFloat())
        val cockNow = COCK[Math.floorMod(slot, COCK.size)]
        val cockWas = COCK[Math.floorMod(slot - 1, COCK.size)]
        val glanceNow = GLANCE[Math.floorMod(slot, GLANCE.size)]
        val glanceWas = GLANCE[Math.floorMod(slot - 1, GLANCE.size)]

        // Step 2: a startled bird holds its head up straight.
        val steady = 1f - 0.8f * fluster
        val flap = if (fluster > 0.03f) {
            fluster.coerceAtMost(1f) * (0.62f + 0.38f * sin((clock * 30.0) % TAU).toFloat())
        } else {
            0f
        }
        return pose(
            cover = cover,
            travel = travel,
            mood = mood,
            yaw = turn.at,
            neck = neck.at.coerceIn(-0.55f, 0.32f),
            cock = (cockWas + (cockNow - cockWas) * snap) * steady,
            glance = (glanceWas + (glanceNow - glanceWas) * snap) * steady,
            blink = if (mood == RoosterMood.STARING) 0f else blinkAt(clock),
            eyeA = wander(clock, 1.7, 3),
            eyeB = wander(clock, 1.1, 8),
            breath = sin((clock * (if (calm) 1.9 else 1.0)) % TAU).toFloat(),
            ripple = ((clock * 1.5) % TAU).toFloat(),
        ).copy(
            sway = pole.at.coerceIn(-0.42f, 0.42f),
            flare = tail.at.coerceIn(0f, 1.1f),
            wing = flap,
            beak = ((fluster - 0.25f) / 0.4f).coerceIn(0f, 1f),
        )
    }

    companion object {
        private const val TAU = 6.283185307179586

        // The angles the head is cocked to, one after another, and the turn that goes with
        // each. The first pair is the pose the bird is parked in.
        private val COCK = floatArrayOf(RoosterPose.REST_HEAD_ROLL, 0.34f, -0.12f, -0.80f, 0.55f, -0.40f)
        private val GLANCE = floatArrayOf(0f, 0.30f, -0.45f, 0.10f, 0.22f, -0.20f, 0.36f)

        // Function that gives the pose with nothing moving, for a phone with animations
        // switched off. It still follows the scroll, because that is a position the finger
        // sets and not an animation.
        // Variables are as for step.
        fun still(cover: Float, travel: Float, mood: RoosterMood): RoosterPose = pose(
            cover = cover,
            travel = travel,
            mood = mood,
            yaw = yawFor(travel, mood),
            neck = neckFor(cover),
            cock = COCK[0],
            glance = GLANCE[0],
            blink = 0f,
            eyeA = 0f,
            eyeB = 0f,
            breath = 0f,
            ripple = 0f,
        ).copy(flare = 0.30f * smooth(cover))

        // Function that puts a pose together from its parts, the same way whether the bird
        // is moving or parked, so the two can never disagree about what scrolling does.
        private fun pose(
            cover: Float, travel: Float, mood: RoosterMood, yaw: Float, neck: Float,
            cock: Float, glance: Float, blink: Float, eyeA: Float, eyeB: Float,
            breath: Float, ripple: Float,
        ): RoosterPose {
            // How much it is looking down at the page's edge: most when the edge is close.
            val watching = smooth(cover / 0.45f) * (1f - smooth((travel - 0.35f) / 0.5f))
            // How much it has turned to the viewer.
            val facing = if (mood == RoosterMood.STARING) 1f else smooth((travel - 0.35f) / 0.7f)
            val loose = (1f - 0.75f * watching) * (1f - 0.7f * facing)
            val lids = when (mood) {
                RoosterMood.DOZING -> 0.62f
                RoosterMood.AWAKE -> 0.10f + 0.22f * facing
                RoosterMood.STARING -> 0.22f
            }
            val down = 0.55f * watching
            return RoosterPose(
                yaw = yaw,
                // Between them the body and the head end up looking straight out.
                headYaw = (RoosterPose.REST_HEAD_YAW + glance * loose) * (1f - facing) +
                    (-1.50f - yaw) * facing,
                headRoll = cock * loose,
                headPitch = -0.38f * watching - (if (mood == RoosterMood.DOZING) 0.22f else 0f),
                stretch = neck - (if (mood == RoosterMood.DOZING) 0.10f else 0f),
                blink = max(lids, blink),
                gazeNearUp = eyeA * loose - down,
                // Facing the viewer, the eyes turn in until they agree, more or less.
                gazeNearSide = 0.5f * eyeB * loose - 0.36f * facing,
                gazeFarUp = eyeB * loose - down,
                gazeFarSide = 0.5f * eyeA * loose + 0.36f * facing,
                breath = breath,
                ripple = ripple,
            )
        }

        // Function that gives the neck's length for how far the page has risen: up to keep
        // watching, then down out of its way.
        internal fun neckFor(cover: Float): Float =
            0.17f * smooth(cover / 0.38f) - 0.49f * smooth((cover - 0.42f) / 0.25f) +
                0.32f * smooth((cover - 0.90f) / 0.10f)

        // Function that gives the way the body is turned for how far the page has gone.
        internal fun yawFor(travel: Float, mood: RoosterMood): Float =
            if (mood == RoosterMood.STARING) {
                -0.95f
            } else {
                RoosterPose.REST_YAW - 0.70f * smooth((travel - 0.30f) / 0.8f)
            }

        // Function that gives how far the lids are shut, a quick blink now and then.
        internal fun blinkAt(clock: Double): Float {
            val slot = floor(clock / 3.1).toInt()
            val start = 0.8 + 1.7 * scatter(slot)
            val into = clock - slot * 3.1 - start
            return if (into < 0.0 || into > 0.20) 0f else (1.0 - abs(into - 0.10) / 0.10).toFloat()
        }

        // Function that lets one eye drift: it holds a direction, then flicks to another.
        private fun wander(clock: Double, pace: Double, seed: Int): Float {
            val slot = floor(clock / pace).toInt()
            val from = scatter(slot * 5 + seed) - 0.5f
            val to = scatter((slot + 1) * 5 + seed) - 0.5f
            return 0.62f * (from + (to - from) * smooth(((clock / pace - slot) * pace / 0.09).toFloat())).toFloat()
        }

        // Function that gives a scattered value, 0 to 1, the same each time for one number.
        private fun scatter(n: Int): Float {
            var h = n * 374761393 + 668265263
            h = (h xor (h ushr 13)) * 1274126177
            return ((h xor (h ushr 16)) and 0xFFFF) / 65535f
        }

        internal fun smooth(t: Float): Float {
            val x = t.coerceIn(0f, 1f)
            return x * x * (3f - 2f * x)
        }
    }
}
