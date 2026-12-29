// Draws the ring from DepthField behind the screen, and moves it.
// Input  is a phase, which the idle drift advances, and a scroll fraction.
// Output is a canvas drawn behind whatever is put on top of it.
//
// Two separate motions, because they answer different things. Left alone the ring turns
// slowly about its own axis, which is the idle drift. Scrolling opens it out and pushes it
// away, on a spring, so a fast scroll overshoots and settles and a slow one does not.
//
// The ring lies flat, so near the top of the screen it is seen almost edge on and reads as
// a shallow band behind the figure. Scrolling leans it towards the viewer until it is very
// nearly round, and that turn is what makes it read as a solid object in a room rather than
// as a flat pattern. Measured in DepthFieldTest: 0.63 tall per wide at the top, 0.94 at the
// bottom.
//
// Everything is drawn into one offscreen layer carrying a single alpha, so two dots that
// overlap cannot add up to something stronger than the ceiling. That ceiling is what keeps
// the text above it legible, and it is a measured number rather than a taste: the secondary
// text colour clears 4.5:1 against the page blended with the accent up to alpha 0.265, so
// the ceiling sits below that.
//
// Usage: from Compose, inside a Box, before the content
//   Box {
//       AnimatedDepthBackdrop(scrollFraction = { fraction }, modifier = Modifier.matchParentSize())
//       ...the screen...
//   }
package com.animeshdali.appbudget.ui.motion

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.material3.MaterialTheme
import kotlin.math.PI

// How many points the ring is made of. Enough to read as a surface, few enough that a
// phone draws it without thinking about it.
private const val POINT_COUNT = 190

// The ring's shape, in its own units. The tube is thin on purpose: at 0.30 the points
// smear into a cloud and the ring stops reading as a ring at all. Tried and looked at.
private const val MAJOR_RADIUS = 1.0f
private const val MINOR_RADIUS = 0.08f

// The strongest the whole backdrop may ever be. See the file header: the secondary text
// colour stops clearing 4.5:1 above 0.265, so this leaves a margin under it.
private const val ALPHA_CEILING = 0.22f

// One turn of the idle drift, in milliseconds. Slow enough that it is never the thing you
// are looking at, fast enough that the screen is not still.
private const val DRIFT_MILLIS = 96_000

// Where the ring is parked when the phone has animations switched off. Not zero, because
// at zero the ring is exactly side-on and reads as a line rather than a ring.
private const val STILL_PHASE = 0.18f

// How far the ring leans and how far it recedes between the top of the screen and the
// bottom. Both together: leaning alone would read as a flip, receding alone as a zoom.
private const val TILT_AT_TOP = 0.62f
private const val TILT_AT_BOTTOM = 1.18f
private const val CAMERA_AT_TOP = 2.9f
private const val CAMERA_AT_BOTTOM = 4.6f

// Function that draws the ring at a given moment. Nothing here animates, so a screenshot
// of it is the same every time and can be compared with an earlier one.
// Variables:
// phase is where the idle drift has got to, 0 to 1 for one full turn.
// scrollFraction is how far down the screen has been scrolled, 0 at the top, 1 once it has
//   scrolled a screenful or more.
// near is the colour of the points closest to the viewer.
// far is the colour of the points furthest away.
// modifier is the usual.
@Composable
internal fun DepthBackdrop(
    phase: Float,
    scrollFraction: Float,
    near: Color,
    far: Color,
    modifier: Modifier = Modifier,
) {
    // The ring itself never changes, so build it once rather than on every frame.
    val points = remember { DepthField.ring(POINT_COUNT, MAJOR_RADIUS, MINOR_RADIUS) }

    val settled = scrollFraction.coerceIn(0f, 1f)
    val tilt = TILT_AT_TOP + (TILT_AT_BOTTOM - TILT_AT_TOP) * settled
    val camera = CAMERA_AT_TOP + (CAMERA_AT_BOTTOM - CAMERA_AT_TOP) * settled

    Canvas(
        modifier = modifier.graphicsLayer {
            // One layer, one alpha. Without this, dots that overlap add up and the brightest
            // place on the screen is no longer a number anyone has checked.
            alpha = ALPHA_CEILING
            compositingStrategy = CompositingStrategy.Offscreen
        },
    ) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas

        // Step 1: Put the ring where it belongs for this phase and this scroll position.
        val placed = DepthField.project(
            points = points,
            spinRadians = (phase * 2.0 * PI).toFloat(),
            tiltRadians = tilt,
            cameraDistance = camera,
            focalLength = 2.4f,
            widthPx = size.width,
            heightPx = size.height,
            baseRadiusPx = size.width / 150f,
            nearAlpha = 1.0f,
            farAlpha = 0.45f,
        )

        // Step 2: Draw it back to front, so a near point covers a far one. The colour warms
        // towards the viewer, which is the second depth cue after size and alpha.
        for (p in placed) {
            drawCircle(
                color = lerp(near, far, p.depth),
                radius = p.radius,
                center = Offset(p.x, p.y),
                alpha = p.alpha,
            )
        }
    }
}

// Function that draws the ring and keeps it moving.
// Variables:
// scrollFraction reports how far the screen has been scrolled, 0 at the top and 1 once a
//   screenful has gone by.
// modifier is the usual.
@Composable
internal fun AnimatedDepthBackdrop(
    scrollFraction: () -> Float,
    modifier: Modifier = Modifier,
) {
    val near = MaterialTheme.colorScheme.primary
    val far = MaterialTheme.colorScheme.onSurfaceVariant
    val target = scrollFraction().coerceIn(0f, 1f)

    // With motion switched off, nothing drifts and nothing springs. The lean still follows
    // the scroll, because that is a position the finger is setting and not an animation.
    if (motionIsOff()) {
        DepthBackdrop(
            phase = STILL_PHASE,
            scrollFraction = target,
            near = near,
            far = far,
            modifier = modifier,
        )
        return
    }

    // The idle drift. One turn every DRIFT_MILLIS, for ever, at a constant rate: an eased
    // repeat would make the ring appear to breathe, which is a second moment on a screen
    // that is allowed one.
    val phase by rememberInfiniteTransition(label = "backdrop drift").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(DRIFT_MILLIS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "backdrop phase",
    )

    // The scroll response, and the reason scrolling looks different from sitting still. The
    // spring lags a fast flick and overshoots when it stops, so the ring is thrown about by
    // a quick scroll and merely leans under a slow one.
    val eased by animateFloatAsState(
        targetValue = target,
        animationSpec = spring(
            stiffness = Spring.StiffnessVeryLow,
            dampingRatio = 0.62f,
        ),
        label = "backdrop lean",
    )

    DepthBackdrop(
        phase = phase,
        scrollFraction = eased,
        near = near,
        far = far,
        modifier = modifier,
    )
}

// Function that reports whether the phone has been told not to animate.
// Returns true when animations are switched off in the phone's accessibility settings, and
// true in a preview, where an endless animation would never settle.
@Composable
private fun motionIsOff(): Boolean {
    if (LocalInspectionMode.current) return true
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}
