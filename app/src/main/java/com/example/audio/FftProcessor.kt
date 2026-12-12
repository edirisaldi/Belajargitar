package com.example.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Pure Kotlin Cooley-Tukey Radix-2 FFT processor with precomputed Hann window and twiddle tables
 * for low-allocation real-time audio analysis.
 */
class FftProcessor(val size: Int) {
  init {
    require(size > 0 && (size and (size - 1)) == 0) { "FFT size must be a power of 2" }
  }

  private val hannWindow = FloatArray(size) { i ->
    (0.5 * (1.0 - cos(2.0 * PI * i / (size - 1)))).toFloat()
  }

  private val bitReversedIndices = IntArray(size).also { table ->
    val bits = Integer.numberOfTrailingZeros(size)
    for (i in 0 until size) {
      table[i] = Integer.reverse(i) ushr (32 - bits)
    }
  }

  private val cosTable = FloatArray(size / 2) { i -> cos(-2.0 * PI * i / size).toFloat() }
  private val sinTable = FloatArray(size / 2) { i -> sin(-2.0 * PI * i / size).toFloat() }

  private val real = FloatArray(size)
  private val imag = FloatArray(size)

  /**
   * Computes single-sided magnitude spectrum (size / 2 bins) of the windowed real input frame.
   */
  fun computeMagnitudeSpectrum(input: FloatArray, outMagnitudes: FloatArray) {
    require(input.size >= size) { "Input must have at least $size samples" }
    require(outMagnitudes.size >= size / 2) { "Output must have at least ${size / 2} bins" }

    for (i in 0 until size) {
      val j = bitReversedIndices[i]
      real[j] = input[i] * hannWindow[i]
      imag[j] = 0f
    }

    var halfStep = 1
    while (halfStep < size) {
      val step = halfStep shl 1
      val tableStride = size / step
      for (groupStart in 0 until size step step) {
        var tableIdx = 0
        for (pair in 0 until halfStep) {
          val i1 = groupStart + pair
          val i2 = i1 + halfStep
          val cosVal = cosTable[tableIdx]
          val sinVal = sinTable[tableIdx]
          val re2 = real[i2]
          val im2 = imag[i2]
          val tRe = cosVal * re2 - sinVal * im2
          val tIm = cosVal * im2 + sinVal * re2
          real[i2] = real[i1] - tRe
          imag[i2] = imag[i1] - tIm
          real[i1] += tRe
          imag[i1] += tIm
          tableIdx += tableStride
        }
      }
      halfStep = step
    }

    val scale = 2.0f / size
    val halfSize = size / 2
    for (k in 0 until halfSize) {
      outMagnitudes[k] = hypot(real[k], imag[k]) * scale
    }
  }
}
