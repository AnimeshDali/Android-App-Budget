// Checks the bird on the blocking screen: that it answers to touch, moves, and stops when gone.
// Input  is touches made by the test.
// Output is a pass or a failure per case.
//
// Usage: gradle :app:test
package com.animeshdali.appbudget.ui.motion

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.Duration
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class RoosterViewTest {

    private lateinit var root: ViewGroup
    private lateinit var bird: RoosterView

    @Before
    fun putItOnTheScreen() {
        // Step 1: a real window to be in, since a view that is in none is told nothing.
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        root = activity.findViewById(android.R.id.content)
        // Step 2: from here on, frames come only as time is let pass. Left alone, this runtime
        // moves its clock on for every frame, and a bird that never stops moving would never
        // let a test finish.
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        // Step 3: the bird, drawn once by hand so that every part has a place to be touched.
        bird = RoosterView(activity, RoosterMood.STARING, sounds = false)
        root.addView(bird, 700, 520)
        letPass(100)
        bird.draw(Canvas(Bitmap.createBitmap(700, 520, Bitmap.Config.ARGB_8888)))
    }

    private val headX get() = bird.scene.rooster.headAtX
    private val neckY get() = bird.scene.rooster.headAtY + 0.45f * bird.scene.rooster.unit

    private fun touch(action: Int, x: Float, y: Float) {
        val event = MotionEvent.obtain(0L, 0L, action, x, y, 0)
        bird.dispatchTouchEvent(event)
        event.recycle()
    }

    private fun letPass(millis: Long) = shadowOf(Looper.getMainLooper()).idleFor(millis, TimeUnit.MILLISECONDS)

    @Test
    fun `a tap pokes the part under it`() {
        touch(MotionEvent.ACTION_DOWN, headX, neckY)
        assertTrue(bird.scene.senses().watching)
        touch(MotionEvent.ACTION_UP, headX, neckY)
        assertEquals(RoosterPart.NECK, bird.scene.lastTapped)
        assertFalse(bird.scene.senses().watching)
    }

    @Test
    fun `resting on its neck strokes it, and is not a tap`() {
        touch(MotionEvent.ACTION_DOWN, headX, neckY)
        letPass(400)
        assertTrue(bird.scene.senses().petting)
        touch(MotionEvent.ACTION_MOVE, headX, neckY - 60f)
        assertTrue("moving is part of stroking", bird.scene.senses().petting)
        touch(MotionEvent.ACTION_UP, headX, neckY - 60f)
        assertFalse(bird.scene.senses().petting)
        assertNull(bird.scene.lastTapped)
    }

    @Test
    fun `dragging sideways pulls the pole, and is neither a stroke nor a tap`() {
        touch(MotionEvent.ACTION_DOWN, headX, neckY)
        touch(MotionEvent.ACTION_MOVE, headX + 120f, neckY)
        letPass(400)
        assertTrue((bird.scene.senses().pull ?: 0f) > 0.4f)
        assertFalse(bird.scene.senses().petting)
        touch(MotionEvent.ACTION_UP, headX + 120f, neckY)
        assertNull(bird.scene.senses().pull)
        assertNull(bird.scene.lastTapped)
    }

    @Test
    fun `it moves while it can be seen and stops when it is taken away`() {
        letPass(1_000)
        val moved = bird.scene.clock
        assertTrue("it has been moving for $moved seconds", moved > 0.3)
        root.removeView(bird)
        letPass(1_000)
        assertEquals(moved, bird.scene.clock, 0.0)
    }
}
