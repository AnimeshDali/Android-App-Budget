// Checks the figures behind the graphs of saved time.
// Input  is fabricated days, written out below.
// Output is a pass or a failure per case.
//
// Usage: gradle :app:test
package com.animeshdali.appbudget.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SavedHistoryTest {

    private val min = 60_000L
    private fun d(text: String) = LocalDate.parse(text)

    // Monday the 28th, Tuesday, no Wednesday, Thursday, and the Monday after.
    private val days = listOf(
        DaySaved("2026-12-28", 10 * min, 20 * min, mapOf("insta" to 15 * min, "reddit" to 5 * min)),
        DaySaved("2026-12-29", 50 * min, -20 * min, mapOf("insta" to -30 * min, "reddit" to 10 * min)),
        DaySaved("2026-12-31", 0L, 30 * min),
        DaySaved("2027-01-04", 20 * min, 10 * min, mapOf("insta" to 10 * min)),
    )

    @Test
    fun `a week has a bar a day, with a gap for a day the limits were off`() {
        val bars = SavedHistory.bars(days, d("2026-12-29"), d("2027-01-04"))
        assertEquals(listOf(-20 * min, null, 30 * min, null, null, null, 10 * min), bars.map { it.savedMillis })
        assertEquals(d("2027-01-04"), bars.last().until)
    }

    @Test
    fun `a long time is shared among fewer bars and nothing goes missing`() {
        for (first in listOf("2026-12-04", "2026-10-01", "2025-01-01", "2016-01-01", "1970-01-01")) {
            val bars = SavedHistory.bars(days, d(first), d("2027-01-04"))
            assertTrue("${bars.size} bars from $first", bars.size in 1..32)
            assertEquals(40 * min, bars.sumOf { it.savedMillis ?: 0L })
            assertEquals(d(first), bars.first().from)
            for ((a, b) in bars.zipWithNext()) assertEquals(a.until.plusDays(1), b.from)
        }
        assertEquals(emptyList<Bar>(), SavedHistory.bars(days, d("2027-01-05"), d("2027-01-04")))
    }

    @Test
    fun `the running total starts from what came before and ends at the total`() {
        val bars = SavedHistory.bars(days, d("2026-12-29"), d("2026-12-31"))
        assertEquals(listOf(20 * min, 0L, 0L, 30 * min), SavedHistory.running(bars, 20 * min))
    }

    @Test
    fun `the graphs look back as far as they are asked to`() {
        assertEquals(d("2026-12-29"), SavedHistory.firstDay(Span.WEEK, d("2020-01-01"), d("2027-01-04")))
        assertEquals(d("2020-01-01"), SavedHistory.firstDay(Span.ALL, d("2020-01-01"), d("2027-01-04")))
        assertEquals(3, SavedHistory.from(days, d("2026-12-29")).size)
    }

    @Test
    fun `days of the week are averaged, apps are ranked, and before is what now and saved make`() {
        assertEquals(listOf(15 * min, -20 * min, null, 30 * min, null, null, null), SavedHistory.weekdays(days))
        assertEquals(listOf("reddit" to 15 * min, "insta" to -5 * min), SavedHistory.apps(days))
        assertEquals(30 * min to 20 * min, SavedHistory.beforeAndNow(days))
        assertNull(SavedHistory.beforeAndNow(emptyList()))
    }

    @Test
    fun `the choice of graphs is kept, and a graph it never heard of is shown last`() {
        val all = SavedHistory.readChoice(null)
        assertEquals(Graph.entries.toList(), all.map { it.graph })
        assertTrue(all.all { it.shown })
        val moved = SavedHistory.moveUp(all, Graph.DAYS).map { if (it.graph == Graph.APPS) it.copy(shown = false) else it }
        assertEquals(Graph.DAYS, moved.first().graph)
        assertEquals(moved, SavedHistory.readChoice(SavedHistory.writeChoice(moved)))
        assertEquals(moved, SavedHistory.moveUp(moved, Graph.DAYS))
        val old = SavedHistory.readChoice("APPS,-DAYS,GONE,APPS")
        assertEquals(listOf(GraphChoice(Graph.APPS), GraphChoice(Graph.DAYS, false)), old.take(2))
        assertEquals(Graph.entries.size, old.size)
    }
}
