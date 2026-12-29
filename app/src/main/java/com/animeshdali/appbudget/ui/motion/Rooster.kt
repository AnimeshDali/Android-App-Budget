// Builds the rooster on its pole as a list of coloured triangles, ready to be drawn.
// Input  is a pose, a set of paints and a frame to fit it to.
// Output is two arrays, corner positions and corner colours, in back to front order.
//
// Plain Kotlin with no Android in it, so the shape is unit tested on the JVM.
//
// The bird is made of curved surfaces, each a grid of corners. For every surface:
//   Step 1: place each corner in space.
//   Step 2: work out which way the surface faces there, from its neighbours.
//   Step 3: lay down an ink silhouette, the same shape grown slightly.
//   Step 4: lay the lit surface over it, far patches first, skipping what faces away.
//
// Axes: x is right, y is up, z is towards the viewer. The bird faces along x before it is
// turned. The top of the pole is at y = -0.42 and the crown of the head is near y = 1.3.
//
// Usage: called from RoosterBackdrop.kt
//   val rooster = Rooster(paint)
//   rooster.build(pose, frame)
//   canvas.drawVertices(..., rooster.corners, ..., rooster.colours, ...)
package com.animeshdali.appbudget.ui.motion

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

// How the bird is standing at one moment. Angles are in radians.
data class RoosterPose(
    val yaw: Float = REST_YAW,             // which way the body is turned
    val headYaw: Float = REST_HEAD_YAW,    // which way the head is turned, on top of the body
    val headRoll: Float = REST_HEAD_ROLL,  // how far the head is cocked to one side
    val headPitch: Float = 0f,             // nodding, positive looks up
    val stretch: Float = 0f,               // neck length: 0 at rest, above it craning, below it ducking
    val sway: Float = 0f,                  // how far the pole is bent sideways at the top
    val flare: Float = 0f,                 // how far the tail is thrown open, 0 to 1
    val wing: Float = 0f,                  // how far the wings are lifted, 0 to 1
    val beak: Float = 0f,                  // how far the beak is open, 0 to 1
    val blink: Float = 0f,                 // how far the lids are closed, 0 to 1
    val winceNear: Float = 0f,             // the same for the near eye alone, when it is poked
    val winceFar: Float = 0f,              // and for the far one
    val gazeNearUp: Float = 0f,            // where the near eye points, up or down
    val gazeNearSide: Float = 0f,          // and to the side
    val gazeFarUp: Float = 0f,             // the far eye, which does not always agree
    val gazeFarSide: Float = 0f,
    val breath: Float = 0f,                // -1 to 1
    val ripple: Float = 0f,                // where the slow wave in the tail has got to
) {
    companion object {
        const val REST_YAW = -0.30f
        const val REST_HEAD_YAW = -0.72f
        const val REST_HEAD_ROLL = -0.62f
    }
}

// The parts of the bird that can be told apart by touch.
enum class RoosterPart { NEAR_EYE, FAR_EYE, BEAK, COMB, HEAD, NECK, BODY, TAIL }

// The colours, as ARGB values, so this file needs nothing from Compose.
data class RoosterPaint(
    val featherDeep: Int,
    val featherMid: Int,
    val featherPale: Int,
    val featherMint: Int,
    val body: Int,
    val bodyShade: Int,
    val comb: Int,
    val pole: Int,
    val twine: Int,
    val eyeWhite: Int,
    val eyeDark: Int,
    val ink: Int,
)

// Where the bird goes on the canvas.
// centreX and poleTopY are the pixel the top of the pole sits at.
// unit is how many pixels one unit of the model covers.
data class RoosterFrame(val centreX: Float, val poleTopY: Float, val unit: Float)

// Sine and cosine read from a table, with a straight line between its entries. A frame asks
// for several thousand of them, and this is most of what makes one cheap. The table is fine
// enough that the error is far below a pixel.
private const val STEPS = 2048
private val SINES = FloatArray(STEPS + 2) { kotlin.math.sin(it * 2.0 * PI / STEPS).toFloat() }

internal fun sin(angle: Float): Float {
    val at = angle * (STEPS / 6.2831855f)
    val below = kotlin.math.floor(at)
    val i = below.toInt() and (STEPS - 1)
    return SINES[i] + (SINES[i + 1] - SINES[i]) * (at - below)
}

internal fun cos(angle: Float): Float = sin(angle + 1.5707964f)

class Rooster(private val paint: RoosterPaint) {

    // The finished picture: six numbers and three colours for each triangle.
    val corners = FloatArray(MAX_TRIANGLES * 6)
    val colours = IntArray(MAX_TRIANGLES * 3)
    var triangles = 0
        private set

    private var pose = RoosterPose()
    private var frame = RoosterFrame(0f, 0f, 1f)

    // Working space for one surface, reused so that drawing a frame allocates nothing big.
    private val px = FloatArray(MAX_GRID)
    private val py = FloatArray(MAX_GRID)
    private val pz = FloatArray(MAX_GRID)
    private val nx = FloatArray(MAX_GRID)
    private val ny = FloatArray(MAX_GRID)
    private val nz = FloatArray(MAX_GRID)
    private val sx = FloatArray(MAX_GRID)
    private val sy = FloatArray(MAX_GRID)
    private val hx = FloatArray(MAX_GRID)
    private val hy = FloatArray(MAX_GRID)
    private val tint = IntArray(MAX_GRID)
    private val order = LongArray(MAX_GRID)

    // The point most recently placed, written by the place functions below.
    private var wx = 0f
    private var wy = 0f
    private var wz = 0f

    // The head's own directions in space, and where its middle is.
    private val headAxes = FloatArray(9)
    private var headX = 0f
    private var headY = 0f
    private var headZ = 0f
    private val headDepth = FloatArray(HEAD_PARTS.size)
    private val headOrder = IntArray(HEAD_PARTS.size)

