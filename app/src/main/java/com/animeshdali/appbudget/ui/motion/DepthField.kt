// Places a ring of points in three dimensions and projects them onto the screen.
// Input  is a count of points, the ring's size, two rotations and a camera distance.
// Output is the same points in screen pixels, each with a radius and an alpha that follow
//        its depth, ordered farthest first so a caller can draw them back to front.
//
// This file holds no Compose and no Android. It is plain arithmetic, so every claim about
// the projection is checked by unit tests rather than by looking at the result.
//
// The ring is a torus: points lie on a tube of radius minorRadius wound around a circle of
// radius majorRadius. It echoes the gauge on the screen above it rather than introducing a
// second shape.
//
// Usage: from Kotlin, no environment needed
//   val points  = DepthField.ring(count = 160, majorRadius = 1f, minorRadius = 0.22f)
//   val placed  = DepthField.project(points, spinRadians = 0.4f, tiltRadians = 0.5f,
//                                    cameraDistance = 3.2f, focalLength = 2.4f,
//                                    widthPx = 1080f, heightPx = 2400f,
//                                    baseRadiusPx = 3f, nearAlpha = 0.5f, farAlpha = 0.05f)
package com.animeshdali.appbudget.ui.motion

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

// One point before projection, in the ring's own space. The ring is centred on the origin
// and lies in the x-z plane, so y is its thickness.
// Variables:
// x, y, z are the point's position.
data class FieldPoint(val x: Float, val y: Float, val z: Float)

// One point after projection, in screen pixels.
// Variables:
// x, y are where to draw it.
// radius is how big, shrinking with distance.
// alpha is how faint, fading with distance.
// depth is 0 at the nearest point of the ring and 1 at the farthest, for the caller's use.
data class PlacedPoint(
    val x: Float,
    val y: Float,
    val radius: Float,
    val alpha: Float,
    val depth: Float,
)

object DepthField {

    // Two irrational fractions of a turn. Stepping by them spreads the points evenly around
    // the ring and around its tube without ever repeating, which a rational step would do.
    // They are constants rather than random numbers so the same call always draws the same
    // ring, and so a screenshot of it can be compared with an earlier one.
    private const val GOLDEN = 0.6180339887498949
    private const val SILVER = 0.4142135623730951

    // The camera must stay outside the ring, or a point can pass through the lens and the
    // projection divides by something at or below zero.
    private const val MIN_CLEARANCE = 0.05f

    // Function that lays out the points on the ring.
    // Variables:
    // count is how many points to place.
    // majorRadius is the ring's own radius, from the centre to the middle of its tube.
    // minorRadius is the tube's radius, which gives the ring its thickness.
    // Returns the points, in no particular order.
    fun ring(count: Int, majorRadius: Float, minorRadius: Float): List<FieldPoint> {
        require(count > 0) { "a ring needs at least one point" }
        require(majorRadius > 0f) { "the ring's radius must be positive" }
        require(minorRadius > 0f) { "the tube's radius must be positive" }
        // GUARD: a tube wider than the ring turns it inside out, which is not what any
        // caller means and would make the depth cue read backwards.
        require(minorRadius < majorRadius) { "the tube must be thinner than the ring" }

        val out = ArrayList<FieldPoint>(count)
        for (i in 0 until count) {
            // Step 1: Pick an angle around the ring and an angle around its tube.
            val around = (i * GOLDEN % 1.0) * 2.0 * PI
            val tube = (i * SILVER % 1.0) * 2.0 * PI

            // Step 2: Turn the two angles into a position on the torus.
            val reach = majorRadius + minorRadius * cos(tube).toFloat()
            out.add(
                FieldPoint(
                    x = reach * cos(around).toFloat(),
                    y = minorRadius * sin(tube).toFloat(),
                    z = reach * sin(around).toFloat(),
                )
            )
        }
        return out
    }

    // Function that spins the ring, tilts it, and projects it onto the screen.
    // Variables:
    // points are the ring's points, from ring().
    // spinRadians turns the ring about its own axis. This is what the idle drift changes.
    // tiltRadians leans the ring towards the viewer. This is what scrolling changes.
    // cameraDistance is how far the camera sits from the ring's centre, in ring units.
    //   A larger value makes the ring smaller. This is the other thing scrolling changes.
    // focalLength sets how strong the perspective is. A larger value flattens it.
    // widthPx, heightPx are the canvas size, so the ring lands in the middle of it.
    // baseRadiusPx is the radius a point gets when it sits at the ring's centre depth.
    // nearAlpha, farAlpha are the alpha at the nearest and farthest point of the ring.
    // Returns the points in screen pixels, farthest first.
    fun project(
        points: List<FieldPoint>,
        spinRadians: Float,
        tiltRadians: Float,
        cameraDistance: Float,
        focalLength: Float,
        widthPx: Float,
        heightPx: Float,
        baseRadiusPx: Float,
        nearAlpha: Float,
        farAlpha: Float,
    ): List<PlacedPoint> {
        require(focalLength > 0f) { "the focal length must be positive" }
        require(baseRadiusPx > 0f) { "a point needs a positive radius" }

        // Step 1: Find how far the ring reaches from its centre, so the camera can be kept
        // clear of it and so depth can be reported on a 0 to 1 scale.
        var extent = 0f
        for (p in points) {
            val reach = sqrt(p.x * p.x + p.y * p.y + p.z * p.z)
            if (reach > extent) extent = reach
        }
        // GUARD: pull the camera back if the caller put it inside the ring. Clamping is
        // better than dividing by zero, and the test holds this to its word.
        val camera = maxOf(cameraDistance, extent + MIN_CLEARANCE)

        val spinCos = cos(spinRadians.toDouble()).toFloat()
        val spinSin = sin(spinRadians.toDouble()).toFloat()
        val tiltCos = cos(tiltRadians.toDouble()).toFloat()
        val tiltSin = sin(tiltRadians.toDouble()).toFloat()

        val centreX = widthPx / 2f
        val centreY = heightPx / 2f

        // The scale a point at the ring's centre depth gets, so baseRadiusPx means what it
        // says and the ring does not change size when only the camera's units change.
        val nominalScale = focalLength / camera

        val out = ArrayList<PlacedPoint>(points.size)
        for (p in points) {
            // Step 2: Spin about the vertical axis, then lean towards the viewer.
            val sx = p.x * spinCos + p.z * spinSin
            val sz = -p.x * spinSin + p.z * spinCos

            val ty = p.y * tiltCos - sz * tiltSin
            val tz = p.y * tiltSin + sz * tiltCos

            // Step 3: Project. Depth grows with tz, so a larger tz is farther away.
            val throwDistance = camera + tz
            val scale = focalLength / throwDistance

            // Step 4: Fade and shrink with depth. depth is 0 at the ring's nearest point.
            val depth = ((tz + extent) / (2f * extent)).coerceIn(0f, 1f)

            // Both axes are scaled by centreX, never by centreY, so the ring stays round
            // on a tall screen instead of being stretched into an oval.
            out.add(
                PlacedPoint(
                    x = centreX + sx * scale * centreX,
                    y = centreY + ty * scale * centreX,
                    radius = baseRadiusPx * (scale / nominalScale),
                    alpha = (nearAlpha + (farAlpha - nearAlpha) * depth).coerceIn(0f, 1f),
                    depth = depth,
                )
            )
        }

        // Step 5: Farthest first, so the caller drawing in order puts near points on top.
        out.sortByDescending { it.depth }
        return out
    }
}
