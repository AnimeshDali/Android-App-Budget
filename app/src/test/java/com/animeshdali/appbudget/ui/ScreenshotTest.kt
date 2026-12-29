// Draws the screen to PNG files, so the design can be looked at rather than reasoned about.
// Input  is fabricated state: nothing here reads the phone or the stored settings.
// Output is build/outputs/roborazzi/*.png when the build is run with
//        -Proborazzi.test.record=true. Without that flag these tests only check the screen
//        composes without throwing, which is worth having on its own.
//
// Robolectric renders Compose on the JVM, so this needs no emulator and no device and runs
// in the same task as the other unit tests.
//
// Usage: in the repository root
//   ./gradlew :app:test -Proborazzi.test.record=true
//   the images land in app/build/outputs/roborazzi/
package com.animeshdali.appbudget.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.animeshdali.appbudget.ui.theme.DapheWatchTheme
import com.github.takahirom.roborazzi.captureRoboImage
import com.animeshdali.appbudget.usage.BlockDecision
import com.animeshdali.appbudget.usage.BlockReason
import com.animeshdali.appbudget.usage.BudgetSettings
import com.animeshdali.appbudget.usage.BudgetStatus
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class ScreenshotTest {

    private val settings = BudgetSettings(
        watchedPackages = setOf("com.instagram.android", "com.reddit.frontpage"),
        dailyBudgetMillis = TimeUnit.MINUTES.toMillis(30),
        weeklyBudgetMillis = TimeUnit.MINUTES.toMillis(180),
    )

    // Function that builds a measurement to draw, with no phone involved.
    // Variables:
    // usedTodayMinutes is how much of the day's allowance has gone.
    // usedWeekMinutes is how much of the week's has gone.
    // Returns the status the hero would be given at that point.
    private fun status(usedTodayMinutes: Long, usedWeekMinutes: Long): BudgetStatus {
        val usedToday = TimeUnit.MINUTES.toMillis(usedTodayMinutes)
        val usedWeek = TimeUnit.MINUTES.toMillis(usedWeekMinutes)
        val dailyLeft = (settings.dailyBudgetMillis - usedToday).coerceAtLeast(0L)
        val weeklyLeft = (settings.weeklyBudgetMillis - usedWeek).coerceAtLeast(0L)
        return BudgetStatus(
            settings = settings,
            todayUsedMillis = usedToday,
            weekUsedMillis = usedWeek,
            daysWithNoRecord = emptyList(),
            currentPackage = null,
            decision = BlockDecision(
                shouldBlock = dailyLeft == 0L,
                reason = if (dailyLeft == 0L) BlockReason.DAILY_EXHAUSTED else BlockReason.WITHIN_BUDGET,
                dailyRemainingMillis = dailyLeft,
                weeklyRemainingMillis = weeklyLeft,
            ),
            insideWindow = true,
        )
    }

    @Test
    fun `the hero, with time left, dark`() {
        captureRoboImage("build/outputs/roborazzi/moment-dark.png") {
            DapheWatchTheme(darkTheme = true) {
                Moment(status = status(usedTodayMinutes = 11, usedWeekMinutes = 64), usageAccess = true)
            }
        }
    }

    @Test
    fun `the hero, with time left, light`() {
        captureRoboImage("build/outputs/roborazzi/moment-light.png") {
            DapheWatchTheme(darkTheme = false) {
                Moment(status = status(usedTodayMinutes = 11, usedWeekMinutes = 64), usageAccess = true)
            }
        }
    }

    @Test
    fun `the hero, out of time, dark`() {
        captureRoboImage("build/outputs/roborazzi/moment-out-of-time.png") {
            DapheWatchTheme(darkTheme = true) {
                Moment(status = status(usedTodayMinutes = 30, usedWeekMinutes = 171), usageAccess = true)
            }
        }
    }

    @Test
    fun `the hero, before usage access is granted, dark`() {
        captureRoboImage("build/outputs/roborazzi/moment-no-permission.png") {
            DapheWatchTheme(darkTheme = true) {
                Moment(status = null, usageAccess = false)
            }
        }
    }

    // The largest font setting is where a layout usually breaks, and nothing else in this
    // project would show it. Two times is Android's maximum for accessibility font size.
    @Test
    fun `the hero at the largest font setting, dark`() {
        captureRoboImage("build/outputs/roborazzi/moment-large-font.png") {
            val base = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = base.density, fontScale = 2f),
            ) {
                DapheWatchTheme(darkTheme = true) {
                    Moment(status = status(usedTodayMinutes = 11, usedWeekMinutes = 64), usageAccess = true)
                }
            }
        }
    }
}
