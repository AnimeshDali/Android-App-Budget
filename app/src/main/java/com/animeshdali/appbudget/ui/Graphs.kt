// The shapes the graphs of saved time are drawn with. They are all made of the same thick,
// round-ended stroke in a faint groove as the arc beside the time left.
// Input  is the figures, in milliseconds, already worked out by SavedHistory.
// Output is a picture of them, and which part of it was tapped.
//
// Usage: called from SavedPanel.kt
package com.animeshdali.appbudget.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.animeshdali.appbudget.ui.motion.motionIsOff
import com.animeshdali.appbudget.ui.theme.ActivityOnDark
import com.animeshdali.appbudget.ui.theme.ActivityOnLight
import com.animeshdali.appbudget.ui.theme.OverOnDark
import com.animeshdali.appbudget.ui.theme.OverOnLight

private val PLOT = 112.dp
private val THICKEST = 12.dp

// The least a graph's scale covers, so that a few seconds do not fill it.
private const val LEAST_SCALE = 60_000L

private val onDark: Boolean
    @Composable get() = MaterialTheme.colorScheme.surface.luminance() < 0.5f

// The colour an activity has and keeps.
@Composable
internal fun activityPaint(id: Int): Color {
    val paints = if (onDark) ActivityOnDark else ActivityOnLight
    return paints[id.mod(paints.size)]
}

// The colour of time over the usual. It is only ever used below the line or beside a minus, so
// nobody has to tell it from the gold.
@Composable
internal fun overPaint(): Color = if (onDark) OverOnDark else OverOnLight

// The groove a stroke runs in, much as behind the arc.
@Composable
internal fun groove(): Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f)

// Function that draws a graph in from nothing once, when it first appears.
// Returns how far in it is, from 0 to 1. With animations off it starts at 1.
@Composable
private fun growth(): State<Float> {
    val calm = motionIsOff()
    val grown = remember { Animatable(if (calm) 1f else 0f) }
    LaunchedEffect(Unit) { grown.animateTo(1f, tween(700)) }
    return grown.asState()
}

// Function that turns a tap into which of several equal parts of the width was tapped.
@Composable
private fun Modifier.picks(count: Int, onPick: (Int) -> Unit): Modifier {
    val pick by rememberUpdatedState(onPick)
    return pointerInput(count) {
        detectTapGestures { at ->
            if (count > 0) pick((at.x / size.width * count).toInt().coerceIn(0, count - 1))
        }
    }
}

// Function that draws one column for each figure, up for time saved and down for time over.
// Variables:
// values is the figures, null where there is none, which leaves an empty groove.
// picked is the one that was tapped, or null. The rest step back from it.
// said is what a screen reader says in place of the picture.
@Composable
internal fun Columns(values: List<Long?>, picked: Int?, onPick: (Int) -> Unit, said: String) {
    val saved = MaterialTheme.colorScheme.primary
    val over = overPaint()
    val track = groove()
    val grown by growth()
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(PLOT)
            .semantics { contentDescription = said }
            .picks(values.size, onPick),
    ) {
        if (values.isEmpty()) return@Canvas
        val top = maxOf(LEAST_SCALE, values.maxOf { it ?: 0L })
        val bottom = minOf(0L, values.minOf { it ?: 0L })
        val slot = size.width / values.size
        val wide = minOf(slot * 0.62f, THICKEST.toPx())
        val round = CornerRadius(wide / 2f, wide / 2f)
        // The line everything stands on.
        val zero = size.height * top / (top - bottom)
        for ((n, value) in values.withIndex()) {
            val x = slot * (n + 0.5f) - wide / 2f
            drawRoundRect(track, Offset(x, 0f), Size(wide, zero), round)
            if (value == null || value == 0L) continue
            val room = if (value > 0L) zero else size.height - zero
            val share = if (value > 0L) value.toFloat() / top else value.toFloat() / bottom
            // Never shorter than it is wide, or it would be a sliver, unless there is no room.
            val long = maxOf(room * share * grown, minOf(wide, room))
            drawRoundRect(
                color = if (value > 0L) saved else over,
                topLeft = Offset(x, if (value > 0L) zero - long else zero),
                size = Size(wide, long),
                cornerRadius = round,
                alpha = if (picked == null || picked == n) 1f else 0.45f,
            )
        }
    }
}

