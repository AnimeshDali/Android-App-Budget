// The time saved, opened up: the figures, and the graphs the person has chosen.
// Input  is the report from SavedTimeReader and the record of where the time went.
// Output is a pop-up. Tapping a graph reads a day out. Nothing is saved here.
//
// Usage: called from BudgetScreen.kt
package com.animeshdali.appbudget.ui

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.animeshdali.appbudget.R
import com.animeshdali.appbudget.usage.Activities
import com.animeshdali.appbudget.usage.ActivityLog
import com.animeshdali.appbudget.usage.Bar
import com.animeshdali.appbudget.usage.DaySaved
import com.animeshdali.appbudget.usage.Graph
import com.animeshdali.appbudget.usage.GraphChoice
import com.animeshdali.appbudget.usage.SavedHistory
import com.animeshdali.appbudget.usage.SavedReport
import com.animeshdali.appbudget.usage.Span
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

// What each graph is called.
internal fun titleOf(graph: Graph): Int = when (graph) {
    Graph.TOTAL -> R.string.graph_total
    Graph.DAYS -> R.string.graph_days
    Graph.ACTIVITIES -> R.string.graph_activities
    Graph.APPS -> R.string.graph_apps
    Graph.BEFORE_NOW -> R.string.graph_before_now
    Graph.WEEKDAYS -> R.string.graph_weekdays
}

private fun titleOf(span: Span): Int = when (span) {
    Span.WEEK -> R.string.span_week
    Span.MONTH -> R.string.span_month
    Span.ALL -> R.string.span_all
}

