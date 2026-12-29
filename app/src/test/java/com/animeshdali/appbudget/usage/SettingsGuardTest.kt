// Checks that the lock lets settings be tightened and never loosened.
// Input  is none; each test builds its own pair of settings.
// Output is a pass or a failure per rule.
// Usage: run with `gradle :app:test`, or in CI on every push.
package com.animeshdali.appbudget.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsGuardTest {

    private val now = 1_000_000_000_000L
    private val hour = 60 * 60 * 1000L

    // Locked for another day, 30 minutes a day, Instagram and Reddit watched.
    private val locked = BudgetSettings(
        watchedPackages = setOf("com.instagram.android", "com.reddit.frontpage"),
        dailyBudgetMillis = 30 * 60 * 1000L,
        weeklyBudgetMillis = 3 * hour,
        lockedUntilMillis = now + 24 * hour,
    )

    private val unlocked = locked.copy(lockedUntilMillis = 0L)

    @Test
    fun `with no lock on, anything may be saved`() {
        val loose = unlocked.copy(
            watchedPackages = emptySet(),
            dailyBudgetMillis = -1L,
            weeklyBudgetMillis = -1L,
        )
        assertTrue(SettingsGuard.check(unlocked, loose, now).allowed)
    }

    @Test
    fun `an expired lock stops applying`() {
        val expired = locked.copy(lockedUntilMillis = now - 1)
        val loose = expired.copy(dailyBudgetMillis = 10 * hour)
        assertTrue(SettingsGuard.check(expired, loose, now).allowed)
    }

    @Test
    fun `an app cannot be taken off the list while locked`() {
        val fewer = locked.copy(watchedPackages = setOf("com.instagram.android"))
        val verdict = SettingsGuard.check(locked, fewer, now)
        assertFalse(verdict.allowed)
        assertTrue(verdict.refusals.any { it.contains("com.reddit.frontpage") })
    }

    @Test
    fun `an app may be added while locked`() {
        val more = locked.copy(watchedPackages = locked.watchedPackages + "com.twitter.android")
        assertTrue(SettingsGuard.check(locked, more, now).allowed)
    }

    @Test
    fun `a budget cannot be raised while locked`() {
        val bigger = locked.copy(dailyBudgetMillis = 2 * hour)
        val verdict = SettingsGuard.check(locked, bigger, now)
        assertFalse(verdict.allowed)
        assertTrue(verdict.refusals.any { it.contains("daily") })
    }

    @Test
    fun `a budget may be lowered while locked`() {
        val smaller = locked.copy(dailyBudgetMillis = 10 * 60 * 1000L)
        assertTrue(SettingsGuard.check(locked, smaller, now).allowed)
    }

    @Test
    fun `a budget cannot be removed while locked`() {
        // Going from a real limit to no limit is the loosest change of all, and would read
        // as "smaller" if the two were compared only by their numbers.
        val none = locked.copy(weeklyBudgetMillis = -1L)
        val verdict = SettingsGuard.check(locked, none, now)
        assertFalse(verdict.allowed)
        assertTrue(verdict.refusals.any { it.contains("weekly") })
    }

    @Test
    fun `a limit may be added where there was none`() {
        val hadNone = locked.copy(weeklyBudgetMillis = -1L)
        val nowHasOne = hadNone.copy(weeklyBudgetMillis = hour)
        assertTrue(SettingsGuard.check(hadNone, nowHasOne, now).allowed)
    }

    @Test
    fun `the window cannot be narrowed while locked`() {
        val later = locked.copy(windowStartMinuteOfDay = 20 * 60)
        assertFalse(SettingsGuard.check(locked, later, now).allowed)

        val earlierEnd = locked.copy(windowEndMinuteOfDay = 20 * 60)
        assertFalse(SettingsGuard.check(locked, earlierEnd, now).allowed)
    }

    @Test
    fun `the window may be widened while locked`() {
        val earlier = locked.copy(windowStartMinuteOfDay = 9 * 60)
        assertTrue(SettingsGuard.check(locked, earlier, now).allowed)
    }

    @Test
    fun `the start of the week cannot be moved while locked`() {
        // Moving it would roll the weekly total back to zero.
        val moved = locked.copy(weekStartsOnMonday = false)
        val verdict = SettingsGuard.check(locked, moved, now)
        assertFalse(verdict.allowed)
        assertTrue(verdict.refusals.any { it.contains("week starts") })
    }

    @Test
    fun `the lock cannot be ended early but may be extended`() {
        val shorter = locked.copy(lockedUntilMillis = now + 1)
        assertFalse(SettingsGuard.check(locked, shorter, now).allowed)

        val longer = locked.copy(lockedUntilMillis = now + 48 * hour)
        assertTrue(SettingsGuard.check(locked, longer, now).allowed)
    }

    @Test
    fun `every refusal in one change is reported at once`() {
        val everythingLooser = locked.copy(
            watchedPackages = emptySet(),
            dailyBudgetMillis = 10 * hour,
            weeklyBudgetMillis = -1L,
            windowStartMinuteOfDay = 22 * 60,
            lockedUntilMillis = 0L,
        )
        val verdict = SettingsGuard.check(locked, everythingLooser, now)
        assertFalse(verdict.allowed)
        assertEquals(5, verdict.refusals.size)
    }

    @Test
    fun `the service cannot be stopped while locked`() {
        assertFalse(SettingsGuard.mayStopService(locked, now))
        assertTrue(SettingsGuard.mayStopService(unlocked, now))
    }
}
