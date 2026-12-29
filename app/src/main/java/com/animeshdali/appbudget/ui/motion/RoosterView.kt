// The rooster in a window that is not drawn by Compose, moving and answering to touch just as
// it does on the app's own page.
// Input  is the bird's mood, and whether it may make a noise.
// Output is a view.
//
// The bird itself is the same RoosterScene the page uses. This file only gives it a beat to
// move to, and turns a plain view's touches into what it feels. There is no page to scroll
// here, so a finger moving up and down is simply watched.
//
// Usage: from BlockOverlay.kt
//   RoosterView(context, RoosterMood.STARING, sounds = true)
package com.animeshdali.appbudget.ui.motion

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.compose.ui.geometry.Offset
import com.animeshdali.appbudget.ui.sound.Speaker
import kotlin.math.abs

@SuppressLint("ViewConstructor")   // It is only ever made in code, never from a layout file.
internal class RoosterView(
    context: Context,
    private val mood: RoosterMood,
    sounds: Boolean,
) : View(context) {

    private val speaker = Speaker(context).apply { on = sounds }
    internal val scene = RoosterScene(context, speaker)
    private var pose: RoosterPose? = null

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val slack = SLACK.value * resources.displayMetrics.density
    private var downX = 0f
    private var downY = 0f
    private var part: RoosterPart? = null
    private var dragging = false
    private var stroking = false

    // One frame after another, for as long as the view can be seen.
    private var running = false
    private val beat = object : Choreographer.FrameCallback {
        override fun doFrame(now: Long) {
            if (!running) return
            scene.advance(now, stage(), mood)?.let {
                pose = it
                invalidate()
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    // A finger rested on something soft has begun to stroke it.
    private val rested = Runnable {
        stroking = true
        scene.stroke()
    }

    init {
        // It is a picture beside words that already say everything it does.
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        scene.still = standsStill(context)
    }

    // The whole view is the bird's stage, with no page to come up over it.
    private fun stage() = RoosterStage(width.toFloat(), height.toFloat(), height.toFloat(), height.toFloat(), 0f)

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) start() else stop()
    }

    override fun onDetachedFromWindow() {
        stop()
        speaker.close()
        super.onDetachedFromWindow()
    }

    private fun start() {
        // GUARD: being told twice that it can be seen must not set two beats going.
        if (running || scene.still) return
        running = true
        scene.begin()
        scene.balance.start()
        Choreographer.getInstance().postFrameCallback(beat)
    }

    private fun stop() {
        removeCallbacks(rested)
        scene.letGo()
        if (!running) return
        running = false
        Choreographer.getInstance().removeFrameCallback(beat)
        scene.balance.stop()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return
        scene.width = width.toFloat()
        scene.height = height.toFloat()
        scene.draw(canvas, pose ?: RoosterMotion.still(0f, 0f, mood), stage())
    }

    @SuppressLint("ClickableViewAccessibility")   // Touching it is a joke and not a control.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val at = Offset(event.x, event.y)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                dragging = false
                stroking = false
                part = scene.partAt(at, slack)
                scene.look(at)
                if (part in SOFT) postDelayed(rested, REST_MILLIS)
            }
            MotionEvent.ACTION_MOVE -> {
                scene.look(at)
                val x = event.x - downX
                val y = event.y - downY
                if (!stroking && !dragging && (abs(x) > slop || abs(y) > slop)) {
                    // It has set off somewhere, so it is not resting. Sideways bends the pole.
                    removeCallbacks(rested)
                    if (abs(x) > abs(y) * 1.3f) dragging = true
                }
                if (dragging) scene.pull(x)
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(rested)
                val still = abs(event.x - downX) <= slop && abs(event.y - downY) <= slop
                if (still && !stroking && !dragging) scene.tap(part)
                scene.letGo()
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(rested)
                scene.letGo()
            }
        }
        return true
    }
}
