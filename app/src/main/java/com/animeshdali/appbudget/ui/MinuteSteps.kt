// Snaps a budget slider's value to a round number of minutes.
// Input: a raw minute count from a slider, and the far end of that slider.
// Output: the nearest step, as whole minutes.
//
// A slider over four hours gives a different value for every pixel the thumb crosses, so a
// finger lands on 37 minutes as easily as on 35. Rounding to a step means the number under
// the thumb is always one a person would have chosen on purpose.
//
// Plain Kotlin on purpose: no Android, no Compose, so the arithmetic is unit tested on the
// JVM rather than guessed at.
//
// # Software
// (no dependencies beyond the Kotlin standard library)
//
// # Usage
// Called from the budget screen's slider; not run on its own.
package com.animeshdali.appbudget.ui

import kotlin.math.roundToInt

object MinuteSteps {

    // The step every budget lands on. Five minutes is fine enough to express half an hour
    // or three quarters of one, and coarse enough that no value looks accidental.
    const val STEP_MINUTES = 5

    // Function that snaps a raw slider value to the nearest step.
    // Variables:
    // minutes is the raw value under the thumb, which may be any fraction.
    // maxMinutes is the far end of the slider.
    // Returns the snapped value in whole minutes, never outside 0..maxMinutes.
    fun snap(minutes: Float, maxMinutes: Float): Long {
        // GUARD: a slider with no range, or a value that is not a number, has no step to
        // land on, so return the one value that is certainly inside it.
        if (!minutes.isFinite() || !maxMinutes.isFinite() || maxMinutes <= 0f) return 0L

        // The far end is kept exact. Rounding it would put the maximum out of reach
        // whenever the range is not itself a whole number of steps.
        if (minutes >= maxMinutes) return maxMinutes.toLong()
        if (minutes <= 0f) return 0L

        val snapped = (minutes / STEP_MINUTES).roundToInt().toLong() * STEP_MINUTES
        return snapped.coerceIn(0L, maxMinutes.toLong())
    }
}
