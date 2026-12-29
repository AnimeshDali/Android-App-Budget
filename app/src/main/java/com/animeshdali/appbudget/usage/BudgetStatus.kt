// Measures where things stand right now: today's use, the week's use, and the decision.
// Input  is the app context and the committed settings.
// Output is one status object.
// The service and the screen both call this, so there is only one copy of the measurement
// and the two can never disagree about how much time is left.
package com.animeshdali.appbudget.usage

import android.content.Context
import android.os.PowerManager
import com.animeshdali.appbudget.data.Prefs
import java.util.TimeZone
import java.util.concurrent.TimeUnit

// Where things stand.
// Variables:
// settings is the configuration the figures were measured against.
// todayUsedMillis is in-window use so far today.
// weekUsedMillis is in-window use so far this week, today included.
// daysWithNoRecord lists days of this week the app has no figure for.
// currentPackage is the app on screen now, or null.
// decision is whether to block, and why.
// insideWindow says whether the limits apply at this moment.
data class BudgetStatus(
    val settings: BudgetSettings,
    val todayUsedMillis: Long,
    val weekUsedMillis: Long,
    val daysWithNoRecord: List<String>,
    val currentPackage: String?,
    val decision: BlockDecision,
    val insideWindow: Boolean,
)

object BudgetStatusReader {

    // How far before the window to read events, so a session already running when the
    // window opens is counted from the opening rather than missed.
    private val LOOKBACK_MILLIS = TimeUnit.HOURS.toMillis(8)

    // Function that measures the current state and decides.
    // Variables:
    // context is any context.
    // prefs is the settings and ledger store.
    // nowMillis is the current time.
    // writeLedger says whether to record today's figure. The service passes true; the screen
    //   passes false, so that merely looking at the app never changes what is stored.
    // Returns the status.
    fun read(
        context: Context,
        prefs: Prefs,
        nowMillis: Long = System.currentTimeMillis(),
        writeLedger: Boolean = false,
    ): BudgetStatus {
        val settings = prefs.loadSettings()
        val zone = TimeZone.getDefault()

        // Step 1: Measure today's in-window use from the event log.
        val windowStart = BudgetPolicy.windowStartToday(settings, nowMillis, zone)
        val readFrom = windowStart - LOOKBACK_MILLIS
        val events = if (nowMillis >= readFrom) {
            UsageEventReader.read(context, readFrom, nowMillis)
        } else {
            emptyList()
        }
        val snapshot = UsageCalculator.snapshot(
            events = events,
            watchedPackages = settings.watchedPackages,
            windowStartMillis = windowStart,
            nowMillis = nowMillis,
            screenIsOn = isScreenOn(context),
            windowEndMillis = windowStart + TimeUnit.MINUTES.toMillis(
                (settings.windowEndMinuteOfDay - settings.windowStartMinuteOfDay).toLong(),
            ),
        )

        // Step 2: Record today's figure, which is what next week's totals are built from.
        val todayKey = DailyLedger.dateKey(nowMillis, zone)
        if (writeLedger) {
            prefs.putDailyTotal(todayKey, snapshot.usedMillis)
        }

        // Step 3: Add up the week from the ledger plus today's live figure.
        val weekStart = BudgetPolicy.weekStart(settings, nowMillis, zone)
        val tally = DailyLedger.tally(
            storedTotals = prefs.loadDailyTotals(),
            todayLiveMillis = snapshot.usedMillis,
            weekStartMillis = weekStart,
            nowMillis = nowMillis,
            timeZone = zone,
        )

        // Step 4: Decide.
        val decision = BudgetPolicy.decide(
            settings = settings,
            currentPackage = snapshot.currentPackage,
            dailyUsedMillis = snapshot.usedMillis,
            weeklyUsedMillis = tally.totalMillis,
            nowMillis = nowMillis,
            timeZone = zone,
        )

        return BudgetStatus(
            settings = settings,
            todayUsedMillis = snapshot.usedMillis,
            weekUsedMillis = tally.totalMillis,
            daysWithNoRecord = tally.daysWithNoRecord,
            currentPackage = snapshot.currentPackage,
            decision = decision,
            insideWindow = BudgetPolicy.isInsideWindow(settings, nowMillis, zone),
        )
    }

    // Function that reports whether the screen is on, so that time with the phone in a
    // pocket is not counted as use.
    // Variables:
    // context is any context.
    // Returns true when the screen is on.
    private fun isScreenOn(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isInteractive
    }
}
