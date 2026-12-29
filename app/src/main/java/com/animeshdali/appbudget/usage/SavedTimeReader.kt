// Gathers what SavedTime needs from the phone, and keeps the running total.
// Input  is the app context, the store, and today's status.
// Output is one report for the screen to show.
//
// Usage: called from BudgetScreen.kt, away from the main thread, because the first time it
// reads about a week of the phone's log.
package com.animeshdali.appbudget.usage

import android.content.Context
import com.animeshdali.appbudget.data.Prefs
import java.util.TimeZone
import java.util.concurrent.TimeUnit

// What there is to say about time saved.
// Variables:
// savedMillis is the total, today so far included, or null when there is nothing to compare
//   with. It is below zero when more has been used than was usual.
// sinceMillis is the day it is counted from.
// days is how many finished days are in it.
// usualMillis is a usual day's use of these apps in these hours, before the app.
// averageMillis is the average since, over the finished days, or null when there are none.
data class SavedReport(
    val savedMillis: Long?,
    val sinceMillis: Long,
    val days: Int,
    val usualMillis: Long,
    val averageMillis: Long?,
)

object SavedTimeReader {

    // How far back to look for what was usual. Android keeps rather less than this.
    private const val LOOK_BACK_DAYS = 14L

    // How long before the hours begin to read from, so that a stretch already running is seen.
    private val LOOKBACK_MILLIS = TimeUnit.HOURS.toMillis(8)

    // Function that brings the total up to date and reports it.
    // Variables:
    // context is any context, and prefs the store.
    // status is where today stands.
    // running says whether the limits are on.
    // nowMillis is the current time.
    // Returns the report.
    fun read(
        context: Context,
        prefs: Prefs,
        status: BudgetStatus,
        running: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
    ): SavedReport {
        val zone = TimeZone.getDefault()
        val today = DailyLedger.dateKey(nowMillis, zone)
        val ledger = prefs.loadDailyTotals()

        // Step 1: the first day with the app, which is the oldest there is any record of.
        val since = prefs.startedOn() ?: (ledger.keys.minOrNull()?.takeIf { it < today } ?: today)
            .also { prefs.setStartedOn(it) }
        val sinceMillis = SavedTime.midnight(since, zone)

        // Step 2: what was usual before that, learned once.
        val usual = prefs.usualUse()?.let { SavedTime.read(it) } ?: SavedTime.learn(
            UsageEventReader.read(context, sinceMillis - TimeUnit.DAYS.toMillis(LOOK_BACK_DAYS), sinceMillis),
            sinceMillis,
            zone,
        )?.also { prefs.setUsualUse(SavedTime.write(it)) }
        if (usual == null) return SavedReport(null, sinceMillis, 0, 0L, null)

        // Step 3: the days that have finished since the last look.
        val settings = status.settings
        fun usualBy(minute: Int) = SavedTime.expected(
            usual, settings.watchedPackages, settings.windowStartMinuteOfDay,
            minOf(minute, settings.windowEndMinuteOfDay),
        )
        val before = prefs.savedSoFar()
        val total = SavedTime.settle(before, SavedTime.daysBetween(since, today, zone), usualBy(24 * 60)) { day ->
            // No record means the limits were not on. Where there is one, the phone's own log
            // is better if it still goes back that far: the record stops short if the phone
            // stopped the app that evening, and would make the day look better than it was.
            ledger[day]?.let { recorded -> usedOn(context, settings, day, zone) ?: recorded }
        }
        if (total != before) prefs.setSavedSoFar(total)

        // Step 4: today, up to this moment.
        val minute = ((nowMillis - SavedTime.midnight(today, zone)) / 60_000L).toInt()
        val soFarToday = if (running) usualBy(minute) - status.todayUsedMillis else 0L

        return SavedReport(
            savedMillis = total.savedMillis + soFarToday,
            sinceMillis = sinceMillis,
            days = total.days,
            usualMillis = usualBy(24 * 60),
            averageMillis = if (total.days > 0) total.usedMillis / total.days else null,
        )
    }

    // Function that measures a finished day from the phone's log.
    // Returns its use inside the hours, or null when the log does not go back that far.
    private fun usedOn(context: Context, settings: BudgetSettings, day: String, zone: TimeZone): Long? {
        val midnight = SavedTime.midnight(day, zone)
        val start = midnight + TimeUnit.MINUTES.toMillis(settings.windowStartMinuteOfDay.toLong())
        val end = midnight + TimeUnit.MINUTES.toMillis(settings.windowEndMinuteOfDay.toLong())
        val events = UsageEventReader.read(context, start - LOOKBACK_MILLIS, end)
        if (events.isEmpty() || events.first().timestampMillis > start) return null
        // Something still on screen as the hours end was on screen up to then.
        return UsageCalculator.snapshot(events, settings.watchedPackages, start, end, screenIsOn = true).usedMillis
    }
}
