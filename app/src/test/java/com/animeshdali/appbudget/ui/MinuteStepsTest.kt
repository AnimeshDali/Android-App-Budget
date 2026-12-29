// Checks that a budget slider lands on round numbers and never outside its range.
// Input: none; the cases are written out below.
// Output: a pass or a failure per case.
//
// # Software
// (JUnit 4, through the project's test configuration)
//
// # Usage
// Run with: gradle :app:test
package com.animeshdali.appbudget.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class MinuteStepsTest {

    private val daily = 240f
    private val weekly = 1_200f

    @Test
    fun `a value already on a step is left alone`() {
        assertEquals(30L, MinuteSteps.snap(30f, daily))
        assertEquals(45L, MinuteSteps.snap(45f, daily))
    }

    @Test
    fun `a value between steps goes to the nearer one`() {
        assertEquals(35L, MinuteSteps.snap(36.4f, daily))
        assertEquals(40L, MinuteSteps.snap(38.1f, daily))
    }

    @Test
    fun `a value halfway between steps goes up`() {
        assertEquals(40L, MinuteSteps.snap(37.5f, daily))
    }

    @Test
    fun `every snapped value is a whole number of steps`() {
        var minutes = 0f
        while (minutes <= daily) {
            val snapped = MinuteSteps.snap(minutes, daily)
            assertEquals(
                "$minutes snapped to $snapped, which is not a multiple of the step",
                0L,
                snapped % MinuteSteps.STEP_MINUTES,
            )
            minutes += 0.37f
        }
    }

    @Test
    fun `the far end is reachable`() {
        assertEquals(240L, MinuteSteps.snap(240f, daily))
        assertEquals(1_200L, MinuteSteps.snap(1_200f, weekly))
    }

    @Test
    fun `a value past the far end is held at it`() {
        assertEquals(240L, MinuteSteps.snap(1_000f, daily))
    }

    @Test
    fun `a value below zero is held at zero`() {
        assertEquals(0L, MinuteSteps.snap(-12f, daily))
    }

    @Test
    fun `zero stays zero rather than rounding up`() {
        assertEquals(0L, MinuteSteps.snap(0f, daily))
        assertEquals(0L, MinuteSteps.snap(1.1f, daily))
    }

    @Test
    fun `a slider with no range gives zero instead of failing`() {
        assertEquals(0L, MinuteSteps.snap(30f, 0f))
        assertEquals(0L, MinuteSteps.snap(30f, -5f))
    }

    @Test
    fun `a value that is not a number gives zero instead of failing`() {
        assertEquals(0L, MinuteSteps.snap(Float.NaN, daily))
        assertEquals(0L, MinuteSteps.snap(Float.POSITIVE_INFINITY, Float.NaN))
    }

    @Test
    fun `no snapped value ever leaves the range`() {
        var minutes = -50f
        while (minutes <= weekly + 50f) {
            val snapped = MinuteSteps.snap(minutes, weekly)
            if (snapped < 0L || snapped > 1_200L) {
                throw AssertionError("$minutes snapped to $snapped, outside the range")
            }
            minutes += 3.3f
        }
    }
}
