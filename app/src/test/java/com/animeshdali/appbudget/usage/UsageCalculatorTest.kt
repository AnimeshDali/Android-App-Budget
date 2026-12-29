// Checks the rules in UsageCalculator against hand-worked event sequences.
// Input  is none; each test builds its own events.
// Output is a pass or a failure per rule.
// Usage: run with `gradle :app:test`, or in CI on every push.
package com.animeshdali.appbudget.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class UsageCalculatorTest {

    private val insta = "com.instagram.android"
    private val reddit = "com.reddit.frontpage"
    private val maps = "com.google.android.apps.maps"

    // A round base time, so the arithmetic in each test reads clearly.
    private val t0 = 1_000_000_000_000L
    private fun min(n: Long) = n * 60_000L

    private fun resumed(pkg: String, at: Long) = ScreenEvent(at, EventType.ACTIVITY_RESUMED, pkg)
    private fun paused(pkg: String, at: Long) = ScreenEvent(at, EventType.ACTIVITY_PAUSED, pkg)

    @Test
    fun `a closed session counts its full length`() {
        val events = listOf(
            resumed(insta, t0),
            paused(insta, t0 + min(10)),
        )
        val snap = UsageCalculator.snapshot(events, setOf(insta), t0, t0 + min(20), screenIsOn = true)
        assertEquals(min(10), snap.usedMillis)
        assertNull("nothing should be on screen after the pause", snap.currentPackage)
    }

    @Test
    fun `an open session counts up to now while the screen is on`() {
        val events = listOf(resumed(insta, t0))
        val snap = UsageCalculator.snapshot(events, setOf(insta), t0, t0 + min(7), screenIsOn = true)
        assertEquals(min(7), snap.usedMillis)
        assertEquals(insta, snap.currentPackage)
    }

    @Test
    fun `an open session stops at the last event once the screen is off`() {
        // The phone was put down at t0+3 with no pause logged. Counting to now would turn a
        // pocketed phone into hours of use, which is the bug this rule prevents.
        val events = listOf(
            resumed(insta, t0),
            ScreenEvent(t0 + min(3), EventType.SCREEN_NON_INTERACTIVE, insta),
        )
        val snap = UsageCalculator.snapshot(events, setOf(insta), t0, t0 + min(90), screenIsOn = false)
        assertEquals(min(3), snap.usedMillis)
        assertNull(snap.currentPackage)
    }

    @Test
    fun `switching apps closes the first session without a pause event`() {
        // Android does not always log a pause when another app takes the screen.
        val events = listOf(
            resumed(insta, t0),
            resumed(reddit, t0 + min(4)),
        )
        val snap = UsageCalculator.snapshot(
            events, setOf(insta, reddit), t0, t0 + min(6), screenIsOn = true,
        )
        // 4 minutes of Instagram, then 2 of Reddit.
        assertEquals(min(6), snap.usedMillis)
        assertEquals(reddit, snap.currentPackage)
    }

    @Test
    fun `time in apps that are not watched is ignored`() {
        val events = listOf(
            resumed(maps, t0),
            resumed(insta, t0 + min(30)),
            paused(insta, t0 + min(35)),
        )
        val snap = UsageCalculator.snapshot(events, setOf(insta), t0, t0 + min(40), screenIsOn = true)
        assertEquals(min(5), snap.usedMillis)
    }

    @Test
    fun `a session straddling the window start counts only from the start`() {
        // Opened at 10 minutes before the window, still open 5 minutes after it.
        val windowStart = t0 + min(10)
        val events = listOf(resumed(insta, t0))
        val snap = UsageCalculator.snapshot(
            events, setOf(insta), windowStart, windowStart + min(5), screenIsOn = true,
        )
        assertEquals("only the in-window part counts", min(5), snap.usedMillis)
    }

    @Test
    fun `re-resuming the same app does not restart its session`() {
        // Moving between screens inside one app logs a resume for each one.
        val events = listOf(
            resumed(insta, t0),
            resumed(insta, t0 + min(2)),
            resumed(insta, t0 + min(4)),
            paused(insta, t0 + min(6)),
        )
        val snap = UsageCalculator.snapshot(events, setOf(insta), t0, t0 + min(10), screenIsOn = true)
        assertEquals(min(6), snap.usedMillis)
    }

    @Test
    fun `a pause from another app does not end this one's session`() {
        val events = listOf(
            resumed(insta, t0),
            paused(maps, t0 + min(1)),
            paused(insta, t0 + min(8)),
        )
        val snap = UsageCalculator.snapshot(events, setOf(insta), t0, t0 + min(10), screenIsOn = true)
        assertEquals(min(8), snap.usedMillis)
    }

    @Test
    fun `the total can never exceed the window itself`() {
        // Two watched apps cannot both be on screen, but a strange log should still not
        // produce more used time than the window has seconds in it.
        val events = listOf(
            resumed(insta, t0),
            resumed(reddit, t0 + min(1)),
            resumed(insta, t0 + min(2)),
        )
        val snap = UsageCalculator.snapshot(
            events, setOf(insta, reddit), t0, t0 + min(3), screenIsOn = true,
        )
        assertEquals(min(3), snap.usedMillis)
    }

    @Test
    fun `nothing is on screen while the screen is off`() {
        val events = listOf(resumed(insta, t0))
        assertNull(UsageCalculator.currentPackage(events, screenIsOn = false))
    }

    @Test
    fun `an out-of-order event list is refused rather than miscounted`() {
        val events = listOf(
            resumed(insta, t0 + min(5)),
            resumed(reddit, t0),
        )
        assertThrows(IllegalArgumentException::class.java) {
            UsageCalculator.intervalsFrom(events, t0 + min(10), screenIsOn = true)
        }
    }

    @Test
    fun `an empty log reads as no use`() {
        val snap = UsageCalculator.snapshot(emptyList(), setOf(insta), t0, t0 + min(30), true)
        assertEquals(0L, snap.usedMillis)
        assertNull(snap.currentPackage)
    }
}
