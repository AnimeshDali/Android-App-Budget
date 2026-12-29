// Makes the rooster's two noises, out of arithmetic rather than a recording.
// Input  is which noise, and how many samples a second are wanted.
// Output is the sound as 16-bit samples, one channel, ready to be played.
//
// Plain Kotlin with no Android in it, so the sound is unit tested on the JVM.
//
// Both are a rubber toy: a note that slides up as the air is pressed out and falls away as
// it stops, with a few overtones to make it nasal. The squawk is lower, longer and rough.
//
// Usage: called from RoosterSpeaker.kt
//   val samples = RoosterVoice.samples(RoosterNoise.SQUEAK, 44_100)
package com.animeshdali.appbudget.ui.motion

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

enum class RoosterNoise { SQUEAK, SQUAWK }

object RoosterVoice {

    // The loudest a sample may be, as a share of the most there is. Well short of full, so
    // that it is a toy and not an alarm.
    const val PEAK = 0.45

    // Function that makes one noise.
    // Variables:
    // noise is which one.
    // rate is how many samples there are to a second.
    // Returns the samples.
    fun samples(noise: RoosterNoise, rate: Int): ShortArray {
        val squeak = noise == RoosterNoise.SQUEAK
        val seconds = if (squeak) 0.19 else 0.34
        val count = (seconds * rate).toInt()
        val wave = DoubleArray(count)

        // Step 1: the note, as a running angle, because its pitch never stops changing.
        var angle = 0.0
        for (i in 0 until count) {
            val u = i / count.toDouble()
            val t = i / rate.toDouble()
            val pitch = if (squeak) {
                820.0 + 980.0 * sin(PI * u.pow(0.75)) + 26.0 * sin(TAU * 31.0 * t)
            } else {
                470.0 + 560.0 * sin(PI * u.pow(0.55)) + 38.0 * sin(TAU * 23.0 * t)
            }
            angle += TAU * pitch / rate
            // Step 2: the overtones.
            val tone = if (squeak) {
                sin(angle) + 0.42 * sin(2 * angle) + 0.20 * sin(3 * angle)
            } else {
                sin(angle) + 0.75 * sin(2 * angle) + 0.55 * sin(3 * angle) + 0.35 * sin(5 * angle)
            }
            // Step 3: the roughness, a fast flutter in the loudness.
            val flutter = if (squeak) 1.0 else 0.72 + 0.28 * sin(TAU * 74.0 * t)
            // Step 4: in quickly, out gently, and silent at both ends so it never clicks.
            val rise = min(1.0, t / 0.010)
            val fall = min(1.0, (seconds - t) / 0.045)
            wave[i] = tone * flutter * rise * fall * exp(-1.4 * u)
        }

        // Step 5: bring the loudest moment to the same level for both.
        val loudest = wave.maxOf { kotlin.math.abs(it) }
        return ShortArray(count) { (wave[it] / loudest * PEAK * Short.MAX_VALUE).toInt().toShort() }
    }

    private const val TAU = 6.283185307179586
}
