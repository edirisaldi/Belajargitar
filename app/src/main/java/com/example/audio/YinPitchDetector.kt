package com.example.audio

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Pure Kotlin YIN fundamental frequency detector for accurate single-string guitar tuning.
 */
class YinPitchDetector(
  private val sampleRate: Int = 44100,
  private val threshold: Float = 0.16f,
) {
  private val guitarStandardHz = floatArrayOf(82.41f, 110.00f, 146.83f, 196.00f, 246.94f, 329.63f)

  fun detectPitch(
    samples: FloatArray,
    a4ReferenceHz: Float = 440f,
    notation: PitchNotation = PitchNotation.SHARP,
  ): TunerPitchResult? {
    val halfLen = minOf(samples.size / 2, 2048)
    if (halfLen < 512) return null

    // Guitar fundamental range ~65 Hz (C2) to 900 Hz
    val minTau = maxOf(16, (sampleRate / 900f).toInt())
    val maxTau = minOf(halfLen - 2, (sampleRate / 65f).toInt())
    if (maxTau <= minTau) return null

    val diff = FloatArray(maxTau + 1)
    for (tau in 1..maxTau) {
      var sum = 0f
      for (j in 0 until halfLen) {
        val d = samples[j] - samples[j + tau]
        sum += d * d
      }
      diff[tau] = sum
    }

    // Cumulative mean normalized difference function (CMNDF)
    val cmndf = FloatArray(maxTau + 1)
    cmndf[0] = 1f
    var runningSum = 0f
    for (tau in 1..maxTau) {
      runningSum += diff[tau]
      cmndf[tau] = if (runningSum > 1e-9f) diff[tau] * tau / runningSum else 1f
    }

    // Find first dip below threshold
    var tauEstimate = -1
    var tau = minTau
    while (tau <= maxTau) {
      if (cmndf[tau] < threshold) {
        while (tau + 1 <= maxTau && cmndf[tau + 1] < cmndf[tau]) {
          tau++
        }
        tauEstimate = tau
        break
      }
      tau++
    }

    if (tauEstimate == -1) return null

    // Parabolic interpolation around tauEstimate
    val betterTau = if (tauEstimate in 1 until maxTau) {
      val s0 = cmndf[tauEstimate - 1]
      val s1 = cmndf[tauEstimate]
      val s2 = cmndf[tauEstimate + 1]
      val denom = 2f * (2f * s1 - s2 - s0)
      if (abs(denom) > 1e-9f) {
        tauEstimate + ((s2 - s0) / denom).coerceIn(-0.5f, 0.5f)
      } else {
        tauEstimate.toFloat()
      }
    } else {
      tauEstimate.toFloat()
    }

    val frequencyHz = sampleRate / betterTau
    if (frequencyHz !in 65f..900f) return null

    val clarity = (1f - cmndf[tauEstimate]).coerceIn(0f, 1f)
    val midiFloat = 69.0 + 12.0 * (ln(frequencyHz.toDouble() / a4ReferenceHz.toDouble()) / LN_2)
    val nearestMidi = midiFloat.roundToInt()
    val centsOffset = ((midiFloat - nearestMidi) * 100.0).toFloat().coerceIn(-50f, 50f)
    val pitchClass = ((nearestMidi % 12) + 12) % 12
    val octave = (nearestMidi / 12) - 1

    // Find nearest standard guitar string (0 = Low E2 .. 5 = High E4)
    val scaleFactor = a4ReferenceHz / 440f
    var nearestStringIdx: Int? = null
    var minSemitoneDist = Float.MAX_VALUE
    for (i in guitarStandardHz.indices) {
      val targetHz = guitarStandardHz[i] * scaleFactor
      val semitones = abs(12f * (ln(frequencyHz / targetHz) / LN_2.toFloat()))
      if (semitones < minSemitoneDist) {
        minSemitoneDist = semitones
        nearestStringIdx = i
      }
    }

    return TunerPitchResult(
      frequencyHz = frequencyHz,
      noteName = NoteNames.nameOf(pitchClass, notation),
      octave = octave,
      centsOffset = centsOffset,
      clarity = clarity,
      nearestGuitarStringIndex = if (minSemitoneDist <= 3.0f) nearestStringIdx else null,
    )
  }

  companion object {
    private val LN_2 = ln(2.0)
  }
}
