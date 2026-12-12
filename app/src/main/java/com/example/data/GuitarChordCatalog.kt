package com.example.data

import com.example.audio.ChordQuality
import com.example.audio.NoteNames
import com.example.audio.PitchNotation

/**
 * Fretboard fingering representation for a 6-string guitar in standard E-A-D-G-B-E tuning.
 * [frets] contains 6 elements from string 6 (Low E) to string 1 (High E):
 * -1 = muted (X), 0 = open (O), >0 = absolute fret number.
 */
data class GuitarChordVoicing(
  val rootIndex: Int,
  val quality: ChordQuality,
  val frets: List<Int>,
  val fingers: List<Int>,
  val baseFret: Int = 1,
  val barreFret: Int? = null,
) {
  fun displayName(notation: PitchNotation): String = quality.formatName(rootIndex, notation)
  fun subtitleIndonesian(notation: PitchNotation): String =
    quality.formatIndonesianSubtitle(rootIndex, notation)
  fun notes(notation: PitchNotation): List<String> = quality.chordNotes(rootIndex, notation)
}

object GuitarChordCatalog {
  private val openVoicings: Map<Pair<Int, ChordQuality>, GuitarChordVoicing> = listOf(
    // C (0)
    GuitarChordVoicing(0, ChordQuality.MAJOR, listOf(-1, 3, 2, 0, 1, 0), listOf(0, 3, 2, 0, 1, 0)),
    GuitarChordVoicing(0, ChordQuality.SEVENTH, listOf(-1, 3, 2, 3, 1, 0), listOf(0, 3, 2, 4, 1, 0)),
    GuitarChordVoicing(0, ChordQuality.MAJOR_SEVENTH, listOf(-1, 3, 2, 0, 0, 0), listOf(0, 3, 2, 0, 0, 0)),
    GuitarChordVoicing(0, ChordQuality.ADD9, listOf(-1, 3, 2, 0, 3, 0), listOf(0, 2, 1, 0, 3, 0)),
    GuitarChordVoicing(0, ChordQuality.SUS4, listOf(-1, 3, 3, 0, 1, 1), listOf(0, 3, 4, 0, 1, 1)),
    GuitarChordVoicing(0, ChordQuality.SUS2, listOf(-1, 3, 0, 0, 1, 3), listOf(0, 2, 0, 0, 1, 4)),

    // D (2)
    GuitarChordVoicing(2, ChordQuality.MAJOR, listOf(-1, -1, 0, 2, 3, 2), listOf(0, 0, 0, 1, 3, 2)),
    GuitarChordVoicing(2, ChordQuality.MINOR, listOf(-1, -1, 0, 2, 3, 1), listOf(0, 0, 0, 2, 3, 1)),
    GuitarChordVoicing(2, ChordQuality.SEVENTH, listOf(-1, -1, 0, 2, 1, 2), listOf(0, 0, 0, 2, 1, 3)),
    GuitarChordVoicing(2, ChordQuality.MAJOR_SEVENTH, listOf(-1, -1, 0, 2, 2, 2), listOf(0, 0, 0, 1, 2, 3)),
    GuitarChordVoicing(2, ChordQuality.MINOR_SEVENTH, listOf(-1, -1, 0, 2, 1, 1), listOf(0, 0, 0, 2, 1, 1)),
    GuitarChordVoicing(2, ChordQuality.SUS4, listOf(-1, -1, 0, 2, 3, 3), listOf(0, 0, 0, 1, 2, 3)),
    GuitarChordVoicing(2, ChordQuality.SUS2, listOf(-1, -1, 0, 2, 3, 0), listOf(0, 0, 0, 1, 3, 0)),
    GuitarChordVoicing(2, ChordQuality.ADD9, listOf(-1, -1, 0, 2, 3, 0), listOf(0, 0, 0, 1, 2, 0)),

    // E (4)
    GuitarChordVoicing(4, ChordQuality.MAJOR, listOf(0, 2, 2, 1, 0, 0), listOf(0, 2, 3, 1, 0, 0)),
    GuitarChordVoicing(4, ChordQuality.MINOR, listOf(0, 2, 2, 0, 0, 0), listOf(0, 2, 3, 0, 0, 0)),
    GuitarChordVoicing(4, ChordQuality.SEVENTH, listOf(0, 2, 0, 1, 0, 0), listOf(0, 2, 0, 1, 0, 0)),
    GuitarChordVoicing(4, ChordQuality.MAJOR_SEVENTH, listOf(0, 2, 1, 1, 0, 0), listOf(0, 3, 1, 2, 0, 0)),
    GuitarChordVoicing(4, ChordQuality.MINOR_SEVENTH, listOf(0, 2, 0, 0, 0, 0), listOf(0, 2, 0, 0, 0, 0)),
    GuitarChordVoicing(4, ChordQuality.SUS4, listOf(0, 2, 2, 2, 0, 0), listOf(0, 2, 3, 4, 0, 0)),
    GuitarChordVoicing(4, ChordQuality.ADD9, listOf(0, 2, 4, 1, 0, 0), listOf(0, 2, 4, 1, 0, 0)),
    GuitarChordVoicing(4, ChordQuality.POWER_5, listOf(0, 2, 2, -1, -1, -1), listOf(0, 1, 2, 0, 0, 0)),

    // F (5)
    GuitarChordVoicing(5, ChordQuality.MAJOR, listOf(1, 3, 3, 2, 1, 1), listOf(1, 3, 4, 2, 1, 1), barreFret = 1),
    GuitarChordVoicing(5, ChordQuality.MAJOR_SEVENTH, listOf(-1, -1, 3, 2, 1, 0), listOf(0, 0, 3, 2, 1, 0)),

    // G (7)
    GuitarChordVoicing(7, ChordQuality.MAJOR, listOf(3, 2, 0, 0, 0, 3), listOf(2, 1, 0, 0, 0, 3)),
    GuitarChordVoicing(7, ChordQuality.SEVENTH, listOf(3, 2, 0, 0, 0, 1), listOf(3, 2, 0, 0, 0, 1)),
    GuitarChordVoicing(7, ChordQuality.MAJOR_SEVENTH, listOf(3, 2, 0, 0, 0, 2), listOf(3, 2, 0, 0, 0, 1)),
    GuitarChordVoicing(7, ChordQuality.SUS4, listOf(3, 3, 0, 0, 1, 3), listOf(2, 3, 0, 0, 1, 4)),
    GuitarChordVoicing(7, ChordQuality.ADD9, listOf(3, 2, 0, 2, 0, 3), listOf(2, 1, 0, 3, 0, 4)),

    // A (9)
    GuitarChordVoicing(9, ChordQuality.MAJOR, listOf(-1, 0, 2, 2, 2, 0), listOf(0, 0, 1, 2, 3, 0)),
    GuitarChordVoicing(9, ChordQuality.MINOR, listOf(-1, 0, 2, 2, 1, 0), listOf(0, 0, 2, 3, 1, 0)),
    GuitarChordVoicing(9, ChordQuality.SEVENTH, listOf(-1, 0, 2, 0, 2, 0), listOf(0, 0, 2, 0, 3, 0)),
    GuitarChordVoicing(9, ChordQuality.MAJOR_SEVENTH, listOf(-1, 0, 2, 1, 2, 0), listOf(0, 0, 2, 1, 3, 0)),
    GuitarChordVoicing(9, ChordQuality.MINOR_SEVENTH, listOf(-1, 0, 2, 0, 1, 0), listOf(0, 0, 2, 0, 1, 0)),
    GuitarChordVoicing(9, ChordQuality.SUS4, listOf(-1, 0, 2, 2, 3, 0), listOf(0, 0, 1, 2, 3, 0)),
    GuitarChordVoicing(9, ChordQuality.SUS2, listOf(-1, 0, 2, 2, 0, 0), listOf(0, 0, 1, 2, 0, 0)),
    GuitarChordVoicing(9, ChordQuality.ADD9, listOf(-1, 0, 2, 4, 2, 0), listOf(0, 0, 1, 4, 2, 0)),
    GuitarChordVoicing(9, ChordQuality.POWER_5, listOf(-1, 0, 2, 2, -1, -1), listOf(0, 0, 1, 2, 0, 0)),

    // B (11)
    GuitarChordVoicing(11, ChordQuality.SEVENTH, listOf(-1, 2, 1, 2, 0, 2), listOf(0, 2, 1, 3, 0, 4)),
  ).associateBy { it.rootIndex to it.quality }

