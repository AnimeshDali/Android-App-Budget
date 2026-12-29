// Adds up a week of watched-app use from a stored record of each day's total.
// Input  is the stored per-day totals and today's freshly measured total.
// Output is the week's total, and which days of the week have no record.
// Why this file exists: Android keeps its usage-event log for only a few days, so a week's
// total cannot be recomputed from events. Each day's total is written down as it is
// measured, and the week is the sum of those records plus today.
// This file holds no Android classes, so every rule is unit tested on the JVM.
package com.animeshdali.appbudget.usage

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

// The week's standing.
// Variables:
// totalMillis is the week's use, today included.
// daysWithNoRecord lists dates in the week the app has no figure for, so the total is
//   known to be at least this much rather than exactly this much.
data class WeeklyTally(
    val totalMillis: Long,
    val daysWithNoRecord: List<String>,
)

object DailyLedger {

    // Function that writes a date as the key the ledger stores it under.
    // A plain yyyy-MM-dd in the phone's own zone, so the record follows local midnights.
    // Variables:
    // millis is any moment on the day wanted.
    // timeZone is the zone to read the date in.
    // Returns the key, for example 2026-12-28.
    fun dateKey(millis: Long, timeZone: TimeZone): String {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = millis }
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
        )
    }

    // Function that lists every date key from the start of the week up to and including today.
    // Variables:
    // weekStartMillis is midnight at the start of the week.
    // nowMillis is the current time.
    // timeZone is the zone to read dates in.
    // Returns the keys, oldest first.
    fun datesInWeekSoFar(weekStartMillis: Long, nowMillis: Long, timeZone: TimeZone): List<String> {
        // GUARD: a week start after now would loop forever below.
        require(weekStartMillis <= nowMillis) { "the week cannot start in the future" }

        val keys = mutableListOf<String>()
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = weekStartMillis }
        val todayKey = dateKey(nowMillis, timeZone)
        var guard = 0
        while (true) {
            val key = dateKey(cal.timeInMillis, timeZone)
            keys.add(key)
            if (key == todayKey) break
            cal.add(Calendar.DAY_OF_YEAR, 1)
            guard += 1
            // GUARD: a week is seven days, so eight steps means something is wrong with the
            // clock or the zone rather than with the data.
            check(guard <= 8) { "walked past the end of the week looking for today" }
        }
        return keys
    }

    // Function that adds up the week.
    // Today's figure comes from the live measurement rather than the stored record, because
    // the stored one is only as fresh as the last time the service wrote it.
    // Variables:
    // storedTotals maps a date key to that day's measured use in milliseconds.
    // todayLiveMillis is today's use as just measured from the event log.
    // weekStartMillis is midnight at the start of the week.
    // nowMillis is the current time.
    // timeZone is the zone to read dates in.
    // Returns the week's total and the days with no record.
    fun tally(
        storedTotals: Map<String, Long>,
        todayLiveMillis: Long,
        weekStartMillis: Long,
        nowMillis: Long,
        timeZone: TimeZone,
    ): WeeklyTally {
        val todayKey = dateKey(nowMillis, timeZone)
        val keys = datesInWeekSoFar(weekStartMillis, nowMillis, timeZone)

        var total = 0L
        val missing = mutableListOf<String>()

        // Step 1: Add each earlier day from its record, noting the ones with none.
        for (key in keys) {
            if (key == todayKey) continue
            val stored = storedTotals[key]
            if (stored == null) {
                missing.add(key)
            } else {
                // GUARD: a negative stored value would quietly shrink the week's total.
                total += maxOf(0L, stored)
            }
        }

        // Step 2: Add today from the live figure.
        total += maxOf(0L, todayLiveMillis)

        return WeeklyTally(totalMillis = total, daysWithNoRecord = missing)
    }
}
