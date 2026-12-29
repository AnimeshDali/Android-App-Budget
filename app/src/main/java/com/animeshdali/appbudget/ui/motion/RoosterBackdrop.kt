// Draws the rooster behind the page and keeps it moving, and draws it alone on a plain view.
// Input  is where the page is, the bird's mood, and a count of taps on it.
// Output is a canvas behind whatever is put on top of it.
//
// The shape is in Rooster.kt, the movement in RoosterMotion.kt and the placing in
// RoosterStage.kt. This file only connects them to the phone.
//
// The triangles go to the graphics chip in one call. It can only draw them from Android 10,
// so an older phone gets the bird standing still, painted into a half-size picture instead.
//
// Usage: from Compose, inside a Box, before the page
//   RoosterBackdrop(stage = { width, height -> RoosterStage(...) }, mood = mood, taps = taps,
//       modifier = Modifier.matchParentSize())
// Usage: from a plain window
//   RoosterView(context, RoosterMood.STARING)
package com.animeshdali.appbudget.ui.motion

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Build
import android.provider.Settings
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import com.animeshdali.appbudget.ui.theme.BirdInk
import com.animeshdali.appbudget.ui.theme.BodyShade
import com.animeshdali.appbudget.ui.theme.BodyWarm
import com.animeshdali.appbudget.ui.theme.CombRed
import com.animeshdali.appbudget.ui.theme.EyeDark
import com.animeshdali.appbudget.ui.theme.EyeWhite
import com.animeshdali.appbudget.ui.theme.FeatherDeep
import com.animeshdali.appbudget.ui.theme.FeatherMid
import com.animeshdali.appbudget.ui.theme.FeatherMint
import com.animeshdali.appbudget.ui.theme.FeatherPale
import com.animeshdali.appbudget.ui.theme.PoleTan
import com.animeshdali.appbudget.ui.theme.TwineBrown

// How long to leave between pictures while the bird is only idling. Thirty a second is
// plenty for breathing, and drawing no more than that is kinder to the battery.
private const val CALM_NANOS = 32_000_000L

// Whether this phone's graphics chip can draw coloured triangles.
private val CHIP_DRAWS_TRIANGLES = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

// The bird's paints, from the palette. They are the same in light and dark.
private fun birdPaint() = RoosterPaint(
    featherDeep = FeatherDeep.toArgb(),
    featherMid = FeatherMid.toArgb(),
    featherPale = FeatherPale.toArgb(),
    featherMint = FeatherMint.toArgb(),
    body = BodyWarm.toArgb(),
    bodyShade = BodyShade.toArgb(),
    comb = CombRed.toArgb(),
    pole = PoleTan.toArgb(),
    twine = TwineBrown.toArgb(),
    eyeWhite = EyeWhite.toArgb(),
    eyeDark = EyeDark.toArgb(),
    ink = BirdInk.toArgb(),
)

// Puts a built rooster on an Android canvas.
private class RoosterPainter {
    val rooster = Rooster(birdPaint())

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
            rooster.triangles * 6, rooster.corners, 0,
            null, 0,
            rooster.colours, 0,
            null, 0, 0,
            brush,
        )
    }
}

// What the moving bird has to remember between frames.
private class RoosterScene {
    val painter = RoosterPainter()
    val motion = RoosterMotion()
    var width = 0f
    var height = 0f
    var clock = 0.0
    var scrolled = 0f
    var speed = 0f
    var taps = 0
}

// Function that draws the bird behind a page.
// Variables:
// stage says where everything is, given the width and height of the canvas. It is called
//   while drawing, so scrolling redraws the bird without rebuilding the page.
// mood is what the bird makes of the budget.
// taps is how many times it has been tapped. Each new one startles it.
// modifier is the usual.
@Composable
internal fun RoosterBackdrop(
    stage: (Float, Float) -> RoosterStage,
    mood: RoosterMood,
    taps: Int,
    modifier: Modifier = Modifier,
) {
    val scene = remember { RoosterScene() }
    val where by rememberUpdatedState(stage)
    val still = motionIsOff() || !CHIP_DRAWS_TRIANGLES
    val pose = remember { mutableStateOf<RoosterPose?>(null) }

    if (!still) {
        LaunchedEffect(scene, mood, taps) {
            if (taps != scene.taps) {
                scene.taps = taps
                scene.motion.startle()
            }
            var last = 0L
            while (true) {
                withFrameNanos { now ->
                    // GUARD: nothing has been measured before the first drawing.
                    if (last == 0L || scene.height <= 0f) {
                        last = now
                        return@withFrameNanos
                    }
                    val at = where(scene.width, scene.height)
                    val moved = at.scrolled != scene.scrolled
                    if (!moved && !scene.motion.busy && now - last < CALM_NANOS) return@withFrameNanos

                    val seconds = (now - last) / 1e9f
                    last = now
                    scene.clock += seconds
                    // Smoothed, because one uneven frame would otherwise look like a flick.
                    val speed = if (seconds > 0f) (at.scrolled - scene.scrolled) / scene.height / seconds else 0f
                    scene.speed += (speed - scene.speed) * 0.35f
                    scene.scrolled = at.scrolled
                    pose.value = scene.motion.step(
                        seconds, scene.clock, at.cover, at.travel, scene.speed, mood,
                    )
                }
            }
        }
    }

    Canvas(modifier) {
        scene.width = size.width
        scene.height = size.height
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val at = where(size.width, size.height)
        val standing = (if (still) null else pose.value) ?: RoosterMotion.still(at.cover, at.travel, mood)
        scene.painter.rooster.build(standing, at.frame())
        drawIntoCanvas { scene.painter.draw(it.nativeCanvas, size.width, size.height, at.edge, at.wash) }
    }
}

// The bird on its own, standing still, for a window that is not drawn by Compose.
internal class RoosterView(context: Context, private val mood: RoosterMood) : View(context) {

    private val painter = RoosterPainter()

    init {
        // It is a picture beside words that already say everything it does.
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return
        val w = width.toFloat()
        val h = height.toFloat()
        painter.rooster.build(RoosterMotion.still(0f, 0f, mood), RoosterStage(w, h, h, h, 0f).frame())
        painter.draw(canvas, w, h, h, 0f)
    }
}

// Function that reports whether the phone has been told not to animate.
// Returns true when animations are switched off in the phone's accessibility settings, and
// true in a preview, where an endless animation would never settle.
@Composable
private fun motionIsOff(): Boolean {
    if (LocalInspectionMode.current) return true
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}
