// Draws the two budget controls to PNG files, so the pair can be looked at rather than
// reasoned about: how the label and the figure sit against each other, how much air is
// between the two budgets, and what the far end of the track says.
// Input  is fabricated: a set limit, an unset one, and the largest the control allows.
// Output is build/outputs/roborazzi/budget-*.png when the build is run with
//        -Proborazzi.test.record=true. Without that flag these only check the control
//        composes without throwing.
//
// # Software
// (Roborazzi and Robolectric, through the project's test configuration)
//
// # Usage
// Run with: gradle :app:test -Proborazzi.test.record=true
package com.animeshdali.appbudget.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.animeshdali.appbudget.ui.theme.DanfeWatchTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class BudgetControlScreenshotTest {

    private val dailyMax = 240f
    private val weeklyMax = 1_200f

    // Function that draws the pair of budgets the way the screen arranges them.
    // Variables:
    // dark says which theme to draw in.
    // dailyMillis and weeklyMillis are the two allowances; below zero means no limit.
    // name is the file the image is written to.
    private fun shoot(dark: Boolean, dailyMillis: Long, weeklyMillis: Long, name: String) {
        captureRoboImage("build/outputs/roborazzi/$name.png") {
            DanfeWatchTheme(darkTheme = dark) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(16.dp),
                        // The same 16dp the screen puts between the two budgets.
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        MinutesSlider(
                            label = "Each day",
                            valueMillis = dailyMillis,
                            maxMinutes = dailyMax,
                            onChange = {},
                        )
                        MinutesSlider(
                            label = "Each week",
                            valueMillis = weeklyMillis,
                            maxMinutes = weeklyMax,
                            onChange = {},
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `both budgets set, dark`() {
        shoot(
            dark = true,
            dailyMillis = TimeUnit.MINUTES.toMillis(30),
            weeklyMillis = TimeUnit.MINUTES.toMillis(180),
            name = "budget-set-dark",
        )
    }

    @Test
    fun `both budgets set, light`() {
        shoot(
            dark = false,
            dailyMillis = TimeUnit.MINUTES.toMillis(30),
            weeklyMillis = TimeUnit.MINUTES.toMillis(180),
            name = "budget-set-light",
        )
    }

    @Test
    fun `the weekly budget is off, dark`() {
        shoot(
            dark = true,
            dailyMillis = TimeUnit.MINUTES.toMillis(45),
            weeklyMillis = -1L,
            name = "budget-weekly-off-dark",
        )
    }

    @Test
    fun `both budgets at their largest, dark`() {
        shoot(
            dark = true,
            dailyMillis = TimeUnit.MINUTES.toMillis(240),
            weeklyMillis = TimeUnit.MINUTES.toMillis(1_200),
            name = "budget-largest-dark",
        )
    }

    @Test
    fun `both budgets off, dark`() {
        shoot(dark = true, dailyMillis = -1L, weeklyMillis = -1L, name = "budget-off-dark")
    }
}
