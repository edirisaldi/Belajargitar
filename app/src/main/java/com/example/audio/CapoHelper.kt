package com.example.audio

import com.example.data.GuitarChordCatalog
import com.example.data.GuitarChordVoicing
import kotlin.math.roundToInt

data class CapoRecommendation(
  val recommendedFret: Int,
  val openChordPercent: Int,
  val previewChords: List<String>,
  val baseKeyLabel: String,
)

/**
 * Guitar Capo transposition and open-chord playability helper.
 * Placing a capo on fret K raises all open strings by +K semitones, so to sound chord R
 * the guitarist fingers shape (R - K) mod 12 relative to the capo.
 */
object CapoHelper {
  const val MAX_CAPO_FRET = 9

  fun transposeRootForCapo(soundingRootIndex: Int, capoFret: Int): Int {
    val safeCapo = capoFret.coerceIn(0, MAX_CAPO_FRET)
    return (((soundingRootIndex - safeCapo) % 12) + 12) % 12
  }

  fun soundingRootFromShape(shapeRootIndex: Int, capoFret: Int): Int {
    val safeCapo = capoFret.coerceIn(0, MAX_CAPO_FRET)
    return (((shapeRootIndex + safeCapo) % 12) + 12) % 12
  }

  fun transposeMatchForCapo(
    match: ChordMatch,
    capoFret: Int,
    notation: PitchNotation,
  ): ChordMatch {
    val safeCapo = capoFret.coerceIn(0, MAX_CAPO_FRET)
    if (safeCapo == 0) return match
    val shapeRoot = transposeRootForCapo(match.rootIndex, safeCapo)
    return match.copy(
      rootIndex = shapeRoot,
      displayName = match.quality.formatName(shapeRoot, notation),
      subtitleIndonesian = match.quality.formatIndonesianSubtitle(shapeRoot, notation),
      activeNotes = match.quality.chordNotes(shapeRoot, notation),
      bassNote = null,
    )
  }

  fun transposeVoicingForCapo(
    soundingVoicing: GuitarChordVoicing,
    capoFret: Int,
  ): GuitarChordVoicing {
    val safeCapo = capoFret.coerceIn(0, MAX_CAPO_FRET)
    if (safeCapo == 0) return soundingVoicing
    val shapeRoot = transposeRootForCapo(soundingVoicing.rootIndex, safeCapo)
    return GuitarChordCatalog.getVoicing(shapeRoot, soundingVoicing.quality)
  }

  /**
   * Scores how beginner-friendly / open-position a chord shape is on standard guitar tuning.
   * Returns 1.0f for core open chords (C, G, D, A, E, Am, Em, Dm), 0.75f for easy open 7/sus chords,
   * and 0.0f for full barre chords.
   */
  fun openPlayabilityScore(rootIndex: Int, quality: ChordQuality): Float {
    val r = ((rootIndex % 12) + 12) % 12
    return when (quality) {
      ChordQuality.MAJOR -> when (r) {
        0, 2, 4, 7, 9 -> 1.0f // C, D, E, G, A
        5 -> 0.45f // F (mini barre / partial)
        else -> 0.0f
      }
      ChordQuality.MINOR -> when (r) {
        2, 4, 9 -> 1.0f // Dm, Em, Am
        else -> 0.0f
      }
      ChordQuality.SEVENTH -> when (r) {
        0, 2, 4, 7, 9, 11 -> 0.85f // C7, D7, E7, G7, A7, B7
        else -> 0.0f
      }
      ChordQuality.MAJOR_SEVENTH -> when (r) {
        0, 2, 5, 7, 9 -> 0.85f // Cmaj7, Dmaj7, Fmaj7, Gmaj7, Amaj7
        else -> 0.0f
      }
      ChordQuality.MINOR_SEVENTH -> when (r) {
        2, 4, 9 -> 0.85f // Dm7, Em7, Am7
        else -> 0.0f
      }
      ChordQuality.SUS4, ChordQuality.SUS2, ChordQuality.ADD9 -> when (r) {
        0, 2, 4, 7, 9 -> 0.85f
        else -> 0.0f
      }
      ChordQuality.DIM, ChordQuality.POWER_5 -> 0.25f
    }
  }

  /**
   * Evaluates capo positions 0..9 for a song's chord progression and recommends the lowest capo
   * fret that maximizes comfortable open guitar chord shapes.
   */
  fun recommendBestCapo(
    segments: List<SongChordSegment>,
    notation: PitchNotation,
  ): CapoRecommendation? {
    if (segments.isEmpty()) return null

    var bestCapo = 0
    var bestWeightedScore = Float.NEGATIVE_INFINITY
    var bestRawOpenRatio = 0f

    for (capo in 0..MAX_CAPO_FRET) {
      var totalDur = 0f
      var openScoreSum = 0f

      for (seg in segments) {
        val dur = (seg.endMs - seg.startMs).coerceAtLeast(250L).toFloat()
        val shapeRoot = transposeRootForCapo(seg.chord.rootIndex, capo)
        val playability = openPlayabilityScore(shapeRoot, seg.chord.quality)
        totalDur += dur
        openScoreSum += playability * dur
      }

      if (totalDur <= 0f) continue
      val rawRatio = (openScoreSum / totalDur).coerceIn(0f, 1f)
      // Slight penalty on higher frets so fret 0 or lower frets win ties cleanly
      val adjustedScore = rawRatio - (capo * 0.012f)

      if (adjustedScore > bestWeightedScore) {
        bestWeightedScore = adjustedScore
        bestCapo = capo
        bestRawOpenRatio = rawRatio
      }
    }

    val fret0Score = run {
      var totalDur = 0f
      var sum = 0f
      for (seg in segments) {
        val dur = (seg.endMs - seg.startMs).coerceAtLeast(250L).toFloat()
        totalDur += dur
        sum += openPlayabilityScore(seg.chord.rootIndex, seg.chord.quality) * dur
      }
      if (totalDur > 0f) sum / totalDur else 0f
    }

    // Only recommend moving capo if it noticeably improves playability over open tuning
    if (bestCapo > 0 && bestRawOpenRatio < fret0Score + 0.14f) {
      bestCapo = 0
      bestRawOpenRatio = fret0Score
    }

    val previewChords = segments
      .map { seg ->
        val shapeRoot = transposeRootForCapo(seg.chord.rootIndex, bestCapo)
        seg.chord.quality.formatName(shapeRoot, notation)
      }
      .distinct()
      .take(4)

    val dominantShape = segments
      .groupBy { transposeRootForCapo(it.chord.rootIndex, bestCapo) to it.chord.quality }
      .maxByOrNull { (_, list) -> list.sumOf { (it.endMs - it.startMs).coerceAtLeast(1L) } }
      ?.key

    val baseKeyLabel = dominantShape?.let { (root, q) ->
      q.formatName(root, notation)
    } ?: (previewChords.firstOrNull() ?: "-")

    return CapoRecommendation(
      recommendedFret = bestCapo,
      openChordPercent = (bestRawOpenRatio * 100f).roundToInt().coerceIn(0, 100),
      previewChords = previewChords,
      baseKeyLabel = baseKeyLabel,
    )
  }
}
