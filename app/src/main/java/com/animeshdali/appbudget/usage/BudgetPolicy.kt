// Decides whether a watched app may be on screen, and what the settings lock allows.
// Input  is the current budgets, how much has been used, and the clock.
// Output is a decision, and for the lock, whether a proposed settings change is allowed.
// Like UsageCalculator this file holds no Android classes, so every rule is unit tested.
package com.animeshdali.appbudget.usage

import java.util.Calendar
import java.util.TimeZone

// The limits the user has committed to.
// Variables:
// watchedPackages is the set of apps being limited.
// dailyBudgetMillis is the allowance per day inside the window; 0 means blocked outright,
//   and a negative value means no daily limit.
// weeklyBudgetMillis is the allowance per week inside the window, same conventions.
// windowStartMinuteOfDay is when the window opens, in minutes from midnight (17:00 = 1020).
// windowEndMinuteOfDay is when it closes; 1440 means midnight at the end of the day.
// weekStartsOnMonday picks which day a week rolls over on.
// lockedUntilMillis is when the settings lock expires; 0 means not locked.
data class BudgetSettings(
    val watchedPackages: Set<String> = emptySet(),
    val dailyBudgetMillis: Long = 30 * 60 * 1000L,
    val weeklyBudgetMillis: Long = -1L,
    val windowStartMinuteOfDay: Int = 17 * 60,
    val windowEndMinuteOfDay: Int = 24 * 60,
    val weekStartsOnMonday: Boolean = true,
    val lockedUntilMillis: Long = 0L,
) {
    // GUARD: nonsensical windows would silently never block anything.
    init {
        require(windowStartMinuteOfDay in 0..1440) { "window start out of range" }
        require(windowEndMinuteOfDay in 0..1440) { "window end out of range" }
        require(windowEndMinuteOfDay > windowStartMinuteOfDay) {
            "window must end after it starts; got $windowStartMinuteOfDay to $windowEndMinuteOfDay"
        }
    }

    val hasDailyLimit: Boolean get() = dailyBudgetMillis >= 0
    val hasWeeklyLimit: Boolean get() = weeklyBudgetMillis >= 0
    fun isLockedAt(nowMillis: Long): Boolean = nowMillis < lockedUntilMillis
}

// Why a watched app is or is not being blocked.
enum class BlockReason {
    NOT_WATCHED,        // the app on screen is not one of the watched ones
    OUTSIDE_WINDOW,     // the limits do not apply at this time of day
    WITHIN_BUDGET,      // watched, in the window, and there is time left
    DAILY_EXHAUSTED,    // the day's allowance is gone
    WEEKLY_EXHAUSTED,   // the week's allowance is gone
}

// The decision for this moment.
// Variables:
// shouldBlock says whether the blocking screen belongs over the app right now.
// reason says why.
// dailyRemainingMillis and weeklyRemainingMillis are what is left, or null where no limit is set.
data class BlockDecision(
    val shouldBlock: Boolean,
    val reason: BlockReason,
    val dailyRemainingMillis: Long?,
    val weeklyRemainingMillis: Long?,
)

object BudgetPolicy {

    // Function that decides whether to block the app currently on screen.
    // The stricter of the two budgets wins, so a weekly limit can stop an app that still
    // has daily time left and the other way round.
    // Variables:
    // settings is the committed configuration.
    // currentPackage is the app on screen now, or null.
    // dailyUsedMillis is in-window use so far today.
    // weeklyUsedMillis is in-window use so far this week, today included.
    // nowMillis is the current time.
    // timeZone is the zone the window's clock times are read in.
    // Returns the decision.
    fun decide(
        settings: BudgetSettings,
        currentPackage: String?,
        dailyUsedMillis: Long,
        weeklyUsedMillis: Long,
        nowMillis: Long,
        timeZone: TimeZone,
    ): BlockDecision {
        val dailyRemaining =
            if (settings.hasDailyLimit) maxOf(0L, settings.dailyBudgetMillis - dailyUsedMillis) else null
        val weeklyRemaining =
            if (settings.hasWeeklyLimit) maxOf(0L, settings.weeklyBudgetMillis - weeklyUsedMillis) else null

        // Step 1: An app that is not watched is never blocked.
        if (currentPackage == null || currentPackage !in settings.watchedPackages) {
            return BlockDecision(false, BlockReason.NOT_WATCHED, dailyRemaining, weeklyRemaining)
        }

        // Step 2: Outside the window the limits do not apply at all.
        if (!isInsideWindow(settings, nowMillis, timeZone)) {
            return BlockDecision(false, BlockReason.OUTSIDE_WINDOW, dailyRemaining, weeklyRemaining)
        }

        // Step 3: Block once either allowance is gone. The weekly one is reported first
        // because it is the harder of the two to get back.
        if (weeklyRemaining != null && weeklyRemaining <= 0L) {
            return BlockDecision(true, BlockReason.WEEKLY_EXHAUSTED, dailyRemaining, weeklyRemaining)
        }
        if (dailyRemaining != null && dailyRemaining <= 0L) {
            return BlockDecision(true, BlockReason.DAILY_EXHAUSTED, dailyRemaining, weeklyRemaining)
        }

        return BlockDecision(false, BlockReason.WITHIN_BUDGET, dailyRemaining, weeklyRemaining)
    }

    // Function that says whether the clock is inside the budget window.
    // Variables:
    // settings holds the window's start and end, in minutes from midnight.
    // nowMillis is the current time.
    // timeZone is the zone to read the clock in.
    // Returns true when the limits apply.
    fun isInsideWindow(settings: BudgetSettings, nowMillis: Long, timeZone: TimeZone): Boolean {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return minuteOfDay >= settings.windowStartMinuteOfDay &&
            minuteOfDay < settings.windowEndMinuteOfDay
    }

    // Function that gives the millisecond at which today's window opened. Used as the point
    // to count today's usage from. Before the window opens this is still today's opening
    // time, which lies in the future, so callers should check isInsideWindow first.
    // Variables:
    // settings holds the window's start.
    // nowMillis is the current time.
    // timeZone is the zone to read the clock in.
    // Returns the window's opening time today, in milliseconds.
    fun windowStartToday(settings: BudgetSettings, nowMillis: Long, timeZone: TimeZone): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, settings.windowStartMinuteOfDay / 60)
            set(Calendar.MINUTE, settings.windowStartMinuteOfDay % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    // Function that gives the first millisecond of the current week, for the weekly total.
    // Variables:
    // settings says which day the week starts on.
    // nowMillis is the current time.
    // timeZone is the zone to read the clock in.
    // Returns midnight at the start of the week.
    fun weekStart(settings: BudgetSettings, nowMillis: Long, timeZone: TimeZone): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val firstDay = if (settings.weekStartsOnMonday) Calendar.MONDAY else Calendar.SUNDAY
        // Step back day by day until the week's first day is reached. At most six steps,
        // and stepping by field keeps daylight-saving changes correct.
        var guard = 0
        while (cal.get(Calendar.DAY_OF_WEEK) != firstDay) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
            guard += 1
            check(guard <= 7) { "could not find the start of the week" }
        }
        return cal.timeInMillis
    }
}
