// Works out how each tile on the app wheel is turned, sized and faded.
// Input  is where a tile sits and how wide the strip is.
// Output is a rotation about the vertical axis, a scale and an alpha.
//
// A flat row of equal tiles reads as a list laid on its side. Turning each tile towards the
// middle, and shrinking and fading it as it goes out, is what makes the strip read as a
// wheel being turned. The rotation is a real perspective transform, not a skew, so the far
// edge of a tile is genuinely shorter than its near edge.
//
// This file holds no Compose and no Android, so the arithmetic is checked by unit tests
// rather than by looking at the result.
//
// Usage: from Kotlin, no environment needed
//   val t = WheelGeometry.tile(tileCentrePx = 300f, viewportCentrePx = 540f,
//                              viewportWidthPx = 1080f)
package com.animeshdali.appbudget.ui.apps

import kotlin.math.abs

// How one tile is drawn.
// Variables:
// rotationY is degrees about the vertical axis. Negative turns the tile's right edge away.
// scale is 1 at the middle of the strip and smaller towards its ends.
// alpha is 1 at the middle and fainter towards the ends.
// distance is how far the tile is from the middle, 0 at the middle and 1 at the edge.
data class WheelTile(
    val rotationY: Float,
    val scale: Float,
    val alpha: Float,
    val distance: Float,
)

object WheelGeometry {

    // How far a tile at the edge of the strip is turned. Past about sixty degrees a tile is
    // too thin to read, and below about thirty the strip looks flat.
    const val MAX_ROTATION_DEGREES = 52f

    // What is left of a tile once it reaches the edge.
    private const val EDGE_SCALE = 0.72f
    private const val EDGE_ALPHA = 0.38f

    // Function that works out how one tile is drawn.
    // Variables:
    // tileCentrePx is the middle of the tile, in the strip's own pixels.
    // viewportCentrePx is the middle of the strip.
    // viewportWidthPx is how wide the strip is.
    // Returns the rotation, scale and alpha for that tile.
    fun tile(
        tileCentrePx: Float,
        viewportCentrePx: Float,
        viewportWidthPx: Float,
    ): WheelTile {
        // GUARD: a strip with no width would divide by zero. It happens on the first frame,
        // before the strip has been measured, and a flat tile is the right answer there.
        if (viewportWidthPx <= 0f) {
            return WheelTile(rotationY = 0f, scale = 1f, alpha = 1f, distance = 0f)
        }

        // Step 1: Measure how far off centre the tile is, as a fraction of half the strip.
        // A tile at the left edge is -1, one at the middle is 0, one at the right edge is 1.
        val offset = ((tileCentrePx - viewportCentrePx) / (viewportWidthPx / 2f))
            .coerceIn(-1f, 1f)
        val distance = abs(offset)

        // Step 2: Turn it towards the middle. A tile on the right turns its right edge away,
        // which is a negative rotation about the vertical axis.
        return WheelTile(
            rotationY = -offset * MAX_ROTATION_DEGREES,
            scale = 1f + (EDGE_SCALE - 1f) * distance,
            alpha = 1f + (EDGE_ALPHA - 1f) * distance,
            distance = distance,
        )
    }
}
