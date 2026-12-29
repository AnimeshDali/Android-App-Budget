// Checks what a finger does to the bird, and that the page can still be scrolled past it.
// Input  is touches made by the test on a stage at the top of a real scrolling list.
// Output is a pass or a failure per case.
//
// Usage: gradle :app:test
package com.animeshdali.appbudget.ui.motion

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.animeshdali.appbudget.ui.sound.Speaker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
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
class RoosterTouchTest {

    private val compose = createComposeRule()

    // The rule needs a plain activity to put the list in, and the app does not declare one.
    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app: Application = RuntimeEnvironment.getApplication()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }).around(compose)

    private lateinit var scene: RoosterScene
    private val list = LazyListState()

    // Where the parts were drawn on the stage, in pixels.
    private val head get() = Offset(scene.rooster.headAtX, scene.rooster.headAtY)
    private val neck get() = head + Offset(0f, 0.45f * scene.rooster.unit)

    @Before
    fun setUp() {
        val app = RuntimeEnvironment.getApplication()
        scene = RoosterScene(app, Speaker(app).apply { on = false })
        // Drawn once by hand, so that every part has a place.
        scene.width = 822f
        scene.height = 1_600f
        val pose = RoosterPose(headRoll = 0f, headYaw = -0.3f)
        scene.draw(Canvas(Bitmap.createBitmap(822, 1_600, Bitmap.Config.ARGB_8888)), pose, RoosterStage(822f, 1_600f, 464f, 464f, 0f))
        compose.setContent {
            LazyColumn(Modifier.fillMaxSize(), state = list) {
                item {
                    Spacer(
                        Modifier.fillMaxWidth().height(232.dp).testTag("stage").roosterTouch(scene) { Offset.Zero },
                    )
                }
                items(40) { Spacer(Modifier.fillMaxWidth().height(100.dp)) }
            }
        }
    }

    private fun scrolled() = list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0

    @Test
    fun `a tap finds the part under it`() {
        compose.onNodeWithTag("stage").performTouchInput { down(neck); up() }
        compose.runOnIdle { assertEquals(RoosterPart.NECK, scene.lastTapped) }
    }

    @Test
    fun `it watches the finger only while it is down`() {
        compose.onNodeWithTag("stage").performTouchInput { down(head + Offset(-200f, 0f)) }
        compose.runOnIdle {
            assertTrue(scene.senses().watching)
            assertTrue(scene.senses().lookX < -1f)
        }
        compose.onNodeWithTag("stage").performTouchInput { up() }
        compose.runOnIdle { assertFalse(scene.senses().watching) }
    }

    @Test
    fun `swiping up over the bird scrolls the page and does not poke it`() {
        compose.onNodeWithTag("stage").performTouchInput {
            down(neck)
            repeat(12) { moveBy(Offset(0f, -30f), 8L) }
            up()
        }
        compose.runOnIdle {
            assertTrue("the page moved", scrolled())
            assertNull(scene.lastTapped)
            assertFalse(scene.senses().watching)
        }
    }

    @Test
    fun `dragging sideways pulls the pole and leaves the page alone`() {
        compose.onNodeWithTag("stage").performTouchInput {
            down(neck)
            repeat(10) { moveBy(Offset(20f, 1f), 8L) }
        }
        compose.runOnIdle { assertTrue((scene.senses().pull ?: 0f) > 0.5f) }
        // Once it has hold of the pole, wandering up and down does not hand it to the page.
        compose.onNodeWithTag("stage").performTouchInput {
            repeat(10) { moveBy(Offset(0f, -30f), 8L) }
        }
        compose.runOnIdle {
            assertNotNull(scene.senses().pull)
            assertFalse(scrolled())
        }
        compose.onNodeWithTag("stage").performTouchInput { up() }
        compose.runOnIdle {
            assertNull(scene.senses().pull)
            assertNull("a drag is not a tap", scene.lastTapped)
        }
    }

    @Test
    fun `resting a finger on its neck strokes it, and stroking does not scroll`() {
        compose.onNodeWithTag("stage").performTouchInput {
            down(neck)
            advanceEventTime(400L)
            repeat(10) { moveBy(Offset(0f, -20f), 16L) }
        }
        compose.runOnIdle {
            assertTrue(scene.senses().petting)
            assertFalse(scrolled())
        }
        compose.onNodeWithTag("stage").performTouchInput { up() }
        compose.runOnIdle {
            assertFalse(scene.senses().petting)
            assertNull("a stroke is not a tap", scene.lastTapped)
        }
    }

    @Test
    fun `standing still, no amount of tapping makes it sulk`() {
        scene.still = true
        repeat(30) { scene.tap(RoosterPart.BODY) }
        assertFalse(scene.motion.sulking)
    }

    @Test
    fun `a phone held nearly level is level`() {
        assertEquals(0f, RoosterBalance.leanOf(0.3f), 0f)
        assertEquals(0.5f, RoosterBalance.leanOf(4.905f), 1e-3f)
        assertEquals(-1f, RoosterBalance.leanOf(-30f), 0f)
    }
}
