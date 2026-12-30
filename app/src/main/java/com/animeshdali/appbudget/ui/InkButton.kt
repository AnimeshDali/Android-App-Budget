// A button painted like the bird: an ink outline round a block of colour that stands up off
// the page, goes down when pressed, and springs back.
// Input  is what to write on it, its paint, and how firmly it presses.
// Output is a button, with a knock on the way down, a tick on the way up, and a tap felt in
//        the hand for each.
//
// Usage: from Compose
//   InkButton(onClick = { ... }, paint = InkPaint.Orange, press = InkPress.FIRM) { Text("Lock") }
package com.animeshdali.appbudget.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.animeshdali.appbudget.R
import com.animeshdali.appbudget.ui.motion.motionIsOff
import com.animeshdali.appbudget.ui.sound.LocalSpeaker
import com.animeshdali.appbudget.ui.sound.Noise
import com.animeshdali.appbudget.ui.theme.BirdInk
import com.animeshdali.appbudget.ui.theme.ButtonOrange
import com.animeshdali.appbudget.ui.theme.ButtonOrangeLip
import com.animeshdali.appbudget.ui.theme.ButtonRed
import com.animeshdali.appbudget.ui.theme.ButtonRedLip
import com.animeshdali.appbudget.ui.theme.ButtonTeal
import com.animeshdali.appbudget.ui.theme.ButtonTealLip
import com.animeshdali.appbudget.ui.theme.Chalk
import com.animeshdali.appbudget.ui.theme.OnOchre
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// The paint on a button: its face, the edge that shows beneath it, and what is written on it.
internal enum class InkPaint(val face: Color, val lip: Color, val text: Color) {
    Orange(ButtonOrange, ButtonOrangeLip, OnOchre),
    Teal(ButtonTeal, ButtonTealLip, Chalk),
    Red(ButtonRed, ButtonRedLip, Chalk),
}

// How a button presses: how far it goes down, and what is heard each way.
internal enum class InkPress(val depth: Dp, val down: Noise, val up: Noise) {
    FIRM(9.dp, Noise.KNOCK, Noise.TICK),
    SOFT(6.dp, Noise.SOFT_KNOCK, Noise.SOFT_TICK),
}

private val INK = 2.5.dp
private val ROUND = 18.dp

// The width of the cross's button, and so of the gap that balances it across a title.
internal val CROSS = 48.dp

// The shortest a press is shown for. A quick tap is over before the eye has seen it go down.
private const val LEAST_DOWN_MILLIS = 75L

// How long after letting go the button does its job, so the spring back is seen before
// something opens over it.
private const val SETTLE_MILLIS = 110L

// Where a button that cannot be pressed sits, as a share of the way down.
private const val HELD = 0.75f

