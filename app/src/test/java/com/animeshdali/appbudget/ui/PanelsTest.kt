// Presses the page's big buttons and the questions they open, first each on its own and then
// on the app's real screen.
// Input  is fabricated settings, stored by the test.
// Output is a pass or a failure per case.
//
// Usage: gradle :app:test
package com.animeshdali.appbudget.ui

import android.app.Application
import android.content.ComponentName
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.animeshdali.appbudget.data.Prefs
import com.animeshdali.appbudget.ui.theme.AppBudgetTheme
import java.util.concurrent.TimeUnit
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

    // A button waits a moment, to be seen springing back, before it does its job.
    private fun settle() {
        compose.mainClock.advanceTimeBy(600L)
        compose.waitForIdle()
    }

    private val lockInPanel get() = compose.onNode(hasText("Lock") and hasClickAction())

    @Test
    fun `nothing locks until a length has been chosen, and then only that one`() {
        var locked: Long? = null
        compose.setContent {
            AppBudgetTheme(darkTheme = true) { LockPanel(endOf = { "end $it" }, onLock = { locked = it }, onDismiss = {}) }
        }
        lockInPanel.assertIsNotEnabled()
        compose.onNodeWithText("7 days").performClick()
        settle()
        assertNull("choosing is not locking", locked)
        val week = TimeUnit.DAYS.toMillis(7)
        compose.onNodeWithText("Locked until end $week").assertExists()
        lockInPanel.assertIsEnabled().performClick()
        settle()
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
        settle()
        assertEquals(true to false, gone to locked)
    }

    @Test
    fun `the lock button works when unlocked and not when locked`() {
        var asked = 0
        var until by mutableStateOf<String?>(null)
        compose.setContent { AppBudgetTheme(darkTheme = true) { LockButton(until = until) { asked++ } } }
        compose.onNodeWithText("Lock").performClick()
        settle()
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
        settle()
        compose.onNodeWithContentDescription("Limits start at 17:00").performClick()
        settle()
        assertEquals(listOf("end", "start"), opened)
    }

    // Function that opens the app's real screen on settings of its own.
    private fun open(): Prefs {
        val app = RuntimeEnvironment.getApplication()
        // Animations off, or the bird would never let the test be idle.
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        val prefs = Prefs(app)
        prefs.saveSettings(prefs.loadSettings().copy(dailyBudgetMillis = TimeUnit.MINUTES.toMillis(30)))
        compose.setContent {
            AppBudgetTheme(darkTheme = true) {
                BudgetScreen(prefs, { true }, { true }, {}, {}, {}, {}, {})
            }
        }
        return prefs
    }

    @Test
    fun `the menu opens, says who built the app, and shuts again`() {
        open()
        compose.onNodeWithText("Built by Animesh Dali").assertIsNotDisplayed()
        compose.onNodeWithContentDescription("Open the menu").performClick()
        settle()
        compose.onNodeWithText("Built by Animesh Dali").performScrollTo().assertIsDisplayed()
        Espresso.pressBack()
        settle()
        compose.onNodeWithText("Built by Animesh Dali").assertIsNotDisplayed()
    }

    @Test
    fun `the page says when nothing is blocked, and the menu's switch agrees with it`() {
        val prefs = open()
        val limits = compose.onNode(isToggleable() and hasText("Limits"))
        limits.assertIsOff()
        compose.onNodeWithText("Turn on").performClick()
        settle()
        assertEquals(true, prefs.isServiceWanted())
        limits.assertIsOn()
        compose.onNodeWithText("Turn on").assertDoesNotExist()
        compose.onNodeWithContentDescription("Open the menu").performClick()
        settle()
        limits.performClick()
        settle()
        assertEquals(false, prefs.isServiceWanted())
    }

    @Test
    fun `locking keeps a limit that was changed and not yet saved`() {
        val prefs = open()
        val page = compose.onNode(hasScrollToNodeAction())

        // Step 1: change the daily limit, and leave it unsaved.
        page.performScrollToNode(hasText("Each day"))
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))[0]
            .performSemanticsAction(SemanticsActions.SetProgress) { it(60f) }
        compose.waitForIdle()
        compose.onNodeWithText("Save").assertExists()
        assertEquals(30L, TimeUnit.MILLISECONDS.toMinutes(prefs.loadSettings().dailyBudgetMillis))

        // Step 2: go back up and lock for a week.
        page.performScrollToNode(hasText("Lock"))
        compose.onNodeWithText("Lock").performClick()
        settle()
        compose.onNodeWithText("Lock for how long?").assertExists()
        compose.onNodeWithText("7 days").performClick()
        settle()
        compose.onNode(hasText("Lock") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        settle()

        // Step 3: the lock is on, the limit went with it, and there is nothing left to save.
        val now = System.currentTimeMillis()
        val saved = prefs.loadSettings()
        assertEquals(60L, TimeUnit.MILLISECONDS.toMinutes(saved.dailyBudgetMillis))
        assertEquals(true, saved.isLockedAt(now + TimeUnit.DAYS.toMillis(6)))
        compose.onNodeWithText("Save").assertDoesNotExist()
        compose.onNodeWithText("Lock for how long?").assertDoesNotExist()
    }
}
