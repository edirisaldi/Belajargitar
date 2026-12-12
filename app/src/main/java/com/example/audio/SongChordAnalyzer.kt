package com.example.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.GuitarChordCatalog
import com.example.data.GuitarChordVoicing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.min

data class SongChordSegment(
  val id: Long,
  val startMs: Long,
  val endMs: Long,
  val chord: ChordMatch,
  val voicing: GuitarChordVoicing,
)

data class SongAnalysisResult(
  val uriString: String,
  val fileName: String,
  val durationMs: Long,
  val segments: List<SongChordSegment>,
  val uniqueChords: List<GuitarChordVoicing>,
  val waveformEnvelope: List<Float>,
)

/**
 * Decodes local audio files (MP3, M4A, WAV, OGG, FLAC, AAC) using MediaExtractor + MediaCodec
 * without requiring broad storage permissions (uses SAF Uri), resamples to 44.1 kHz mono,
 * and computes a timestamped guitar chord progression timeline.
 */
class SongChordAnalyzer(
  private val targetSampleRate: Int = 44100,
  private val fftSize: Int = 8192,
  private val hopSize: Int = 4096,
) {

  suspend fun analyzeSong(
    context: Context,
    uri: Uri,
    a4ReferenceHz: Float,
    sensitivity: SensitivityLevel,
    notation: PitchNotation,
    onProgress: (Float) -> Unit,
  ): SongAnalysisResult = withContext(Dispatchers.IO) {
    val fileName = resolveFileName(context, uri)
    val metadataDurationMs = resolveDurationMs(context, uri)

    val extractor = MediaExtractor()
    var codec: MediaCodec? = null

    try {
      extractor.setDataSource(context, uri, null)

      var audioTrackIndex = -1
      var trackFormat: MediaFormat? = null
      for (i in 0 until extractor.trackCount) {
        val format = extractor.getTrackFormat(i)
        val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
        if (mime.startsWith("audio/")) {
          audioTrackIndex = i
          trackFormat = format
          break
        }
      }

      if (audioTrackIndex == -1 || trackFormat == null) {
        throw IllegalStateException("File ini tidak memiliki trek audio yang dapat diproses.")
      }

      extractor.selectTrack(audioTrackIndex)
      val mime = trackFormat.getString(MediaFormat.KEY_MIME)!!
      val trackDurationUs = if (trackFormat.containsKey(MediaFormat.KEY_DURATION)) {
        trackFormat.getLong(MediaFormat.KEY_DURATION)
      } else {
        metadataDurationMs * 1000L
      }

      codec = MediaCodec.createDecoderByType(mime)
      codec.configure(trackFormat, null, null, 0)
      codec.start()

      val engine = ChordDetectorEngine(sampleRate = targetSampleRate, fftSize = fftSize)
      val analysisWindow = FloatArray(fftSize)
      var windowFill = 0

      var sourceSampleRate = if (trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
        trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
      } else {
        targetSampleRate
      }
      var channelCount = if (trackFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
        trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
      } else {
        1
      }
      var pcmEncoding = android.media.AudioFormat.ENCODING_PCM_16BIT

      val resampledCollector = FloatRingCollector(capacity = fftSize * 4)
      var totalTargetSamplesProcessed = 0L

      val rawTimeline = ArrayList<RawFramePrediction>()
      val envelopeSamples = ArrayList<Float>(512)

      val bufferInfo = MediaCodec.BufferInfo()
      var inputDone = false
      var outputDone = false

      while (!outputDone) {
        currentCoroutineContext().ensureActive()

        if (!inputDone) {
          val inIdx = codec.dequeueInputBuffer(10_000L)
          if (inIdx >= 0) {
            val inBuf = codec.getInputBuffer(inIdx)
            if (inBuf != null) {
              val sampleSize = extractor.readSampleData(inBuf, 0)
              if (sampleSize < 0) {
                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                inputDone = true
              } else {
                val pts = extractor.sampleTime
                codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                if (trackDurationUs > 0L) {
                  val prog = (pts.toFloat() / trackDurationUs.toFloat()).coerceIn(0f, 0.96f)
                  onProgress(prog)
                }
                extractor.advance()
              }
            }
          }
        }

        val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
        when {
          outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
            val outFmt = codec.outputFormat
            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
              sourceSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            }
            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
              channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            }
            if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
              pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
            }
          }
          outIdx >= 0 -> {
            val outBuf = codec.getOutputBuffer(outIdx)
            if (outBuf != null && bufferInfo.size > 0) {
              outBuf.position(bufferInfo.offset)
              outBuf.limit(bufferInfo.offset + bufferInfo.size)
              outBuf.order(ByteOrder.LITTLE_ENDIAN)

              val monoChunk = decodeToMono44100(
                buffer = outBuf,
                byteCount = bufferInfo.size,
                channels = channelCount.coerceAtLeast(1),
                srcSampleRate = sourceSampleRate.coerceAtLeast(8000),
                targetSampleRate = targetSampleRate,
                pcmEncoding = pcmEncoding,
              )

              resampledCollector.append(monoChunk)

              // Feed overlapping hop frames into ChordDetectorEngine
              while (resampledCollector.available() >= fftSize) {
                resampledCollector.peekInto(analysisWindow, fftSize)
                resampledCollector.consume(hopSize)

                val frameResult = engine.analyzeFrame(
                  samples = analysisWindow,
                  rmsThreshold = sensitivity.rmsThreshold * 0.7f,
                  a4ReferenceHz = a4ReferenceHz,
                  notation = notation,
                )

                val centerSample = totalTargetSamplesProcessed + (fftSize / 2)
                val timestampMs = (centerSample * 1000L) / targetSampleRate
                totalTargetSamplesProcessed += hopSize

                envelopeSamples.add((frameResult.rms * 4.5f).coerceIn(0.05f, 1f))
                rawTimeline.add(
                  RawFramePrediction(
                    timestampMs = timestampMs,
                    rms = frameResult.rms,
                    chord = frameResult.detectedChord,
                  ),
                )
              }
            }

            codec.releaseOutputBuffer(outIdx, false)
            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
              outputDone = true
            }
          }
        }
      }

      // Process any trailing samples left in collector
      if (resampledCollector.available() >= 1024 && windowFill >= 0) {
        analysisWindow.fill(0f)
        val rem = min(resampledCollector.available(), fftSize)
        resampledCollector.peekInto(analysisWindow, rem)
        val frameResult = engine.analyzeFrame(
          samples = analysisWindow,
          rmsThreshold = sensitivity.rmsThreshold * 0.7f,
          a4ReferenceHz = a4ReferenceHz,
          notation = notation,
        )
        val timestampMs = (totalTargetSamplesProcessed * 1000L) / targetSampleRate
        rawTimeline.add(
          RawFramePrediction(
            timestampMs = timestampMs,
            rms = frameResult.rms,
            chord = frameResult.detectedChord,
          ),
        )
      }

      val actualDurationMs = maxOf(
        metadataDurationMs,
        if (trackDurationUs > 0L) trackDurationUs / 1000L else 0L,
        (totalTargetSamplesProcessed * 1000L) / targetSampleRate,
      )

      val mergedSegments = buildCleanSegments(
        rawFrames = rawTimeline,
        totalDurationMs = actualDurationMs,
        notation = notation,
      )

      val uniqueVoicings = mergedSegments
        .map { it.voicing }
        .distinctBy { it.rootIndex to it.quality }

      val downsampledEnvelope = downsampleEnvelope(envelopeSamples, targetBars = 72)

      onProgress(1.0f)

      SongAnalysisResult(
        uriString = uri.toString(),
        fileName = fileName,
        durationMs = actualDurationMs,
        segments = mergedSegments,
        uniqueChords = uniqueVoicings,
        waveformEnvelope = downsampledEnvelope,
      )
    } finally {
      try {
        codec?.stop()
      } catch (_: Throwable) {
      }
      try {
        codec?.release()
      } catch (_: Throwable) {
      }
      try {
        extractor.release()
      } catch (_: Throwable) {
      }
    }
  }

  private fun decodeToMono44100(
    buffer: java.nio.ByteBuffer,
    byteCount: Int,
    channels: Int,
    srcSampleRate: Int,
    targetSampleRate: Int,
    pcmEncoding: Int,
  ): FloatArray {
    val isFloat = pcmEncoding == android.media.AudioFormat.ENCODING_PCM_FLOAT
    val bytesPerSample = if (isFloat) 4 else 2
    val frameCount = byteCount / (bytesPerSample * channels)
    if (frameCount <= 0) return FloatArray(0)

    val mono = FloatArray(frameCount)
    if (isFloat) {
      val fb = buffer.asFloatBuffer()
      for (i in 0 until frameCount) {
        var sum = 0f
        for (c in 0 until channels) {
          sum += fb.get()
        }
        mono[i] = (sum / channels).coerceIn(-1f, 1f)
      }
    } else {
      val sb = buffer.asShortBuffer()
      for (i in 0 until frameCount) {
        var sum = 0f
        for (c in 0 until channels) {
          sum += sb.get() / 32768f
        }
        mono[i] = sum / channels
      }
    }

    if (srcSampleRate == targetSampleRate || frameCount < 2) {
      return mono
    }

    val ratio = srcSampleRate.toDouble() / targetSampleRate.toDouble()
    val outLen = ((frameCount - 1) / ratio).toInt().coerceAtLeast(1)
    val resampled = FloatArray(outLen)
    for (i in 0 until outLen) {
      val srcPos = i * ratio
      val idx0 = srcPos.toInt().coerceIn(0, frameCount - 1)
      val idx1 = (idx0 + 1).coerceIn(0, frameCount - 1)
      val frac = (srcPos - idx0).toFloat()
      resampled[i] = mono[idx0] * (1f - frac) + mono[idx1] * frac
    }
    return resampled
  }

  internal fun buildCleanSegments(
    rawFrames: List<RawFramePrediction>,
    totalDurationMs: Long,
    notation: PitchNotation,
  ): List<SongChordSegment> {
    if (rawFrames.isEmpty()) return emptyList()

    // Mode filter over a sliding 5-frame (~460ms) window to suppress transient strum glitches
    val smoothed = ArrayList<RawFramePrediction>(rawFrames.size)
    for (i in rawFrames.indices) {
      val start = maxOf(0, i - 2)
      val end = minOf(rawFrames.lastIndex, i + 2)
      val counts = HashMap<Pair<Int, ChordQuality>, MutableList<ChordMatch>>()
      for (j in start..end) {
        val ch = rawFrames[j].chord ?: continue
        val key = ch.rootIndex to ch.quality
        counts.getOrPut(key) { ArrayList() }.add(ch)
      }
      val bestGroup = counts.values.maxByOrNull { group ->
        group.size + group.sumOf { it.confidence.toDouble() } * 0.25
      }
      val chosen = bestGroup?.maxByOrNull { it.confidence }?.let { ch ->
        ch.copy(
          displayName = ch.quality.formatName(ch.rootIndex, notation),
          subtitleIndonesian = ch.quality.formatIndonesianSubtitle(ch.rootIndex, notation),
          activeNotes = ch.quality.chordNotes(ch.rootIndex, notation),
        )
      }
      smoothed.add(rawFrames[i].copy(chord = chosen))
    }

    // Merge consecutive frames sharing the same chord
    val merged = ArrayList<SongChordSegment>()
    var segId = 1L
    var activeChord: ChordMatch? = null
    var segStartMs = 0L

    for (i in smoothed.indices) {
      val frame = smoothed[i]
      val ch = frame.chord
      if (ch == null) {
        if (activeChord != null) {
          val endMs = frame.timestampMs.coerceAtLeast(segStartMs + 250L)
          if (endMs - segStartMs >= 350L) {
            merged.add(
              SongChordSegment(
                id = segId++,
                startMs = segStartMs,
                endMs = endMs,
                chord = activeChord,
                voicing = GuitarChordCatalog.getVoicing(activeChord.rootIndex, activeChord.quality),
              ),
            )
          }
          activeChord = null
        }
        continue
      }

      if (activeChord == null) {
        activeChord = ch
        segStartMs = if (merged.isEmpty() && frame.timestampMs < 500L) 0L else frame.timestampMs
      } else if (activeChord.rootIndex != ch.rootIndex || activeChord.quality != ch.quality) {
        val endMs = frame.timestampMs
        if (endMs - segStartMs >= 350L) {
          merged.add(
            SongChordSegment(
              id = segId++,
              startMs = segStartMs,
              endMs = endMs,
              chord = activeChord,
              voicing = GuitarChordCatalog.getVoicing(activeChord.rootIndex, activeChord.quality),
            ),
          )
          segStartMs = endMs
        }
        activeChord = ch
      } else if (ch.confidence > activeChord.confidence) {
        activeChord = ch
      }
    }

    if (activeChord != null) {
      val finalEnd = maxOf(totalDurationMs, segStartMs + 400L)
      merged.add(
        SongChordSegment(
          id = segId,
          startMs = segStartMs,
          endMs = finalEnd,
          chord = activeChord,
          voicing = GuitarChordCatalog.getVoicing(activeChord.rootIndex, activeChord.quality),
        ),
      )
    }

    // Merge adjacent identical segments that may remain after short-blip removal
    val finalClean = ArrayList<SongChordSegment>(merged.size)
    for (seg in merged) {
      val prev = finalClean.lastOrNull()
      if (prev != null &&
        prev.chord.rootIndex == seg.chord.rootIndex &&
        prev.chord.quality == seg.chord.quality
      ) {
        finalClean[finalClean.lastIndex] = prev.copy(
          endMs = seg.endMs,
          chord = if (seg.chord.confidence > prev.chord.confidence) seg.chord else prev.chord,
        )
      } else {
        finalClean.add(seg)
      }
    }

    return finalClean
  }

  private fun downsampleEnvelope(samples: List<Float>, targetBars: Int): List<Float> {
    if (samples.isEmpty()) return List(targetBars) { 0.1f }
    if (samples.size <= targetBars) return samples
    val out = ArrayList<Float>(targetBars)
    val chunkSize = samples.size.toFloat() / targetBars
    for (b in 0 until targetBars) {
      val start = (b * chunkSize).toInt().coerceIn(0, samples.lastIndex)
      val end = ((b + 1) * chunkSize).toInt().coerceIn(start + 1, samples.size)
      var peak = 0f
      for (k in start until end) {
        if (samples[k] > peak) peak = samples[k]
      }
      out.add(peak.coerceIn(0.06f, 1f))
    }
    return out
  }

  private fun resolveFileName(context: Context, uri: Uri): String {
    try {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
          if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) {
              val name = cursor.getString(idx)
              if (!name.isNullOrBlank()) return name.substringBeforeLast(".")
            }
          }
        }
    } catch (_: Throwable) {
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Lagu Pilihan"
  }

  private fun resolveDurationMs(context: Context, uri: Uri): Long {
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(context, uri)
      val durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
      durStr?.toLongOrNull() ?: 0L
    } catch (_: Throwable) {
      0L
    } finally {
      try {
        retriever.release()
      } catch (_: Throwable) {
      }
    }
  }

  internal data class RawFramePrediction(
    val timestampMs: Long,
    val rms: Float,
    val chord: ChordMatch?,
  )

  private class FloatRingCollector(capacity: Int) {
    private var buf = FloatArray(capacity)
    private var head = 0
    private var tail = 0
    private var count = 0

    fun available(): Int = count

    fun append(data: FloatArray) {
      if (data.isEmpty()) return
      ensureCapacity(count + data.size)
      for (sample in data) {
        buf[tail] = sample
        tail = (tail + 1) % buf.size
      }
      count += data.size
    }

    fun peekInto(dest: FloatArray, len: Int) {
      val n = min(len, count)
      for (i in 0 until n) {
        dest[i] = buf[(head + i) % buf.size]
      }
    }

    fun consume(len: Int) {
      val n = min(len, count)
      head = (head + n) % buf.size
      count -= n
    }

    private fun ensureCapacity(needed: Int) {
      if (needed <= buf.size) return
      var newCap = buf.size * 2
      while (newCap < needed) newCap *= 2
      val next = FloatArray(newCap)
      for (i in 0 until count) {
        next[i] = buf[(head + i) % buf.size]
      }
      buf = next
      head = 0
      tail = count
    }
  }
}
