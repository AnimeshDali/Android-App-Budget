// Draws the page's big buttons, and the questions they open, to PNG files.
// Input  is fabricated: two blocked apps, ten to choose from, and coloured squares for icons.
// Output is build/outputs/roborazzi/panel-*.png when the build is run with
//        -Proborazzi.test.record=true.
//
// Usage: gradle :app:test -Proborazzi.test.record=true
package com.animeshdali.appbudget.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.animeshdali.appbudget.ui.theme.DapheWatchTheme
import com.animeshdali.appbudget.usage.SavedReport
import com.github.takahirom.roborazzi.captureRoboImage
import java.util.concurrent.TimeUnit
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val APPS = listOf(
    "Instagram", "Reddit", "Airbnb", "Alta Open", "Amazon Alexa", "Amazon Shopping", "Amex",
    "Authenticator", "Back Market", "Calendar",
).map { InstalledApp(packageName = "app." + it.lowercase().replace(" ", ""), label = it) }

private val CHOSEN = setOf("app.instagram", "app.reddit")

// Stands in for an app's icon: a plain square in a colour that depends on its name.
private val ICON: @Composable (String) -> ImageBitmap? = { name ->
    Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888).apply {
        eraseColor(android.graphics.Color.HSVToColor(floatArrayOf((name.hashCode() and 1023) % 360f, 0.6f, 0.9f)))
    }.asImageBitmap()
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class PanelsScreenshotTest {

    private fun shoot(name: String, dark: Boolean = true, fontScale: Float = 1f, content: @Composable () -> Unit) {
        captureRoboImage("build/outputs/roborazzi/panel-$name.png") {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                DapheWatchTheme(darkTheme = dark) {
                    Surface(color = MaterialTheme.colorScheme.surface) { content() }
                }
            }
        }
    }

    @Composable
    private fun Buttons() {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
            LockButton(until = null) {}
            LockButton(until = "2027-01-05 11:20") {}
            ClockButtons("17:00", "Midnight", {}, {})
            BlockedAppsButton(CHOSEN.toList(), {}, ICON)
            BlockedAppsButton(emptyList(), {}, ICON)
        }
    }

    @Test
    fun `the buttons, dark`() = shoot("buttons-dark") { Buttons() }

    @Test
    fun `the buttons, light`() = shoot("buttons-light", dark = false) { Buttons() }

    @Test
    fun `the buttons at the largest font setting`() = shoot("buttons-large-font", fontScale = 2f) { Buttons() }

    private val half = TimeUnit.MINUTES.toMillis(30)

    @Composable
    private fun Question(until: String?, first: LockLength?) =
        LockPanel(half, half * 8, until, { "2027-01-05 11:20" }, { _, _, _ -> }, { _, _ -> }, {}, first)

    @Test
    fun `tightening while locked`() = shoot("lock-tighten") { Question("2027-01-05 11:20", null) }

    // Figures made up for the picture: ten days, an hour and a half a day before and 40 minutes now.
    private val report = SavedReport(half * 17, 1_766_300_000_000L, 10, half * 3, half * 4 / 3)

    @Test
    fun `time saved, in each of its states`() = shoot("saved") {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SavedButton(report) {}
            SavedButton(report.copy(savedMillis = -half)) {}
            SavedButton(report.copy(savedMillis = null)) {}
            SavedButton(null) {}
        }
    }

    @Test
    fun `how the time saved was worked out`() = shoot("saved-panel") { SavedPanel(report) {} }

    @Test
    fun `asking how long`() = shoot("lock") { Question(null, null) }

    @Test
    fun `asking how long, with one chosen`() =
        shoot("lock-chosen") { Question(null, LockLength.WEEK) }

    @Test
    fun `asking how long, at the largest font setting`() =
        shoot("lock-large-font", fontScale = 2f) { Question(null, LockLength.WEEK) }

    @Test
    fun `choosing the apps`() =
        shoot("apps") { BlockedAppsPanel(APPS, CHOSEN, emptySet(), { _, _ -> }, {}, ICON) }

    @Test
    fun `the save bar, turned down`() = shoot("save") {
        Column { SaveBar(listOf("The window cannot end earlier while the lock is on"), {}, {}); Text("") }
    }

    @Composable
    private fun Menu(on: Boolean, until: String?) =
        SideMenu(on, mayChange = until == null, lockedUntil = until, {}, {}, soundsOn = true, onSounds = {}, version = "0.8.0")

    @Test
    fun `the menu`() = shoot("menu") { Menu(on = false, until = null) }

    @Test
    fun `the menu while locked, light`() = shoot("menu-locked-light", dark = false) { Menu(on = true, until = "2027-01-05 11:20") }

    @Test
    fun `the menu at the largest font setting`() = shoot("menu-large-font", fontScale = 2f) { Menu(on = true, until = null) }
}
