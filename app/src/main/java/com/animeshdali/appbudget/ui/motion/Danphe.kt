// Builds a danphe, the Himalayan monal, on its post as a list of coloured triangles, ready to be drawn.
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
// Usage: called from DanpheBackdrop.kt
//   val danphe = Danphe(paint)
//   danphe.build(pose, frame)
//   canvas.drawVertices(..., danphe.corners, ..., danphe.colours, ...)
package com.animeshdali.appbudget.ui.motion

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

// How the bird is standing at one moment. Angles are in radians.
data class DanphePose(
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
enum class DanphePart { NEAR_EYE, FAR_EYE, BEAK, CREST, HEAD, NECK, BODY, TAIL }

// The colours, as ARGB values, so this file needs nothing from Compose.
data class DanphePaint(
    val velvet: Int,        // the breast and belly, nearly black
    val green: Int,         // the head and the crest
    val red: Int,           // down the back of the neck: red, then orange, then yellow, then teal
    val orange: Int,
    val yellow: Int,
    val teal: Int,
    val blue: Int,          // the wing, from its lower edge up
    val violet: Int,
    val magenta: Int,
    val flight: Int,        // the long wing feathers
    val copper: Int,        // the tail
    val copperPale: Int,
    val skin: Int,          // the bare blue round the eye
    val horn: Int,          // the beak
    val leg: Int,
    val bark: Int,
    val moss: Int,
    val eyeWhite: Int,
    val iris: Int,
    val eyeDark: Int,
    val ink: Int,
)

// Where the bird goes on the canvas.
// centreX and poleTopY are the pixel the top of the pole sits at.
// unit is how many pixels one unit of the model covers.
data class DanpheFrame(val centreX: Float, val poleTopY: Float, val unit: Float)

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

class Danphe(private val paint: DanphePaint) {

    // The finished picture: six numbers and three colours for each triangle.
    val corners = FloatArray(MAX_TRIANGLES * 6)
    val colours = IntArray(MAX_TRIANGLES * 3)
    var triangles = 0
        private set

    private var pose = DanphePose()
    private var frame = DanpheFrame(0f, 0f, 1f)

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
    fun build(nextPose: DanphePose, nextFrame: DanpheFrame) {
        pose = nextPose
        frame = nextFrame
        triangles = 0
        aimHead()
        markSpots()

        // Step 1: the post, its creeper, and the feet gripping it. Always behind the bird.
        pole()
        creeper()
        feet()

        // Step 2: the parts that change places as the body turns, farthest first.
        val nearSide = if (cos(pose.yaw) >= 0f) 1f else -1f
        bodyPoint(-0.80f, -0.30f, 0f)
        val tailInFront = wz > 0.20f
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
                DanphePart.NEAR_EYE -> headPoint(s.x, s.y, s.z * nearSide)
                DanphePart.FAR_EYE -> headPoint(s.x, s.y, -s.z * nearSide)
                DanphePart.BEAK, DanphePart.CREST, DanphePart.HEAD -> headPoint(s.x, s.y, s.z)
                else -> bodyPoint(s.x, s.y, s.z)
            }
            spotX[i] = screenX(wx, wz)
            spotY[i] = screenY(wy, wz)
            if (s.part == DanphePart.HEAD) {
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
    fun partAt(x: Float, y: Float, slack: Float): DanphePart? {
        // Step 1: the first part the point is squarely on. Small parts come first, so an
        // eye is an eye and not merely the head.
        var nearest: DanphePart? = null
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
            val bark = scale(paint.bark, 0.82f + 0.30f * grain(c * 7 + 3))
            // Moss over the top, hanging lower on some sides than on others.
            if (r <= 2 || (r == 3 && grain(c * 5 + 1) > 0.45f)) scale(paint.moss, 0.88f + 0.25f * grain(c + r * 9)) else bark
        }) { r, c ->
            val a = TAU * c / cols
            worldPoint(POLE_R[r] * cos(a), POLE_Y[r], POLE_R[r] * sin(a))
        }
    }

    // Function that draws a creeper: three turns round the post, climbing.
    private fun creeper() {
        for (turn in 0 until 3) {
            val y = -0.86f - 0.17f * turn
            val lean = 0.085f
            surface(25, 6, closed = true, ink = INK * 0.7f, color = { r, _ ->
                scale(paint.moss, 0.70f + 0.45f * grain(r / 2 * 5 + turn))
            }) { r, c ->
                val a = TAU * r / 24
                val b = TAU * c / 6
                val reach = 0.216f + 0.020f * cos(b)
                worldPoint(reach * cos(a), y + lean * cos(a) + 0.020f * sin(b), reach * sin(a))
            }
        }
    }

    // Function that draws two feet, three toes each, curled over the front of the pole.
    private fun feet() {
        for (side in SIDES) {
            // The leg, short, coming down out of the body.
            surface(4, 8, closed = true, ink = INK, color = { r, _ ->
                scale(paint.leg, 0.92f + 0.05f * r)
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
                        r >= 9 -> scale(paint.leg, 0.45f)               // the claw
                        r % 2 == 0 -> scale(paint.leg, 0.88f)           // the scales
                        else -> scale(paint.leg, 1.12f)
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

    // Function that draws the body and the neck as one skin: nearly black in front and beneath,
    // and down the back of the neck a run of colours into the violet of the back.
    private fun body() {
        val rows = 36
        val cols = 28
        surface(rows, cols, closed = true, ink = INK, color = { r, c ->
            val y = BODY_Y.at(r / (rows - 1f))
            val a = TAU * c / cols
            // Where the back meets the breast. The edge is ragged, the way feathers lie.
            val rag = 0.16f * sin(y * 34f) + 0.10f * sin(y * 61f + 2f)
            val back = ((-cos(a) + 0.34f + rag) / 0.22f).coerceIn(0f, 1f)
            val under = ((y + 0.02f + 0.03f * sin(a * 5f)) / 0.07f).coerceIn(0f, 1f)
            // The head's green comes a little way down the front as well.
            val hood = ((y - 0.82f - 0.02f * sin(a * 6f)) / 0.05f).coerceIn(0f, 1f)
            val dark = scale(paint.velvet, 0.86f + 0.30f * grain(r * 17 + c * 3))
            mix(mix(dark, nape(y + 0.012f * sin(a * 9f)), back * under), paint.green, hood)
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
            val narrow = if (ca < 0f) 1f - 0.45f * ca * ca * backness(y) else 1f
            bodyPoint(x, y, BODY_SIDE.at(t) * swell * narrow * sin(a))
        }
    }

    // Function that gives the colour of the back at a given height, from the violet between
    // the wings up through teal, yellow, orange and red to the green of the head.
    private fun nape(y: Float): Int {
        val stops = NAPE
        if (y <= stops[0]) return paint.violet
        for (i in 1 until stops.size) {
            if (y < stops[i]) return mix(napeColour(i - 1), napeColour(i), (y - stops[i - 1]) / (stops[i] - stops[i - 1]))
        }
        return paint.green
    }

    private fun napeColour(i: Int): Int = when (i) {
        0 -> paint.violet
        1 -> paint.teal
        2 -> paint.yellow
        3 -> paint.orange
        4 -> paint.red
        else -> paint.green
    }

    // Function that says how much of the pointed back there is at a given height, so the
    // body narrows towards the tail and the neck stays round.
    private fun backness(y: Float): Float = (1f - abs(y - 0.05f) / 0.32f).coerceIn(0f, 1f)

    // Function that says how far out the body's side is at a point, so a wing can lie on it.
    private fun flank(x: Float, y: Float): Float {
        val t = HEIGHTS[((y - LOWEST) / (HIGHEST - LOWEST) * (HEIGHTS.size - 1)).toInt().coerceIn(0, HEIGHTS.size - 1)]
        val reach = if (x >= SPINE_X) BODY_FRONT.at(t) - SPINE_X else SPINE_X - BODY_BACK.at(t)
        val u = ((x - SPINE_X) / max(0.05f, reach)).coerceIn(-0.98f, 0.98f)
        val narrow = if (u < 0f) 1f - 0.45f * u * u * backness(y) else 1f
        return max(0.05f, BODY_SIDE.at(t) * narrow * sqrt(1f - u * u))
    }

    // Function that draws one wing: rows of feathers laid like tiles, the long dark ones first
    // and the small bright ones of the shoulder last. Folded, it lies along the body. Lifted,
    // it swings up and out from the shoulder.
    // Variables:
    // side is 1 or -1, for the two sides of the body.
    private fun wing(side: Float) {
        val out = pose.wing.coerceIn(0f, 1.2f)
        // The far wing is behind the body unless it is lifted.
        val near = side * cos(pose.yaw) >= 0f
        if (!near && out < 0.04f && abs(sin(pose.yaw)) < 0.75f) return
        for (row in WING) {
            for (k in 0 until row.count) {
                val u = k / (row.count - 1f)
                val x = row.x0 + (row.x1 - row.x0) * u
                val y = row.y0 + (row.y1 - row.y0) * u
                val root = when (row.paint) {
                    0 -> paint.flight
                    1 -> mix(paint.blue, paint.teal, u)
                    2 -> mix(paint.violet, paint.blue, 0.35f + 0.65f * u)
                    else -> mix(paint.magenta, paint.violet, u)
                }
                val tip = when (row.paint) {
                    0 -> scale(paint.flight, 0.75f)
                    1 -> mix(paint.teal, paint.blue, 0.25f * (1f - u))
                    2 -> mix(paint.blue, paint.teal, 0.5f * u)
                    else -> mix(paint.violet, paint.blue, 0.5f * u)
                }
                feather(
                    x, y, row.angle + 0.10f * (u - 0.5f), 0.10f, row.length * (1f - 0.12f * u), row.width, root, tip,
                ) { px, py, lift ->
                    wingPoint(px, py, row.layer + lift, side, out)
                }
            }
        }
    }

    // Function that places a point of a wing.
    // Variables:
    // x and y are where it is with the wing folded, and lift how far it stands off the body.
    // side is which wing, and out how far the wing is lifted.
    private fun wingPoint(x: Float, y: Float, lift: Float, side: Float, out: Float) {
        val dx = x - SHOULDER_X
        val dy = y - SHOULDER_Y
        val turn = -1.75f * out
        val c = cos(turn)
        val s = sin(turn)
        val folded = flank(x, y) + lift
        val open = 0.26f + 0.42f * sqrt(dx * dx + dy * dy) + lift
        bodyPoint(
            SHOULDER_X + dx * c - dy * s,
            SHOULDER_Y + dx * s + dy * c,
            side * (folded + (open - folded) * out.coerceAtMost(1f)),
        )
    }

    // Function that draws the tail: a short copper fan that hangs behind, with a few teal
    // feathers over its root. Flared, it lifts and opens.
    private fun tail() {
        val open = pose.flare
        for (k in 0 until TAIL_FEATHERS) {
            // From the outsides in, so the middle ones lie on top.
            val place = if (k % 2 == 0) k / 2 else TAIL_FEATHERS - 1 - k / 2
            val u = place / (TAIL_FEATHERS - 1f) * 2f - 1f
            val angle = 3.84f - 0.80f * open + u * (0.27f + 0.40f * open) + 0.04f * sin(pose.ripple - u)
            feather(
                -0.40f, -0.03f, angle, 0.06f, 0.76f - 0.08f * u * u, 0.078f, paint.copper,
                if (place % 2 == 0) paint.copper else paint.copperPale,
            ) { x, y, lift -> bodyPoint(x, y, u * (0.16f + 0.14f * open) + lift) }
        }
        for (k in 0..3) {
            val u = k / 1.5f - 1f
            feather(
                -0.34f, 0.05f + 0.02f * k, 3.66f - 0.62f * open + 0.26f * u, 0.10f, 0.36f, 0.066f, paint.teal,
                mix(paint.teal, paint.green, 0.6f),
            ) { x, y, lift -> bodyPoint(x, y, 0.06f * u + 0.03f + lift) }
        }
    }

    // Function that draws one feather: a ribbon, creased along its quill and round at the end,
    // with the ink laid down first a little larger.
    // Variables:
    // x and y are where it grows from, angle the way it sets off, and bend how far it turns.
    // length and width are its size.
    // root and tip are its colours at each end.
    // put places a point, given where it is and how far the crease lifts it.
    private inline fun feather(
        x: Float, y: Float, angle: Float, bend: Float, length: Float, width: Float, root: Int, tip: Int,
        put: (Float, Float, Float) -> Unit,
    ) {
        for (pass in 0..1) {
            val inked = pass == 0
            surface(FEATHER_ROWS + 1, 3, closed = false, ink = 0f, lit = !inked, color = { r, c ->
                if (inked) {
                    paint.ink
                } else {
                    scale(mix(root, tip, r / FEATHER_ROWS.toFloat()), if (c == 1) 0.82f else 1.06f)
                }
            }) { r, c ->
                // The rows crowd towards the tip, where the outline curves most.
                val left = 1f - r / FEATHER_ROWS.toFloat()
                val t = 1f - left * sqrt(left)
                val a = angle + bend * t
                val far = (length + (if (inked) INK else 0f)) * t
                // Narrow at the root, widest two thirds along, and round at the end.
                val past = max(0f, (t - 0.66f) / 0.34f)
                val wide = width * min(1f, 0.35f + 1.3f * t) * sqrt(max(0f, 1f - past * past)) + (if (inked) INK * 0.9f else 0f)
                val across = c - 1f
                put(
                    x + far * cos(a) - sin(a) * wide * across,
                    y + far * sin(a) + cos(a) * wide * across,
                    if (c == 1) 0.016f else 0f,
                )
            }
        }
    }

    // Function that works out where the head is and which way it points, before any of it
    // is drawn.
    private fun aimHead() {
        bodyPoint(SPINE_X + 0.02f, NECK_TOP + 0.085f, 0f)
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
        // Step 2: farthest first. Five parts, so a plain insertion sort is enough.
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
                1 -> crest()
                2 -> beak()
                3 -> eye(1f)
                4 -> eye(-1f)
            }
        }
    }

    private fun skull() {
        surface(14, 18, closed = true, ink = INK, color = { r, c ->
            val a = TAU * c / 18
            val b = PI_F * (r + 0.02f) / 13.04f
            val x = sin(b) * cos(a)
            val y = cos(b)
            val z = abs(sin(b) * sin(a))
            // Bare blue skin round each eye, green feathers everywhere else.
            val off = (x - 0.46f) * (x - 0.46f) + (y - 0.30f) * (y - 0.30f) + (z - 0.83f) * (z - 0.83f)
            mix(paint.skin, scale(paint.green, 0.92f + 0.20f * grain(r * 13 + c)), ((off - 0.42f) / 0.16f).coerceIn(0f, 1f))
        }) { r, c ->
            val b = PI_F * (r + 0.02f) / 13.04f
            val a = TAU * c / 18
            // Longer than it is high, and flatter on top than a ball.
            headPoint(0.168f * sin(b) * cos(a), 0.138f * cos(b), 0.124f * sin(b) * sin(a))
        }
    }

    // Function that draws the crest: bare wires that rise from the crown and sweep back, each
    // with a leaf of green at its end.
    private fun crest() {
        val open = pose.flare
        for (k in 0 until CREST_WIRES) {
            val u = k / (CREST_WIRES - 1f)
            val from = 1.50f + 0.80f * u - 0.40f * open * (0.5f - u)
            val long = 0.33f + 0.07f * sin(PI_F * u)
            // They nod with the bird, the last ones latest.
            val bend = 0.62f - 0.20f * u + 0.10f * sin(pose.ripple * 1f - k * 0.6f) + 0.9f * pose.sway
            val z = CREST_SIDES[k] * (1f + open)
            for (pass in 0..1) {
                val inked = pass == 0
                val rows = 13
                surface(rows, 3, closed = false, ink = 0f, lit = !inked, color = { r, c ->
                    when {
                        inked || r < 7 -> paint.ink
                        else -> scale(mix(paint.green, paint.teal, 0.35f * u), if (c == 1) 0.80f else 1.10f)
                    }
                }) { r, c ->
                    val t = r / (rows - 1f)
                    val a = from + bend * t
                    // A wire for the first half, and a leaf for the rest.
                    val leaf = max(0f, (t - 0.58f) / 0.42f)
                    val wide = 0.006f + 0.034f * sin(PI_F * leaf.pow(1.25f)).coerceAtLeast(0f) + (if (inked) 0.007f else 0f)
                    val far = (long + (if (inked) 0.008f else 0f)) * t
                    headPoint(
                        -0.035f - 0.05f * u + far * cos(a) - sin(a) * wide * (c - 1f),
                        0.118f - 0.018f * u + far * sin(a) + cos(a) * wide * (c - 1f),
                        z * (0.15f + 1.2f * t) + (if (c == 1) 0.008f else 0f),
                    )
                }
            }
        }
    }

    // Function that draws the beak, two halves that part when it calls. The upper one hooks
    // down over the lower.
    private fun beak() {
        for (half in SIDES) {
            val upper = half > 0f
            val open = pose.beak * (if (upper) 0.20f else 0.60f) * half
            surface(9, 10, closed = true, ink = INK * 0.85f, color = { r, _ ->
                scale(paint.horn, if (upper) 1.15f - 0.045f * r else 0.84f)
            }) { r, c ->
                val t = r / 8f
                val a = TAU * c / 10
                val fat = (1f - t).pow(0.66f) * (if (upper) 0.046f else 0.036f) + 0.003f
                val x = (if (upper) 0.150f else 0.100f) * t
                val hook = if (upper) -0.062f * t * t * t else 0.006f * t
                val y = -0.022f + half * 0.014f * (1f - t) + fat * 0.80f * sin(a) + hook
                headPoint(0.140f + x * cos(open), y + x * sin(open), fat * cos(a))
            }
        }
    }

    // Function that draws one eye: the ball, the brown ring, the pupil, then the lid.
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
        cap(z, EYE_R * 1.012f, dx, up, dz, 0.47f, 4, 14, 0f, paint.eyeDark, false)
        cap(z, EYE_R * 1.024f, dx, up, dz, 0.40f, 4, 14, 0f, paint.iris, false)
        cap(z, EYE_R * 1.036f, dx, up, dz, 0.21f, 4, 12, 0f, paint.eyeDark, false)

        // The lid sits on the ball like a cap and slides down over it.
        val shut = max(pose.blink, if (near) pose.winceNear else pose.winceFar).coerceIn(0f, 1f)
        cap(
            z, EYE_R * 1.075f, -0.42f + 0.62f * shut, 0.90f, side * 0.10f,
            0.86f + 1.75f * shut, 9, 18, INK * 0.6f, scale(paint.skin, 0.80f), true,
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
        // The sky shows along the edges, or a bird that is nearly black would be lost on a
        // page that is too.
        val edge = 1f - max(0f, z)
        val rim = edge * edge * edge * 0.20f
        val r = tone((colour shr 16) and 255, 0.44f, shade, glint + rim * 0.55f)
        val g = tone((colour shr 8) and 255, 0.50f, shade, glint + rim * 0.80f)
        val b = tone(colour and 255, 0.64f, shade, glint + rim)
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
    private class Spot(val part: DanphePart, val x: Float, val y: Float, val z: Float, val size: Float)

    // One row of a wing. count is how many feathers it has, x0, y0 to x1, y1 the line they grow
    // from, angle the way they point, layer how far the row stands off the body, and paint which
    // of the wing's colours it is.
    private class WingRow(
        val count: Int, val x0: Float, val y0: Float, val x1: Float, val y1: Float,
        val angle: Float, val length: Float, val width: Float, val layer: Float, val paint: Int,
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

        private const val MAX_TRIANGLES = 14_000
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
        private const val NECK_BASE = 0.40f
        private const val NECK_TOP = 0.98f
        private const val SHOULDER_X = 0.27f
        private const val SHOULDER_Y = 0.30f
        private const val HEAD_SIZE = 1.20f     // drawn a little large, because it is where the life is
        private const val EYE_X = 0.070f
        private const val EYE_Y = 0.056f
        private const val EYE_Z = 0.106f
        private const val EYE_R = 0.098f
        private const val FEATHER_ROWS = 9
        private const val TAIL_FEATHERS = 9
        private const val CREST_WIRES = 7
        // How far each wire leans to one side or the other, so the crest is a bunch and not a comb.
        private val CREST_SIDES = floatArrayOf(0.05f, -0.10f, 0.12f, -0.03f, -0.13f, 0.09f, 0.00f)

        // The light comes from the upper left, in front.
        private const val LIGHT_X = -0.42f
        private const val LIGHT_Y = 0.66f
        private const val LIGHT_Z = 0.62f

        // The body from underneath to the top of the neck: how high each ring is, how far
        // it reaches forwards, how far back, and how far to each side.
        private val BODY_Y = Curve(-0.34f, -0.31f, -0.22f, -0.09f, 0.05f, 0.19f, 0.33f, 0.47f, 0.61f, 0.75f, 0.88f, 1.00f)
        private val BODY_FRONT = Curve(0.17f, 0.29f, 0.40f, 0.475f, 0.50f, 0.485f, 0.445f, 0.395f, 0.350f, 0.320f, 0.302f, 0.296f)
        private val BODY_BACK = Curve(0.15f, -0.03f, -0.24f, -0.42f, -0.48f, -0.40f, -0.26f, -0.12f, -0.02f, 0.030f, 0.052f, 0.058f)
        private val BODY_SIDE = Curve(0.012f, 0.14f, 0.25f, 0.315f, 0.330f, 0.312f, 0.275f, 0.226f, 0.182f, 0.150f, 0.132f, 0.124f)

        // How far up the body each height is, read off once, for finding its side quickly.
        private const val LOWEST = -0.34f
        private const val HIGHEST = 1.00f
        private val HEIGHTS = FloatArray(97) { i ->
            val y = LOWEST + (HIGHEST - LOWEST) * i / 96f
            var low = 0f
            var high = 1f
            repeat(18) {
                val middle = (low + high) / 2f
                if (BODY_Y.at(middle) < y) low = middle else high = middle
            }
            (low + high) / 2f
        }

        // Where the colours of the neck change, from the back up to the head.
        private val NAPE = floatArrayOf(0.36f, 0.47f, 0.55f, 0.635f, 0.735f, 0.84f)

        // The wing, the long feathers first so that the short bright ones lie over them.
        private val WING = arrayOf(
            WingRow(4, -0.14f, 0.05f, 0.02f, -0.13f, 3.66f, 0.50f, 0.060f, 0.012f, 0),
            WingRow(6, -0.10f, 0.20f, 0.14f, -0.10f, 3.64f, 0.38f, 0.066f, 0.024f, 1),
            WingRow(6, 0.04f, 0.31f, 0.27f, -0.02f, 3.62f, 0.31f, 0.064f, 0.036f, 2),
            WingRow(5, 0.17f, 0.39f, 0.35f, 0.12f, 3.60f, 0.25f, 0.062f, 0.048f, 3),
        )

        private val POLE_Y = floatArrayOf(-0.42f, -0.42f, -0.44f, -0.62f, -0.85f, -1.2f, -1.7f, -2.4f, -9.0f)
        private val POLE_R = floatArrayOf(0.002f, 0.196f, 0.210f, 0.207f, 0.204f, 0.207f, 0.204f, 0.206f, 0.206f)

        // What can be touched, in the order it is looked for.
        private val SPOTS = arrayOf(
            Spot(DanphePart.NEAR_EYE, 0.080f, 0.056f, 0.130f, 0.125f),
            Spot(DanphePart.FAR_EYE, 0.080f, 0.056f, 0.130f, 0.115f),
            Spot(DanphePart.BEAK, 0.215f, -0.03f, 0f, 0.085f),
            Spot(DanphePart.CREST, -0.14f, 0.32f, 0f, 0.18f),
            Spot(DanphePart.HEAD, 0f, 0f, 0f, 0.18f),
            Spot(DanphePart.NECK, SPINE_X, 0.86f, 0f, 0.14f),
            Spot(DanphePart.NECK, SPINE_X, 0.69f, 0f, 0.16f),
            Spot(DanphePart.NECK, SPINE_X, 0.52f, 0f, 0.20f),
            Spot(DanphePart.BODY, 0.05f, 0.08f, 0f, 0.40f),
            Spot(DanphePart.TAIL, -0.62f, -0.18f, 0f, 0.20f),
            Spot(DanphePart.TAIL, -0.82f, -0.38f, 0f, 0.20f),
        )

        // Roughly where each part of the head is, for deciding which covers which: the skull,
        // the crest, the beak and the two eyes.
        private val HEAD_PARTS = arrayOf(
            floatArrayOf(0f, 0f, 0f),
            floatArrayOf(-0.10f, 0.17f, 0f),
            floatArrayOf(0.20f, -0.02f, 0f),
            floatArrayOf(0.075f, 0.056f, 0.125f),
            floatArrayOf(0.075f, 0.056f, -0.125f),
        )
    }
}
