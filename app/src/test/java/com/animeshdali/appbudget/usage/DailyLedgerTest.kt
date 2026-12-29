// Checks the per-day record that the weekly total is built from.
// Input  is none; each test builds its own clock in a fixed zone.
// Output is a pass or a failure per rule.
// Usage: run with `gradle :app:test`, or in CI on every push.
package com.animeshdali.appbudget.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class DailyLedgerTest {

    private val utc = TimeZone.getTimeZone("UTC")
    private val minute = 60_000L

    private fun at(year: Int, month: Int, day: Int, hour: Int, minuteOfHour: Int = 0): Long =
        Calendar.getInstance(utc).apply {
            clear()
            set(year, month - 1, day, hour, minuteOfHour, 0)
        }.timeInMillis

    @Test
    fun `a date key is the plain local date`() {
        assertEquals("2026-12-28", DailyLedger.dateKey(at(2026, 12, 28, 23, 59), utc))
        assertEquals("2027-01-03", DailyLedger.dateKey(at(2027, 1, 3, 0, 1), utc))
    }

    @Test
    fun `the week so far lists every day up to and including today`() {
        val weekStart = at(2026, 12, 28, 0)
        val wednesday = at(2026, 12, 30, 19)
        val keys = DailyLedger.datesInWeekSoFar(weekStart, wednesday, utc)
        assertEquals(listOf("2026-12-28", "2026-12-29", "2026-12-30"), keys)
    }

    @Test
    fun `on the first day of the week only that day is listed`() {
        val weekStart = at(2026, 12, 28, 0)
        val keys = DailyLedger.datesInWeekSoFar(weekStart, at(2026, 12, 28, 18), utc)
        assertEquals(listOf("2026-12-28"), keys)
    }

    @Test
    fun `the week adds the stored days to today's live figure`() {
        val weekStart = at(2026, 12, 28, 0)
        val wednesday = at(2026, 12, 30, 19)
        val stored = mapOf(
            "2026-12-28" to 20 * minute,
            "2026-12-29" to 25 * minute,
            // Today's stored figure is deliberately stale and must be ignored in favour of
            // the live one, which is the whole reason today is handled separately.
            "2026-12-30" to 1 * minute,
        )
        val tally = DailyLedger.tally(stored, 10 * minute, weekStart, wednesday, utc)
        assertEquals(55 * minute, tally.totalMillis)
        assertTrue(tally.daysWithNoRecord.isEmpty())
    }

    @Test
    fun `days with no record are reported rather than counted as zero`() {
        // A day the app was not running leaves a gap. The total is then a floor, and the
        // user is told so rather than being given a figure that is too generous.
        val weekStart = at(2026, 12, 28, 0)
        val wednesday = at(2026, 12, 30, 19)
        val stored = mapOf("2026-12-28" to 20 * minute)
        val tally = DailyLedger.tally(stored, 10 * minute, weekStart, wednesday, utc)
        assertEquals(30 * minute, tally.totalMillis)
        assertEquals(listOf("2026-12-29"), tally.daysWithNoRecord)
    }

    @Test
    fun `a stored negative figure cannot shrink the week`() {
        val weekStart = at(2026, 12, 28, 0)
        val tuesday = at(2026, 12, 29, 19)
        val stored = mapOf("2026-12-28" to -500L)
        val tally = DailyLedger.tally(stored, 10 * minute, weekStart, tuesday, utc)
        assertEquals(10 * minute, tally.totalMillis)
    }

    @Test
    fun `a week that starts in the future is refused`() {
        try {
            DailyLedger.datesInWeekSoFar(at(2027, 1, 1, 0), at(2026, 12, 28, 0), utc)
            throw AssertionError("a future week start should have been refused")
        } catch (e: IllegalArgumentException) {
            // Expected.
        }
    }
}
