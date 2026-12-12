package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive

enum class AnalysisMode {
  CHORD_DETECTOR,
  TUNER,
}

data class AnalysisConfig(
  val mode: AnalysisMode = AnalysisMode.CHORD_DETECTOR,
  val sensitivity: SensitivityLevel = SensitivityLevel.MEDIUM,
  val a4ReferenceHz: Float = 440f,
  val notation: PitchNotation = PitchNotation.SHARP,
  val simpleChordsOnly: Boolean = true,
)

/**
 * Streams real-time audio frames from the device microphone via AudioRecord and runs
 * ChordDetectorEngine / YinPitchDetector on Dispatchers.IO.
 */
class AudioCaptureManager(
  private val sampleRate: Int = 44100,
  private val fftSize: Int = 8192,
  private val hopSize: Int = 2048,
) {
  private val chordEngine = ChordDetectorEngine(sampleRate = sampleRate, fftSize = fftSize)
  private val tunerEngine = YinPitchDetector(sampleRate = sampleRate)

  fun resetDetector() {
    chordEngine.reset()
  }

  @SuppressLint("MissingPermission")
  fun observeAudioFrames(configProvider: () -> AnalysisConfig): Flow<AudioAnalysisFrame> = flow {
    val minBufferBytes = AudioRecord.getMinBufferSize(
      sampleRate,
      AudioFormat.CHANNEL_IN_MONO,
      AudioFormat.ENCODING_PCM_16BIT,
    )
    if (minBufferBytes == AudioRecord.ERROR || minBufferBytes == AudioRecord.ERROR_BAD_VALUE) {
      throw IllegalStateException("Perangkat tidak mendukung perekaman audio 44.1 kHz")
    }

    val bufferBytes = maxOf(minBufferBytes * 2, hopSize * 4)
    val recorder = createBestAudioRecord(bufferBytes)
      ?: throw IllegalStateException("Gagal menginisialisasi mikrofon perangkat")

    val readShortBuffer = ShortArray(hopSize)
    val ringBuffer = FloatArray(fftSize)
    val analysisWindow = FloatArray(fftSize)
    var ringWritePos = 0
    var totalSamplesRead = 0

    chordEngine.reset()

    try {
      recorder.startRecording()
      if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
        throw IllegalStateException("Mikrofon sedang digunakan oleh aplikasi lain")
      }

      while (currentCoroutineContext().isActive) {
        val readCount = recorder.read(readShortBuffer, 0, hopSize)
        if (readCount <= 0) continue

        for (i in 0 until readCount) {
          ringBuffer[ringWritePos] = readShortBuffer[i] / 32768.0f
          ringWritePos = (ringWritePos + 1) % fftSize
        }
        totalSamplesRead += readCount

        if (totalSamplesRead >= fftSize) {
          // Unroll ring buffer into chronological frame
          val firstPart = fftSize - ringWritePos
          System.arraycopy(ringBuffer, ringWritePos, analysisWindow, 0, firstPart)
          if (ringWritePos > 0) {
            System.arraycopy(ringBuffer, 0, analysisWindow, firstPart, ringWritePos)
          }

          val cfg = configProvider()
          val baseFrame = chordEngine.analyzeFrame(
            samples = analysisWindow,
            rmsThreshold = cfg.sensitivity.rmsThreshold,
            a4ReferenceHz = cfg.a4ReferenceHz,
            notation = cfg.notation,
            simpleChordsOnly = cfg.simpleChordsOnly,
          )

          val finalFrame = if (cfg.mode == AnalysisMode.TUNER && baseFrame.isSignalActive) {
            val pitch = tunerEngine.detectPitch(
              samples = analysisWindow,
              a4ReferenceHz = cfg.a4ReferenceHz,
              notation = cfg.notation,
            )
            baseFrame.copy(tunerPitch = pitch)
          } else {
            baseFrame
          }

          emit(finalFrame)
        }
      }
    } finally {
      try {
        if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
          recorder.stop()
        }
      } catch (_: IllegalStateException) {
      }
      recorder.release()
    }
  }.flowOn(Dispatchers.IO)

  @SuppressLint("MissingPermission")
  private fun createBestAudioRecord(bufferBytes: Int): AudioRecord? {
    val sources = listOf(
      MediaRecorder.AudioSource.UNPROCESSED,
      MediaRecorder.AudioSource.VOICE_RECOGNITION,
      MediaRecorder.AudioSource.MIC,
    )
    for (source in sources) {
      try {
        val candidate = AudioRecord(
          source,
          sampleRate,
          AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
          bufferBytes,
        )
        if (candidate.state == AudioRecord.STATE_INITIALIZED) {
          return candidate
        }
        candidate.release()
      } catch (_: SecurityException) {
        throw SecurityException("Izin mikrofon diperlukan untuk mendeteksi chord")
      } catch (_: Throwable) {
      }
    }
    return null
  }
}
