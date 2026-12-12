package com.example

import com.example.audio.ChordDetectorEngine
import com.example.audio.ChordMatch
import com.example.audio.ChordQuality
import com.example.audio.PitchNotation
import com.example.audio.SensitivityLevel
import com.example.audio.SongChordAnalyzer
import com.example.audio.YinPitchDetector
import com.example.data.GuitarChordCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

class ChordDetectorEngineTest {

  private fun synthesizeGuitarChordFrame(
    frets: List<Int>,
    sampleRate: Int = 44100,
    numSamples: Int = 8192,
  ): FloatArray {
    val openMidi = intArrayOf(40, 45, 50, 55, 59, 64)
    val buffer = FloatArray(numSamples)
    for (s in 0 until 6) {
      val fret = frets[s]
      if (fret < 0) continue
      val midi = openMidi[s] + fret
      val freq = 440.0 * 2.0.pow((midi - 69) / 12.0)
      for (i in 0 until numSamples) {
        val t = i.toDouble() / sampleRate
        // Fundamental + 2nd + 3rd harmonic simulating acoustic guitar timbre
        val sample = 0.55 * sin(2.0 * PI * freq * t) +
          0.25 * sin(2.0 * PI * (freq * 2.0) * t) +
          0.12 * sin(2.0 * PI * (freq * 3.0) * t)
        buffer[i] += (sample * 0.14).toFloat()
      }
    }
    return buffer
  }

  private fun detectStableChord(frets: List<Int>): com.example.audio.ChordMatch? {
    val engine = ChordDetectorEngine(sampleRate = 44100, fftSize = 8192)
    val frame = synthesizeGuitarChordFrame(frets)
    var result: com.example.audio.ChordMatch? = null
    repeat(3) {
      result = engine.analyzeFrame(
        samples = frame,
        rmsThreshold = SensitivityLevel.MEDIUM.rmsThreshold,
        a4ReferenceHz = 440f,
        notation = PitchNotation.SHARP,
      ).detectedChord
    }
    return result
  }

  @Test
  fun `detects C major open chord accurately`() {
    val match = detectStableChord(listOf(-1, 3, 2, 0, 1, 0))
    assertNotNull(match)
    assertEquals(0, match!!.rootIndex)
    assertEquals(ChordQuality.MAJOR, match.quality)
    assertEquals("C", match.displayName)
  }

  @Test
  fun `detects A minor open chord accurately`() {
    val match = detectStableChord(listOf(-1, 0, 2, 2, 1, 0))
    assertNotNull(match)
    assertEquals(9, match!!.rootIndex)
    assertEquals(ChordQuality.MINOR, match.quality)
    assertEquals("Am", match.displayName)
  }

  @Test
  fun `detects G major open chord accurately`() {
    val match = detectStableChord(listOf(3, 2, 0, 0, 0, 3))
    assertNotNull(match)
    assertEquals(7, match!!.rootIndex)
    assertEquals(ChordQuality.MAJOR, match.quality)
    assertEquals("G", match.displayName)
  }

  @Test
  fun `detects D major open chord accurately`() {
    val match = detectStableChord(listOf(-1, -1, 0, 2, 3, 2))
    assertNotNull(match)
    assertEquals(2, match!!.rootIndex)
    assertEquals(ChordQuality.MAJOR, match.quality)
    assertEquals("D", match.displayName)
  }

  @Test
  fun `detects E minor open chord accurately`() {
    val match = detectStableChord(listOf(0, 2, 2, 0, 0, 0))
    assertNotNull(match)
    assertEquals(4, match!!.rootIndex)
    assertEquals(ChordQuality.MINOR, match.quality)
    assertEquals("Em", match.displayName)
  }

  @Test
  fun `yin tuner detects low E2 and high E4 strings accurately`() {
    val tuner = YinPitchDetector(sampleRate = 44100)
    val lowE = FloatArray(4096) { i ->
      val t = i / 44100.0
      (0.5 * sin(2.0 * PI * 82.41 * t) + 0.2 * sin(2.0 * PI * 164.82 * t)).toFloat()
    }
    val lowResult = tuner.detectPitch(lowE)
    assertNotNull(lowResult)
    assertEquals("E", lowResult!!.noteName)
    assertEquals(2, lowResult.octave)
    assertTrue("Cents offset should be within ±3¢", abs(lowResult.centsOffset) < 3f)

    val highE = FloatArray(4096) { i ->
      val t = i / 44100.0
      (0.6 * sin(2.0 * PI * 329.63 * t)).toFloat()
    }
    val highResult = tuner.detectPitch(highE)
    assertNotNull(highResult)
    assertEquals("E", highResult!!.noteName)
    assertEquals(4, highResult.octave)
    assertTrue("Cents offset should be within ±3¢", abs(highResult.centsOffset) < 3f)
  }

  @Test
  fun `chord catalog covers all roots and qualities with 6 strings`() {
    val all = GuitarChordCatalog.allChords()
    assertEquals(12 * ChordQuality.entries.size, all.size)
    all.forEach { voicing ->
      assertEquals(6, voicing.frets.size)
      assertEquals(6, voicing.fingers.size)
    }
  }

  @Test
  fun `song chord analyzer merges frames and filters single-frame glitches`() {
    val analyzer = SongChordAnalyzer()
    fun matchOf(root: Int, quality: ChordQuality, conf: Float = 0.85f) = ChordMatch(
      rootIndex = root,
      quality = quality,
      displayName = quality.formatName(root, PitchNotation.SHARP),
      subtitleIndonesian = quality.formatIndonesianSubtitle(root, PitchNotation.SHARP),
      confidence = conf,
      activeNotes = quality.chordNotes(root, PitchNotation.SHARP),
      bassNote = null,
    )

    val cMatch = matchOf(0, ChordQuality.MAJOR)
    val glitchMatch = matchOf(6, ChordQuality.DIM, 0.55f)
    val gMatch = matchOf(7, ChordQuality.MAJOR)

    // 10 frames of C (0..900ms, with a 1-frame glitch at 400ms), followed by 10 frames of G (1000..1900ms)
    val frames = (0 until 20).map { i ->
      val chord = when {
        i == 4 -> glitchMatch
        i < 10 -> cMatch
        else -> gMatch
      }
      SongChordAnalyzer.RawFramePrediction(
        timestampMs = i * 100L,
        rms = 0.1f,
        chord = chord,
      )
    }

    val segments = analyzer.buildCleanSegments(
      rawFrames = frames,
      totalDurationMs = 2000L,
      notation = PitchNotation.SHARP,
    )

    assertEquals(2, segments.size)
    assertEquals("C", segments[0].chord.displayName)
    assertEquals(0L, segments[0].startMs)
    assertEquals("G", segments[1].chord.displayName)
    assertEquals(2000L, segments[1].endMs)
  }
}
