// Draws the window and the lock to PNG files, so the two settings that were rebuilt can
// be looked at rather than reasoned about, including at the largest font setting a phone
// allows, where a label that does not fit is the usual failure.
// Input  is fabricated: a window from five in the evening to midnight, and the four lock
//        lengths the app offers.
// Output is build/outputs/roborazzi/window-*.png and lock-*.png when the build is run
//        with -Proborazzi.test.record=true.
//
// # Software
// (Roborazzi and Robolectric, through the project's test configuration)
//
// # Usage
// Run with: gradle :app:test -Proborazzi.test.record=true
package com.animeshdali.appbudget.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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
class SettingsSectionsScreenshotTest {

    // Five in the evening to the midnight that closes the day, which is what the app
    // starts with and what the user asked the app to do.
    private val startMinute = 17 * 60
    private val endMinute = 24 * 60

    // Function that draws one piece on the screen's own surface.
    // Variables:
    // dark says which theme to draw in.
    // fontScale is the user's font setting; 1 is the default and 2 is Android's largest.
    // name is the file the image is written to.
    // content is the piece being drawn.
    private fun shoot(
        dark: Boolean,
        fontScale: Float,
        name: String,
        content: @Composable () -> Unit,
    ) {
        captureRoboImage("build/outputs/roborazzi/$name.png") {
            val base = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = base.density, fontScale = fontScale),
            ) {
                AppBudgetTheme(darkTheme = dark) {
                    Surface(color = MaterialTheme.colorScheme.surface) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(16.dp),
                        ) {
                            content()
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Window() {
        WindowFields(
            startMinuteOfDay = startMinute,
            endMinuteOfDay = endMinute,
            onPickStart = {},
            onPickEnd = {},
        )
    }

    @Test
    fun `the window, dark`() {
        shoot(dark = true, fontScale = 1f, name = "window-dark") { Window() }
    }

    @Test
    fun `the window, light`() {
        shoot(dark = false, fontScale = 1f, name = "window-light") { Window() }
    }

    @Test
    fun `the window at the largest font setting`() {
        shoot(dark = true, fontScale = 2f, name = "window-large-font") { Window() }
    }

    @Test
    fun `the lock lengths, dark`() {
        shoot(dark = true, fontScale = 1f, name = "lock-dark") { LockChips { _, _ -> } }
    }

    @Test
    fun `the lock lengths, light`() {
        shoot(dark = false, fontScale = 1f, name = "lock-light") { LockChips { _, _ -> } }
    }

    @Test
    fun `the lock lengths at the largest font setting`() {
        shoot(dark = true, fontScale = 2f, name = "lock-large-font") { LockChips { _, _ -> } }
    }
}
