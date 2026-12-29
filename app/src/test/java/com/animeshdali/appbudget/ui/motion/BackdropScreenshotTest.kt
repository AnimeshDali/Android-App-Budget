// Draws the backdrop on its own, at fixed phases, so it can be looked at.
// Input  is a phase and a scroll fraction, both given rather than animated, so the same
//        run always produces the same image.
// Output is build/outputs/roborazzi/backdrop-*.png when recording is on.
//
// The pair at rest and scrolled is the point of this file: the two must look like the same
// object seen differently, not like two different pictures.
//
// Usage: in the repository root
//   ./gradlew :app:test -Proborazzi.test.record=true --tests '*BackdropScreenshotTest'
package com.animeshdali.appbudget.ui.motion

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.animeshdali.appbudget.ui.theme.AppBudgetTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class BackdropScreenshotTest {

    // Function that draws one still of the backdrop on the page colour behind it.
    // Variables:
    // name is the file to write.
    // phase is where the idle drift has got to.
    // scroll is how far down the screen has been scrolled.
    // dark says which theme to draw it in.
    private fun shot(name: String, phase: Float, scroll: Float, dark: Boolean = true) {
        captureRoboImage("build/outputs/roborazzi/backdrop-$name.png") {
            AppBudgetTheme(darkTheme = dark) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface),
                ) {
                    DepthBackdrop(
                        phase = phase,
                        scrollFraction = scroll,
                        near = MaterialTheme.colorScheme.primary,
                        far = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    @Test fun `at rest, dark`() = shot("rest-dark", phase = 0.18f, scroll = 0f)

    @Test fun `a quarter of a turn later, dark`() = shot("drift-dark", phase = 0.43f, scroll = 0f)

    @Test fun `scrolled halfway, dark`() = shot("half-dark", phase = 0.18f, scroll = 0.5f)

    @Test fun `scrolled to the bottom, dark`() = shot("scrolled-dark", phase = 0.18f, scroll = 1f)

    @Test fun `overshot past the bottom, dark`() =
        // The spring overshoots on a fast flick, so the ring is drawn past its end stop too.
        shot("overshoot-dark", phase = 0.18f, scroll = 1.15f)

    @Test fun `at rest, light`() = shot("rest-light", phase = 0.18f, scroll = 0f, dark = false)

    @Test fun `scrolled to the bottom, light`() =
        shot("scrolled-light", phase = 0.18f, scroll = 1f, dark = false)
}
