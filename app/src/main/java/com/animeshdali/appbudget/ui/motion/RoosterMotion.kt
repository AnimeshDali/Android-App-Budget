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
// It answers to being touched. It watches a finger, flinches from a poke in the eye, shuts
// its eyes when stroked, lets its pole be pulled over and let go, keeps its balance when the
// phone is tipped, and turns its back on anyone who will not leave it alone.
//
// Usage: called from RoosterBackdrop.kt
//   val motion = RoosterMotion()
//   val pose = motion.step(seconds, clock, cover, travel, speed, mood, senses)
//   val noise = motion.poke(part)
//   val parked = RoosterMotion.still(cover, travel, mood)
package com.animeshdali.appbudget.ui.motion

import com.animeshdali.appbudget.ui.sound.Noise
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// What the bird makes of the budget.
// DOZING: the limits are off, or it is outside the hours they cover.
// AWAKE: there is time left.
// STARING: there is none.
enum class RoosterMood { DOZING, AWAKE, STARING }

// What the bird can feel at one moment.
// watching says a finger is down, and lookX and lookY where it is from the bird's head, in
//   the model's own units, right and up.
// petting says the finger is stroking it.
// pull is how far sideways its pole is being dragged, in the same units, or null for not.
// lean is which way is up: 0 with the phone upright, towards 1 as it is tipped to the left
//   and towards -1 as it is tipped to the right.
data class RoosterSenses(
    val watching: Boolean = false,
    val lookX: Float = 0f,
    val lookY: Float = 0f,
    val petting: Boolean = false,
    val pull: Float? = null,
    val lean: Float = 0f,
)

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

    // How much of its attention is on the finger, and how content it is, each 0 to 1.
    private var attention = 0f
    private var content = 0f
    private var lookTurn = -1.5f
    private var lookUp = 0f
    private var petSide = 0f

    // How far each eye is screwed up after a poke.
    private var winceNear = 0f
    private var winceFar = 0f

    // How much it has been bothered lately, and how long it will go on sulking.
    private var bother = 0f
    private var sulk = 0f
    private var backTurned = 0f

    // Which way is up, smoothed, because a hand is never quite still.
    private var upright = 0f

    // Whether it is sulking, and so taking no notice.
    val sulking: Boolean get() = sulk > 0f

    // Whether anything beyond the idle movement is still going on. While it is not, the
    // screen can be drawn less often.
    val busy: Boolean
        get() = fluster > 0.02f || abs(pole.moving) > 0.03f || abs(neck.moving) > 0.03f ||
            abs(turn.moving) > 0.03f || attention > 0.02f || content > 0.02f || winceNear > 0.02f ||
            winceFar > 0.02f || abs(tail.moving) > 0.05f

    // Function that startles the bird.
    fun startle() {
        fluster = 1f
        pole.moving += 1.6f
    }

    // Function that has the bird answer a tap.
    // Variables:
    // part is what was tapped, or null for the empty stage beside it.
    // Returns the noise it makes, or null for none.
    fun poke(part: RoosterPart?): Noise? {
        // Step 1: while it sulks, all anyone gets is a flick of the tail.
        if (sulking) {
            tail.moving += 7f
            return null
        }
        // Step 2: a tap beside it is not a tap on it.
        if (part == null) return null
        // Step 3: it has only so much patience.
        bother += 1f
        if (bother >= PATIENCE) {
            bother = 0f
            sulk = SULK_SECONDS
            return Noise.SQUAWK
        }
        // Step 4: otherwise it depends where.
        return when (part) {
            RoosterPart.NEAR_EYE, RoosterPart.FAR_EYE -> {
                if (part == RoosterPart.NEAR_EYE) winceNear = 1.6f else winceFar = 1.6f
                neck.moving -= 4.5f
                pole.moving -= 1.1f
                Noise.SQUEAK
            }
            RoosterPart.COMB, RoosterPart.BEAK -> {
                fluster = max(fluster, 0.60f)
                neck.moving += 3.2f
                Noise.SQUAWK
            }
            RoosterPart.TAIL -> {
                tail.moving += 11f
                pole.moving += 1.3f
                Noise.SQUEAK
            }
            RoosterPart.HEAD, RoosterPart.NECK, RoosterPart.BODY -> {
                startle()
                Noise.SQUEAK
            }
        }
    }

    // Function that moves everything on and reports the new pose.
    // Variables:
    // seconds is how long it has been since the last step.
    // clock is a running time in seconds, which the idle movement is read from.
    // cover is how much of the bird the page has risen over, 0 to 1.
    // travel is how far the page has been scrolled, in screenfuls.
    // speed is how fast it is being scrolled, in screenfuls a second, positive going down.
    // mood is what the bird makes of the budget.
    // senses is what it can feel.
    // Returns the pose.
    fun step(
        seconds: Float, clock: Double, cover: Float, travel: Float, speed: Float, mood: RoosterMood,
        senses: RoosterSenses = RoosterSenses(),
    ): RoosterPose {
        // GUARD: a long gap between frames would throw a spring off for good, so time is
        // capped, and cut into steps small enough for the stiffest spring to be steady.
        var left = seconds.coerceIn(0f, 0.10f)
        val push = speed.coerceIn(-6f, 6f)
        fluster = max(fluster, ((abs(push) - 1.3f) / 1.1f).coerceIn(0f, 1f))
        // Sitting up to see is only for when it is interested.
        val watching = senses.watching && !sulking
        val petted = senses.petting && !sulking
        if (petted) petSide = if (senses.lookX >= 0f) 1f else -1f
        // Where the finger is from the head, as a turn and a nod. It is taken to be a little
        // in front of the bird, so that a finger on its beak has it looking straight out.
        val aimTurn = (-atan2(0.9, senses.lookX.toDouble())).toFloat().coerceIn(-2.6f, -0.45f)
        val aimUp = atan2(senses.lookY, sqrt(senses.lookX * senses.lookX + 0.81f)).coerceIn(-0.85f, 0.75f)
        while (left > 0f) {
            val dt = min(left, 1f / 120f)
            val pull = senses.pull
            if (pull != null && !sulking) {
                // Held: the pole goes where it is pulled, harder the further it goes, and
                // is left there for the spring to take when it is let go.
                pole.at += (LIMIT * pull / (LIMIT + abs(pull)) - pole.at) * min(1f, dt * 24f)
                pole.moving = 0f
            } else {
                pole.step(dt, 0.26f * upright + 0.05f * petSide * content, push * 5.5f)
            }
            neck.step(dt, neckFor(cover) + 0.07f * content)
            turn.step(dt, if (sulking) AWAY else yawFor(travel, mood) + 0.10f * upright)
            // Everything that fades in and out, each at its own pace.
            attention += ((if (watching) 1f else 0f) - attention) * min(1f, dt * (if (watching) 13f else 2.4f))
            content += ((if (petted) 1f else 0f) - content) * min(1f, dt * (if (petted) 5f else 2.2f))
            backTurned += ((if (sulking) 1f else 0f) - backTurned) * min(1f, dt * 5f)
            upright += (senses.lean.coerceIn(-1f, 1f) - upright) * min(1f, dt * 7f)
            if (watching) {
                lookTurn += (aimTurn - lookTurn) * min(1f, dt * 16f)
                lookUp += (aimUp - lookUp) * min(1f, dt * 16f)
            }
            winceNear = max(0f, winceNear - 2.6f * dt)
            winceFar = max(0f, winceFar - 2.6f * dt)
            bother = max(0f, bother - 0.40f * dt)
            sulk = max(0f, sulk - dt)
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
        val usual = pose(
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
        )

        // Step 3: tipped a long way, it puts its wings out to keep its balance.
        val teeter = ((abs(upright) - 0.42f) / 0.35f).coerceIn(0f, 1f)
        val balancing = teeter * (0.60f + 0.30f * sin((clock * 19.0) % TAU).toFloat())

        // Step 4: what it is attending to takes over from the idle movement by degrees, so
        // that it never jumps from one to the other.
        val a = smooth(attention)
        val s = smooth(backTurned)
        val c = smooth(content)
        fun blend(from: Float, to: Float, by: Float) = from + (to - from) * by
        val headYaw = blend(blend(usual.headYaw, lookTurn - turn.at, a), -0.10f, s)
        // Stroked, it lays its head over towards the hand.
        val headRoll = blend(blend(blend(usual.headRoll, 0.10f * petSide, a), -0.42f * petSide, c), 0f, s)
        val headPitch = blend(blend(usual.headPitch, lookUp, a), 0.34f, s)
        return usual.copy(
            headYaw = headYaw,
            headRoll = headRoll,
            headPitch = headPitch,
            // It keeps its eyes open to watch, even if it was dozing.
            blink = max(max(blend(usual.blink, min(usual.blink, 0.10f), a), 0.94f * c), 0.45f * s),
            winceNear = winceNear.coerceIn(0f, 1f),
            winceFar = winceFar.coerceIn(0f, 1f),
            // Looking at something close, the eyes turn in on it.
            gazeNearUp = blend(usual.gazeNearUp, 0.30f * lookUp, a),
            gazeFarUp = blend(usual.gazeFarUp, 0.30f * lookUp, a),
            gazeNearSide = blend(usual.gazeNearSide, -0.34f, a),
            gazeFarSide = blend(usual.gazeFarSide, 0.34f, a),
            sway = pole.at.coerceIn(-LIMIT, LIMIT),
            flare = tail.at.coerceIn(0f, 1.1f),
            wing = max(flap, balancing),
            beak = ((fluster - 0.25f) / 0.4f).coerceIn(0f, 1f),
        )
    }

    companion object {
        private const val TAU = 6.283185307179586

        private const val LIMIT = 0.42f         // the furthest the pole will bend
        private const val PATIENCE = 5f         // taps close together before it has had enough
        private const val SULK_SECONDS = 4.5f
        private const val AWAY = 1.42f          // the way it faces to turn its back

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