  fun getVoicing(rootIndex: Int, quality: ChordQuality): GuitarChordVoicing {
    val normalizedRoot = ((rootIndex % 12) + 12) % 12
    openVoicings[normalizedRoot to quality]?.let { return it }
    return buildMovableVoicing(normalizedRoot, quality)
  }

  fun allChords(): List<GuitarChordVoicing> {
    val list = ArrayList<GuitarChordVoicing>(12 * ChordQuality.entries.size)
    for (root in 0 until 12) {
      for (quality in ChordQuality.entries) {
        list.add(getVoicing(root, quality))
      }
    }
    return list
  }

  fun searchChords(
    query: String,
    selectedQuality: ChordQuality?,
    selectedRoot: Int?,
    notation: PitchNotation,
  ): List<GuitarChordVoicing> {
    val trimmed = query.trim().lowercase()
    return allChords().filter { voicing ->
      val matchesRoot = selectedRoot == null || voicing.rootIndex == selectedRoot
      val matchesQuality = selectedQuality == null || voicing.quality == selectedQuality
      val matchesQuery = if (trimmed.isEmpty()) {
        true
      } else {
        val sharpName = voicing.quality.formatName(voicing.rootIndex, PitchNotation.SHARP).lowercase()
        val flatName = voicing.quality.formatName(voicing.rootIndex, PitchNotation.FLAT).lowercase()
        val display = voicing.displayName(notation).lowercase()
        val indo = voicing.subtitleIndonesian(notation).lowercase()
        sharpName.contains(trimmed) || flatName.contains(trimmed) || display.contains(trimmed) || indo.contains(trimmed)
      }
      matchesRoot && matchesQuality && matchesQuery
    }
  }

