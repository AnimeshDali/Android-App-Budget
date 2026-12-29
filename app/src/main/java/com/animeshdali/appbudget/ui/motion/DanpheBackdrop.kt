// Draws the danphe behind the page and keeps it moving.
// Input  is where the page is, the bird's mood, and what it feels through its DanpheScene.
// Output is a canvas behind whatever is put on top of it.
//
// The shape is in Danphe.kt, the movement in DanpheMotion.kt, the placing in
// DanpheStage.kt and the touching in DanpheTouch.kt. This file only draws them.
//
// The triangles go to the graphics chip in one call. It can only draw them from Android 10,
// so an older phone gets the bird standing still, painted into a half-size picture instead.
//
// Usage: from Compose, inside a Box, before the page
//   val scene = rememberDanpheScene(rememberSpeaker(on = true))
//   DanpheBackdrop(scene, stage = { width, height -> DanpheStage(...) }, mood = mood,
//       modifier = Modifier.matchParentSize())
package com.animeshdali.appbudget.ui.motion

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.animeshdali.appbudget.ui.sound.Noise
import com.animeshdali.appbudget.ui.sound.Speaker
import com.animeshdali.appbudget.ui.theme.BirdBlue
import com.animeshdali.appbudget.ui.theme.BirdCopper
import com.animeshdali.appbudget.ui.theme.BirdCopperPale
import com.animeshdali.appbudget.ui.theme.BirdFlight
import com.animeshdali.appbudget.ui.theme.BirdGreen
import com.animeshdali.appbudget.ui.theme.BirdHorn
import com.animeshdali.appbudget.ui.theme.BirdInk
import com.animeshdali.appbudget.ui.theme.BirdLeg
import com.animeshdali.appbudget.ui.theme.BirdMagenta
import com.animeshdali.appbudget.ui.theme.BirdOrange
import com.animeshdali.appbudget.ui.theme.BirdRed
import com.animeshdali.appbudget.ui.theme.BirdSkin
import com.animeshdali.appbudget.ui.theme.BirdTeal
import com.animeshdali.appbudget.ui.theme.BirdVelvet
import com.animeshdali.appbudget.ui.theme.BirdViolet
import com.animeshdali.appbudget.ui.theme.BirdYellow
import com.animeshdali.appbudget.ui.theme.EyeDark
import com.animeshdali.appbudget.ui.theme.EyeIris
import com.animeshdali.appbudget.ui.theme.EyeWhite
import com.animeshdali.appbudget.ui.theme.PostBark
import com.animeshdali.appbudget.ui.theme.PostMoss

// How long to leave between pictures while the bird is only idling. Thirty a second is
// plenty for breathing, and drawing no more than that is kinder to the battery.
private const val CALM_NANOS = 32_000_000L

// Whether this phone's graphics chip can draw coloured triangles.
private val CHIP_DRAWS_TRIANGLES = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

// The bird's paints, from the palette. They are the same in light and dark.
private fun birdPaint() = DanphePaint(
    velvet = BirdVelvet.toArgb(),
    green = BirdGreen.toArgb(),
    red = BirdRed.toArgb(),
    orange = BirdOrange.toArgb(),
    yellow = BirdYellow.toArgb(),
    teal = BirdTeal.toArgb(),
    blue = BirdBlue.toArgb(),
    violet = BirdViolet.toArgb(),
    magenta = BirdMagenta.toArgb(),
    flight = BirdFlight.toArgb(),
    copper = BirdCopper.toArgb(),
    copperPale = BirdCopperPale.toArgb(),
    skin = BirdSkin.toArgb(),
    horn = BirdHorn.toArgb(),
    leg = BirdLeg.toArgb(),
    bark = PostBark.toArgb(),
    moss = PostMoss.toArgb(),
    eyeWhite = EyeWhite.toArgb(),
    iris = EyeIris.toArgb(),
    eyeDark = EyeDark.toArgb(),
    ink = BirdInk.toArgb(),
)
// Puts a built danphe on an Android canvas.
private class DanphePainter {
    val danphe = Danphe(birdPaint())

    // White, because the triangles' own colours are multiplied by it.
    private val brush = Paint().apply { color = android.graphics.Color.WHITE }
    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
    private var picture: Bitmap? = null

