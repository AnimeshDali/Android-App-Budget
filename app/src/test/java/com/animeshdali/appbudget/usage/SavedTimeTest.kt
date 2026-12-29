// Checks the arithmetic of time saved, and that time after the hours end is not counted.
// Input  is fabricated days of use, written out below.
// Output is a pass or a failure per case.
//
// Usage: gradle :app:test
package com.animeshdali.appbudget.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.TimeZone

class SavedTimeTest {

    private val zone = TimeZone.getTimeZone("America/Chicago")
    private val minute = 60_000L
    private val hour = 60 * minute

    private fun at(day: String, h: Int, m: Int = 0) = SavedTime.midnight(day, zone) + h * hour + m * minute

    // Function that makes one stretch of use, as the phone would log it.
    private fun use(app: String, day: String, h: Int, m: Int, minutes: Int) = listOf(
        ScreenEvent(at(day, h, m), EventType.ACTIVITY_RESUMED, app),
        ScreenEvent(at(day, h, m) + minutes * minute, EventType.ACTIVITY_PAUSED, app),
    )

    // Four days before the app. The first is the one that should be left out.
    private val before = (
        use("insta", "2026-12-25", 18, 0, 200) +
            use("insta", "2026-12-26", 18, 30, 60) +          // half in the 18th hour, half in the 19th
            use("maps", "2026-12-26", 20, 0, 30) +
            use("insta", "2026-12-27", 9, 0, 45) +
            use("insta", "2026-12-28", 18, 0, 30)
        ).sortedBy { it.timestampMillis }
    private val usual = SavedTime.learn(before, SavedTime.midnight("2026-12-29", zone), zone)!!

    @Test
    fun `usual use is shared among its hours and averaged over the days`() {
        assertEquals(3, usual.days)
        // The 18th hour had 30 minutes one day, none the next and 30 the last.
        assertEquals(20 * minute, usual.perHour.getValue("insta")[18])
        assertEquals(10 * minute, usual.perHour.getValue("insta")[19])
        assertEquals(15 * minute, usual.perHour.getValue("insta")[9])
        assertEquals(10 * minute, usual.perHour.getValue("maps")[20])
    }

    @Test
    fun `nothing from the first day with the app, or after, counts as usual`() {
        val after = before + use("insta", "2026-12-29", 18, 0, 59)
        assertEquals(usual, SavedTime.learn(after, SavedTime.midnight("2026-12-29", zone), zone))
    }

    @Test
    fun `too few days is not called usual`() {
        assertNull(SavedTime.learn(emptyList(), at("2026-12-29", 0), zone))
        assertNull(SavedTime.learn(use("a", "2026-12-27", 9, 0, 5) + use("a", "2026-12-28", 9, 0, 5), at("2026-12-29", 0), zone))
    }

    @Test
    fun `what is expected follows the apps and the hours`() {
        fun expected(apps: Set<String>, from: Int, until: Int) = SavedTime.expected(usual, apps, from, until)
        assertEquals(30 * minute, expected(setOf("insta"), 17 * 60, 24 * 60))
        assertEquals(40 * minute, expected(setOf("insta", "maps"), 17 * 60, 24 * 60))
        assertEquals(45 * minute, expected(setOf("insta"), 0, 24 * 60))
        // Half way through an hour, half of what is usual in it.
        assertEquals(10 * minute, expected(setOf("insta"), 17 * 60, 18 * 60 + 30))
        assertEquals(0L, expected(setOf("insta"), 17 * 60, 16 * 60))
        assertEquals(0L, expected(setOf("never opened"), 0, 24 * 60))
    }

    @Test
    fun `days add up, a bad day takes away, and a day with the limits off is left out`() {
        val used = mapOf("2026-12-29" to 10 * minute, "2026-12-30" to 50 * minute, "2027-01-01" to 0L)
        val days = SavedTime.daysBetween("2026-12-29", "2027-01-02", zone)
        assertEquals(listOf("2026-12-29", "2026-12-30", "2026-12-31", "2027-01-01"), days)
        val total = SavedTime.settle(SavedSoFar(), days, 30 * minute) { used[it] }
        // Twenty saved, twenty over, nothing known, thirty saved.
        assertEquals(SavedSoFar("2027-01-01", 30 * minute, 60 * minute, 3), total)
    }

    @Test
    fun `no day is ever counted twice`() {
        val days = SavedTime.daysBetween("2026-12-29", "2026-12-31", zone)
        val once = SavedTime.settle(SavedSoFar(), days, 30 * minute) { 0L }
        assertEquals(once, SavedTime.settle(once, days, 30 * minute) { 0L })
        assertEquals(60 * minute, once.savedMillis)
    }

    @Test
    fun `the days are right across a change of the clocks`() {
        val days = SavedTime.daysBetween("2026-03-06", "2026-03-11", zone)
        assertEquals(listOf("2026-03-06", "2026-03-07", "2026-03-08", "2026-03-09", "2026-03-10"), days)
    }

    @Test
    fun `what is stored comes back as it went, and nonsense does not`() {
        assertEquals(usual, SavedTime.read(SavedTime.write(usual)))
        for (bad in listOf("", "x", "0", "3;insta=1,2", "3;insta")) assertNull(bad, SavedTime.read(bad))
    }

    @Test
    fun `use after the hours end is not counted`() {
        // Hours from 17:00 to 22:00, and the phone looked at again at 23:30.
        val events = use("insta", "2026-12-29", 21, 50, 20) + use("insta", "2026-12-29", 23, 0, 30)
        val seen = UsageCalculator.snapshot(
            events = events,
            watchedPackages = setOf("insta"),
            windowStartMillis = at("2026-12-29", 17),
            nowMillis = at("2026-12-29", 23, 30),
            screenIsOn = true,
            windowEndMillis = at("2026-12-29", 22),
        )
        assertEquals(10 * minute, seen.usedMillis)
    }
}
