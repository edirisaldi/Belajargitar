package com.example.audio

enum class PitchNotation(val labelId: String) {
  SHARP("Sharp (#)"),
  FLAT("Flat (b)"),
}

enum class SensitivityLevel(val label: String, val rmsThreshold: Float) {
  LOW("Rendah (Ruangan Ramai)", 0.025f),
  MEDIUM("Sedang (Standar)", 0.011f),
  HIGH("Tinggi (Petikan Pelan)", 0.0045f),
}

enum class AppThemeMode(val label: String) {
  DARK_STUDIO("Studio Gelap"),
  LIGHT_PARCHMENT("Akustik Terang"),
  SYSTEM("Ikuti Sistem"),
}

object NoteNames {
  private val SHARP_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
  private val FLAT_NAMES = arrayOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")

  fun nameOf(pitchClass: Int, notation: PitchNotation = PitchNotation.SHARP): String {
    val idx = ((pitchClass % 12) + 12) % 12
    return when (notation) {
      PitchNotation.SHARP -> SHARP_NAMES[idx]
      PitchNotation.FLAT -> FLAT_NAMES[idx]
    }
  }
}

enum class ChordQuality(
  val symbol: String,
  val indonesianName: String,
  val intervals: IntArray,
  val weights: FloatArray,
  val parsimonyPrior: Float,
) {
  MAJOR(
    symbol = "",
    indonesianName = "Mayor",
    intervals = intArrayOf(0, 4, 7),
    weights = floatArrayOf(1.0f, 0.92f, 0.80f),
    parsimonyPrior = 1.00f,
  ),
  MINOR(
    symbol = "m",
    indonesianName = "Minor",
    intervals = intArrayOf(0, 3, 7),
    weights = floatArrayOf(1.0f, 0.92f, 0.80f),
    parsimonyPrior = 1.00f,
  ),
  SEVENTH(
    symbol = "7",
    indonesianName = "Dominan 7",
    intervals = intArrayOf(0, 4, 7, 10),
    weights = floatArrayOf(1.0f, 0.88f, 0.72f, 0.82f),
    parsimonyPrior = 0.94f,
  ),
  MAJOR_SEVENTH(
    symbol = "maj7",
    indonesianName = "Mayor 7",
    intervals = intArrayOf(0, 4, 7, 11),
    weights = floatArrayOf(1.0f, 0.88f, 0.72f, 0.82f),
    parsimonyPrior = 0.93f,
  ),
  MINOR_SEVENTH(
    symbol = "m7",
    indonesianName = "Minor 7",
    intervals = intArrayOf(0, 3, 7, 10),
    weights = floatArrayOf(1.0f, 0.88f, 0.72f, 0.82f),
    parsimonyPrior = 0.94f,
  ),
  SUS4(
    symbol = "sus4",
    indonesianName = "Suspended 4",
    intervals = intArrayOf(0, 5, 7),
    weights = floatArrayOf(1.0f, 0.88f, 0.80f),
    parsimonyPrior = 0.94f,
  ),
  SUS2(
    symbol = "sus2",
    indonesianName = "Suspended 2",
    intervals = intArrayOf(0, 2, 7),
    weights = floatArrayOf(1.0f, 0.88f, 0.80f),
    parsimonyPrior = 0.94f,
  ),
  ADD9(
    symbol = "add9",
    indonesianName = "Add 9",
    intervals = intArrayOf(0, 4, 7, 2),
    weights = floatArrayOf(1.0f, 0.85f, 0.72f, 0.80f),
    parsimonyPrior = 0.91f,
  ),
  DIM(
    symbol = "dim",
    indonesianName = "Diminished",
    intervals = intArrayOf(0, 3, 6),
    weights = floatArrayOf(1.0f, 0.90f, 0.86f),
    parsimonyPrior = 0.92f,
  ),
  POWER_5(
    symbol = "5",
    indonesianName = "Power Chord",
    intervals = intArrayOf(0, 7),
    weights = floatArrayOf(1.0f, 0.90f),
    parsimonyPrior = 0.86f,
  );

  fun formatName(rootIndex: Int, notation: PitchNotation): String {
    return "${NoteNames.nameOf(rootIndex, notation)}$symbol"
  }

  fun formatIndonesianSubtitle(rootIndex: Int, notation: PitchNotation): String {
    return "${NoteNames.nameOf(rootIndex, notation)} $indonesianName"
  }

  fun chordNotes(rootIndex: Int, notation: PitchNotation): List<String> {
    return intervals.map { interval -> NoteNames.nameOf(rootIndex + interval, notation) }
  }
}

data class ChordMatch(
  val rootIndex: Int,
  val quality: ChordQuality,
  val displayName: String,
  val subtitleIndonesian: String,
  val confidence: Float,
  val activeNotes: List<String>,
  val bassNote: String?,
  val runnerUpName: String? = null,
)

data class TunerPitchResult(
  val frequencyHz: Float,
  val noteName: String,
  val octave: Int,
  val centsOffset: Float,
  val clarity: Float,
  val nearestGuitarStringIndex: Int?,
)

data class AudioAnalysisFrame(
  val rms: Float,
  val rmsDb: Float,
  val isSignalActive: Boolean,
  val isStrumOnset: Boolean,
  val chroma: FloatArray,
  val spectrumBands: List<Float>,
  val detectedChord: ChordMatch?,
  val tunerPitch: TunerPitchResult?,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is AudioAnalysisFrame) return false
    return rms == other.rms &&
      rmsDb == other.rmsDb &&
      isSignalActive == other.isSignalActive &&
      isStrumOnset == other.isStrumOnset &&
      chroma.contentEquals(other.chroma) &&
      spectrumBands == other.spectrumBands &&
      detectedChord == other.detectedChord &&
      tunerPitch == other.tunerPitch
  }

  override fun hashCode(): Int {
    var result = rms.hashCode()
    result = 31 * result + rmsDb.hashCode()
    result = 31 * result + isSignalActive.hashCode()
    result = 31 * result + isStrumOnset.hashCode()
    result = 31 * result + chroma.contentHashCode()
    result = 31 * result + spectrumBands.hashCode()
    result = 31 * result + (detectedChord?.hashCode() ?: 0)
    result = 31 * result + (tunerPitch?.hashCode() ?: 0)
    return result
  }
}
