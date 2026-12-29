// Checks the blocking decision and the window and week arithmetic.
// Input  is none; each test builds its own clock in a fixed zone.
// Output is a pass or a failure per rule.
// Usage: run with `gradle :app:test`, or in CI on every push.
package com.animeshdali.appbudget.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class BudgetPolicyTest {

    // A fixed zone, so these tests do not depend on where the machine running them is.
    private val utc = TimeZone.getTimeZone("UTC")
    private val insta = "com.instagram.android"
    private val minute = 60_000L

    private val settings = BudgetSettings(
        watchedPackages = setOf(insta),
        dailyBudgetMillis = 30 * minute,
        weeklyBudgetMillis = 180 * minute,
        windowStartMinuteOfDay = 17 * 60,
        windowEndMinuteOfDay = 24 * 60,
    )

    // Function that builds a moment on a given date and clock time, in UTC.
    private fun at(year: Int, month: Int, day: Int, hour: Int, minuteOfHour: Int = 0): Long =
        Calendar.getInstance(utc).apply {
            clear()
            set(year, month - 1, day, hour, minuteOfHour, 0)
        }.timeInMillis

    @Test
    fun `before the window opens nothing is blocked however much was used`() {
        val fourPm = at(2026, 12, 28, 16, 30)
        val decision = BudgetPolicy.decide(settings, insta, 5 * 60 * minute, 5 * 60 * minute, fourPm, utc)
        assertFalse(decision.shouldBlock)
        assertEquals(BlockReason.OUTSIDE_WINDOW, decision.reason)
    }

    @Test
    fun `inside the window with time left nothing is blocked`() {
        val sixPm = at(2026, 12, 28, 18)
        val decision = BudgetPolicy.decide(settings, insta, 10 * minute, 10 * minute, sixPm, utc)
        assertFalse(decision.shouldBlock)
        assertEquals(BlockReason.WITHIN_BUDGET, decision.reason)
        assertEquals(20 * minute, decision.dailyRemainingMillis)
    }

    @Test
    fun `the daily limit blocks once it is spent`() {
        val sixPm = at(2026, 12, 28, 18)
        val decision = BudgetPolicy.decide(settings, insta, 30 * minute, 30 * minute, sixPm, utc)
        assertTrue(decision.shouldBlock)
        assertEquals(BlockReason.DAILY_EXHAUSTED, decision.reason)
        assertEquals(0L, decision.dailyRemainingMillis)
    }

    @Test
    fun `the weekly limit blocks even with daily time left`() {
        // This is the case the weekly limit exists for: a fresh day, but the week is gone.
        val sixPm = at(2026, 12, 28, 18)
        val decision = BudgetPolicy.decide(settings, insta, 0L, 180 * minute, sixPm, utc)
        assertTrue(decision.shouldBlock)
        assertEquals(BlockReason.WEEKLY_EXHAUSTED, decision.reason)
        assertEquals(30 * minute, decision.dailyRemainingMillis)
    }

    @Test
    fun `an app that is not watched is never blocked`() {
        val sixPm = at(2026, 12, 28, 18)
        val decision = BudgetPolicy.decide(settings, "com.google.android.apps.maps", 99 * minute, 99 * minute, sixPm, utc)
        assertFalse(decision.shouldBlock)
        assertEquals(BlockReason.NOT_WATCHED, decision.reason)
    }

    @Test
    fun `an empty screen is never blocked`() {
        val sixPm = at(2026, 12, 28, 18)
        assertFalse(BudgetPolicy.decide(settings, null, 99 * minute, 99 * minute, sixPm, utc).shouldBlock)
    }

    @Test
    fun `a budget of zero blocks the app outright inside the window`() {
        val zero = settings.copy(dailyBudgetMillis = 0L)
        val sixPm = at(2026, 12, 28, 18)
        assertTrue(BudgetPolicy.decide(zero, insta, 0L, 0L, sixPm, utc).shouldBlock)
    }

    @Test
    fun `a negative budget means no limit at all`() {
        val none = settings.copy(dailyBudgetMillis = -1L, weeklyBudgetMillis = -1L)
        val sixPm = at(2026, 12, 28, 18)
        val decision = BudgetPolicy.decide(none, insta, 99 * 60 * minute, 99 * 60 * minute, sixPm, utc)
        assertFalse(decision.shouldBlock)
        assertEquals(null, decision.dailyRemainingMillis)
    }

    @Test
    fun `the window includes its start minute and excludes its end`() {
        assertTrue(BudgetPolicy.isInsideWindow(settings, at(2026, 12, 28, 17, 0), utc))
        assertTrue(BudgetPolicy.isInsideWindow(settings, at(2026, 12, 28, 23, 59), utc))
        assertFalse(BudgetPolicy.isInsideWindow(settings, at(2026, 12, 28, 16, 59), utc))
    }

    @Test
    fun `the window start is today's five pm`() {
        val tenPm = at(2026, 12, 28, 22, 15)
        assertEquals(at(2026, 12, 28, 17, 0), BudgetPolicy.windowStartToday(settings, tenPm, utc))
    }

    @Test
    fun `the week starts on the most recent Monday midnight`() {
        // 2026-12-28 is a Monday, so a Wednesday that week must come back to it.
        val monday = at(2026, 12, 28, 12)
        assertEquals(
            Calendar.MONDAY,
            Calendar.getInstance(utc).apply { timeInMillis = monday }.get(Calendar.DAY_OF_WEEK),
        )
        val wednesday = at(2026, 12, 30, 19, 30)
        val weekStart = BudgetPolicy.weekStart(settings, wednesday, utc)
        assertEquals(at(2026, 12, 28, 0, 0), weekStart)
    }

    @Test
    fun `a Monday evening is already in its own week`() {
        val mondayEvening = at(2026, 12, 28, 19)
        assertEquals(at(2026, 12, 28, 0, 0), BudgetPolicy.weekStart(settings, mondayEvening, utc))
    }

    @Test
    fun `a Sunday belongs to the week that started the Monday before`() {
        // 2027-01-03 is the Sunday after Monday 2026-12-28.
        val sunday = at(2027, 1, 3, 20)
        assertEquals(
            Calendar.SUNDAY,
            Calendar.getInstance(utc).apply { timeInMillis = sunday }.get(Calendar.DAY_OF_WEEK),
        )
        assertEquals(at(2026, 12, 28, 0, 0), BudgetPolicy.weekStart(settings, sunday, utc))
    }

    @Test
    fun `a window that ends before it starts is refused`() {
        try {
            BudgetSettings(windowStartMinuteOfDay = 20 * 60, windowEndMinuteOfDay = 10 * 60)
            throw AssertionError("a backwards window should have been refused")
        } catch (e: IllegalArgumentException) {
            // Expected.
        }
    }
}
