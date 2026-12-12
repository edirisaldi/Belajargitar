package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Real-time guitar chord recognition engine using Harmonic Pitch Class Profile (HPCP),
 * bass-register weighting, template matching with non-chord penalty, and strum-aware smoothing.
 */
class ChordDetectorEngine(
  val sampleRate: Int = 44100,
  val fftSize: Int = 8192,
) {
  private val fft = FftProcessor(fftSize)
  private val magnitudes = FloatArray(fftSize / 2)
  private val smoothedChroma = FloatArray(12)
  private val smoothedBassChroma = FloatArray(12)

  private var prevRms = 0f
  private var lastStableChord: ChordMatch? = null
  private var candidateKey: String? = null
  private var candidateStreak: Int = 0
  private var silentFrames: Int = 0

  fun reset() {
    smoothedChroma.fill(0f)
    smoothedBassChroma.fill(0f)
    prevRms = 0f
    lastStableChord = null
    candidateKey = null
    candidateStreak = 0
    silentFrames = 0
  }

  fun analyzeFrame(
    samples: FloatArray,
    rmsThreshold: Float = SensitivityLevel.MEDIUM.rmsThreshold,
    a4ReferenceHz: Float = 440f,
    notation: PitchNotation = PitchNotation.SHARP,
  ): AudioAnalysisFrame {
    var sumSq = 0.0
    val len = minOf(samples.size, fftSize)
    for (i in 0 until len) {
      val s = samples[i].toDouble()
      sumSq += s * s
    }
    val rms = kotlin.math.sqrt(sumSq / len).toFloat()
    val rmsDb = if (rms > 1e-7f) (20f * log10(rms)).coerceIn(-80f, 0f) else -80f

    fft.computeMagnitudeSpectrum(samples, magnitudes)

    val isSignalActive = rms >= rmsThreshold
    val isStrumOnset = isSignalActive && rms > prevRms * 1.75f && rms > rmsThreshold * 1.8f

    if (!isSignalActive) {
      silentFrames++
      // Decay smoothed chroma gradually during brief pauses, clear after ~1.4 seconds of silence
      for (i in 0 until 12) {
        smoothedChroma[i] *= 0.80f
        smoothedBassChroma[i] *= 0.80f
      }
      if (silentFrames > 30) {
        lastStableChord = null
        candidateKey = null
        candidateStreak = 0
      }
      prevRms = rms
      return AudioAnalysisFrame(
        rms = rms,
        rmsDb = rmsDb,
        isSignalActive = false,
        isStrumOnset = false,
        chroma = smoothedChroma.copyOf(),
        spectrumBands = extractSpectrumBands(magnitudes),
        detectedChord = if (silentFrames <= 30) lastStableChord else null,
        tunerPitch = null,
      )
    }

    silentFrames = 0

    val frameChroma = FloatArray(12)
    val frameBassChroma = FloatArray(12)
    computeGuitarHpcp(
      magnitudes = magnitudes,
      a4ReferenceHz = a4ReferenceHz,
      outChroma = frameChroma,
      outBassChroma = frameBassChroma,
    )

    // On a fresh strum attack, flush stale chord memory fast so new chords snap cleanly
    val alpha = if (isStrumOnset) 0.72f else 0.36f
    for (i in 0 until 12) {
      smoothedChroma[i] = smoothedChroma[i] * (1f - alpha) + frameChroma[i] * alpha
      smoothedBassChroma[i] = smoothedBassChroma[i] * (1f - alpha) + frameBassChroma[i] * alpha
    }

    val normalizedChroma = normalizeVector(smoothedChroma)
    val normalizedBass = normalizeVector(smoothedBassChroma)

    val rawBest = classifyChord(normalizedChroma, normalizedBass, notation)

    val stable = updateHysteresis(rawBest, isStrumOnset)
    prevRms = rms

    return AudioAnalysisFrame(
      rms = rms,
      rmsDb = rmsDb,
      isSignalActive = true,
      isStrumOnset = isStrumOnset,
      chroma = normalizedChroma,
      spectrumBands = extractSpectrumBands(magnitudes),
      detectedChord = stable,
      tunerPitch = null,
    )
  }

  internal fun computeGuitarHpcp(
    magnitudes: FloatArray,
    a4ReferenceHz: Float,
    outChroma: FloatArray,
    outBassChroma: FloatArray,
  ) {
    outChroma.fill(0f)
    outBassChroma.fill(0f)

    val binHz = sampleRate.toFloat() / fftSize.toFloat()
    val minBin = max(2, (72f / binHz).toInt())
    val maxBin = minOf(magnitudes.size - 3, (2200f / binHz).toInt())

    // Compute local spectral peak floor to reject broadband room noise
    var totalMag = 0f
    for (k in minBin..maxBin) {
      totalMag += magnitudes[k]
    }
    val avgMag = totalMag / max(1, maxBin - minBin + 1)
    val peakFloor = avgMag * 1.4f

    for (k in minBin..maxBin) {
      val m = magnitudes[k]
      if (m <= peakFloor) continue

      // Local peak emphasis: give full credit to spectral peaks, reduced credit to skirts
      val isLocalPeak = m >= magnitudes[k - 1] && m >= magnitudes[k + 1]
      val peakFactor = if (isLocalPeak) 1.0f else 0.25f

      // Parabolic interpolation for sub-bin frequency accuracy
      val freq = if (isLocalPeak) {
        val alpha = magnitudes[k - 1]
        val beta = magnitudes[k]
        val gamma = magnitudes[k + 1]
        val denom = alpha - 2f * beta + gamma
        val delta = if (abs(denom) > 1e-9f) (0.5f * (alpha - gamma) / denom).coerceIn(-0.5f, 0.5f) else 0f
        (k + delta) * binHz
      } else {
        k * binHz
      }

      if (freq < 72f || freq > 2200f) continue

      // Logarithmic dynamic compression so higher strings remain audible alongside bass strings
      val compressedMag = m.pow(0.62f) * peakFactor

      // Frequency weighting tailored for guitar body (80 Hz - 700 Hz fundamentals & low harmonics)
      val freqWeight = when {
        freq < 95f -> 0.85f
        freq <= 680f -> 1.0f
        freq <= 1200f -> 0.72f
        else -> 0.38f
      }

      val midiFloat = 69.0 + 12.0 * (ln(freq.toDouble() / a4ReferenceHz.toDouble()) / LN_2)
      val nearestMidi = midiFloat.roundToInt()
      val semitoneError = abs(midiFloat - nearestMidi).toFloat()

      // Reject off-pitch noise between semitones using a crisp raised-cosine window
      if (semitoneError < 0.45f) {
        val tuningWeight = cos((semitoneError / 0.45f) * (PI.toFloat() / 2f)).let { it * it }
        val pitchClass = ((nearestMidi % 12) + 12) % 12
        val contribution = compressedMag * freqWeight * tuningWeight
        outChroma[pitchClass] += contribution

        // Guitar bass register: E2 (82 Hz) up to C4 (261 Hz)
        if (freq in 72f..265f) {
          val bassBias = if (freq < 170f) 1.35f else 0.85f
          outBassChroma[pitchClass] += compressedMag * tuningWeight * bassBias
        }
      }
    }
  }

  internal fun classifyChord(
    chroma: FloatArray,
    bassChroma: FloatArray,
    notation: PitchNotation,
  ): ChordMatch? {
    val chromaEnergy = chroma.sum()
    if (chromaEnergy < 0.05f) return null

    // Find strongest bass pitch class if significant
    var bestBassIdx = -1
    var bestBassVal = 0f
    for (i in 0 until 12) {
      if (bassChroma[i] > bestBassVal) {
        bestBassVal = bassChroma[i]
        bestBassIdx = i
      }
    }
    val hasClearBass = bestBassVal >= 0.35f

    data class ScoredCandidate(
      val rootIndex: Int,
      val quality: ChordQuality,
      val score: Float,
    )

    val candidates = ArrayList<ScoredCandidate>(12 * ChordQuality.entries.size)

    for (root in 0 until 12) {
      for (quality in ChordQuality.entries) {
        val intervals = quality.intervals
        val weights = quality.weights

        var templateEnergy = 0f
        var templateNormSq = 0f
        var inChordMask = 0

        for (i in intervals.indices) {
          val pc = (root + intervals[i]) % 12
          val w = weights[i]
          templateEnergy += chroma[pc] * w
          templateNormSq += w * w
          inChordMask = inChordMask or (1 shl pc)
        }

        // Cosine similarity between chord template and chroma vector
        val chromaNorm = kotlin.math.sqrt(chroma.fold(0f) { acc, v -> acc + v * v })
        val templateNorm = kotlin.math.sqrt(templateNormSq)
        val cosineSim = if (chromaNorm > 1e-6f && templateNorm > 1e-6f) {
          templateEnergy / (chromaNorm * templateNorm)
        } else {
          0f
        }

        // Penalize strong notes outside this chord template
        var outOfChordPenalty = 0f
        for (pc in 0 until 12) {
          if ((inChordMask and (1 shl pc)) == 0 && chroma[pc] > 0.22f) {
            outOfChordPenalty += chroma[pc] * 0.24f
          }
        }

        // Bass root awareness: strongly favors the root matching the lowest plucked string
        val bassBonus = if (hasClearBass) {
          when {
            bestBassIdx == root -> 0.14f * bestBassVal
            (inChordMask and (1 shl bestBassIdx)) != 0 -> 0.02f
            else -> -0.09f * bestBassVal
          }
        } else {
          0f
        }

        // Ensure the root itself has meaningful presence
        val rootPresenceBonus = if (chroma[root] < 0.25f) -0.18f else 0f

        val finalScore =
          (cosineSim * quality.parsimonyPrior) - outOfChordPenalty + bassBonus + rootPresenceBonus

        candidates.add(ScoredCandidate(root, quality, finalScore))
      }
    }

    candidates.sortByDescending { it.score }
    val best = candidates.firstOrNull() ?: return null
    if (best.score < 0.42f) return null

    val second = candidates.getOrNull(1)
    val margin = if (second != null) (best.score - second.score).coerceIn(0f, 0.35f) else 0.2f
    val confidence = ((best.score * 0.78f) + (margin * 0.65f)).coerceIn(0.35f, 0.99f)

    return ChordMatch(
      rootIndex = best.rootIndex,
      quality = best.quality,
      displayName = best.quality.formatName(best.rootIndex, notation),
      subtitleIndonesian = best.quality.formatIndonesianSubtitle(best.rootIndex, notation),
      confidence = confidence,
      activeNotes = best.quality.chordNotes(best.rootIndex, notation),
      bassNote = if (hasClearBass) NoteNames.nameOf(bestBassIdx, notation) else null,
      runnerUpName = second?.takeIf { it.score >= 0.40f }
        ?.let { it.quality.formatName(it.rootIndex, notation) },
    )
  }

  private fun updateHysteresis(rawBest: ChordMatch?, isStrumOnset: Boolean): ChordMatch? {
    if (rawBest == null) return lastStableChord

    val key = "${rawBest.rootIndex}:${rawBest.quality.name}"
    if (isStrumOnset && rawBest.confidence >= 0.62f) {
      candidateKey = key
      candidateStreak = 2
      lastStableChord = rawBest
      return rawBest
    }

    if (key == candidateKey) {
      candidateStreak++
    } else {
      candidateKey = key
      candidateStreak = 1
    }

    val currentStableKey = lastStableChord?.let { "${it.rootIndex}:${it.quality.name}" }
    if (lastStableChord == null || currentStableKey == key) {
      if (candidateStreak >= 2 || rawBest.confidence >= 0.65f) {
        lastStableChord = rawBest
      }
    } else if (candidateStreak >= 3 || (candidateStreak >= 2 && rawBest.confidence >= 0.76f)) {
      lastStableChord = rawBest
    }

    return lastStableChord
  }

  private fun normalizeVector(vec: FloatArray): FloatArray {
    var maxVal = 0f
    for (v in vec) {
      if (v > maxVal) maxVal = v
    }
    if (maxVal < 1e-6f) return FloatArray(vec.size)
    return FloatArray(vec.size) { i -> (vec[i] / maxVal).coerceIn(0f, 1f) }
  }

  private fun extractSpectrumBands(magnitudes: FloatArray): List<Float> {
    val bandCount = 24
    val binHz = sampleRate.toFloat() / fftSize.toFloat()
    val bands = ArrayList<Float>(bandCount)
    // Log-spaced bands from 75 Hz to 2400 Hz
    val minLog = ln(75.0)
    val maxLog = ln(2400.0)
    for (b in 0 until bandCount) {
      val fStart = kotlin.math.exp(minLog + (maxLog - minLog) * b / bandCount).toFloat()
      val fEnd = kotlin.math.exp(minLog + (maxLog - minLog) * (b + 1) / bandCount).toFloat()
      val kStart = max(1, (fStart / binHz).toInt())
      val kEnd = minOf(magnitudes.size - 1, max(kStart, (fEnd / binHz).toInt()))
      var peak = 0f
      for (k in kStart..kEnd) {
        if (magnitudes[k] > peak) peak = magnitudes[k]
      }
      val normalized = (peak.pow(0.45f) * 3.8f).coerceIn(0f, 1f)
      bands.add(normalized)
    }
    return bands
  }

  companion object {
    private val LN_2 = ln(2.0)
  }
}