    // Function that draws the bird, at full strength above a line and as a wash below it.
    // Variables:
    // canvas is what to draw on, and width and height its size.
    // edge is where the line is, and wash how strong the paint below it is, 0 to 1.
    fun draw(canvas: Canvas, width: Float, height: Float, edge: Float, wash: Float) {
        if (edge > 0f) {
            val whole = canvas.save()
            canvas.clipRect(0f, 0f, width, minOf(edge, height))
            triangles(canvas, width, height)
            canvas.restoreToCount(whole)
        }
        if (edge < height && wash > 0.004f) {
            // One layer with one strength, so paint over paint is no stronger than the limit.
            val whole = canvas.save()
            canvas.clipRect(0f, maxOf(0f, edge), width, height)
            canvas.saveLayerAlpha(
                0f, maxOf(0f, edge), width, height, (wash * 255).toInt(),
            )
            triangles(canvas, width, height)
            canvas.restoreToCount(whole)
        }
    }

    private fun triangles(canvas: Canvas, width: Float, height: Float) {
        if (CHIP_DRAWS_TRIANGLES || !canvas.isHardwareAccelerated) {
            put(canvas)
            return
        }
        // GUARD: on an older phone the call above would draw nothing at all and say nothing,
        // so paint into memory, where it does work, and lay the picture down.
        val w = (width / 2).toInt().coerceAtLeast(1)
        val h = (height / 2).toInt().coerceAtLeast(1)
        val into = picture?.takeIf { it.width == w && it.height == h }
            ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { picture = it }
        into.eraseColor(0)
        put(Canvas(into).apply { scale(0.5f, 0.5f) })
        canvas.drawBitmap(into, Matrix().apply { setScale(2f, 2f) }, smooth)
    }

    private fun put(canvas: Canvas) {
        canvas.drawVertices(
            Canvas.VertexMode.TRIANGLES,
            danphe.triangles * 6, danphe.corners, 0,
            null, 0,
            danphe.colours, 0,
            null, 0, 0,
            brush,
        )
    }
}

// One bird: how it was last drawn, how it is moving, and what it can feel. Everything here
// is used from the main thread only.
internal class DanpheScene(context: Context, private val speaker: Speaker) {
    internal val danphe get() = painter.danphe
    private val painter = DanphePainter()
    val motion = DanpheMotion()
    val balance = DanpheBalance(context) { lean = it }

    var width = 0f
    var height = 0f
    var clock = 0.0
        private set
    private var scrolled = 0f
    private var speed = 0f
    private var last = 0L

    // Whether it stands still, on a phone with animations switched off.
    var still = false

    // The part most recently tapped, or null when that was beside the bird.
    var lastTapped: DanphePart? = null
        private set

    private var finger: Offset? = null
    private var stroking = false
    private var pull: Float? = null
    private var lean = 0f

    // Function that says what the bird feels now, in its own units.
    fun senses(): DanpheSenses {
        val at = finger
        val unit = danphe.unit
        if (at == null || unit <= 0f) return DanpheSenses(lean = lean)
        return DanpheSenses(
            watching = true,
            lookX = (at.x - danphe.headAtX) / unit,
            lookY = (danphe.headAtY - at.y) / unit,
            petting = stroking,
            pull = pull?.div(unit),
            lean = lean,
        )
    }

    // Function that starts the frames afresh, so that the time since they last ran is not
    // taken for one long frame.
    fun begin() {
        last = 0L
    }

    // Function that moves the bird on by one frame.
    // Variables:
    // now is the time of the frame, in nanoseconds.
    // at is where everything is, and mood what the bird makes of the budget.
    // Returns the new pose, or null when there is no need to draw it again yet.
    fun advance(now: Long, at: DanpheStage, mood: DanpheMood): DanphePose? {
        // GUARD: nothing has been measured before the first drawing.
        if (last == 0L || height <= 0f) {
            last = now
            return null
        }
        val felt = senses()
        val calm = at.scrolled == scrolled && !motion.busy && !felt.watching
        if (calm && now - last < CALM_NANOS) return null

        val seconds = (now - last) / 1e9f
        last = now
        clock += seconds
        // Smoothed, because one uneven frame would otherwise look like a flick.
        val pace = if (seconds > 0f) (at.scrolled - scrolled) / height / seconds else 0f
        speed += (pace - speed) * 0.35f
        scrolled = at.scrolled
        return motion.step(seconds, clock, at.cover, at.travel, speed, mood, felt)
    }

