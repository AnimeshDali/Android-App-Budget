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
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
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
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.animeshdali.appbudget.data.Prefs
import com.animeshdali.appbudget.ui.theme.DanfeWatchTheme
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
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

    // Function that shows the lock's question on its own, noting what it does.
    private val done = ArrayList<String>()
    private fun ask(daily: Long = 30L, weekly: Long = -1L, lockedUntil: String? = null) = compose.setContent {
        fun minutes(millis: Long) = if (millis < 0) "none" else TimeUnit.MILLISECONDS.toMinutes(millis).toString()
        DanfeWatchTheme(darkTheme = true) {
            LockPanel(
                daily = TimeUnit.MINUTES.toMillis(daily),
                weekly = if (weekly < 0) weekly else TimeUnit.MINUTES.toMillis(weekly),
                lockedUntil = lockedUntil,
                endOf = { "end $it" },
                onLock = { span, day, week -> done += "lock $span ${minutes(day)} ${minutes(week)}" },
                onSave = { day, week -> done += "save ${minutes(day)} ${minutes(week)}" },
                onDismiss = { done += "cancel" },
            )
        }
    }

    // Function that drags one of the two sliders, 0 for each day and 1 for each week.
    private fun slide(which: Int, to: Float) {
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))[which]
            .performSemanticsAction(SemanticsActions.SetProgress) { it(to) }
        compose.waitForIdle()
    }

    private fun press(text: String) {
        compose.onNode(hasText(text) and hasClickAction()).performScrollTo().performClick()
        settle()
    }

    @Test
    fun `nothing locks until a length has been chosen, and then with the limits as set`() {
        ask()
        lockInPanel.assertIsNotEnabled()
        press("7 days")
        assertEquals("choosing is not locking", emptyList<String>(), done)
        val week = TimeUnit.DAYS.toMillis(7)
        compose.onNodeWithText("Locked until end $week").assertExists()
        slide(0, 60f)
        slide(1, 300f)
        press("Lock")
        assertEquals(listOf("lock $week 60 300"), done)
    }

    @Test
    fun `the limits can be saved without locking, or left alone`() {
        ask()
        slide(0, 45f)
        press("Save without locking")
        press("Cancel")
        assertEquals(listOf("save 45 none", "cancel"), done)
    }

    @Test
    fun `while locked the limits go down but not up, and no other lock is offered`() {
        ask(daily = 30L, weekly = 120L, lockedUntil = "tomorrow")
        compose.onNodeWithText("7 days").assertDoesNotExist()
        slide(0, 200f)
        slide(1, 60f)
        press("Save")
        assertEquals(listOf("save 30 60"), done)
    }

    @Test
    fun `a locked limit is only ever tightened`() {
        val half = TimeUnit.MINUTES.toMillis(30)
        assertEquals(half, tighter(half, -1L))
        assertEquals(half, tighter(half, half * 2))
        assertEquals(0L, tighter(half, 0L))
        assertEquals(half, tighter(-1L, half))
    }

    @Test
    fun `the arc is empty with everything left and full with nothing left`() {
        assertEquals(0f, usedShare(30L, 30L), 0f)
        assertEquals(0.75f, usedShare(10L, 40L), 0f)
        assertEquals(1f, usedShare(0L, 30L), 0f)
        assertEquals("no limit", 0f, usedShare(null, -1L), 0f)
        assertEquals("a limit of nothing", 1f, usedShare(0L, 0L), 0f)
    }

    @Test
    fun `the lock button says when it ends, and can still be pressed to tighten`() {
        var asked = 0
        var until by mutableStateOf<String?>(null)
        compose.setContent { DanfeWatchTheme(darkTheme = true) { LockButton(until = until) { asked++ } } }
        compose.onNodeWithText("Lock").performClick()
        settle()
        until = "tomorrow"
        compose.onNodeWithText("Locked until tomorrow").performClick()
        settle()
        assertEquals(2, asked)
    }

    @Test
    fun `each clock opens its own end`() {
        val opened = ArrayList<String>()
        compose.setContent {
            DanfeWatchTheme(darkTheme = true) {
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
            DanfeWatchTheme(darkTheme = true) {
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
    fun `locking keeps hours that were changed and not yet saved`() {
        val prefs = open()
        val page = compose.onNode(hasScrollToNodeAction())

        // Step 1: change when the limits start, and leave it unsaved.
        page.performScrollToNode(hasContentDescription("Limits start at 17:00"))
        compose.onNodeWithContentDescription("Limits start at 17:00").performClick()
        settle()
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("18")
        settle()
        compose.onNodeWithText("Set").performClick()
        settle()
        compose.onNodeWithText("Save").assertExists()
        assertEquals(17 * 60, prefs.loadSettings().windowStartMinuteOfDay)

        // Step 2: set a limit and lock for a week.
        page.performScrollToNode(hasText("Lock"))
        compose.onNodeWithText("Lock").performClick()
        settle()
        slide(0, 60f)
        press("7 days")
        compose.onNode(hasText("Lock") and hasClickAction() and hasAnyAncestor(isDialog())).performScrollTo().performClick()
        settle()

        // Step 3: the lock is on, both went with it, and there is nothing left to save.
        val saved = prefs.loadSettings()
        assertEquals(18 * 60, saved.windowStartMinuteOfDay)
        assertEquals(60L, TimeUnit.MILLISECONDS.toMinutes(saved.dailyBudgetMillis))
        assertEquals(true, saved.isLockedAt(System.currentTimeMillis() + TimeUnit.DAYS.toMillis(6)))
        compose.onNodeWithText("Save").assertDoesNotExist()
        compose.onNodeWithText("Set your limits").assertDoesNotExist()
    }
}