// Function that draws the pop-up.
// Variables:
// report is what there is to say, and log is where the time went.
// nameOf gives an app's own name.
// graphs is which to show and in what order.
// span is how far back they look, and onSpan changes it.
// onShare opens the question of where the time went, or is null when there is none to share.
// onDone closes it.
// today is the day it is.
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SavedPanel(
    report: SavedReport,
    log: ActivityLog,
    nameOf: (String) -> String,
    graphs: List<GraphChoice>,
    span: Span,
    onSpan: (Span) -> Unit,
    onShare: (() -> Unit)?,
    onDone: () -> Unit,
    today: LocalDate = LocalDate.now(),
) {
    Panel(
        title = stringResource(R.string.saved_title),
        foot = {
            InkButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.action_done), style = MaterialTheme.typography.titleMedium)
            }
        },
    ) {
        val saved = report.savedMillis
        if (saved == null) {
            Text(
                stringResource(R.string.saved_how_unknown),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                // ---- The figures -----------------------------------------------------------
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Figure(stringResource(R.string.saved_usual), duration(report.usualMillis))
                    report.averageMillis?.let { Figure(stringResource(R.string.saved_average), duration(it)) }
                    Figure(stringResource(R.string.saved_days), report.days.toString())
                    Figure(stringResource(R.string.saved_total), signed(saved))
                }
                if (onShare != null) {
                    InkButton(onClick = onShare, modifier = Modifier.fillMaxWidth(), paint = InkPaint.Orange) {
                        Text(
                            stringResource(R.string.share_open, duration(Activities.left(log, saved))),
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                // ---- The graphs --------------------------------------------------------------
                val shown = graphs.filter { it.shown }
                if (shown.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    // One choice of how far back, over all of them.
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    ) {
                        for (choice in Span.entries) {
                            FilterChip(
                                selected = span == choice,
                                onClick = { onSpan(choice) },
                                label = { Text(stringResource(titleOf(choice))) },
                            )
                        }
                    }
                }

                val since = remember(report.sinceMillis) {
                    Instant.ofEpochMilli(report.sinceMillis).atZone(ZoneId.systemDefault()).toLocalDate()
                }
                val first = SavedHistory.firstDay(span, since, today)
                val finished = SavedHistory.from(report.finished, first)
                val days = finished + listOfNotNull(report.today)
                val bars = SavedHistory.bars(days, first, today)
                val before = saved - days.sumOf { it.savedMillis }

                for ((graph, _) in shown) {
                    when (graph) {
                        Graph.TOTAL -> TotalGraph(bars, before)
                        Graph.DAYS -> DaysGraph(bars)
                        Graph.ACTIVITIES -> ActivitiesGraph(log, if (span == Span.ALL) null else first.toString())
                        Graph.APPS -> AppsGraph(SavedHistory.apps(days), nameOf)
                        // A day that is not over would drag an average down, so these leave it out.
                        Graph.BEFORE_NOW -> BeforeNowGraph(finished)
                        Graph.WEEKDAYS -> WeekdaysGraph(finished)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------
// The graphs
// ---------------------------------------------------------------------------------------

// Function that draws the total as it built up.
// Variables:
// bars is the days, or runs of days, and before is what had been saved before the first.
@Composable
private fun TotalGraph(bars: List<Bar>, before: Long) {
    if (bars.isEmpty()) return
    var picked by remember(bars.size) { mutableStateOf<Int?>(null) }
    val total = SavedHistory.running(bars, before)
    val at = picked ?: total.lastIndex
    // The first is what there was before the first day.
    val day = if (at == 0) bars.first().from.minusDays(1L) else bars[at - 1].until
    GraphBox(R.string.graph_total, stringResource(R.string.graph_by_day, write(day), signed(total[at]))) {
        Trail(
            values = total,
            picked = picked,
            onPick = { picked = it },
            said = stringResource(R.string.graph_total_said, signed(total.first()), signed(total.last())),
        )
        Ends(write(bars.first().from), write(bars.last().until))
    }
}

// Function that draws the time saved each day, or each run of days when there are many.
@Composable
private fun DaysGraph(bars: List<Bar>) {
    if (bars.isEmpty()) return
    var picked by remember(bars.size) { mutableStateOf<Int?>(null) }
    val bar = bars[picked ?: bars.lastIndex]
    val value = bar.savedMillis?.let { signed(it) } ?: stringResource(R.string.graph_limits_off)
    val days = if (bar.from == bar.until) {
        write(bar.until)
    } else {
        stringResource(R.string.graph_days_range, write(bar.from), write(bar.until))
    }
    val single = bars.last().from == bars.last().until
    GraphBox(
        if (single) R.string.graph_days else R.string.graph_runs,
        stringResource(R.string.graph_by_day, days, value),
    ) {
        Columns(
            values = bars.map { it.savedMillis },
            picked = picked,
            onPick = { picked = it },
            said = bars.mapNotNull { b -> b.savedMillis?.let { "${write(b.until)}, ${signed(it)}" } }.joinToString(". "),
        )
        Ends(write(bars.first().from), write(bars.last().until))
    }
}

// Function that draws what the saved time was put towards.
// Variables:
// fromDay is the first day to count, as a date key, or null for all of them.
@Composable
private fun ActivitiesGraph(log: ActivityLog, fromDay: String?) {
    val totals = Activities.totals(log, fromDay)
    val whole = totals.sumOf { it.second }
    GraphBox(R.string.graph_activities, if (whole > 0L) duration(whole) else null) {
        if (whole <= 0L) {
            Empty(R.string.graph_activities_empty)
        } else {
            RingsAndNames(
                totals.map { (activity, given) ->
                    Named(activity.name, duration(given), given.toFloat() / whole, activityPaint(activity.id))
                },
            )
        }
    }
}

// Function that draws which apps the time was saved from, the most first.
@Composable
private fun AppsGraph(apps: List<Pair<String, Long>>, nameOf: (String) -> String) {
    val most = apps.maxOfOrNull { abs(it.second) } ?: 0L
    GraphBox(R.string.graph_apps, null) {
        if (most == 0L) {
            Empty(R.string.graph_empty)
        } else {
            for ((app, millis) in apps) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Figure(nameOf(app), signed(millis))
                    Level(
                        share = abs(millis).toFloat() / most,
                        paint = if (millis < 0L) overPaint() else MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

// Function that draws a usual day before the app against an average one now.
@Composable
private fun BeforeNowGraph(finished: List<DaySaved>) {
    val pair = SavedHistory.beforeAndNow(finished)
    val most = pair?.let { maxOf(it.first, it.second) } ?: 0L
    GraphBox(R.string.graph_before_now, null) {
        if (pair == null || most <= 0L) {
            Empty(R.string.graph_empty)
        } else {
            val (before, now) = pair
            RingsAndNames(
                listOf(
                    Named(stringResource(R.string.graph_before), duration(before), before.toFloat() / most, MaterialTheme.colorScheme.outline),
                    Named(stringResource(R.string.graph_now), duration(now), now.toFloat() / most, MaterialTheme.colorScheme.primary),
                ),
            )
        }
    }
}

// Function that draws the average saved on each day of the week.
@Composable
private fun WeekdaysGraph(finished: List<DaySaved>) {
    var picked by remember { mutableStateOf<Int?>(null) }
    val values = SavedHistory.weekdays(finished)
    val locale = Locale.getDefault()
    fun full(n: Int) = DayOfWeek.of(n + 1).getDisplayName(TextStyle.FULL, locale)
    // The best day, until another is asked about.
    val best = values.indices.filter { values[it] != null }.maxByOrNull { values[it]!! }
    val at = picked ?: best
    val caption = if (best == null || at == null) {
        null
    } else {
        stringResource(
            R.string.graph_by_day, full(at),
            values[at]?.let { signed(it) } ?: stringResource(R.string.graph_no_days),
        )
    }
    GraphBox(R.string.graph_weekdays, caption) {
        if (best == null) {
            Empty(R.string.graph_empty)
        } else {
            Columns(
                values = values,
                picked = picked,
                onPick = { picked = it },
                said = values.mapIndexedNotNull { n, v -> v?.let { "${full(n)}, ${signed(it)}" } }.joinToString(". "),
            )
            // The picture's own description already names the days in full.
            Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
                for (n in values.indices) {
                    Text(
                        DayOfWeek.of(n + 1).getDisplayName(TextStyle.NARROW, locale),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------
// What they share
// ---------------------------------------------------------------------------------------

// Function that puts a name over a graph, and under the name what is being read out.
@Composable
private fun GraphBox(title: Int, caption: String?, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        if (caption != null) {
            Text(
                caption,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        content()
    }
}

// One share of a whole: its name, its figure written out, the share, and its colour.
private data class Named(val name: String, val value: String, val share: Float, val paint: Color)

@Composable
private fun RingsAndNames(parts: List<Named>) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Rings(parts.map { it.share to it.paint })
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (part in parts) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Dot(part.paint)
                    Column {
                        Text(
                            part.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(part.value, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

// Function that draws the spot of colour beside a name.
@Composable
internal fun Dot(paint: Color) {
    Box(Modifier.size(width = 12.dp, height = 20.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(paint))
    }
}

// Function that writes the first and last day under a graph.
@Composable
private fun Ends(first: String, last: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        for (text in listOf(first, last).distinct()) {
            Text(
                text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Empty(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

// Function that writes a day without its year, in the phone's own order.
private fun write(day: LocalDate): String {
    val locale = Locale.getDefault()
    return day.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMd"), locale))
}

// Function that writes a length of time that may be below zero. Less than a minute over is
// written as none.
internal fun signed(millis: Long): String =
    (if (millis <= -60_000L) "−" else "") + duration(abs(millis))
