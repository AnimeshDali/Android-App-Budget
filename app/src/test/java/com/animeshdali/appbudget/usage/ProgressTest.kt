// Checks that the progress file gives back exactly what went into it, or nothing at all.
// Input  is fabricated progress and spoiled copies of its file.
// Output is a pass or a failure per case.
//
// Usage: gradle :app:test
package com.animeshdali.appbudget.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressTest {

    private val usual = SavedTime.write(UsualUse(3, mapOf("com.instagram.android" to List(24) { it * 1000L })))
    private val progress = Progress(
        started = "2026-12-29",
        usual = usual,
        soFar = SavedSoFar("2026-12-31", 5_400_000L, 1_200_000L, 2),
        days = listOf(
            DaySaved("2026-12-29", 600_000L, -1_800_000L, mapOf("com.instagram.android" to -1_900_000L, "com.reddit.frontpage" to 100_000L)),
            DaySaved("2026-12-31", 600_000L, 7_200_000L),
        ),
        log = ActivityLog(
            listOf(Activity(0, "Working out"), Activity(1, "Gaming", shown = false), Activity(3, "Lire à voix haute")),
            listOf(Share("2026-12-31", 0, 60_000L), Share("2026-12-31", 1, 120_000L)),
        ),
    )

    @Test
    fun `what is written comes back as it went`() {
        assertEquals(progress, ProgressText.read(ProgressText.write(progress)))
        val bare = Progress("2026-12-29", null, SavedSoFar(), emptyList(), ActivityLog(emptyList()))
        assertEquals(bare, ProgressText.read(ProgressText.write(bare)))
        // A computer may have saved it with its own line endings.
        assertEquals(progress, ProgressText.read(ProgressText.write(progress).replace("\n", "\r\n")))
    }

    @Test
    fun `anything else is refused whole`() {
        val good = ProgressText.write(progress)
        val spoiled = listOf(
            "", "hello", "danfe-watch-progress", "danfe-watch-progress 1",
            good.replace("progress 1\n", "progress 2\n"),
            good.replace("started 2026-12-29", "started yesterday"),
            good.replace("total 2026-12-31 5400000", "total 2026-12-31 lots"),
            good.replace("day 2026-12-31", "day 2026-12-29"),
            good.replace("activity 0", "activity 99"),
            good.replace("share 2026-12-31 0 60000", "share 2026-12-31 5 60000"),
            good.replace("share 2026-12-31 0 60000", "share 2026-12-31 0 -60000"),
            good.replace("usual 3;", "usual x;"),
        )
        for ((n, text) in spoiled.withIndex()) {
            assertFalse("case $n was not spoiled", text == good)
            assertNull("case $n", ProgressText.read(text))
        }
    }

    @Test
    fun `an empty start is not worth a file`() {
        val empty = progress.copy(soFar = SavedSoFar(), log = ActivityLog(progress.log.activities))
        assertFalse(empty.worthKeeping)
        assertTrue(progress.worthKeeping)
        assertTrue(empty.copy(log = progress.log).worthKeeping)
    }
}
