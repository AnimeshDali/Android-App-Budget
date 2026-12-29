// Connects the rooster to the finger and to the way the phone is held.
// Input  is touches on the bird's stage, and the phone's gravity sensor.
// Output is what the bird feels, handed to its RoosterScene.
//
// Up and down belongs to the page. A finger that moves up or down scrolls, as it does
// anywhere else, and the bird only watches it go by. The bird gets three things:
//   a tap, which pokes whatever part is under it;
//   a sideways drag, which bends the pole;
//   a finger rested on the head, neck or body, which strokes it from then on.
//
// Usage: from Compose
//   val scene = rememberRoosterScene(speaker)
//   Modifier.roosterTouch(scene, origin = { Offset(x, y) })
package com.animeshdali.appbudget.ui.motion

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import android.view.WindowManager
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs

// How long a finger rests on the bird before it counts as stroking it.
internal const val REST_MILLIS = 260L

// How far outside a part a touch still counts. The eyes are smaller than a fingertip.
internal val SLACK = 14.dp

// The parts that can be stroked. Nothing with an eye in it.
internal val SOFT = setOf(RoosterPart.HEAD, RoosterPart.NECK, RoosterPart.BODY, RoosterPart.COMB)

// Function that lets the bird feel a finger on whatever this is applied to.
// Variables:
// scene is the bird.
// origin is where this element's top left corner is on the bird's canvas. It is asked for at
//   each touch, because the page moves over the bird.
internal fun Modifier.roosterTouch(scene: RoosterScene, origin: () -> Offset): Modifier =
    pointerInput(scene) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val part = scene.partAt(origin() + down.position, SLACK.toPx())
            var stroking = false
            var dragging = false
            var taken = false
            var now = down.uptimeMillis
            scene.look(origin() + down.position)
            try {
                while (true) {
                    // Step 1: the next thing the finger does, or, if it is resting on
                    // something soft, the moment that has gone on long enough.
                    val waiting = part in SOFT && !stroking && !dragging
                    val event = if (waiting) {
                        val left = (REST_MILLIS - (now - down.uptimeMillis)).coerceAtLeast(1L)
                        withTimeoutOrNull(left) { awaitPointerEvent() }
                    } else {
                        awaitPointerEvent()
                    }
                    if (event == null) {
                        stroking = true
                        scene.stroke()
                        continue
                    }

                    // Step 2: the finger lifted, or was lost.
                    val finger = event.changes.firstOrNull { it.id == down.id }
                    if (finger == null) {
                        taken = true
                        break
                    }
                    if (!finger.pressed) break
                    now = finger.uptimeMillis
                    scene.look(origin() + finger.position)

                    // Step 3: it moved. Once stroking or dragging, the page is not to have it.
                    val moved = finger.position - down.position
                    if (!stroking && !dragging && abs(moved.x) > viewConfiguration.touchSlop &&
                        abs(moved.x) > abs(moved.y) * 1.3f
                    ) {
                        dragging = true
                    }
                    if (dragging) scene.pull(moved.x)
                    if (stroking || dragging) {
                        finger.consume()
                        continue
                    }

                    // Step 4: let the page have its turn, and give way if it took it.
                    val after = awaitPointerEvent(PointerEventPass.Final)
                    if (after.changes.any { it.id == down.id && it.isConsumed }) {
                        taken = true
                        break
                    }
                }
                if (!taken && !stroking && !dragging) scene.tap(part)
            } finally {
                scene.letGo()
            }
        }
    }

// Reports which way is up, from the pull of gravity. It needs no permission.
// Variables:
// context finds the sensor.
// onLean is called with 0 for upright, towards 1 tipped left and towards -1 tipped right.
internal class RoosterBalance(context: Context, private val onLean: (Float) -> Unit) : SensorEventListener {

    private val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY)
        ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    @Suppress("DEPRECATION")
    private val display = (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay

    fun start() {
        sensor?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    fun stop() {
        sensors.unregisterListener(this)
        onLean(0f)
    }

    override fun onSensorChanged(event: SensorEvent) {
        // The sensor's sideways is the phone's own. Turned on its side, the screen's is not.
        val sideways = when (display.rotation) {
            Surface.ROTATION_90 -> -event.values[1]
            Surface.ROTATION_180 -> -event.values[0]
            Surface.ROTATION_270 -> event.values[1]
            else -> event.values[0]
        }
        onLean(leanOf(sideways))
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        // Function that turns a sideways pull, in metres a second squared, into a lean. The
        // sensor reads the push that holds the phone up, so it points to the higher side,
        // and that is the way the bird has to lean to stay upright.
        internal fun leanOf(sideways: Float): Float {
            val share = (sideways / 9.81f).coerceIn(-1f, 1f)
            // Nobody holds a phone exactly level, so a small tip is no tip.
            return if (abs(share) < 0.05f) 0f else share
        }
    }
}