    // Function that rebuilds the whole picture.
    // Variables:
    // nextPose is how the bird is standing.
    // nextFrame is where it goes on the canvas.
    fun build(nextPose: RoosterPose, nextFrame: RoosterFrame) {
        pose = nextPose
        frame = nextFrame
        triangles = 0
        aimHead()
        markSpots()

        // Step 1: the pole, its twine, and the feet gripping it. Always behind the bird.
        pole()
        twine()
        feet()

        // Step 2: the parts that change places as the body turns, farthest first.
        val nearSide = if (cos(pose.yaw) >= 0f) 1f else -1f
        bodyPoint(-0.95f, 0.30f, 0f)
        val tailInFront = wz > 0.30f
        wing(-nearSide)
        if (!tailInFront) tail()
        body()
        wing(nearSide)
        if (tailInFront) tail()

        // Step 3: the head, which sits on the end of the neck and so covers it.
        head()
    }

    // -----------------------------------------------------------------------------------
    // Touch
    // -----------------------------------------------------------------------------------

    // Where each part was last drawn: a round spot on the canvas, small parts first.
    private val spotX = FloatArray(SPOTS.size)
    private val spotY = FloatArray(SPOTS.size)

    // Where the middle of the head was last drawn, and how many pixels one unit covered.
    var headAtX = 0f
        private set
    var headAtY = 0f
        private set
    val unit: Float get() = frame.unit

    private fun markSpots() {
        val nearSide = if (cos(pose.yaw + pose.headYaw) >= 0f) 1f else -1f
        for (i in SPOTS.indices) {
            val s = SPOTS[i]
            when (s.part) {
                RoosterPart.NEAR_EYE -> headPoint(s.x, s.y, s.z * nearSide)
                RoosterPart.FAR_EYE -> headPoint(s.x, s.y, -s.z * nearSide)
                RoosterPart.BEAK, RoosterPart.COMB, RoosterPart.HEAD -> headPoint(s.x, s.y, s.z)
                else -> bodyPoint(s.x, s.y, s.z)
            }
            spotX[i] = screenX(wx, wz)
            spotY[i] = screenY(wy, wz)
            if (s.part == RoosterPart.HEAD) {
                headAtX = spotX[i]
                headAtY = spotY[i]
            }
        }
    }

    // Function that finds which part of the bird, as it was last drawn, is at a point.
    // Variables:
    // x and y are the point on the canvas.
    // slack is how far outside a part, in pixels, still counts, since a finger is wide.
    // Returns the part, or null when the point is not on the bird.
    fun partAt(x: Float, y: Float, slack: Float): RoosterPart? {
        // Step 1: the first part the point is squarely on. Small parts come first, so an
        // eye is an eye and not merely the head.
        var nearest: RoosterPart? = null
        var least = slack
        for (i in SPOTS.indices) {
            val dx = x - spotX[i]
            val dy = y - spotY[i]
            val outside = sqrt(dx * dx + dy * dy) - SPOTS[i].size * frame.unit
            if (outside <= 0f) return SPOTS[i].part
            // Step 2: failing that, whichever it only just missed.
            if (outside < least) {
                least = outside
                nearest = SPOTS[i].part
            }
        }
        return nearest
    }

    // -----------------------------------------------------------------------------------
    // The parts
    // -----------------------------------------------------------------------------------

    // Function that draws the pole, with a flat sawn top and a grain running down it.
    private fun pole() {
        val cols = 22
        surface(POLE_Y.size, cols, closed = true, ink = INK, color = { r, c ->
            // The grain is a different shade for each strip, so it runs the pole's length.
            scale(paint.pole, (0.90f + 0.16f * grain(c * 7 + 3)) * (if (r <= 1) 1.10f else 1f))
        }) { r, c ->
            val a = TAU * c / cols
            worldPoint(POLE_R[r] * cos(a), POLE_Y[r], POLE_R[r] * sin(a))
        }
    }

    // Function that draws the twine: four turns, each a little askew.
    private fun twine() {
        for (turn in 0 until 4) {
            val y = -0.80f - 0.052f * turn
            val lean = 0.10f * (grain(turn * 13 + 5) - 0.5f)
            surface(25, 6, closed = true, ink = INK * 0.7f, color = { r, _ ->
                scale(paint.twine, 0.88f + 0.30f * grain(r / 2 * 5 + turn))
            }) { r, c ->
                val a = TAU * r / 24
                val b = TAU * c / 6
                val reach = 0.222f + 0.027f * cos(b)
                worldPoint(reach * cos(a), y + lean * cos(a) + 0.027f * sin(b), reach * sin(a))
            }
        }
    }

    // Function that draws two feet, three toes each, curled over the front of the pole.
    private fun feet() {
        for (side in SIDES) {
            // The leg, short, coming down out of the body.
            surface(4, 8, closed = true, ink = INK, color = { r, _ ->
                scale(paint.bodyShade, 0.92f + 0.05f * r)
            }) { r, c ->
                val a = TAU * c / 8
                val t = r / 3f
                worldPoint(
                    side * 0.100f + 0.040f * cos(a),
                    -0.20f - 0.21f * t,
                    0.02f + 0.05f * t + 0.040f * sin(a),
                )
            }
            for (toe in -1..1) {
                val x = side * 0.104f + toe * 0.056f
                surface(11, 7, closed = true, ink = INK, color = { r, _ ->
                    when {
                        r >= 9 -> paint.eyeWhite                        // the claw
                        r % 2 == 0 -> scale(paint.bodyShade, 0.90f)     // the scales
                        else -> scale(paint.bodyShade, 1.10f)
                    }
                }) { r, c ->
                    // Out over the top of the pole, round the edge, and down the front.
                    val t = r / 10f
                    val bend = (t * 1.15f).coerceAtMost(1f) * HALF_PI
                    val z = 0.05f + 0.195f * sin(bend)
                    val y = -0.385f - 0.125f * (1f - cos(bend)) - 0.02f * t
                    val thick = 0.034f * (1f - 3.4f * max(0f, t - 0.75f)).coerceAtLeast(0.08f)
                    val a = TAU * c / 7
                    // The toe's cross-section turns with it, so it stays round at the edge.
                    worldPoint(
                        x + thick * cos(a),
                        y + thick * sin(a) * cos(bend),
                        z + thick * sin(a) * sin(bend),
                    )
                }
            }
        }
    }