  private fun buildMovableVoicing(rootIndex: Int, quality: ChordQuality): GuitarChordVoicing {
    val eShapeFret = ((rootIndex - 4) + 12) % 12
    val aShapeFret = ((rootIndex - 9) + 12) % 12

    // Special compact voicings for dim & power chords
    if (quality == ChordQuality.DIM) {
      val f = if (aShapeFret == 0) 12 else aShapeFret
      return GuitarChordVoicing(
        rootIndex = rootIndex,
        quality = quality,
        frets = listOf(-1, f, f + 1, f + 2, f + 1, -1),
        fingers = listOf(0, 1, 2, 4, 3, 0),
        baseFret = f,
      )
    }

    if (quality == ChordQuality.POWER_5) {
      return if (eShapeFret in 1..6) {
        GuitarChordVoicing(
          rootIndex = rootIndex,
          quality = quality,
          frets = listOf(eShapeFret, eShapeFret + 2, eShapeFret + 2, -1, -1, -1),
          fingers = listOf(1, 3, 4, 0, 0, 0),
          baseFret = eShapeFret,
        )
      } else {
        val f = if (aShapeFret == 0) 12 else aShapeFret
        GuitarChordVoicing(
          rootIndex = rootIndex,
          quality = quality,
          frets = listOf(-1, f, f + 2, f + 2, -1, -1),
          fingers = listOf(0, 1, 3, 4, 0, 0),
          baseFret = f,
        )
      }
    }

    // Choose E-shape for roots near F..A (frets 1..5), A-shape otherwise (frets 1..6)
    val useEShape = eShapeFret in 1..5
    return if (useEShape) {
      val f = eShapeFret
      val (frets, fingers) = when (quality) {
        ChordQuality.MAJOR -> listOf(f, f + 2, f + 2, f + 1, f, f) to listOf(1, 3, 4, 2, 1, 1)
        ChordQuality.MINOR -> listOf(f, f + 2, f + 2, f, f, f) to listOf(1, 3, 4, 1, 1, 1)
        ChordQuality.SEVENTH -> listOf(f, f + 2, f, f + 1, f, f) to listOf(1, 3, 1, 2, 1, 1)
        ChordQuality.MAJOR_SEVENTH -> listOf(f, -1, f + 1, f + 1, f, -1) to listOf(1, 0, 3, 4, 2, 0)
        ChordQuality.MINOR_SEVENTH -> listOf(f, f + 2, f, f, f, f) to listOf(1, 3, 1, 1, 1, 1)
        ChordQuality.SUS4 -> listOf(f, f + 2, f + 2, f + 2, f, f) to listOf(1, 2, 3, 4, 1, 1)
        ChordQuality.SUS2 -> listOf(-1, -1, f + 2, f + 4, f + 4, -1) to listOf(0, 0, 1, 3, 4, 0)
        ChordQuality.ADD9 -> listOf(f, f + 2, f + 4, f + 1, f, f) to listOf(1, 2, 4, 1, 1, 1)
        else -> listOf(f, f + 2, f + 2, f + 1, f, f) to listOf(1, 3, 4, 2, 1, 1)
      }
      GuitarChordVoicing(
        rootIndex = rootIndex,
        quality = quality,
        frets = frets,
        fingers = fingers,
        baseFret = f,
        barreFret = if (quality != ChordQuality.MAJOR_SEVENTH && quality != ChordQuality.SUS2) f else null,
      )
    } else {
      val f = if (aShapeFret == 0) 12 else aShapeFret
      val (frets, fingers) = when (quality) {
        ChordQuality.MAJOR -> listOf(-1, f, f + 2, f + 2, f + 2, f) to listOf(0, 1, 2, 3, 4, 1)
        ChordQuality.MINOR -> listOf(-1, f, f + 2, f + 2, f + 1, f) to listOf(0, 1, 3, 4, 2, 1)
        ChordQuality.SEVENTH -> listOf(-1, f, f + 2, f, f + 2, f) to listOf(0, 1, 3, 1, 4, 1)
        ChordQuality.MAJOR_SEVENTH -> listOf(-1, f, f + 2, f + 1, f + 2, f) to listOf(0, 1, 3, 2, 4, 1)
        ChordQuality.MINOR_SEVENTH -> listOf(-1, f, f + 2, f, f + 1, f) to listOf(0, 1, 3, 1, 2, 1)
        ChordQuality.SUS4 -> listOf(-1, f, f + 2, f + 2, f + 3, f) to listOf(0, 1, 2, 3, 4, 1)
        ChordQuality.SUS2 -> listOf(-1, f, f + 2, f + 2, f, f) to listOf(0, 1, 3, 4, 1, 1)
        ChordQuality.ADD9 -> listOf(-1, f, f + 2, f + 4, f + 2, f) to listOf(0, 1, 2, 4, 1, 1)
        else -> listOf(-1, f, f + 2, f + 2, f + 2, f) to listOf(0, 1, 2, 3, 4, 1)
      }
      GuitarChordVoicing(
        rootIndex = rootIndex,
        quality = quality,
        frets = frets,
        fingers = fingers,
        baseFret = f,
        barreFret = f,
      )
    }
  }

  val standardGuitarStrings: List<Pair<String, Float>> = listOf(
    "E2 (Senar 6)" to 82.41f,
    "A2 (Senar 5)" to 110.00f,
    "D3 (Senar 4)" to 146.83f,
    "G3 (Senar 3)" to 196.00f,
    "B3 (Senar 2)" to 246.94f,
    "E4 (Senar 1)" to 329.63f,
  )

  fun rootDisplayLabel(rootIndex: Int, notation: PitchNotation): String =
    NoteNames.nameOf(rootIndex, notation)
}
