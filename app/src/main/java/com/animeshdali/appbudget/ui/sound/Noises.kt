// Makes the app's noises, out of arithmetic rather than recordings.
// Input  is which noise, and how many samples a second are wanted.
// Output is the sound as 16-bit samples, one channel, ready to be played.
//
// Plain Kotlin with no Android in it, so the sounds are unit tested on the JVM.
//
// The bird's two are a rubber toy: a note that slides up as the air is pressed out and falls
// away as it stops, with a few overtones to make it nasal. The buttons' are something struck:
// a few notes that start together and die away quickly, with a scratch of noise at the front.
//
// Usage: called from Speaker.kt
//   val samples = Noises.samples(Noise.SQUEAK, 44_100)
package com.animeshdali.appbudget.ui.sound

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// seconds is how long each lasts, and level the loudest it gets, as a share of the most there
// is. All are well short of full.
enum class Noise(val seconds: Double, val level: Double) {
    SQUEAK(0.19, 0.45),       // the bird, poked
    SQUAWK(0.34, 0.45),       // the bird, offended
    KNOCK(0.075, 0.50),       // the lock button going down
    TICK(0.040, 0.30),        // and coming up
    SOFT_KNOCK(0.055, 0.26),  // the quieter buttons going down
    SOFT_TICK(0.030, 0.15),   // and coming up
    BOLT(0.300, 0.52),        // the lock shutting
}

object Noises {

    // Function that makes one noise.
    // Variables:
    // noise is which one.
    // rate is how many samples there are to a second.
    // Returns the samples.
    fun samples(noise: Noise, rate: Int): ShortArray {
        val wave = when (noise) {
            Noise.SQUEAK, Noise.SQUAWK -> toy(noise, rate)
            // Wood: a low thump, a hollow note above it, and a scratch.
            Noise.KNOCK -> struck(noise, rate, Hit(0.0, 0.30, 172.0 to 0.020, 560.0 to 0.011, 1_240.0 to 0.006))
            Noise.SOFT_KNOCK -> struck(noise, rate, Hit(0.0, 0.16, 235.0 to 0.014, 690.0 to 0.009, 1_350.0 to 0.004))
            Noise.TICK -> struck(noise, rate, Hit(0.0, 0.22, 1_480.0 to 0.007, 2_350.0 to 0.005, 3_900.0 to 0.003))
            Noise.SOFT_TICK -> struck(noise, rate, Hit(0.0, 0.10, 1_750.0 to 0.005, 2_700.0 to 0.004))
            // Metal, then wood: a bolt slides across, and lands.
            Noise.BOLT -> struck(
                noise, rate,
                Hit(0.0, 0.35, 910.0 to 0.016, 2_130.0 to 0.012, 3_370.0 to 0.007),
                Hit(0.085, 0.45, 128.0 to 0.055, 415.0 to 0.030, 1_060.0 to 0.035, 1_730.0 to 0.024),
            )
        }
        // Bring the loudest moment to the level set for it.
        val loudest = wave.maxOf { abs(it) }
        return ShortArray(wave.size) { (wave[it] / loudest * noise.level * Short.MAX_VALUE).toInt().toShort() }
    }

    // One blow. at is when it lands, scratch how much noise is in it, and notes the pitches it
    // rings at, each with the time it takes to die away.
    private class Hit(val at: Double, val scratch: Double, vararg val notes: Pair<Double, Double>)

    private fun struck(noise: Noise, rate: Int, vararg hits: Hit): DoubleArray {
        val count = (noise.seconds * rate).toInt()
        return DoubleArray(count) { i ->
            var sum = 0.0
            for (hit in hits) {
                val t = i / rate.toDouble() - hit.at
                if (t < 0.0) continue
                // In within a thousandth of a second: sharp to the ear, but not a pop.
                val rise = min(1.0, t / 0.0009)
                for ((k, note) in hit.notes.withIndex()) {
                    sum += rise * sin(TAU * note.first * t) * exp(-t / note.second) / (1.0 + 0.5 * k)
                }
                sum += rise * hit.scratch * (scatter(i) * 2.0 - 1.0) * exp(-t / 0.003)
            }
            sum * min(1.0, (count - 1 - i) / (0.004 * rate))
        }
    }

    private fun toy(noise: Noise, rate: Int): DoubleArray {
        val squeak = noise == Noise.SQUEAK
        val count = (noise.seconds * rate).toInt()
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
            // Step 4: in quickly, out gently, and silent at both ends so it never pops.
            val rise = min(1.0, t / 0.010)
            val fall = min(1.0, (noise.seconds - t) / 0.045)
            wave[i] = tone * flutter * rise * fall * exp(-1.4 * u)
        }
        return wave
    }

    // Function that gives a scattered value, 0 to 1, the same each time for one number.
    private fun scatter(n: Int): Double {
        var h = n * 374761393 + 668265263
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFFFF) / 65535.0
    }

    private const val TAU = 6.283185307179586
}
