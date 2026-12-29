// Works out how much time has been saved, against how the phone was used before the app.
// Input  is the screen events from the days before the app was started, and each day's use
//        since.
// Output is what is usual for a set of apps and hours, and the running total saved.
//
// What is usual is learned once, for every app and every hour of the day, and then kept.
// That way the comparison still holds when the apps or the hours are changed later: it is
// always the same apps in the same hours, before and after.
//
// Time saved is what would have been usual less what was used. A day over the usual takes
// away from the total rather than being left out, or the figure would only ever flatter.
//
// This file holds no Android classes, so every rule is unit tested on the JVM.
package com.animeshdali.appbudget.usage

import java.util.Calendar
import java.util.TimeZone

// How the phone was used before the app.
// Variables:
// days is how many days it was learned from.
// perHour gives, for each app, its average use in each of the day's 24 hours, in milliseconds.
data class UsualUse(val days: Int, val perHour: Map<String, List<Long>>)

// The running total over the days that are finished.
// Variables:
// through is the last day that has been looked at, as a date key, or null for none.
// savedMillis is the total saved, which is below zero when more was used than was usual.
// usedMillis is the use on those days, and days is how many were counted.
data class SavedSoFar(
    val through: String? = null,
    val savedMillis: Long = 0L,
    val usedMillis: Long = 0L,
    val days: Int = 0,
)

object SavedTime {

    // The fewest whole days worth calling usual. One day may have been any sort of day.
    const val LEAST_DAYS = 2

    private const val HOUR = 3_600_000L

    // Function that learns what is usual.
    // Variables:
    // events is the event log from before the app was started, sorted oldest first.
    // untilMillis is midnight at the start of the first day with the app.
    // timeZone is the zone hours are read in.
    // Returns what is usual, or null when there are too few days to say.
    fun learn(events: List<ScreenEvent>, untilMillis: Long, timeZone: TimeZone): UsualUse? {
        val before = events.filter { it.timestampMillis < untilMillis }
        if (before.isEmpty()) return null

        // Step 1: the days there is a record of. The oldest is left out, because the phone
        // throws its log away from the far end and that day is likely to be half gone.
        val days = before.map { DailyLedger.dateKey(it.timestampMillis, timeZone) }.distinct().sorted().drop(1).toSet()
        if (days.size < LEAST_DAYS) return null

        // Step 2: share each stretch of use out among the hours it covers.
        val totals = HashMap<String, LongArray>()
        val cal = Calendar.getInstance(timeZone)
        for (stretch in UsageCalculator.intervalsFrom(before, untilMillis, screenIsOn = false)) {
            var at = stretch.startMillis
            while (at < stretch.endMillis) {
                cal.timeInMillis = at
                val hour = cal.get(Calendar.HOUR_OF_DAY)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                cal.add(Calendar.HOUR_OF_DAY, 1)
                // GUARD: when the clocks change, the next hour can come out no later than
                // this moment, which would loop for ever.
                val next = minOf(stretch.endMillis, maxOf(cal.timeInMillis, at + 1L))
                if (DailyLedger.dateKey(at, timeZone) in days) {
                    totals.getOrPut(stretch.packageName) { LongArray(24) }[hour] += next - at
                }
                at = next
            }
        }

        // Step 3: average over the days, including those an app was not opened on.
        return UsualUse(days.size, totals.mapValues { (_, hours) -> hours.map { it / days.size } })
    }

    // Function that gives the usual use of some apps between two times of day.
    // Variables:
    // usual is what was learned.
    // packages is the apps.
    // fromMinute and untilMinute are the times, in minutes from midnight.
    // Returns the use, in milliseconds.
    fun expected(usual: UsualUse, packages: Set<String>, fromMinute: Int, untilMinute: Int): Long {
        var total = 0L
        for ((name, hours) in usual.perHour) {
            if (name !in packages) continue
            for (hour in 0 until 24) {
                val inside = minOf(untilMinute, (hour + 1) * 60) - maxOf(fromMinute, hour * 60)
                if (inside > 0) total += hours[hour] * inside / 60
            }
        }
        return total
    }

    // Function that adds finished days to the running total.
    // Variables:
    // soFar is the total up to now.
    // days is the finished days since then, as date keys, oldest first.
    // usualMillis is what a whole day would usually come to.
    // usedOn gives a day's use, or null when the limits were not on that day, in which case it
    //   is not the app's to take credit for and is left out.
    // Returns the new total.
    fun settle(soFar: SavedSoFar, days: List<String>, usualMillis: Long, usedOn: (String) -> Long?): SavedSoFar {
        var out = soFar
        for (day in days) {
            // GUARD: a day already counted must not be counted again.
            if (out.through != null && day <= out.through!!) continue
            val used = usedOn(day)
            out = if (used == null) {
                out.copy(through = day)
            } else {
                SavedSoFar(day, out.savedMillis + usualMillis - used, out.usedMillis + used, out.days + 1)
            }
        }
        return out
    }

    // Function that lists the days from one up to but not including another.
    // Variables:
    // fromKey and untilKey are date keys.
    // timeZone is the zone they are in.
    // Returns the keys, oldest first, and none when the first is not before the second.
    fun daysBetween(fromKey: String, untilKey: String, timeZone: TimeZone): List<String> {
        val out = ArrayList<String>()
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = midnight(fromKey, timeZone) }
        while (true) {
            // Read at noon, so that a day an hour short or long is still that day.
            val key = DailyLedger.dateKey(cal.timeInMillis + 12 * HOUR, timeZone)
            // GUARD: ten years of days means a clock set wrong, not ten years of use.
            if (key >= untilKey || out.size > 3_660) return out
            out.add(key)
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
    }

    // Function that gives the first moment of a day.
    fun midnight(key: String, timeZone: TimeZone): Long {
        val (year, month, day) = key.split("-").map { it.toInt() }
        return Calendar.getInstance(timeZone).apply {
            clear()
            set(year, month - 1, day)
        }.timeInMillis
    }

    // Function that writes what is usual as one line, to be stored. Whole seconds are plenty.
    fun write(usual: UsualUse): String =
        usual.days.toString() + usual.perHour.entries.sortedBy { it.key }.joinToString("") { (name, hours) ->
            ";" + name + "=" + hours.joinToString(",") { (it / 1000L).toString() }
        }

    // Function that reads that line back.
    // Returns what is usual, or null when the line is not one that write made.
    fun read(line: String): UsualUse? {
        val parts = line.split(";")
        val days = parts[0].toIntOrNull()?.takeIf { it > 0 } ?: return null
        val perHour = parts.drop(1).associate { part ->
            val name = part.substringBefore("=")
            val hours = part.substringAfter("=", "").split(",").map { (it.toLongOrNull() ?: return null) * 1000L }
            if (hours.size != 24) return null
            name to hours
        }
        return UsualUse(days, perHour)
    }
}