// Function that draws the button.
// Variables:
// onClick is what it does.
// paint is its colours, and press how firmly it goes down.
// enabled says whether it can be pressed. One that cannot is drawn already down.
// held draws it dulled and already down, like one that cannot be pressed, though it can.
// settle says to let it spring back before doing its job, for a button that opens something.
// room is the space kept round what is written.
// content is what is on it.
@Composable
internal fun InkButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    paint: InkPaint = InkPaint.Teal,
    press: InkPress = InkPress.SOFT,
    enabled: Boolean = true,
    held: Boolean = false,
    settle: Boolean = true,
    room: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scope = rememberCoroutineScope()
    val speaker = LocalSpeaker.current
    val view = LocalView.current
    val calm = motionIsOff()
    // How far down it is, 0 to 1, and a little below 0 as it springs past the top.
    val sunk = remember { Animatable(0f) }

    LaunchedEffect(source, press, calm) {
        var since = 0L
        source.interactions.collect { touch ->
            when (touch) {
                is PressInteraction.Press -> {
                    since = System.nanoTime()
                    speaker?.play(press.down)
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    launch { sunk.animateTo(1f, tween(45)) }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    val shown = (System.nanoTime() - since) / 1_000_000L
                    launch {
                        delay((LEAST_DOWN_MILLIS - shown).coerceAtLeast(0L))
                        if (touch is PressInteraction.Release) {
                            speaker?.play(press.up)
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                        if (calm) {
                            sunk.animateTo(0f, tween(90))
                        } else {
                            sunk.animateTo(0f, spring(dampingRatio = 0.38f, stiffness = Spring.StiffnessMedium))
                        }
                    }
                }
            }
        }
    }

    val depth = press.depth
    val ring = MaterialTheme.colorScheme.onSurface
    // One that cannot be pressed is dulled, and stays down.
    val page = MaterialTheme.colorScheme.surface
    val up = enabled && !held
    val face = if (up) paint.face else lerp(paint.face, page, 0.70f)
    val lip = if (up) paint.lip else lerp(paint.lip, page, 0.70f)
    val written = if (up) paint.text else MaterialTheme.colorScheme.onSurface

    Box(
        modifier = modifier
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Button,
            ) {
                if (settle) {
                    scope.launch {
                        delay(LEAST_DOWN_MILLIS + SETTLE_MILLIS)
                        onClick()
                    }
                } else {
                    onClick()
                }
            }
            .drawWithCache {
                val drop = depth.toPx()
                val ink = INK.toPx()
                val tall = size.height - drop
                val shape = drawnBox(Size(size.width, tall), ROUND.toPx(), ink / 2f)
                val wash = Brush.verticalGradient(
                    0f to lerp(face, Color.White, 0.12f),
                    0.45f to face,
                    1f to lerp(face, lip, 0.28f),
                    endY = tall,
                )
                val outline = Stroke(width = ink, join = StrokeJoin.Round)
                onDrawBehind {
                    val down = (if (up) sunk.value else HELD + sunk.value * (1f - HELD)) * drop
                    // Step 1: the block. The face covers all of it but its foot.
                    translate(top = drop) {
                        drawPath(shape, lip)
                        drawPath(shape, BirdInk, style = outline)
                    }
                    translate(top = down) {
                        // Step 2: its face, in one wash, light at the top.
                        drawPath(shape, wash)
                        // Step 3: the shine, a brushstroke and a dot.
                        if (up) {
                            val y = ink + 8.dp.toPx()
                            val x = ROUND.toPx()
                            val long = (size.width * 0.22f).coerceAtMost(72.dp.toPx())
                            val shine = Color.White.copy(alpha = 0.42f)
                            drawLine(shine, Offset(x, y), Offset(x + long, y), 3.dp.toPx(), StrokeCap.Round)
                            drawCircle(shine, 1.6.dp.toPx(), Offset(x + long + 8.dp.toPx(), y))
                        }
                        drawPath(shape, BirdInk, style = outline)
                        if (focused) drawPath(shape, ring, style = outline)
                    }
                }
            }
            .padding(bottom = depth),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides written) {
            Box(
                modifier = Modifier
                    // What is written goes down with the face it is written on.
                    .offset {
                        val down = if (up) sunk.value else HELD + sunk.value * (1f - HELD)
                        IntOffset(0, (down * depth.toPx()).toInt())
                    }
                    .padding(room),
                contentAlignment = Alignment.Center,
                content = content,
            )
        }
    }
}

// Function that draws the red cross that shuts a question. It is as big as a finger needs.
// Variables:
// onClick shuts it.
@Composable
internal fun InkCross(onClick: () -> Unit) {
    val said = stringResource(R.string.action_close)
    InkButton(
        onClick = onClick,
        modifier = Modifier.size(width = CROSS, height = CROSS + InkPress.SOFT.depth).semantics { contentDescription = said },
        paint = InkPaint.Red,
        settle = false,
        room = PaddingValues(0.dp),
    ) {
        val paint = LocalContentColor.current
        Canvas(Modifier.size(20.dp)) {
            // Two strokes that bow a little, like the outline does, inked first and then painted.
            val one = Path().apply {
                moveTo(0f, size.height * 0.04f)
                quadraticTo(size.width * 0.56f, size.height * 0.42f, size.width, size.height * 0.98f)
            }
            val two = Path().apply {
                moveTo(size.width * 0.97f, 0f)
                quadraticTo(size.width * 0.44f, size.height * 0.46f, size.width * 0.02f, size.height)
            }
            for ((wide, colour) in listOf(8.5.dp to BirdInk, 4.5.dp to paint)) {
                val stroke = Stroke(wide.toPx(), cap = StrokeCap.Round)
                drawPath(one, colour, style = stroke)
                drawPath(two, colour, style = stroke)
            }
        }
    }
}

// Function that draws a rounded box the way a hand would, its line wandering by a pixel or
// so, the same way every time.
// Variables:
// size is the box, corner the size of its corners, and inset how far inside to keep the line.
// Returns the outline.
private fun drawnBox(size: Size, corner: Float, inset: Float): Path {
    val r = corner.coerceAtMost(minOf(size.width, size.height) / 2f)
    val path = Path()
    var n = 0
    val middles = listOf(
        Offset(size.width - r, r) to -90.0,
        Offset(size.width - r, size.height - r) to 0.0,
        Offset(r, size.height - r) to 90.0,
        Offset(r, r) to 180.0,
    )
    for ((middle, from) in middles) {
        for (step in 0..10) {
            val a = (from + step * 9.0) * PI / 180.0
            // Two or three slow bends in the whole way round. Any quicker and the corners look
            // torn rather than drawn.
            val round = n / 44f * 2f * PI.toFloat()
            val wander = inset * 0.9f
            val x = middle.x + (r - inset) * cos(a).toFloat() + wander * sin(2f * round + 0.8f)
            val y = middle.y + (r - inset) * sin(a).toFloat() + wander * cos(3f * round + 0.3f)
            if (n == 0) path.moveTo(x, y) else path.lineTo(x, y)
            n++
        }
    }
    path.close()
    return path
}
