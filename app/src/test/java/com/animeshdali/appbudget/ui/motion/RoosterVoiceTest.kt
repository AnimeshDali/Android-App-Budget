// Checks the rooster's two noises: short, not too loud, and with no click at either end.
// Input  is none.
// Output is a pass or a failure per case.
//
// Usage: gradle :app:test
package com.animeshdali.appbudget.ui.motion

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RoosterVoiceTest {

    private val rate = 44_100

    // Function that estimates the pitch of part of a noise, by counting how often it rises
    // through the middle.
    private fun pitch(s: ShortArray, from: Double, to: Double): Double {
        val a = (s.size * from).toInt()
        val b = (s.size * to).toInt()
        val rises = (a + 1 until b).count { s[it - 1] < 0 && s[it] >= 0 }
        return rises * rate / (b - a).toDouble()
    }

    @Test
    fun `both are short and neither passes the level set for it`() {
        for (noise in RoosterNoise.values()) {
            val s = RoosterVoice.samples(noise, rate)
            assertTrue(s.size / rate.toDouble() in 0.1..0.5)
            assertEquals(RoosterVoice.PEAK, s.maxOf { abs(it.toInt()) } / Short.MAX_VALUE.toDouble(), 0.001)
        }
    }

    @Test
    fun `both start and end in silence`() {
        for (noise in RoosterNoise.values()) {
            val s = RoosterVoice.samples(noise, rate)
            assertTrue(abs(s.first().toInt()) < 60 && abs(s.last().toInt()) < 60)
        }
    }

    @Test
    fun `the squeak slides up and then down`() {
        val s = RoosterVoice.samples(RoosterNoise.SQUEAK, rate)
        val middle = pitch(s, 0.3, 0.5)
        assertTrue(middle > pitch(s, 0.0, 0.08) + 200 && middle > pitch(s, 0.9, 1.0) + 200)
    }

    @Test
    fun `it is the same every time`() {
        assertArrayEquals(
            RoosterVoice.samples(RoosterNoise.SQUAWK, rate), RoosterVoice.samples(RoosterNoise.SQUAWK, rate),
        )
    }
}
