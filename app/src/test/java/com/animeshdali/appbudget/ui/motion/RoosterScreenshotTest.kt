// Draws the bird, the whole settings screen and the blocking panel's bird to PNG files.
// Input  is fabricated: a page of plain lines, and settings stored by the test.
// Output is build/outputs/roborazzi/rooster-*.png and screen-*.png when the build is run
//        with -Proborazzi.test.record=true.
//
// Animations are switched off first, the way a person would switch them off, so the bird
// stands still and a picture of it is the same every time.
//
// Usage: gradle :app:test -Proborazzi.test.record=true
package com.animeshdali.appbudget.ui.motion

import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.animeshdali.appbudget.data.Prefs
import com.animeshdali.appbudget.service.BlockOverlay
import com.animeshdali.appbudget.ui.BudgetScreen
import com.animeshdali.appbudget.ui.sound.rememberSpeaker
import com.animeshdali.appbudget.ui.theme.AppBudgetTheme
import com.animeshdali.appbudget.usage.BudgetSettings
import com.github.takahirom.roborazzi.captureRoboImage
import java.util.concurrent.TimeUnit
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class RoosterScreenshotTest {

    private val context get() = RuntimeEnvironment.getApplication()

    @Before
    fun switchAnimationsOff() {
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    }

    // Function that draws the bird with a page of lines scrolled some way over it.
    private fun shoot(name: String, dark: Boolean, scrolledDp: Int, mood: RoosterMood) {
        captureRoboImage("build/outputs/roborazzi/rooster-$name.png") {
            AppBudgetTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                    val density = LocalDensity.current.density
                    Box(Modifier.fillMaxSize()) {
                        RoosterBackdrop(
                            scene = rememberRoosterScene(rememberSpeaker(on = false)),
                            stage = { w, h ->
                                val s = 232 * density
                                val gone = scrolledDp * density
                                RoosterStage(w, h, s, maxOf(0f, s - gone), gone)
                            },
                            mood = mood,
                            modifier = Modifier.matchParentSize(),
                        )
                        Column(
                            Modifier.offset(y = maxOf(0, 232 - scrolledDp).dp).padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(24.dp),
                        ) {
                            repeat(14) {
                                Text(
                                    "Use outside these hours is neither counted nor blocked",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `on its stage, dark`() = shoot("rest-dark", true, 0, RoosterMood.AWAKE)

    @Test
    fun `on its stage, light`() = shoot("rest-light", false, 0, RoosterMood.AWAKE)

    @Test
    fun `watching the page come up`() = shoot("craning-dark", true, 80, RoosterMood.AWAKE)

    @Test
    fun `behind the page, dark`() = shoot("behind-dark", true, 1_100, RoosterMood.AWAKE)

    @Test
    fun `behind the page, light`() = shoot("behind-light", false, 1_100, RoosterMood.AWAKE)

    @Test
    fun `dozing`() = shoot("dozing-dark", true, 0, RoosterMood.DOZING)

    @Test
    fun `the bird on the blocking panel`() {
        captureRoboImage("build/outputs/roborazzi/rooster-panel.png") {
            AppBudgetTheme(darkTheme = true) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    AndroidView(
                        factory = { RoosterView(it, RoosterMood.STARING, sounds = false) },
                        modifier = Modifier.fillMaxWidth().height(260.dp),
                    )
                }
            }
        }
    }

    @Test
    fun `the whole blocking screen`() {
        captureRoboImage("build/outputs/roborazzi/blocked-screen.png") {
            AndroidView(
                factory = {
                    BlockOverlay(it).buildView("Instagram is out of time", "Today's time is used up. It resets tomorrow.")
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    // Function that draws the app's real screen, with the limits running all day so that what
    // it shows does not depend on when the test is run.
    private fun screen(name: String, dark: Boolean, fontScale: Float = 1f, running: Boolean = true) {
        val prefs = Prefs(context)
        prefs.saveSettings(
            BudgetSettings(
                watchedPackages = setOf("com.instagram.android", "com.reddit.frontpage"),
                dailyBudgetMillis = TimeUnit.MINUTES.toMillis(30),
                weeklyBudgetMillis = TimeUnit.MINUTES.toMillis(180),
                windowStartMinuteOfDay = 0,
                windowEndMinuteOfDay = 24 * 60,
            ),
        )
        prefs.setServiceWanted(running)
        captureRoboImage("build/outputs/roborazzi/screen-$name.png") {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                AppBudgetTheme(darkTheme = dark) {
                    BudgetScreen(
                        prefs = prefs,
                        hasUsageAccess = { true },
                        hasOverlayPermission = { true },
                        onOpenUsageAccessSettings = {},
                        onOpenOverlaySettings = {},
                        onOpenBatterySettings = {},
                        onStartService = {},
                        onStopService = {},
                    )
                }
            }
        }
    }

    @Test
    fun `the whole screen, dark`() = screen("dark", true)

    @Test
    @Config(qualifiers = "w411dp-h1300dp-xhdpi")
    fun `the whole page with the limits off`() = screen("off", true, running = false)

    @Test
    fun `the whole screen, light`() = screen("light", false)

    @Test
    fun `the whole screen at the largest font setting`() = screen("large-font", true, 2f)

    // Taller than any phone, so that every section of the page is in one picture.
    @Test
    @Config(qualifiers = "w411dp-h1300dp-xhdpi")
    fun `the whole page, end to end`() = screen("full-page", true)

    @Test
    @Config(qualifiers = "w320dp-h568dp-xhdpi")
    fun `the whole screen on a small phone`() = screen("small", true)

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    fun `the whole screen on its side`() = screen("landscape", true)
}
