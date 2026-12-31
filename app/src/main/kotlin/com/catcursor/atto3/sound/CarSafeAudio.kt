package com.catcursor.atto3.sound

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Car-safe gentle synthetic meow sound.
 * Uses USAGE_ASSISTANCE_SONIFICATION and NO AudioFocus request so Spotify / YouTube Music / Google Maps never pause or duck.
 */
class CarSafeAudio {
    @Volatile
    private var playing = false

    fun playGentleMeow(volume: Float) {
        if (playing) return
        val clampedVol = volume.coerceIn(0.05f, 1.0f) * 0.35f
        playing = true
        thread(isDaemon = true, name = "CatMeowAudio") {
            var track: AudioTrack? = null
            try {
                val sampleRate = 22050
                val durationSec = 0.34f
                val count = (sampleRate * durationSec).toInt()
                val samples = ShortArray(count)

                var phase = 0.0
                for (i in 0 until count) {
                    val t = i.toFloat() / sampleRate
                    val u = t / durationSec
                    // Soft rising-then-falling meow formant contour
                    val freq = when {
                        u < 0.35f -> 560f + (u / 0.35f) * 280f
                        else -> 840f - ((u - 0.35f) / 0.65f) * 320f
                    }
                    val env = sin(u * PI).toFloat() * exp(-u * 1.4f)
                    phase += 2.0 * PI * freq / sampleRate
                    val wave = (sin(phase) * 0.72 + sin(phase * 2.0) * 0.22 + sin(phase * 3.0) * 0.06)
                    val s = (wave * env * clampedVol * Short.MAX_VALUE).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    samples[i] = s.toShort()
                }

                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()

                val format = AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()

                track = AudioTrack(
                    attrs,
                    format,
                    samples.size * 2,
                    AudioTrack.MODE_STATIC,
                    AudioManager.AUDIO_SESSION_ID_GENERATE
                )
                track.write(samples, 0, samples.size)
                track.play()
                Thread.sleep(380)
            } catch (_: Throwable) {
                // Ignore audio errors on car head units without sonification route
            } finally {
                runCatching { track?.stop() }
                runCatching { track?.release() }
                playing = false
            }
        }
    }
}
