// Checks the app's noises: short, not too loud, and with no click at either end.
// Input  is none.
// Output is a pass or a failure per case.
//
// Usage: gradle :app:test
package com.animeshdali.appbudget.ui.sound

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class NoisesTest {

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
    fun `all are short and none passes the level set for it`() {
        for (noise in Noise.values()) {
            val s = Noises.samples(noise, rate)
            assertTrue(s.size / rate.toDouble() in 0.02..0.5)
            assertEquals(noise.level, s.maxOf { abs(it.toInt()) } / Short.MAX_VALUE.toDouble(), 0.001)
        }
    }

    @Test
    fun `all start and end in silence`() {
        for (noise in Noise.values()) {
            val s = Noises.samples(noise, rate)
            assertTrue(abs(s.first().toInt()) < 60 && abs(s.last().toInt()) < 60)
        }
    }

    @Test
    fun `the squeak slides up and then down`() {
        val s = Noises.samples(Noise.SQUEAK, rate)
        val middle = pitch(s, 0.3, 0.5)
        assertTrue(middle > pitch(s, 0.0, 0.08) + 200 && middle > pitch(s, 0.9, 1.0) + 200)
    }

    @Test
    fun `the quieter buttons are quieter, and coming up is quieter than going down`() {
        assertTrue(Noise.SOFT_KNOCK.level < Noise.KNOCK.level && Noise.SOFT_TICK.level < Noise.TICK.level)
        assertTrue(Noise.TICK.level < Noise.KNOCK.level && Noise.SOFT_TICK.level < Noise.SOFT_KNOCK.level)
    }

    @Test
    fun `a button is loudest at the start and has died away by the end`() {
        for (noise in listOf(Noise.KNOCK, Noise.TICK, Noise.SOFT_KNOCK, Noise.SOFT_TICK)) {
            val s = Noises.samples(noise, rate)
            fun loudest(from: Int, to: Int) = (from until to).maxOf { abs(s[it].toInt()) }
            assertTrue("$noise", loudest(0, s.size / 4) > 4 * loudest(s.size * 3 / 4, s.size))
        }
    }

    @Test
    fun `it is the same every time`() {
        assertArrayEquals(
            Noises.samples(Noise.SQUAWK, rate), Noises.samples(Noise.SQUAWK, rate),
        )
    }
}