    fun draw(canvas: Canvas, pose: DanphePose, at: DanpheStage) {
        danphe.build(pose, at.frame())
        painter.draw(canvas, width, height, at.edge, at.wash)
    }

    fun partAt(at: Offset, slack: Float): DanphePart? = danphe.partAt(at.x, at.y, slack)

    fun look(at: Offset) {
        finger = at
    }

    fun stroke() {
        stroking = true
    }

    fun pull(pixels: Float) {
        pull = pixels
    }

    fun tap(part: DanphePart?) {
        lastTapped = part
        // GUARD: standing still, nothing ever moves its patience on, so a poke that wore it
        // out would leave it sulking for good. There it only makes its noise.
        val noise = (if (still) part?.let { Noise.SQUEAK } else motion.poke(part)) ?: return
        speaker.play(noise)
    }

    // Function that ends a touch. A pole pulled well over squeaks as it springs back.
    fun letGo() {
        val far = pull?.div(danphe.unit.coerceAtLeast(1f)) ?: 0f
        if (!motion.sulking && kotlin.math.abs(far) > 0.35f) speaker.play(Noise.SQUEAK)
        finger = null
        stroking = false
        pull = null
    }
}

// Function that makes the bird, and runs the phone's gravity sensor for it while the app is on
// the screen and not otherwise.
// Variables:
// speaker plays its noises.
@Composable
internal fun rememberDanpheScene(speaker: Speaker): DanpheScene {
    val context = LocalContext.current
    val scene = remember(context, speaker) { DanpheScene(context.applicationContext, speaker) }
    scene.still = motionIsOff() || !CHIP_DRAWS_TRIANGLES

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(scene, scene.still, lifecycle) {
        val watcher = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> if (!scene.still) scene.balance.start()
                Lifecycle.Event.ON_PAUSE -> scene.balance.stop()
                else -> Unit
            }
        }
        lifecycle.addObserver(watcher)
        onDispose {
            lifecycle.removeObserver(watcher)
            scene.balance.stop()
        }
    }
    return scene
}

// Function that draws the bird behind a page.
// Variables:
// scene is the bird, from rememberDanpheScene.
// stage says where everything is, given the width and height of the canvas. It is called
//   while drawing, so scrolling redraws the bird without rebuilding the page.
// mood is what the bird makes of the budget.
// modifier is the usual.
@Composable
internal fun DanpheBackdrop(
    scene: DanpheScene,
    stage: (Float, Float) -> DanpheStage,
    mood: DanpheMood,
    modifier: Modifier = Modifier,
) {
    val where by rememberUpdatedState(stage)
    val still = scene.still
    val pose = remember { mutableStateOf<DanphePose?>(null) }

    if (!still) {
        LaunchedEffect(scene, mood) {
            scene.begin()
            while (true) {
                withFrameNanos { now ->
                    scene.advance(now, where(scene.width, scene.height), mood)?.let { pose.value = it }
                }
            }
        }
    }

    Canvas(modifier) {
        scene.width = size.width
        scene.height = size.height
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val at = where(size.width, size.height)
        val standing = (if (still) null else pose.value) ?: DanpheMotion.still(at.cover, at.travel, mood)
        drawIntoCanvas { scene.draw(it.nativeCanvas, standing, at) }
    }
}

// Function that reports whether the phone has been told not to animate.
// Returns true when animations are switched off in the phone's accessibility settings, and
// true in a preview, where an endless animation would never settle.
@Composable
internal fun motionIsOff(): Boolean {
    if (LocalInspectionMode.current) return true
    val context = LocalContext.current
    return remember(context) { animationsAreOff(context) }
}

private fun animationsAreOff(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

// Function that says whether the bird has to stand still on this phone.
internal fun standsStill(context: Context): Boolean = animationsAreOff(context) || !CHIP_DRAWS_TRIANGLES