    // Function that draws the body and the neck as one skin, teal below and warm above.
    private fun body() {
        val rows = 34
        val cols = 26
        surface(rows, cols, closed = true, ink = INK, color = { r, c ->
            val y = BODY_Y.at(r / (rows - 1f))
            val a = TAU * c / cols
            // The edge between the two colours is ragged, the way the feathers lie.
            val edge = 0.02f + 0.030f * sin(a * 5f) + 0.014f * sin(a * 8f + 1f)
            val back = max(0f, -cos(a))
            val warm = mix(
                paint.body,
                paint.bodyShade,
                (back * 0.9f + 0.35f * grain(r * 31 + c)).coerceIn(0f, 1f),
            )
            val cool = mix(paint.featherDeep, paint.featherMid, 0.45f * grain(r * 17 + c * 3))
            mix(cool, warm, ((y - edge) / 0.060f).coerceIn(0f, 1f))
        }) { r, c ->
            val t = r / (rows - 1f)
            val y = BODY_Y.at(t)
            val a = TAU * c / cols
            val ca = cos(a)
            val swell = 1f + 0.022f * pose.breath * (1f - t)
            // A different reach forwards and backwards, which is what gives the body its
            // full chest and the point the tail grows out of.
            val x = if (ca >= 0f) {
                SPINE_X + (BODY_FRONT.at(t) - SPINE_X) * ca * swell
            } else {
                SPINE_X + (SPINE_X - BODY_BACK.at(t)) * ca
            }
            val narrow = if (ca < 0f) 1f - 0.55f * ca * ca * backness(y) else 1f
            bodyPoint(x, y, BODY_SIDE.at(t) * swell * narrow * sin(a))
        }
    }

    // Function that says how much of the pointed back there is at a given height, so the
    // body narrows towards the tail and the neck stays round.
    private fun backness(y: Float): Float = (1f - abs(y - 0.04f) / 0.30f).coerceIn(0f, 1f)

    // Function that draws one wing, a spread of feathers thrown up from the shoulder. They
    // are tucked out of sight until the bird flaps.
    // Variables:
    // side is 1 or -1, for the two sides of the body.
    private fun wing(side: Float) {
        if (pose.wing < 0.04f) return
        val out = pose.wing.coerceIn(0f, 1.2f)
        for (k in 0..4) {
            val angle = 2.75f - 1.05f * out + 0.24f * k
            val long = (0.66f - 0.075f * k) * out.pow(0.5f)
            val colour = when (k) {
                0, 1 -> paint.featherDeep
                2, 3 -> paint.featherMid
                else -> paint.featherPale
            }
            for (pass in 0..1) {
                val inked = pass == 0
                surface(11, 3, closed = false, ink = 0f, lit = !inked, color = { _, c ->
                    if (inked) paint.ink else scale(colour, if (c == 1) 0.84f else 1.06f)
                }) { r, c ->
                    val t = r / 10f
                    val bend = angle + 0.45f * t * t
                    val wide = 0.075f * sin(PI_F * (0.10f + 0.90f * t).pow(0.7f)).coerceAtLeast(0f) +
                        (if (inked) INK else 0f)
                    bodyPoint(
                        0.10f + long * t * cos(bend) - sin(bend) * wide * (c - 1f),
                        0.12f + long * t * sin(bend) + cos(bend) * wide * (c - 1f),
                        side * (0.25f + 0.22f * t + 0.012f * k) + (if (c == 1) 0.02f else 0f),
                    )
                }
            }
        }
    }

    // Function that draws the tail: long plumes that rise, arch over and fall.
    private fun tail() {
        for (k in PLUMES.indices) {
            val p = PLUMES[k]
            val colour = when (p.colour) {
                0 -> paint.featherDeep
                1 -> paint.featherMid
                2 -> paint.featherPale
                else -> paint.featherMint
            }
            plume(p, k, grow = INK, colour = paint.ink, lit = false)
            plume(p, k, grow = 0f, colour = colour, lit = true)
        }
    }

    // Function that draws one plume as a creased ribbon along a falling curve.
    // Variables:
    // p is the plume's shape.
    // k is its place in the tail, which sets when the ripple reaches it.
    // grow widens it, for the ink behind.
    // colour is its paint, and lit says whether light falls on it.
    private fun plume(p: Plume, k: Int, grow: Float, colour: Int, lit: Boolean) {
        val open = pose.flare
        val from = p.from - 0.42f * open * (1f - p.rank)
        val to = p.to - 0.75f * open
        val step = p.length * (1f + 0.14f * open) / PLUME_ROWS
        var x = -0.50f
        var y = 0.05f + 0.07f * (1f - p.rank)
        surface(PLUME_ROWS + 1, 3, closed = false, ink = 0f, lit = lit, color = { r, c ->
            // Darker along the quill and towards the root.
            if (lit) scale(colour, (if (c == 1) 0.84f else 1.06f) * (0.84f + 0.24f * r / PLUME_ROWS)) else colour
        }) { r, c ->
            val t = r / PLUME_ROWS.toFloat()
            val angle = from + (to - from) * t.pow(0.85f) +
                0.07f * t * sin(pose.ripple - k * 0.7f - t * 2f)
            // The middle of the ribbon moves on once per row, on its first corner.
            if (c == 0 && r > 0) {
                x += step * cos(angle)
                y += step * sin(angle)
            }
            val across = c - 1f
            val wide = p.width * sin(PI_F * (0.06f + 0.94f * t).pow(0.62f)).coerceAtLeast(0f) + grow
            val z = p.z * (0.4f + t) * (1f + 0.8f * open) + (if (c == 1) 0.028f else 0f)
            bodyPoint(x - sin(angle) * wide * across, y + cos(angle) * wide * across, z)
        }
    }

