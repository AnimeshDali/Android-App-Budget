// Works out what the graphs of saved time show.
// Input  is the time saved on each day.
// Output is a bar for each day or run of days, averages, and totals.
//
// This file holds no Android classes, so every rule is unit tested on the JVM.
package com.animeshdali.appbudget.usage

import java.time.LocalDate
import java.time.temporal.ChronoUnit

// One day with the limits on.
// Variables:
// day is the day, as a date key.
// usedMillis is the use of the blocked apps inside the hours.
// savedMillis is how far under the usual that was, and is below zero for a day over it.
// byApp is the same for each app, and is empty when the phone no longer had the detail.
data class DaySaved(
    val day: String,
    val usedMillis: Long,
    val savedMillis: Long,
    val byApp: Map<String, Long> = emptyMap(),
)

// How far back the graphs look. days is null for as far as there is.
enum class Span(val days: Int?) { WEEK(7), MONTH(30), ALL(null) }

// One bar: the days it covers, and the time saved over them, or null when the limits were not
// on for any of them.
data class Bar(val from: LocalDate, val until: LocalDate, val savedMillis: Long?)

// The graphs there are, in the order they start in.
enum class Graph { TOTAL, DAYS, ACTIVITIES, APPS, BEFORE_NOW, WEEKDAYS }

data class GraphChoice(val graph: Graph, val shown: Boolean = true)

object SavedHistory {

    // The most bars that can be told apart across a phone.
    private const val MOST_BARS = 31

    // How many days a bar can cover: a day, a week, four weeks, a quarter, a year.
    private val WIDTHS = listOf(1, 7, 28, 91, 364)

    // Function that gives the first day the graphs look at.
    // Variables:
    // today is today, and since the first day with the app.
    fun firstDay(span: Span, since: LocalDate, today: LocalDate): LocalDate =
        span.days?.let { today.minusDays(it - 1L) } ?: minOf(since, today)

    // Function that keeps the days from one on.
    fun from(days: List<DaySaved>, first: LocalDate): List<DaySaved> = days.filter { it.day >= first.toString() }

    // Function that shares the days out among bars.
    // Variables:
    // days is each day's saving.
    // first and today are the ends of the graph.
    // Returns the bars, oldest first. The last always ends today.
    fun bars(days: List<DaySaved>, first: LocalDate, today: LocalDate): List<Bar> {
        val count = ChronoUnit.DAYS.between(first, today) + 1L
        // GUARD: a clock put back can leave the first day after today.
        if (count < 1L) return emptyList()
        val width = WIDTHS.firstOrNull { (count + it - 1) / it <= MOST_BARS } ?: ((count + MOST_BARS - 1) / MOST_BARS).toInt()
        val byDay = days.associate { it.day to it.savedMillis }
        val out = ArrayList<Bar>()
        var until = today
        while (until >= first) {
            val from = maxOf(first, until.minusDays(width - 1L))
            var total: Long? = null
            var day = from
            while (day <= until) {
                byDay[day.toString()]?.let { total = (total ?: 0L) + it }
                day = day.plusDays(1L)
            }
            out.add(Bar(from, until, total))
            until = from.minusDays(1L)
        }
        return out.reversed()
    }

    // Function that adds the bars up as they go.
    // Variables:
    // before is what had been saved before the first of them.
    // Returns the running total, starting with before, so there is one more than there are bars.
    fun running(bars: List<Bar>, before: Long): List<Long> =
        bars.runningFold(before) { total, bar -> total + (bar.savedMillis ?: 0L) }

    // Function that averages the time saved on each day of the week.
    // Returns seven figures, Monday first, null for a day of the week there is nothing for.
    fun weekdays(days: List<DaySaved>): List<Long?> {
        val sorted = days.groupBy { LocalDate.parse(it.day).dayOfWeek.value }
        return (1..7).map { n -> sorted[n]?.let { those -> those.sumOf { it.savedMillis } / those.size } }
    }

    // Function that adds up the time saved from each app, the most first.
    fun apps(days: List<DaySaved>): List<Pair<String, Long>> {
        val out = HashMap<String, Long>()
        for (day in days) for ((name, saved) in day.byApp) out[name] = (out[name] ?: 0L) + saved
        return out.entries.map { it.key to it.value }.sortedWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { it.first })
    }

    // Function that averages a day's use before the app and a day's use now.
    // Returns the two, or null when there are no days to go by.
    fun beforeAndNow(days: List<DaySaved>): Pair<Long, Long>? {
        if (days.isEmpty()) return null
        val used = days.sumOf { it.usedMillis }
        return (used + days.sumOf { it.savedMillis }) / days.size to used / days.size
    }

    // Function that writes which graphs are shown, and in what order, as one line.
    fun writeChoice(choice: List<GraphChoice>): String =
        choice.joinToString(",") { (if (it.shown) "" else "-") + it.graph.name }

    // Function that reads that line back. A graph it does not mention goes at the end, shown, so
    // that one added by a later version is not missed.
    fun readChoice(line: String?): List<GraphChoice> {
        val named = line.orEmpty().split(",").mapNotNull { word ->
            Graph.entries.firstOrNull { it.name == word.removePrefix("-") }?.let { GraphChoice(it, !word.startsWith("-")) }
        }.distinctBy { it.graph }
        return named + Graph.entries.filter { graph -> named.none { it.graph == graph } }.map { GraphChoice(it) }
    }

    // Function that moves a graph one place up.
    fun moveUp(choice: List<GraphChoice>, graph: Graph): List<GraphChoice> {
        val at = choice.indexOfFirst { it.graph == graph }
        if (at < 1) return choice
        return choice.toMutableList().apply { add(at - 1, removeAt(at)) }
    }
}
