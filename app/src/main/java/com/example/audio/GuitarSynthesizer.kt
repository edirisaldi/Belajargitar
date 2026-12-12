package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Karplus-Strong plucked guitar string synthesizer using AudioTrack so users can audition
 * chord voicings in the Kamus Chord library and compare against their real guitar.
 */
class GuitarSynthesizer(private val sampleRate: Int = 44100) {

  private val openStringMidi = intArrayOf(40, 45, 50, 55, 59, 64) // E2, A2, D3, G3, B3, E4

  suspend fun playChordStrum(
    frets: List<Int>,
    a4ReferenceHz: Float = 440f,
    durationSec: Float = 1.6f,
  ) = withContext(Dispatchers.Default) {
    if (frets.size != 6) return@withContext

    val totalSamples = (sampleRate * durationSec).toInt()
    val mixBuffer = FloatArray(totalSamples)
    val strumDelaySamples = (sampleRate * 0.028f).toInt()

    var activeStrings = 0
    for (stringIdx in 0 until 6) {
      val fret = frets[stringIdx]
      if (fret < 0) continue

      val midi = openStringMidi[stringIdx] + fret
      val freqHz = a4ReferenceHz * 2.0.pow((midi - 69) / 12.0).toFloat()
      val startSample = activeStrings * strumDelaySamples
      activeStrings++

      synthesizePluckedString(
        freqHz = freqHz,
        startSample = startSample,
        outMix = mixBuffer,
        decay = 0.9965f - stringIdx * 0.0004f,
      )
    }

    if (activeStrings == 0) return@withContext

    // Normalize softly and fade out tail
    var maxAbs = 0.001f
    for (s in mixBuffer) {
      val a = kotlin.math.abs(s)
      if (a > maxAbs) maxAbs = a
    }
    val gain = 0.78f / maxAbs
    val fadeSamples = (sampleRate * 0.15f).toInt()

    val pcm = ShortArray(totalSamples)
    for (i in 0 until totalSamples) {
      val env = if (i > totalSamples - fadeSamples) {
        (totalSamples - i).toFloat() / fadeSamples
      } else {
        1f
      }
      val sample = (mixBuffer[i] * gain * env).coerceIn(-1f, 1f)
      pcm[i] = (sample * 32767f).roundToInt().toShort()
    }

    playPcmBuffer(pcm)
  }

  suspend fun playReferenceTone(freqHz: Float, durationSec: Float = 1.2f) =
    withContext(Dispatchers.Default) {
      val totalSamples = (sampleRate * durationSec).toInt()
      val buffer = FloatArray(totalSamples)
      synthesizePluckedString(freqHz = freqHz, startSample = 0, outMix = buffer, decay = 0.9965f)

      var maxAbs = 0.001f
      for (s in buffer) {
        val a = kotlin.math.abs(s)
        if (a > maxAbs) maxAbs = a
      }
      val gain = 0.75f / maxAbs
      val pcm = ShortArray(totalSamples)
      val fadeSamples = (sampleRate * 0.12f).toInt()
      for (i in 0 until totalSamples) {
        val env = if (i > totalSamples - fadeSamples) {
          (totalSamples - i).toFloat() / fadeSamples
        } else {
          1f
        }
        pcm[i] = ((buffer[i] * gain * env).coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
      }
      playPcmBuffer(pcm)
    }

  private fun synthesizePluckedString(
    freqHz: Float,
    startSample: Int,
    outMix: FloatArray,
    decay: Float,
  ) {
    val period = (sampleRate / freqHz).roundToInt().coerceIn(20, 2000)
    val delayLine = FloatArray(period)
    val rng = Random(freqHz.toInt() * 31 + startSample)

    // Warm plucked excitation (filtered noise + gentle fundamental)
    for (i in 0 until period) {
      val noise = (rng.nextFloat() * 2f - 1f) * 0.65f
      val warmSine = kotlin.math.sin(2.0 * PI * i / period).toFloat() * 0.35f
      delayLine[i] = noise + warmSine
    }
    // Simple 1-pass lowpass smoothing on initial excitation for nylon/acoustic warmth
    for (i in 1 until period) {
      delayLine[i] = 0.5f * (delayLine[i] + delayLine[i - 1])
    }

    var ptr = 0
    for (n in startSample until outMix.size) {
      val nextPtr = (ptr + 1) % period
      val avg = 0.5f * (delayLine[ptr] + delayLine[nextPtr]) * decay
      outMix[n] += delayLine[ptr]
      delayLine[ptr] = avg
      ptr = nextPtr
    }
  }

  private fun playPcmBuffer(pcm: ShortArray) {
    val minBufBytes = AudioTrack.getMinBufferSize(
      sampleRate,
      AudioFormat.CHANNEL_OUT_MONO,
      AudioFormat.ENCODING_PCM_16BIT,
    )
    val byteCount = maxOf(minBufBytes, pcm.size * 2)
    val track = AudioTrack.Builder()
      .setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
          .build(),
      )
      .setAudioFormat(
        AudioFormat.Builder()
          .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
          .setSampleRate(sampleRate)
          .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
          .build(),
      )
      .setTransferMode(AudioTrack.MODE_STATIC)
      .setBufferSizeInBytes(pcm.size * 2)
      .build()

    try {
      track.write(pcm, 0, pcm.size)
      track.play()
      val waitMs = ((pcm.size.toFloat() / sampleRate) * 1000f).toLong().coerceAtMost(2000L)
      Thread.sleep(waitMs)
    } catch (_: Throwable) {
    } finally {
      try {
        track.stop()
      } catch (_: IllegalStateException) {
      }
      track.release()
    }
  }
}
