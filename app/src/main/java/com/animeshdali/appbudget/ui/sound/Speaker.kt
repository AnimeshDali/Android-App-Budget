// Plays the app's noises.
// Input  is which noise.
// Output is the noise, unless sounds are switched off or the phone is on silent or vibrate.
//
// Usage: from Compose
//   val speaker = rememberSpeaker(on = sounds)
//   CompositionLocalProvider(LocalSpeaker provides speaker) { ... }
package com.animeshdali.appbudget.ui.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import kotlin.random.Random

// The loudspeaker for whatever is being drawn, or null where there is none, as in a preview.
internal val LocalSpeaker = staticCompositionLocalOf<Speaker?> { null }

internal class Speaker(context: Context) {

    // Whether sounds are switched on in the app.
    var on = true

    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val tracks = HashMap<Noise, AudioTrack>()

    fun play(noise: Noise) {
        if (!on || audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        try {
            val track = tracks.getOrPut(noise) { load(noise) }
            // GUARD: a phone that would not make the track gives one that throws when used.
            if (track.state != AudioTrack.STATE_INITIALIZED) return
            if (track.playState != AudioTrack.PLAYSTATE_STOPPED) track.stop()
            track.reloadStaticData()
            // Never quite the same twice. The bird varies a lot and the buttons only a little.
            val spread = if (noise == Noise.SQUEAK || noise == Noise.SQUAWK) 0.13 else 0.03
            track.playbackRate = (RATE * (1.0 - spread + 2 * spread * Random.nextDouble())).toInt()
            track.play()
        } catch (e: IllegalStateException) {
            // A noise is never worth stopping the app for.
        } catch (e: UnsupportedOperationException) {
            // No audio at all on this phone, which comes to the same thing.
        }
    }

    // Function that lets go of the loudspeaker.
    fun close() {
        tracks.values.forEach { it.release() }
        tracks.clear()
    }

    private fun load(noise: Noise): AudioTrack {
        val samples = Noises.samples(noise, RATE)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * 2)
            .build()
        track.write(samples, 0, samples.size)
        return track
    }

    private companion object {
        const val RATE = 44_100
    }
}

// Function that makes the loudspeaker, and lets go of it when the screen is left.
// Variables:
// on says whether sounds are switched on.
@Composable
internal fun rememberSpeaker(on: Boolean): Speaker {
    val context = LocalContext.current.applicationContext
    val speaker = remember(context) { Speaker(context) }
    speaker.on = on
    DisposableEffect(speaker) { onDispose { speaker.close() } }
    return speaker
}
