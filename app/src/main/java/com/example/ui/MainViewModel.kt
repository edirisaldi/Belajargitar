package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AnalysisConfig
import com.example.audio.AnalysisMode
import com.example.audio.AppThemeMode
import com.example.audio.AudioCaptureManager
import com.example.audio.ChordMatch
import com.example.audio.ChordQuality
import com.example.audio.ChordStabilityPreset
import com.example.audio.GuitarSynthesizer
import com.example.audio.PitchNotation
import com.example.audio.SensitivityLevel
import com.example.audio.SongAnalysisResult
import com.example.audio.SongChordAnalyzer
import com.example.audio.SongChordSegment
import com.example.audio.SongPlayerController
import com.example.audio.TunerPitchResult
import com.example.data.GuitarChordCatalog
import com.example.data.GuitarChordVoicing
import com.example.data.UserSettings
import com.example.data.UserSettingsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ChordHistoryItem(
  val id: Long,
  val match: ChordMatch,
)

data class SongAnalyzerUiState(
  val isAnalyzing: Boolean = false,
  val progress: Float = 0f,
  val errorMessage: String? = null,
  val result: SongAnalysisResult? = null,
  val isPlaying: Boolean = false,
  val positionMs: Long = 0L,
  val playbackSpeed: Float = 1.0f,
  val stabilityPreset: ChordStabilityPreset = ChordStabilityPreset.STABIL,
) {
  fun currentSegmentAt(ms: Long): SongChordSegment? {
    val segs = result?.segments ?: return null
    return segs.firstOrNull { ms in it.startMs..it.endMs }
      ?: segs.lastOrNull { ms >= it.startMs }
  }
}

