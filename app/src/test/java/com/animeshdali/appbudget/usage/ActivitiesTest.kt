// Checks what happens to saved time once it is given to activities.
// Input  is fabricated activities and amounts.
// Output is a pass or a failure per case.
//
// Usage: gradle :app:test
package com.animeshdali.appbudget.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActivitiesTest {

    private val min = 60_000L
    private val start = Activities.startWith(listOf("Working out", "Gaming", "Studying"))

    @Test
    fun `time given is taken off what is left, and adds up`() {
        val once = Activities.give(start, "2026-12-29", mapOf(0 to 10 * min, 2 to 5 * min, 1 to 0L))
        assertEquals(9 * min, Activities.left(once, 24 * min))
        val twice = Activities.give(once, "2026-12-29", mapOf(0 to 4 * min))
        assertEquals("one entry a day for each", 2, twice.shares.size)
        val later = Activities.give(twice, "2026-12-30", mapOf(0 to min))
        assertEquals(listOf("Working out" to 15 * min, "Studying" to 5 * min), Activities.totals(later, null).map { it.first.name to it.second })
        assertEquals(listOf("Working out" to min), Activities.totals(later, "2026-12-30").map { it.first.name to it.second })
    }

    @Test
    fun `nothing is ever owed`() {
        val given = Activities.give(start, "2026-12-29", mapOf(0 to 20 * min))
        assertEquals(0L, Activities.left(given, 5 * min))
        assertEquals(0L, Activities.left(start, -5 * min))
        assertEquals("nothing can be taken back", given, Activities.give(given, "2026-12-29", mapOf(0 to -min, 7 to min)))
    }

    @Test
    fun `an activity of your own gets a colour nobody else has`() {
        val more = Activities.add(start, "  Reading \n books ")!!
        assertEquals(Activity(3, "Reading books"), more.activities.last())
        assertNull("already there", Activities.add(more, "reading books"))
        assertNull("no name", Activities.add(more, "  "))
        var full = start
        for (n in 1..5) full = Activities.add(full, "Number $n")!!
        assertNull("no colour left", Activities.add(full, "One more"))
    }

    @Test
    fun `one that was given time is hidden and can come back, and one that was not is gone`() {
        val given = Activities.give(start, "2026-12-29", mapOf(1 to min))
        val hidden = Activities.remove(given, 1)
        assertEquals(listOf("Working out", "Studying"), hidden.shown.map { it.name })
        assertEquals(min, Activities.totals(hidden, null).single().second)
        assertEquals(given, Activities.add(hidden, "gaming"))
        assertEquals(2, Activities.remove(given, 0).activities.size)
    }

    @Test
    fun `a slider gives round minutes, and all there is at the end`() {
        assertEquals(0L, Activities.minutes(2f, 24L))
        assertEquals(10L, Activities.minutes(11.9f, 24L))
        assertEquals(24L, Activities.minutes(22f, 24L))
        assertEquals("never more than there is room for", 7L, Activities.minutes(20f, 7L))
        assertEquals(0L, Activities.minutes(20f, 0L))
        assertEquals(45L, Activities.minutes(50f, 600L))
    }
}