// Function that draws a figure rising and falling from left to right.
// Variables:
// values is the figures, at least two.
// picked is the one that was tapped, or null for the last.
// said is what a screen reader says in place of the picture.
@Composable
internal fun Trail(values: List<Long>, picked: Int?, onPick: (Int) -> Unit, said: String) {
    val paint = MaterialTheme.colorScheme.primary
    val page = MaterialTheme.colorScheme.surfaceContainerHigh
    val track = groove()
    val grown by growth()
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(PLOT)
            .semantics { contentDescription = said }
            .picks(values.size, onPick),
    ) {
        if (values.size < 2) return@Canvas
        val stroke = 6.dp.toPx()
        val dot = 7.dp.toPx()
        val ring = 2.dp.toPx()
        val edge = dot + ring
        val top = maxOf(LEAST_SCALE, values.max())
        val bottom = minOf(0L, values.min())
        fun x(n: Int) = edge + (size.width - 2 * edge) * n / (values.size - 1)
        fun y(value: Long) = edge + (size.height - 2 * edge) * (top - value) / (top - bottom)

        // Step 1: the line it is measured from.
        drawLine(track, Offset(edge, y(0L)), Offset(size.width - edge, y(0L)), stroke, StrokeCap.Round)

        // Step 2: the figure, with a thin wash under it.
        val line = Path()
        values.forEachIndexed { n, value ->
            if (n == 0) line.moveTo(x(n), y(value)) else line.lineTo(x(n), y(value))
        }
        val under = Path().apply {
            addPath(line)
            lineTo(x(values.lastIndex), y(0L))
            lineTo(x(0), y(0L))
            close()
        }
        clipRect(right = size.width * grown) {
            drawPath(under, paint, alpha = 0.10f)
            drawPath(line, paint, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        // Step 3: the one being read out.
        if (grown >= 1f) {
            val at = (picked ?: values.lastIndex).coerceIn(0, values.lastIndex)
            drawCircle(page, edge, Offset(x(at), y(values[at])))
            drawCircle(paint, dot, Offset(x(at), y(values[at])))
        }
    }
}

// Function that draws quarter circles one inside another, each filled as far as its share.
// What they are is written beside them, so a screen reader is told nothing here.
// Variables:
// parts is each share, from 0 to 1, and its colour, the outermost first.
@Composable
internal fun Rings(parts: List<Pair<Float, Color>>) {
    val track = groove()
    val grown by growth()
    Canvas(Modifier.size(PLOT).clearAndSetSemantics { }) {
        if (parts.isEmpty()) return@Canvas
        // The gap between two is a third of a stroke, and the innermost keeps a hollow.
        val stroke = minOf(THICKEST.toPx(), size.width / (parts.size * 4f / 3f + 1f))
        parts.forEachIndexed { n, (share, paint) ->
            val inset = stroke / 2f + n * stroke * 4f / 3f
            quarter(track, 1f, inset, stroke)
            if (share > 0f) quarter(paint, share.coerceAtMost(1f) * grown, inset, stroke)
        }
    }
}

// Function that draws a quarter circle about the box's bottom right corner, or part of one.
private fun DrawScope.quarter(paint: Color, share: Float, inset: Float, stroke: Float) = drawArc(
    color = paint,
    startAngle = 180f,
    sweepAngle = 90f * share,
    useCenter = false,
    topLeft = Offset(inset, inset),
    size = Size((size.width - inset) * 2f, (size.height - inset) * 2f),
    style = Stroke(stroke, cap = StrokeCap.Round),
)

// Function that draws one level bar filled as far as its share.
@Composable
internal fun Level(share: Float, paint: Color) {
    val track = groove()
    val grown by growth()
    Canvas(Modifier.fillMaxWidth().height(8.dp).clearAndSetSemantics { }) {
        val round = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(track, cornerRadius = round)
        if (share > 0f) {
            val long = maxOf(size.height, size.width * share.coerceAtMost(1f) * grown)
            drawRoundRect(paint, size = Size(long, size.height), cornerRadius = round)
        }
    }
}