data class MainUiState(
  val isListening: Boolean = false,
  val hasMicPermission: Boolean = false,
  val errorMessage: String? = null,
  val analysisMode: AnalysisMode = AnalysisMode.CHORD_DETECTOR,
  val rmsDb: Float = -80f,
  val isSignalActive: Boolean = false,
  val isStrumOnset: Boolean = false,
  val chroma: FloatArray = FloatArray(12),
  val spectrumBands: List<Float> = List(24) { 0f },
  val detectedChord: ChordMatch? = null,
  val detectedVoicing: GuitarChordVoicing? = null,
  val chordHistory: List<ChordHistoryItem> = emptyList(),
  val tunerPitch: TunerPitchResult? = null,
  val settings: UserSettings = UserSettings(),
  val libraryQuery: String = "",
  val librarySelectedRoot: Int? = null,
  val librarySelectedQuality: ChordQuality? = null,
  val playingChordKey: String? = null,
  val playingTunerStringIndex: Int? = null,
  val songState: SongAnalyzerUiState = SongAnalyzerUiState(),
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is MainUiState) return false
    return isListening == other.isListening &&
      hasMicPermission == other.hasMicPermission &&
      errorMessage == other.errorMessage &&
      analysisMode == other.analysisMode &&
      rmsDb == other.rmsDb &&
      isSignalActive == other.isSignalActive &&
      isStrumOnset == other.isStrumOnset &&
      chroma.contentEquals(other.chroma) &&
      spectrumBands == other.spectrumBands &&
      detectedChord == other.detectedChord &&
      detectedVoicing == other.detectedVoicing &&
      chordHistory == other.chordHistory &&
      tunerPitch == other.tunerPitch &&
      settings == other.settings &&
      libraryQuery == other.libraryQuery &&
      librarySelectedRoot == other.librarySelectedRoot &&
      librarySelectedQuality == other.librarySelectedQuality &&
      playingChordKey == other.playingChordKey &&
      playingTunerStringIndex == other.playingTunerStringIndex &&
      songState == other.songState
  }

  override fun hashCode(): Int {
    var result = isListening.hashCode()
    result = 31 * result + hasMicPermission.hashCode()
    result = 31 * result + (errorMessage?.hashCode() ?: 0)
    result = 31 * result + analysisMode.hashCode()
    result = 31 * result + rmsDb.hashCode()
    result = 31 * result + isSignalActive.hashCode()
    result = 31 * result + isStrumOnset.hashCode()
    result = 31 * result + chroma.contentHashCode()
    result = 31 * result + spectrumBands.hashCode()
    result = 31 * result + (detectedChord?.hashCode() ?: 0)
    result = 31 * result + (detectedVoicing?.hashCode() ?: 0)
    result = 31 * result + chordHistory.hashCode()
    result = 31 * result + (tunerPitch?.hashCode() ?: 0)
    result = 31 * result + settings.hashCode()
    result = 31 * result + libraryQuery.hashCode()
    result = 31 * result + (librarySelectedRoot ?: 0)
    result = 31 * result + (librarySelectedQuality?.hashCode() ?: 0)
    result = 31 * result + (playingChordKey?.hashCode() ?: 0)
    result = 31 * result + (playingTunerStringIndex ?: 0)
    result = 31 * result + songState.hashCode()
    return result
  }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
  private val settingsRepository = UserSettingsRepository(application.applicationContext)
  private val audioCaptureManager = AudioCaptureManager()
  private val synthesizer = GuitarSynthesizer()
  private val songAnalyzer = SongChordAnalyzer()
  private val songPlayer = SongPlayerController()

  private val _uiState = MutableStateFlow(MainUiState())
  val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

  private var captureJob: Job? = null
  private var synthJob: Job? = null
  private var songAnalyzeJob: Job? = null
  private var songTickerJob: Job? = null
  private var historyCounter = 0L

  init {
    viewModelScope.launch {
      settingsRepository.settingsFlow.collect { loadedSettings ->
        _uiState.update { current ->
          // Reformat currently displayed chord if notation changed
          val updatedChord = current.detectedChord?.let { ch ->
            ch.copy(
              displayName = ch.quality.formatName(ch.rootIndex, loadedSettings.notation),
              subtitleIndonesian = ch.quality.formatIndonesianSubtitle(
                ch.rootIndex,
                loadedSettings.notation,
              ),
              activeNotes = ch.quality.chordNotes(ch.rootIndex, loadedSettings.notation),
            )
          }
          val updatedSongResult = current.songState.result?.let { existingResult ->
            val needsResegment = (loadedSettings.notation != current.settings.notation ||
              loadedSettings.simpleChordsOnly != current.settings.simpleChordsOnly) &&
              existingResult.rawFrames.isNotEmpty()
            if (needsResegment) {
              songAnalyzer.resegment(
                result = existingResult,
                rmsThreshold = loadedSettings.sensitivity.rmsThreshold,
                notation = loadedSettings.notation,
                preset = current.songState.stabilityPreset,
                simpleChordsOnly = loadedSettings.simpleChordsOnly,
              )
            } else {
              existingResult
            }
          }
          val clearedLibraryQuality = if (
            loadedSettings.simpleChordsOnly &&
            current.librarySelectedQuality != null &&
            current.librarySelectedQuality !in com.example.audio.ChordDetectorEngine.SIMPLE_QUALITIES
          ) {
            null
          } else {
            current.librarySelectedQuality
          }
          current.copy(
            settings = loadedSettings,
            detectedChord = updatedChord,
            librarySelectedQuality = clearedLibraryQuality,
            songState = current.songState.copy(result = updatedSongResult),
          )
        }
      }
    }
  }

  fun onMicPermissionChanged(granted: Boolean) {
    _uiState.update { it.copy(hasMicPermission = granted) }
  }

  fun setAnalysisMode(mode: AnalysisMode) {
    _uiState.update { it.copy(analysisMode = mode, tunerPitch = null) }
  }

  fun startListening() {
    if (captureJob?.isActive == true) return
    _uiState.update { it.copy(isListening = true, errorMessage = null) }

    captureJob = viewModelScope.launch {
      audioCaptureManager
        .observeAudioFrames {
          val s = _uiState.value
          AnalysisConfig(
            mode = s.analysisMode,
            sensitivity = s.settings.sensitivity,
            a4ReferenceHz = s.settings.a4ReferenceHz,
            notation = s.settings.notation,
            simpleChordsOnly = s.settings.simpleChordsOnly,
          )
        }
        .catch { err ->
          _uiState.update {
            it.copy(
              isListening = false,
              isSignalActive = false,
              errorMessage = err.message ?: "Gagal mengakses mikrofon",
            )
          }
        }
        .collect { frame ->
          _uiState.update { current ->
            val match = frame.detectedChord
            val voicing = match?.let { GuitarChordCatalog.getVoicing(it.rootIndex, it.quality) }

            val updatedHistory = if (
              current.analysisMode == AnalysisMode.CHORD_DETECTOR &&
              match != null &&
              match.confidence >= 0.55f
            ) {
              val latest = current.chordHistory.firstOrNull()?.match
              val isNewChord = latest == null ||
                latest.rootIndex != match.rootIndex ||
                latest.quality != match.quality
              if (isNewChord) {
                historyCounter++
                (listOf(ChordHistoryItem(historyCounter, match)) + current.chordHistory).take(24)
              } else {
                current.chordHistory
              }
            } else {
              current.chordHistory
            }

            current.copy(
              rmsDb = frame.rmsDb,
              isSignalActive = frame.isSignalActive,
              isStrumOnset = frame.isStrumOnset,
              chroma = frame.chroma,
              spectrumBands = frame.spectrumBands,
              detectedChord = match,
              detectedVoicing = voicing,
              chordHistory = updatedHistory,
              tunerPitch = frame.tunerPitch ?: if (frame.isSignalActive) current.tunerPitch else null,
            )
          }
        }
    }
  }

  fun stopListening() {
    captureJob?.cancel()
    captureJob = null
    audioCaptureManager.resetDetector()
    _uiState.update {
      it.copy(
        isListening = false,
        isSignalActive = false,
        isStrumOnset = false,
        rmsDb = -80f,
        spectrumBands = List(24) { 0f },
        chroma = FloatArray(12),
        tunerPitch = null,
      )
    }
  }

  fun toggleListening() {
    if (_uiState.value.isListening) stopListening() else startListening()
  }

  fun clearHistory() {
    _uiState.update { it.copy(chordHistory = emptyList()) }
  }

  fun dismissError() {
    _uiState.update { it.copy(errorMessage = null) }
  }

  fun updateLibraryQuery(query: String) {
    _uiState.update { it.copy(libraryQuery = query) }
  }

  fun updateLibraryRootFilter(root: Int?) {
    _uiState.update { it.copy(librarySelectedRoot = root) }
  }

  fun updateLibraryQualityFilter(quality: ChordQuality?) {
    _uiState.update { it.copy(librarySelectedQuality = quality) }
  }

  fun playChordPreview(voicing: GuitarChordVoicing) {
    val key = "${voicing.rootIndex}:${voicing.quality.name}"
    synthJob?.cancel()
    synthJob = viewModelScope.launch {
      _uiState.update { it.copy(playingChordKey = key, playingTunerStringIndex = null) }
      try {
        synthesizer.playChordStrum(
          frets = voicing.frets,
          a4ReferenceHz = _uiState.value.settings.a4ReferenceHz,
        )
      } finally {
        _uiState.update { it.copy(playingChordKey = null) }
      }
    }
  }

  fun playTunerReferenceString(stringIndex: Int, baseHz: Float) {
    synthJob?.cancel()
    synthJob = viewModelScope.launch {
      _uiState.update { it.copy(playingTunerStringIndex = stringIndex, playingChordKey = null) }
      try {
        val calibratedHz = baseHz * (_uiState.value.settings.a4ReferenceHz / 440f)
        synthesizer.playReferenceTone(calibratedHz)
      } finally {
        _uiState.update { it.copy(playingTunerStringIndex = null) }
      }
    }
  }

  fun analyzeSongUri(uri: Uri) {
    stopListening()
    pauseSongPlayback()
    songAnalyzeJob?.cancel()

    _uiState.update {
      it.copy(
        songState = it.songState.copy(
          isAnalyzing = true,
          progress = 0f,
          errorMessage = null,
          isPlaying = false,
          positionMs = 0L,
        ),
      )
    }

    songAnalyzeJob = viewModelScope.launch {
      try {
        val currentSettings = _uiState.value.settings
        val currentPreset = _uiState.value.songState.stabilityPreset
        val result = songAnalyzer.analyzeSong(
          context = getApplication(),
          uri = uri,
          a4ReferenceHz = currentSettings.a4ReferenceHz,
          sensitivity = currentSettings.sensitivity,
          notation = currentSettings.notation,
          stabilityPreset = currentPreset,
          simpleChordsOnly = currentSettings.simpleChordsOnly,
          onProgress = { progress ->
            _uiState.update {
              it.copy(songState = it.songState.copy(progress = progress))
            }
          },
        )

        songPlayer.prepare(getApplication(), uri) {
          songTickerJob?.cancel()
          _uiState.update {
            it.copy(songState = it.songState.copy(isPlaying = false, positionMs = 0L))
          }
          songPlayer.seekTo(0L)
        }

        _uiState.update {
          it.copy(
            songState = it.songState.copy(
              isAnalyzing = false,
              progress = 1f,
              result = result,
              errorMessage = if (result.segments.isEmpty()) {
                "Tidak ada chord gitar yang cukup jelas terdeteksi dalam lagu ini."
              } else {
                null
              },
              isPlaying = false,
              positionMs = 0L,
            ),
          )
        }
      } catch (t: Throwable) {
        _uiState.update {
          it.copy(
            songState = it.songState.copy(
              isAnalyzing = false,
              progress = 0f,
              errorMessage = t.message ?: "Gagal membaca atau menganalisis file lagu.",
            ),
          )
        }
      }
    }
  }

  fun toggleSongPlayback() {
    val state = _uiState.value.songState
    if (state.result == null || state.isAnalyzing) return
    if (state.isPlaying) {
      pauseSongPlayback()
    } else {
      stopListening()
      songPlayer.play()
      _uiState.update { it.copy(songState = it.songState.copy(isPlaying = true)) }
      startSongTicker()
    }
  }

  fun pauseSongPlayback() {
    songTickerJob?.cancel()
    songTickerJob = null
    songPlayer.pause()
    _uiState.update { it.copy(songState = it.songState.copy(isPlaying = false)) }
  }

  fun seekSongTo(ms: Long) {
    val duration = _uiState.value.songState.result?.durationMs ?: 0L
    val clamped = ms.coerceIn(0L, duration)
    songPlayer.seekTo(clamped)
    _uiState.update { it.copy(songState = it.songState.copy(positionMs = clamped)) }
  }

  fun skipSongBy(deltaMs: Long) {
    seekSongTo(_uiState.value.songState.positionMs + deltaMs)
  }

  fun toggleSongSpeed() {
    val nextSpeed = if (_uiState.value.songState.playbackSpeed < 0.9f) 1.0f else 0.75f
    songPlayer.setSpeed(nextSpeed)
    _uiState.update { it.copy(songState = it.songState.copy(playbackSpeed = nextSpeed)) }
  }

  fun setSongStabilityPreset(preset: ChordStabilityPreset) {
    _uiState.update { current ->
      val existingResult = current.songState.result
      val updatedResult = if (existingResult != null && existingResult.rawFrames.isNotEmpty()) {
        songAnalyzer.resegment(
          result = existingResult,
          rmsThreshold = current.settings.sensitivity.rmsThreshold,
          notation = current.settings.notation,
          preset = preset,
          simpleChordsOnly = current.settings.simpleChordsOnly,
        )
      } else {
        existingResult
      }
      current.copy(
        songState = current.songState.copy(
          stabilityPreset = preset,
          result = updatedResult,
        ),
      )
    }
  }

  fun clearSongAnalysis() {
    songAnalyzeJob?.cancel()
    songTickerJob?.cancel()
    songPlayer.release()
    _uiState.update {
      it.copy(
        songState = SongAnalyzerUiState(stabilityPreset = it.songState.stabilityPreset),
      )
    }
  }

  private fun startSongTicker() {
    songTickerJob?.cancel()
    songTickerJob = viewModelScope.launch {
      while (isActive) {
        _uiState.update {
          it.copy(
            songState = it.songState.copy(
              positionMs = songPlayer.currentPositionMs(),
              isPlaying = songPlayer.isPlaying(),
            ),
          )
        }
        delay(16L)
      }
    }
  }

  fun setA4Reference(hz: Float) {
    viewModelScope.launch { settingsRepository.setA4Reference(hz) }
  }

  fun setSensitivity(level: SensitivityLevel) {
    viewModelScope.launch { settingsRepository.setSensitivity(level) }
  }

  fun setNotation(notation: PitchNotation) {
    viewModelScope.launch { settingsRepository.setNotation(notation) }
  }

  fun setThemeMode(mode: AppThemeMode) {
    viewModelScope.launch { settingsRepository.setThemeMode(mode) }
  }

  fun setCapoFret(fret: Int) {
    viewModelScope.launch { settingsRepository.setCapoFret(fret) }
  }

  fun setSimpleChordsOnly(simpleOnly: Boolean) {
    viewModelScope.launch { settingsRepository.setSimpleChordsOnly(simpleOnly) }
  }

  override fun onCleared() {
    super.onCleared()
    captureJob?.cancel()
    synthJob?.cancel()
    songAnalyzeJob?.cancel()
    songTickerJob?.cancel()
    songPlayer.release()
  }
}
