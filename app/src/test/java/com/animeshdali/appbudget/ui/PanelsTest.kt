// Presses the page's big buttons and the questions they open, and draws each to a PNG file.
// Input  is fabricated: two blocked apps, ten to choose from, and coloured squares for icons.
// Output is a pass or a failure per case, and build/outputs/roborazzi/panel-*.png when the
//        build is run with -Proborazzi.test.record=true.
//
// Usage: gradle :app:test -Proborazzi.test.record=true
package com.animeshdali.appbudget.ui

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.animeshdali.appbudget.ui.theme.AppBudgetTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.TimeUnit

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
class PanelsTest {

    private val compose = createComposeRule()

    // The rule needs a plain activity to draw in, and the app does not declare one.
    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app: Application = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }).around(compose)

    private val lockInPanel get() = compose.onNode(hasText("Lock") and hasClickAction())

    @Test
    fun `nothing locks until a length has been chosen, and then only that one`() {
        var locked: Long? = null
        compose.setContent {
            AppBudgetTheme(darkTheme = true) { LockPanel(endOf = { "end $it" }, onLock = { locked = it }, onDismiss = {}) }
        }
        lockInPanel.assertIsNotEnabled()
        compose.onNodeWithText("7 days").performClick()
        compose.waitForIdle()
        assertNull("choosing is not locking", locked)
        val week = TimeUnit.DAYS.toMillis(7)
        compose.onNodeWithText("Locked until end $week").assertExists()
        lockInPanel.assertIsEnabled().performClick()
        compose.waitForIdle()
        assertEquals(week, locked)
    }

    @Test
    fun `cancelling does not lock`() {
        var locked = false
        var gone = false
        compose.setContent {
            AppBudgetTheme(darkTheme = true) { LockPanel(endOf = { "" }, onLock = { locked = true }, onDismiss = { gone = true }) }
        }
        compose.onNodeWithText("30 days").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForIdle()
        assertEquals(true to false, gone to locked)
    }

    @Test
    fun `the lock button works when unlocked and not when locked`() {
        var asked = 0
        var until by mutableStateOf<String?>(null)
        compose.setContent { AppBudgetTheme(darkTheme = true) { LockButton(until = until) { asked++ } } }
        compose.onNodeWithText("Lock").performClick()
        compose.waitForIdle()
        assertEquals(1, asked)
        until = "tomorrow"
        compose.onNodeWithText("Locked until tomorrow").assertIsNotEnabled()
    }

    @Test
    fun `each clock opens its own end`() {
        val opened = ArrayList<String>()
        compose.setContent {
            AppBudgetTheme(darkTheme = true) {
                ClockButtons("17:00", "Midnight", { opened += "start" }, { opened += "end" })
            }
        }
        compose.onNodeWithContentDescription("Limits end at Midnight").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Limits start at 17:00").performClick()
        compose.waitForIdle()
        assertEquals(listOf("end", "start"), opened)
    }

    // ---- pictures ----------------------------------------------------------------------------

    private fun shoot(name: String, dark: Boolean = true, fontScale: Float = 1f, content: @Composable () -> Unit) {
        captureRoboImage("build/outputs/roborazzi/panel-$name.png") {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                AppBudgetTheme(darkTheme = dark) {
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

    @Test
    fun `asking how long`() = shoot("lock") { LockPanel({ "2027-01-05 11:20" }, {}, {}) }

    @Test
    fun `asking how long, with one chosen`() =
        shoot("lock-chosen") { LockPanel({ "2027-01-05 11:20" }, {}, {}, first = LockLength.WEEK) }

    @Test
    fun `asking how long, at the largest font setting`() =
        shoot("lock-large-font", fontScale = 2f) { LockPanel({ "2027-01-05 11:20" }, {}, {}, first = LockLength.WEEK) }

    @Test
    fun `choosing the apps`() =
        shoot("apps") { BlockedAppsPanel(APPS, CHOSEN, emptySet(), { _, _ -> }, {}, ICON) }

    @Test
    fun `the save bar, turned down`() = shoot("save") {
        Column { SaveBar(listOf("The window cannot end earlier while the lock is on"), {}, {}); Text("") }
    }
}