    // Function that works out where the head is and which way it points, before any of it
    // is drawn.
    private fun aimHead() {
        bodyPoint(SPINE_X, NECK_TOP + 0.10f, 0f)
        headX = wx
        headY = wy
        headZ = wz
        // Nod first, then cock the head about its own beak, then turn it.
        val cp = cos(pose.headPitch)
        val sp = sin(pose.headPitch)
        val cr = cos(pose.headRoll)
        val sr = sin(pose.headRoll)
        val turn = pose.yaw + pose.headYaw
        val ct = cos(turn)
        val st = sin(turn)
        for (axis in 0..2) {
            val ax = if (axis == 0) 1f else 0f
            val ay = if (axis == 1) 1f else 0f
            val az = if (axis == 2) 1f else 0f
            val bx = ax * cp - ay * sp
            val by = ax * sp + ay * cp
            val dy = by * cr - az * sr
            val dz = by * sr + az * cr
            headAxes[axis * 3] = bx * ct + dz * st
            headAxes[axis * 3 + 1] = dy
            headAxes[axis * 3 + 2] = -bx * st + dz * ct
        }
    }

    // Function that draws the head, its parts sorted by how near they are.
    private fun head() {
        // Step 1: how near each part's middle is to the viewer.
        for (i in HEAD_PARTS.indices) {
            val h = HEAD_PARTS[i]
            headDepth[i] = h[0] * headAxes[2] + h[1] * headAxes[5] + h[2] * headAxes[8]
            headOrder[i] = i
        }
        // Step 2: farthest first. Seven parts, so a plain insertion sort is enough.
        for (i in 1 until headOrder.size) {
            val v = headOrder[i]
            var j = i - 1
            while (j >= 0 && headDepth[headOrder[j]] > headDepth[v]) {
                headOrder[j + 1] = headOrder[j]
                j--
            }
            headOrder[j + 1] = v
        }
        // Step 3: draw them.
        for (i in headOrder) {
            when (i) {
                0 -> skull()
                1 -> comb()
                2 -> beak()
                3 -> eye(1f)
                4 -> eye(-1f)
                5 -> wattle(1f)
                6 -> wattle(-1f)
            }
        }
    }

    private fun skull() {
        surface(12, 16, closed = true, ink = INK, color = { r, c ->
            // The bare red face runs round the front, the feathers start behind it.
            val front = cos(TAU * c / 16) * sin(PI_F * (r + 0.02f) / 11.04f)
            mix(paint.body, paint.comb, ((front - 0.28f) / 0.22f).coerceIn(0f, 1f))
        }) { r, c ->
            val b = PI_F * (r + 0.02f) / 11.04f
            val a = TAU * c / 16
            headPoint(0.135f * sin(b) * cos(a), 0.135f * cos(b), 0.118f * sin(b) * sin(a))
        }
    }

    // Function that draws the comb: a thick serrated crest laid back over the crown.
    private fun comb() {
        val rows = 41
        surface(rows, 10, closed = true, ink = INK, color = { r, c ->
            scale(paint.comb, 0.92f + 0.16f * grain(r / 4 * 11 + c))
        }) { r, c ->
            val t = r / (rows - 1f)
            // Along the skull from the brow to the nape.
            val a = 0.95f + 1.75f * t
            // Five points, tallest in the middle, each leaning back.
            val point = (1f - abs((t * 5f) % 1f - 0.55f) / 0.55f).coerceIn(0f, 1f)
            val tall = (0.060f + 0.235f * sin(PI_F * (0.12f + 0.80f * t))) * (0.58f + 0.42f * point) *
                min(1f, (1f - t) * 8f + 0.08f) * min(1f, t * 10f + 0.15f)
            // Up one side and down the other, thick at the root and thin at the edge.
            val round = TAU * c / 10
            val up = 0.5f - 0.5f * cos(round)
            headPoint(
                cos(a) * (0.118f + tall * up) - 0.105f * up * up,
                sin(a) * (0.118f + tall * up),
                0.030f * sin(round) * (1f - 0.45f * up),
            )
        }
    }

    // Function that draws the beak, two halves that part when it squawks.
    private fun beak() {
        for (half in SIDES) {
            val open = pose.beak * (if (half > 0f) 0.22f else 0.62f) * half
            surface(7, 10, closed = true, ink = INK, color = { r, _ ->
                scale(paint.bodyShade, if (half > 0f) 1.12f - 0.03f * r else 0.86f)
            }) { r, c ->
                val t = r / 6f
                val a = TAU * c / 10
                val fat = (1f - t).pow(0.72f) * 0.052f + 0.003f
                val x = (if (half > 0f) 0.165f else 0.115f) * t
                val y = -0.012f + half * 0.016f * (1f - t) + fat * 0.72f * sin(a) - 0.035f * t * t
                headPoint(0.10f + x * cos(open), y + x * sin(open), fat * cos(a))
            }
        }
    }

