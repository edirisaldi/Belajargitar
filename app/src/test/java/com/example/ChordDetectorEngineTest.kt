package com.example

import com.example.audio.CapoHelper
import com.example.audio.ChordDetectorEngine
import com.example.audio.ChordMatch
import com.example.audio.ChordQuality
import com.example.audio.ChordStabilityPreset
import com.example.audio.PitchNotation
import com.example.audio.RawSongChromaFrame
import com.example.audio.SensitivityLevel
import com.example.audio.SongChordAnalyzer
import com.example.audio.SongChordSegment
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
import kotlin.random.Random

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

  private fun detectStableChord(frets: List<Int>): ChordMatch? {
    val engine = ChordDetectorEngine(sampleRate = 44100, fftSize = 8192)
    val frame = synthesizeGuitarChordFrame(frets)
    var result: ChordMatch? = null
    repeat(4) {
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
  fun `guitar focus features score higher tonality for harmonic chords than percussive noise`() {
    val engine = ChordDetectorEngine(sampleRate = 44100, fftSize = 8192)
    val harmonicFrame = synthesizeGuitarChordFrame(listOf(-1, 3, 2, 0, 1, 0))
    val rng = Random(42)
    val noiseFrame = FloatArray(8192) { (rng.nextFloat() * 2f - 1f) * 0.25f }

    val harmonicFeatures = engine.extractRawGuitarFeatures(harmonicFrame, guitarFocusMode = true)
    val noiseFeatures = engine.extractRawGuitarFeatures(noiseFrame, guitarFocusMode = true)

    assertTrue(
      "Harmonic guitar chord (${harmonicFeatures.tonality}) must exceed broadband noise (${noiseFeatures.tonality})",
      harmonicFeatures.tonality > noiseFeatures.tonality + 0.25f,
    )
  }

  @Test
  fun `song chord analyzer viterbi decoder ignores transient glitches under STABIL preset`() {
    val analyzer = SongChordAnalyzer()

    fun chromaFor(notes: List<Int>, scale: Float = 1f): FloatArray {
      val arr = FloatArray(12)
      notes.forEach { pc -> arr[pc] = scale }
      return arr
    }

    val cChroma = chromaFor(listOf(0, 4, 7))
    val cBass = chromaFor(listOf(0))
    val gChroma = chromaFor(listOf(7, 11, 2))
    val gBass = chromaFor(listOf(7))
    val drumOrVocalGlitchChroma = chromaFor(listOf(1, 6, 10))
    val glitchBass = chromaFor(listOf(6))

    // ~2.0s of C (22 frames @ 100ms) with a 2-frame low-tonality vocal/drum burst,
    // followed by ~2.0s of G (22 frames @ 100ms).
    val frames = (0 until 44).map { i ->
      val isGlitch = i in 9..10
      val isC = i < 22
      RawSongChromaFrame(
        timestampMs = i * 100L,
        rms = 0.12f,
        tonality = if (isGlitch) 0.15f else 0.85f,
        chroma = when {
          isGlitch -> drumOrVocalGlitchChroma
          isC -> cChroma
          else -> gChroma
        },
        bassChroma = when {
          isGlitch -> glitchBass
          isC -> cBass
          else -> gBass
        },
      )
    }

    val segments = analyzer.decodeGuitarChordSequence(
      rawFrames = frames,
      totalDurationMs = 4400L,
      rmsThreshold = 0.01f,
      notation = PitchNotation.SHARP,
      preset = ChordStabilityPreset.STABIL,
    )

    assertEquals(2, segments.size)
    assertEquals("C", segments[0].chord.displayName)
    assertEquals(0L, segments[0].startMs)
    assertEquals("G", segments[1].chord.displayName)
    assertEquals(4400L, segments[1].endMs)
  }

  @Test
  fun `capo helper transposes sounding chords to open shapes and recommends optimal fret`() {
    // Sounding Bb (10) with Capo Fret 3 -> G shape (7)
    assertEquals(7, CapoHelper.transposeRootForCapo(10, 3))
    // Sounding F (5) with Capo Fret 1 -> E shape (4)
    assertEquals(4, CapoHelper.transposeRootForCapo(5, 1))
    // Sounding C (0) with Capo Fret 2 -> Bb (10)
    assertEquals(10, CapoHelper.transposeRootForCapo(0, 2))

    fun seg(id: Long, root: Int, quality: ChordQuality, startMs: Long, endMs: Long): SongChordSegment {
      val match = ChordMatch(
        rootIndex = root,
        quality = quality,
        displayName = quality.formatName(root, PitchNotation.SHARP),
        subtitleIndonesian = quality.formatIndonesianSubtitle(root, PitchNotation.SHARP),
        confidence = 0.9f,
        activeNotes = quality.chordNotes(root, PitchNotation.SHARP),
        bassNote = null,
      )
      return SongChordSegment(
        id = id,
        startMs = startMs,
        endMs = endMs,
        chord = match,
        voicing = GuitarChordCatalog.getVoicing(root, quality),
      )
    }

    // Barre progression: G# (8), D# (3), Fm (5), C# (1) -> Capo Fret 1 yields G, D, Em, C!
    val segments = listOf(
      seg(1L, 8, ChordQuality.MAJOR, 0L, 2000L),
      seg(2L, 3, ChordQuality.MAJOR, 2000L, 4000L),
      seg(3L, 5, ChordQuality.MINOR, 4000L, 6000L),
      seg(4L, 1, ChordQuality.MAJOR, 6000L, 8000L),
    )

    val rec = CapoHelper.recommendBestCapo(segments, PitchNotation.SHARP)
    assertNotNull(rec)
    assertEquals(1, rec!!.recommendedFret)
    assertEquals(100, rec.openChordPercent)
    assertEquals(listOf("G", "D", "Em", "C"), rec.previewChords)
  }

  @Test
  fun `live engine transitions between C major and G major within 3 frames`() {
    val engine = ChordDetectorEngine(sampleRate = 44100, fftSize = 8192)
    val cFrame = synthesizeGuitarChordFrame(listOf(-1, 3, 2, 0, 1, 0))
    val gFrame = synthesizeGuitarChordFrame(listOf(3, 2, 0, 0, 0, 3))

    repeat(3) {
      engine.analyzeFrame(cFrame, SensitivityLevel.MEDIUM.rmsThreshold)
    }
    var switched: ChordMatch? = null
    repeat(3) {
      switched = engine.analyzeFrame(gFrame, SensitivityLevel.MEDIUM.rmsThreshold).detectedChord
    }

    assertNotNull(switched)
    assertEquals("G", switched!!.displayName)
  }

  @Test
  fun `beginner simple mode restricts song chords to major and minor only`() {
    val analyzer = SongChordAnalyzer()
    // Cmaj7 chroma (C, E, G, B) repeated across 20 frames (2s)
    val cmaj7Chroma = FloatArray(12).apply {
      this[0] = 1.0f // C
      this[4] = 0.9f // E
      this[7] = 0.8f // G
      this[11] = 0.85f // B (maj7)
    }
    val cBass = FloatArray(12).apply { this[0] = 1.0f }
    val frames = (0 until 20).map { i ->
      RawSongChromaFrame(
        timestampMs = i * 100L,
        rms = 0.14f,
        tonality = 0.9f,
        chroma = cmaj7Chroma,
        bassChroma = cBass,
      )
    }

    val simpleSegments = analyzer.decodeGuitarChordSequence(
      rawFrames = frames,
      totalDurationMs = 2000L,
      rmsThreshold = 0.01f,
      notation = PitchNotation.SHARP,
      preset = ChordStabilityPreset.STABIL,
      simpleChordsOnly = true,
    )

    assertEquals(1, simpleSegments.size)
    assertEquals(ChordQuality.MAJOR, simpleSegments[0].chord.quality)
    assertEquals("C", simpleSegments[0].chord.displayName)
  }
}