    private fun wattle(side: Float) {
        surface(9, 10, closed = true, ink = INK, color = { r, _ ->
            scale(paint.comb, 1.06f - 0.02f * r)
        }) { r, c ->
            val t = (r + 0.02f) / 8.04f
            val a = TAU * c / 10
            val fat = sin(PI_F * t.pow(1.35f)).coerceAtLeast(0.02f)
            headPoint(
                0.105f - 0.02f * t + 0.034f * fat * cos(a),
                -0.065f - 0.165f * t,
                side * (0.040f + 0.012f * t) + 0.024f * fat * sin(a),
            )
        }
    }

    // Function that draws one eye: the ball, the amber ring, the pupil, then the lid.
    // Variables:
    // side is 1 or -1, for the two sides of the head.
    private fun eye(side: Float) {
        val near = side * cos(pose.yaw + pose.headYaw) >= 0f
        val up = if (near) pose.gazeNearUp else pose.gazeFarUp
        val across = if (near) pose.gazeNearSide else pose.gazeFarSide
        val z = side * EYE_Z
        cap(z, EYE_R, 1f, 0f, 0f, PI_F * 0.995f, 13, 18, INK, paint.eyeWhite, true)

        // The eyes stick out sideways, so each looks forwards and outwards.
        val dx = 0.80f - 0.35f * abs(across)
        val dz = side * 0.52f + across
        cap(z, EYE_R * 1.012f, dx, up, dz, 0.44f, 4, 14, 0f, paint.eyeDark, false)
        cap(z, EYE_R * 1.024f, dx, up, dz, 0.37f, 4, 14, 0f, paint.bodyShade, false)
        cap(z, EYE_R * 1.036f, dx, up, dz, 0.20f, 4, 12, 0f, paint.eyeDark, false)

        // The lid sits on the ball like a cap and slides down over it.
        val shut = max(pose.blink, if (near) pose.winceNear else pose.winceFar).coerceIn(0f, 1f)
        cap(
            z, EYE_R * 1.075f, -0.42f + 0.62f * shut, 0.90f, side * 0.10f,
            0.86f + 1.75f * shut, 9, 18, INK * 0.6f, scale(paint.comb, 0.88f), true,
        )
    }

    // Function that draws part of an eyeball, from a point on it outwards.
    // Variables:
    // z is which side of the head the ball is on, and radius its size.
    // dx, dy, dz is the way the middle of the cap points, in the head's own directions.
    // spread is how far the cap reaches round the ball, in radians.
    // rows, cols is how finely it is divided, ink the outline, and colour its paint.
    // lit says whether light falls on it.
    private fun cap(
        z: Float, radius: Float, dx: Float, dy: Float, dz: Float, spread: Float,
        rows: Int, cols: Int, ink: Float, colour: Int, lit: Boolean,
    ) {
        // Step 1: three directions at right angles, the first along the cap's own axis.
        val l = 1f / sqrt(dx * dx + dy * dy + dz * dz)
        val ax = dx * l
        val ay = dy * l
        val az = dz * l
        val level = abs(ay) < 0.9f
        var ux = if (level) az else 0f
        var uy = if (level) 0f else -az
        var uz = if (level) -ax else ay
        val m = 1f / sqrt(ux * ux + uy * uy + uz * uz)
        ux *= m
        uy *= m
        uz *= m
        val vx = ay * uz - az * uy
        val vy = az * ux - ax * uz
        val vz = ax * uy - ay * ux
        // Step 2: rings round that axis, spreading outwards.
        surface(rows, cols, closed = true, ink = ink, lit = lit, ball = true, cap = spread < 3f, color = { _, _ -> colour }) { r, c ->
            val b = spread * (r + 0.03f) / (rows - 1 + 0.03f)
            val a = TAU * c / cols
            val f = cos(b) * radius
            val p = sin(b) * radius * cos(a)
            val q = sin(b) * radius * sin(a)
            headPoint(
                EYE_X + ax * f + ux * p + vx * q,
                EYE_Y + ay * f + uy * p + vy * q,
                z + az * f + uz * p + vz * q,
            )
        }
    }

    // -----------------------------------------------------------------------------------
    // Placing points
    // -----------------------------------------------------------------------------------

    // Function that places a point that belongs to the pole, bending with it.
    private fun worldPoint(x: Float, y: Float, z: Float) {
        // The pole is held far below and bends more the higher up it goes.
        val up = max(0f, (y + 2.4f) / 2.4f)
        wx = x + pose.sway * up * up
        wy = y - 0.35f * pose.sway * pose.sway * up
        wz = z
    }

    // Function that places a point that belongs to the body, turning with it. Points up the
    // neck are carried up when it stretches and forwards when it ducks.
    private fun bodyPoint(x: Float, y: Float, z: Float) {
        val above = max(0f, y - NECK_BASE)
        val far = above / (NECK_TOP - NECK_BASE)
        val bx = x + (if (pose.stretch < 0f) -0.30f * pose.stretch * far * far else 0f)
        val by = if (above > 0f) NECK_BASE + above * (1f + pose.stretch) else y
        val c = cos(pose.yaw)
        val s = sin(pose.yaw)
        worldPoint(bx * c + z * s, by, -bx * s + z * c)
    }

    // Function that places a point that belongs to the head.
    private fun headPoint(x: Float, y: Float, z: Float) {
        val a = headAxes
        wx = headX + HEAD_SIZE * (x * a[0] + y * a[3] + z * a[6])
        wy = headY + HEAD_SIZE * (x * a[1] + y * a[4] + z * a[7])
        wz = headZ + HEAD_SIZE * (x * a[2] + y * a[5] + z * a[8])
    }

    // -----------------------------------------------------------------------------------
    // Turning a grid of points into triangles
    // -----------------------------------------------------------------------------------

    // Function that draws one curved surface.
    // Variables:
    // rows and cols are the size of its grid of corners.
    // closed says whether the last column joins back to the first.
    // ink is how far the outline stands proud of the surface, or 0 for none.
    // lit says whether light falls on it.
    // ball says the grid starts at a point rather than at a ring, so the outward side is
    //   judged from the first corner instead of from the middle of each ring.
    // cap says it is an open piece lying on something else, which changes how it is inked.
    // color gives the paint at a corner.
    // place puts a corner in space, by calling one of the place functions above.
    private inline fun surface(
        rows: Int,
        cols: Int,
        closed: Boolean,
        ink: Float,
        lit: Boolean = true,
        ball: Boolean = false,
        cap: Boolean = false,
        color: (Int, Int) -> Int,
        place: (Int, Int) -> Unit,
    ) {
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val i = r * cols + c
                place(r, c)
                px[i] = wx
                py[i] = wy
                pz[i] = wz
                tint[i] = color(r, c)
            }
        }
        faceOutwards(rows, cols, closed, ball)
        lay(rows, cols, closed, ink, lit, cap)
    }

    // Function that works out which way the surface faces at each corner of the grid.
    private fun faceOutwards(rows: Int, cols: Int, closed: Boolean, ball: Boolean) {
        var outward = 0f
        for (r in 0 until rows) {
            // Step 1: the middle of this ring, which every corner of it should face away from.
            var mx = 0f
            var my = 0f
            var mz = 0f
            for (c in 0 until cols) {
                mx += px[r * cols + c] / cols
                my += py[r * cols + c] / cols
                mz += pz[r * cols + c] / cols
            }
            for (c in 0 until cols) {
                // Step 2: the direction square to the lines through this corner's neighbours.
                val i = r * cols + c
                val u0 = max(0, r - 1) * cols + c
                val u1 = min(rows - 1, r + 1) * cols + c
                val v0 = r * cols + if (closed) (c + cols - 1) % cols else max(0, c - 1)
                val v1 = r * cols + if (closed) (c + 1) % cols else min(cols - 1, c + 1)
                val ax = px[u1] - px[u0]
                val ay = py[u1] - py[u0]
                val az = pz[u1] - pz[u0]
                val bx = px[v1] - px[v0]
                val by = py[v1] - py[v0]
                val bz = pz[v1] - pz[v0]
                val x = ay * bz - az * by
                val y = az * bx - ax * bz
                val z = ax * by - ay * bx
                val l = sqrt(x * x + y * y + z * z)
                // GUARD: where the grid is pinched to a point there is no direction to
                // find, so point at the viewer rather than divide by nothing.
                nx[i] = if (l > 1e-9f) x / l else 0f
                ny[i] = if (l > 1e-9f) y / l else 0f
                nz[i] = if (l > 1e-9f) z / l else 1f
                outward += nx[i] * (px[i] - mx) + ny[i] * (py[i] - my) + nz[i] * (pz[i] - mz)
            }
        }
        if (ball) {
            // From a cap's first corner, the way out is away from its far edge.
            outward = 0f
            val last = (rows - 1) * cols
            for (c in 0 until cols) {
                outward += nx[c] * (px[0] - px[last + c]) + ny[c] * (py[0] - py[last + c]) +
                    nz[c] * (pz[0] - pz[last + c])
            }
        }
        // Step 3: turn them all to point outwards. An open ribbon has no inside, so each of
        // its corners faces the viewer.
        for (i in 0 until rows * cols) {
            if (if (closed) outward < 0f else nz[i] < 0f) {
                nx[i] = -nx[i]
                ny[i] = -ny[i]
                nz[i] = -nz[i]
            }
        }
    }

    // Function that outlines, lights, sorts and writes out the grid that was just placed.
    private fun lay(rows: Int, cols: Int, closed: Boolean, ink: Float, lit: Boolean, cap: Boolean) {
        val count = rows * cols
        val across = if (closed) cols else cols - 1
        for (i in 0 until count) {
            sx[i] = screenX(px[i], pz[i])
            sy[i] = screenY(py[i], pz[i])
        }

        // Step 1: the ink, the whole shape grown outwards and laid down flat.
        if (ink > 0f) {
            for (i in 0 until count) {
                val z = pz[i] + nz[i] * ink
                hx[i] = screenX(px[i] + nx[i] * ink, z)
                hy[i] = screenY(py[i] + ny[i] * ink, z)
            }
            if (cap) {
                // Carry the edge of the cap on a little, so its rim is inked as well.
                for (i in count - cols until count) {
                    val j = i - cols
                    val dx = px[i] - px[j]
                    val dy = py[i] - py[j]
                    val dz = pz[i] - pz[j]
                    val far = 1.6f * ink / max(1e-6f, sqrt(dx * dx + dy * dy + dz * dz))
                    val z = pz[i] + nz[i] * ink + dz * far
                    hx[i] = screenX(px[i] + nx[i] * ink + dx * far, z)
                    hy[i] = screenY(py[i] + ny[i] * ink + dy * far, z)
                }
            }
            for (r in 0 until rows - 1) {
                for (c in 0 until across) {
                    val a = r * cols + c
                    val b = r * cols + (c + 1) % cols
                    // The far side of the grown shape is enough: it shows as a rim round the
                    // near side. An open cap has no far side, and the inside of it must not
                    // be painted over the ball it sits on, so there it is the near side.
                    if (faces(a, b, a + cols, b + cols) != cap) continue
                    triangle(hx, hy, a, b, b + cols, paint.ink, paint.ink, paint.ink)
                    triangle(hx, hy, a, b + cols, a + cols, paint.ink, paint.ink, paint.ink)
                }
            }
        }

        // Step 2: the light.
        if (lit) for (i in 0 until count) tint[i] = light(tint[i], nx[i], ny[i], nz[i])

        // Step 3: the patches that face the viewer, sorted so near ones cover far ones.
        var n = 0
        for (r in 0 until rows - 1) {
            for (c in 0 until across) {
                val a = r * cols + c
                val b = r * cols + (c + 1) % cols
                val d = a + cols
                val e = b + cols
                if (closed && !faces(a, b, d, e)) continue
                val depth = ((pz[a] + pz[b] + pz[d] + pz[e]) * 25_000f).toLong() + 1_000_000L
                order[n++] = (depth shl 20) or (r.toLong() shl 10) or c.toLong()
            }
        }
        java.util.Arrays.sort(order, 0, n)
        for (k in 0 until n) {
            val r = ((order[k] shr 10) and 1023L).toInt()
            val c = (order[k] and 1023L).toInt()
            val a = r * cols + c
            val b = r * cols + (c + 1) % cols
            val d = a + cols
            val e = b + cols
            triangle(sx, sy, a, b, e, tint[a], tint[b], tint[e])
            triangle(sx, sy, a, e, d, tint[a], tint[e], tint[d])
        }
    }

    // Function that says whether the patch between four corners is turned to the viewer.
    private fun faces(a: Int, b: Int, d: Int, e: Int): Boolean {
        val vx = -(px[a] + px[e]) / 2f
        val vy = EYE_LEVEL - (py[a] + py[e]) / 2f
        val vz = CAMERA - (pz[a] + pz[e]) / 2f
        return (nx[a] + nx[b] + nx[d] + nx[e]) * vx +
            (ny[a] + ny[b] + ny[d] + ny[e]) * vy +
            (nz[a] + nz[b] + nz[d] + nz[e]) * vz > 0f
    }

    private fun screenX(x: Float, z: Float): Float =
        frame.centreX + x * frame.unit * CAMERA / (CAMERA - z)

    // The viewer's eye is above the pole's top, so its sawn end just shows.
    private fun screenY(y: Float, z: Float): Float {
        val flat = (y - EYE_LEVEL) * CAMERA / (CAMERA - z) + EYE_LEVEL
        return frame.poleTopY - (flat - POLE_TOP) * frame.unit
    }

    // Function that writes one triangle, with a colour for each of its corners.
    private fun triangle(x: FloatArray, y: FloatArray, a: Int, b: Int, c: Int, ca: Int, cb: Int, cc: Int) {
        if (triangles >= MAX_TRIANGLES) return   // GUARD: never write past the arrays
        val at = triangles * 6
        corners[at] = x[a]
        corners[at + 1] = y[a]
        corners[at + 2] = x[b]
        corners[at + 3] = y[b]
        corners[at + 4] = x[c]
        corners[at + 5] = y[c]
        val k = triangles * 3
        colours[k] = ca
        colours[k + 1] = cb
        colours[k + 2] = cc
        triangles++
    }

    // -----------------------------------------------------------------------------------
    // Colour
    // -----------------------------------------------------------------------------------

    // Function that lights a colour. Shade is a cool wash over the paint rather than black,
    // and the brightest part lets the paper through, which is how watercolour does it.
    private fun light(colour: Int, x: Float, y: Float, z: Float): Int {
        val d = x * LIGHT_X + y * LIGHT_Y + z * LIGHT_Z
        val k = ((d + 0.45f) / 1.25f).coerceIn(0f, 1f)
        val shade = k * k * (3f - 2f * k)
        val glint = ((d - 0.80f) / 0.20f).coerceIn(0f, 1f) * 0.22f
        val r = tone((colour shr 16) and 255, 0.44f, shade, glint)
        val g = tone((colour shr 8) and 255, 0.50f, shade, glint)
        val b = tone(colour and 255, 0.64f, shade, glint)
        return OPAQUE or (r shl 16) or (g shl 8) or b
    }

    private fun tone(v: Int, dark: Float, shade: Float, glint: Float): Int {
        val lit = v * (dark + (1.04f - dark) * shade)
        return (lit + (255f - lit) * glint).toInt().coerceIn(0, 255)
    }

    private fun scale(colour: Int, by: Float): Int {
        val r = (((colour shr 16) and 255) * by).toInt().coerceIn(0, 255)
        val g = (((colour shr 8) and 255) * by).toInt().coerceIn(0, 255)
        val b = ((colour and 255) * by).toInt().coerceIn(0, 255)
        return OPAQUE or (r shl 16) or (g shl 8) or b
    }

    private fun mix(a: Int, b: Int, t: Float): Int {
        val r = ((a shr 16) and 255) + (((b shr 16) and 255) - ((a shr 16) and 255)) * t
        val g = ((a shr 8) and 255) + (((b shr 8) and 255) - ((a shr 8) and 255)) * t
        val u = (a and 255) + ((b and 255) - (a and 255)) * t
        return OPAQUE or (r.toInt() shl 16) or (g.toInt() shl 8) or u.toInt()
    }

    // Function that gives the same scattered value, 0 to 1, for the same number every time,
    // so the paint is uneven without shimmering from frame to frame.
    private fun grain(n: Int): Float {
        var h = n * 374761393
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFFFF) / 65535f
    }

    // A round spot that stands for a part when it is touched. Its place is in the head's own
    // directions for the parts of the head and in the body's for the rest.
    private class Spot(val part: RoosterPart, val x: Float, val y: Float, val z: Float, val size: Float)

    // One tail feather. from and to are the directions it sets off and ends in, rank is its
    // place from the top of the tail, 0, to the bottom, 1.
    private class Plume(
        val from: Float, val to: Float, val length: Float, val width: Float,
        val z: Float, val colour: Int, val rank: Float,
    )

    // A list of heights or reaches read as one smooth curve.
    private class Curve(private vararg val v: Float) {
        fun at(t: Float): Float {
            val x = t.coerceIn(0f, 1f) * (v.size - 1)
            val i = min(x.toInt(), v.size - 2)
            val f = x - i
            val a = v[max(0, i - 1)]
            val b = v[i]
            val c = v[i + 1]
            val d = v[min(v.size - 1, i + 2)]
            return b + 0.5f * f * (c - a + f * (2f * a - 5f * b + 4f * c - d + f * (3f * (b - c) + d - a)))
        }
    }

    companion object {
        const val POLE_TOP = -0.42f

        private const val MAX_TRIANGLES = 12_000
        private const val MAX_GRID = 1_300
        private const val PI_F = PI.toFloat()
        private const val TAU = 6.2831855f
        private const val HALF_PI = 1.5707964f
        private const val OPAQUE = 0xFF shl 24
        private const val INK = 0.013f          // how thick the outline is
        private const val CAMERA = 6.0f         // how far away the viewer stands
        private const val EYE_LEVEL = 0.55f     // and how high
        private val SIDES = floatArrayOf(-1f, 1f)

        private const val SPINE_X = 0.17f
        private const val NECK_BASE = 0.30f
        private const val NECK_TOP = 1.00f
        private const val HEAD_SIZE = 1.28f     // drawn large, because the head is the joke
        private const val EYE_X = 0.062f
        private const val EYE_Y = 0.058f
        private const val EYE_Z = 0.112f
        private const val EYE_R = 0.100f
        private const val PLUME_ROWS = 18

        // The light comes from the upper left, in front.
        private const val LIGHT_X = -0.42f
        private const val LIGHT_Y = 0.66f
        private const val LIGHT_Z = 0.62f

        // The body from underneath to the top of the neck: how high each ring is, how far
        // it reaches forwards, how far back, and how far to each side.
        private val BODY_Y = Curve(-0.34f, -0.31f, -0.22f, -0.09f, 0.03f, 0.13f, 0.25f, 0.39f, 0.55f, 0.72f, 0.88f, 1.02f)
        private val BODY_FRONT = Curve(0.18f, 0.29f, 0.395f, 0.455f, 0.455f, 0.425f, 0.375f, 0.33f, 0.300f, 0.282f, 0.272f, 0.268f)
        private val BODY_BACK = Curve(0.16f, -0.02f, -0.22f, -0.44f, -0.58f, -0.47f, -0.25f, -0.07f, 0.015f, 0.052f, 0.068f, 0.072f)
        private val BODY_SIDE = Curve(0.012f, 0.13f, 0.235f, 0.285f, 0.290f, 0.265f, 0.228f, 0.183f, 0.144f, 0.118f, 0.104f, 0.098f)

        private val POLE_Y = floatArrayOf(-0.42f, -0.42f, -0.44f, -0.62f, -0.85f, -1.2f, -1.7f, -2.4f, -9.0f)
        private val POLE_R = floatArrayOf(0.002f, 0.196f, 0.210f, 0.207f, 0.204f, 0.207f, 0.204f, 0.206f, 0.206f)

        // The tail, back plumes first so the front ones lie over them.
        private val PLUMES = arrayOf(
            Plume(1.95f, 4.55f, 1.28f, 0.085f, -0.16f, 0, 0.00f),
            Plume(2.35f, 4.35f, 1.10f, 0.080f, -0.10f, 1, 0.35f),
            Plume(2.95f, 4.55f, 0.66f, 0.070f, -0.05f, 1, 0.85f),
            Plume(2.10f, 4.70f, 1.12f, 0.080f, 0.02f, 0, 0.12f),
            Plume(2.50f, 4.60f, 0.98f, 0.080f, 0.06f, 2, 0.45f),
            Plume(2.72f, 4.75f, 0.76f, 0.072f, 0.10f, 3, 0.65f),
            Plume(3.15f, 4.85f, 0.50f, 0.062f, 0.13f, 2, 1.00f),
        )

        // What can be touched, in the order it is looked for.
        private val SPOTS = arrayOf(
            Spot(RoosterPart.NEAR_EYE, 0.075f, 0.058f, 0.135f, 0.135f),
            Spot(RoosterPart.FAR_EYE, 0.075f, 0.058f, 0.135f, 0.125f),
            Spot(RoosterPart.BEAK, 0.200f, -0.03f, 0f, 0.09f),
            Spot(RoosterPart.COMB, -0.05f, 0.27f, 0f, 0.17f),
            Spot(RoosterPart.HEAD, 0f, 0f, 0f, 0.17f),
            Spot(RoosterPart.NECK, SPINE_X, 0.88f, 0f, 0.13f),
            Spot(RoosterPart.NECK, SPINE_X, 0.70f, 0f, 0.15f),
            Spot(RoosterPart.NECK, SPINE_X, 0.50f, 0f, 0.18f),
            Spot(RoosterPart.BODY, 0.06f, 0.06f, 0f, 0.38f),
            Spot(RoosterPart.TAIL, -0.62f, 0.32f, 0f, 0.24f),
            Spot(RoosterPart.TAIL, -0.95f, 0.18f, 0f, 0.30f),
        )

        // Roughly where each part of the head is, for deciding which covers which: the
        // skull, the comb, the beak, the two eyes and the two wattles.
        private val HEAD_PARTS = arrayOf(
            floatArrayOf(0f, 0f, 0f),
            floatArrayOf(-0.03f, 0.17f, 0f),
            floatArrayOf(0.19f, -0.02f, 0f),
            floatArrayOf(0.075f, 0.058f, 0.125f),
            floatArrayOf(0.075f, 0.058f, -0.125f),
            floatArrayOf(0.10f, -0.13f, 0.045f),
            floatArrayOf(0.10f, -0.13f, -0.045f),
        )
    }
}
