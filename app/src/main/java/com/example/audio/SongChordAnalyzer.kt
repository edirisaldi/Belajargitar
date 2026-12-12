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
import kotlin.math.min
import kotlin.math.sqrt

enum class ChordStabilityPreset(
  val label: String,
  val switchPenalty: Float,
  val minSegmentMs: Long,
  val windowRadiusFrames: Int,
) {
  STABIL(
    label = "Stabil (Fokus Gitar)",
    switchPenalty = 1.65f,
    minSegmentMs = 1400L,
    windowRadiusFrames = 10,
  ),
  SEDANG(
    label = "Seimbang",
    switchPenalty = 1.05f,
    minSegmentMs = 950L,
    windowRadiusFrames = 7,
  ),
  CEPAT(
    label = "Progresi Cepat",
    switchPenalty = 0.60f,
    minSegmentMs = 600L,
    windowRadiusFrames = 4,
  ),
}

data class SongChordSegment(
  val id: Long,
  val startMs: Long,
  val endMs: Long,
  val chord: ChordMatch,
  val voicing: GuitarChordVoicing,
)

data class RawSongChromaFrame(
  val timestampMs: Long,
  val rms: Float,
  val tonality: Float,
  val chroma: FloatArray,
  val bassChroma: FloatArray,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is RawSongChromaFrame) return false
    return timestampMs == other.timestampMs &&
      rms == other.rms &&
      tonality == other.tonality &&
      chroma.contentEquals(other.chroma) &&
      bassChroma.contentEquals(other.bassChroma)
  }

  override fun hashCode(): Int {
    var result = timestampMs.hashCode()
    result = 31 * result + rms.hashCode()
    result = 31 * result + tonality.hashCode()
    result = 31 * result + chroma.contentHashCode()
    result = 31 * result + bassChroma.contentHashCode()
    return result
  }
}

data class SongAnalysisResult(
  val uriString: String,
  val fileName: String,
  val durationMs: Long,
  val segments: List<SongChordSegment>,
  val uniqueChords: List<GuitarChordVoicing>,
  val waveformEnvelope: List<Float>,
  val rawFrames: List<RawSongChromaFrame> = emptyList(),
)

/**
 * Decodes local audio files (MP3, M4A, WAV, OGG, FLAC, AAC) using MediaExtractor + MediaCodec
 * without requiring broad storage permissions (uses SAF Uri), extracts guitar-focused harmonic
 * features, and applies Viterbi HMM sequence decoding so chords stay locked to guitar harmony
 * rather than jumping on vocals, drums, or fast passing notes.
 */
class SongChordAnalyzer(
  private val targetSampleRate: Int = 44100,
  private val fftSize: Int = 8192,
  private val hopSize: Int = 2048,
) {

  private val songQualities = listOf(
    ChordQuality.MAJOR,
    ChordQuality.MINOR,
    ChordQuality.SEVENTH,
    ChordQuality.MAJOR_SEVENTH,
    ChordQuality.MINOR_SEVENTH,
    ChordQuality.SUS4,
    ChordQuality.SUS2,
  )

  suspend fun analyzeSong(
    context: Context,
    uri: Uri,
    a4ReferenceHz: Float,
    sensitivity: SensitivityLevel,
    notation: PitchNotation,
    stabilityPreset: ChordStabilityPreset = ChordStabilityPreset.STABIL,
    simpleChordsOnly: Boolean = true,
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

      val rawFrames = ArrayList<RawSongChromaFrame>(1024)
      val envelopeSamples = ArrayList<Float>(1024)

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

              while (resampledCollector.available() >= fftSize) {
                resampledCollector.peekInto(analysisWindow, fftSize)
                resampledCollector.consume(hopSize)

                val feats = engine.extractRawGuitarFeatures(
                  samples = analysisWindow,
                  a4ReferenceHz = a4ReferenceHz,
                  guitarFocusMode = true,
                )

                val centerSample = totalTargetSamplesProcessed + (fftSize / 2)
                val timestampMs = (centerSample * 1000L) / targetSampleRate
                totalTargetSamplesProcessed += hopSize

                envelopeSamples.add((feats.rms * 4.5f).coerceIn(0.05f, 1f))
                rawFrames.add(
                  RawSongChromaFrame(
                    timestampMs = timestampMs,
                    rms = feats.rms,
                    tonality = feats.tonality,
                    chroma = feats.chroma,
                    bassChroma = feats.bassChroma,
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

      if (resampledCollector.available() >= 1024) {
        analysisWindow.fill(0f)
        val rem = min(resampledCollector.available(), fftSize)
        resampledCollector.peekInto(analysisWindow, rem)
        val feats = engine.extractRawGuitarFeatures(
          samples = analysisWindow,
          a4ReferenceHz = a4ReferenceHz,
          guitarFocusMode = true,
        )
        val timestampMs = (totalTargetSamplesProcessed * 1000L) / targetSampleRate
        rawFrames.add(
          RawSongChromaFrame(
            timestampMs = timestampMs,
            rms = feats.rms,
            tonality = feats.tonality,
            chroma = feats.chroma,
            bassChroma = feats.bassChroma,
          ),
        )
      }

      val actualDurationMs = maxOf(
        metadataDurationMs,
        if (trackDurationUs > 0L) trackDurationUs / 1000L else 0L,
        (totalTargetSamplesProcessed * 1000L) / targetSampleRate,
      )

      val segments = decodeGuitarChordSequence(
        rawFrames = rawFrames,
        totalDurationMs = actualDurationMs,
        rmsThreshold = sensitivity.rmsThreshold * 0.55f,
        notation = notation,
        preset = stabilityPreset,
        simpleChordsOnly = simpleChordsOnly,
      )

      val uniqueVoicings = segments
        .map { it.voicing }
        .distinctBy { it.rootIndex to it.quality }

      val downsampledEnvelope = downsampleEnvelope(envelopeSamples, targetBars = 72)

      onProgress(1.0f)

      SongAnalysisResult(
        uriString = uri.toString(),
        fileName = fileName,
        durationMs = actualDurationMs,
        segments = segments,
        uniqueChords = uniqueVoicings,
        waveformEnvelope = downsampledEnvelope,
        rawFrames = rawFrames,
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

  /**
   * Re-segments an already decoded song instantaneously when the user changes
   * stability preset or enharmonic notation.
   */
  fun resegment(
    result: SongAnalysisResult,
    rmsThreshold: Float,
    notation: PitchNotation,
    preset: ChordStabilityPreset,
    simpleChordsOnly: Boolean = true,
  ): SongAnalysisResult {
    if (result.rawFrames.isEmpty()) return result
    val newSegments = decodeGuitarChordSequence(
      rawFrames = result.rawFrames,
      totalDurationMs = result.durationMs,
      rmsThreshold = rmsThreshold * 0.55f,
      notation = notation,
      preset = preset,
      simpleChordsOnly = simpleChordsOnly,
    )
    return result.copy(
      segments = newSegments,
      uniqueChords = newSegments.map { it.voicing }.distinctBy { it.rootIndex to it.quality },
    )
  }

  /**
   * Global Viterbi HMM decoder over tonality-weighted, beat-smoothed guitar chroma frames.
   */
  internal fun decodeGuitarChordSequence(
    rawFrames: List<RawSongChromaFrame>,
    totalDurationMs: Long,
    rmsThreshold: Float,
    notation: PitchNotation,
    preset: ChordStabilityPreset = ChordStabilityPreset.STABIL,
    simpleChordsOnly: Boolean = true,
  ): List<SongChordSegment> {
    if (rawFrames.isEmpty()) return emptyList()

    val engine = ChordDetectorEngine(sampleRate = targetSampleRate, fftSize = fftSize)
    val activeQualities = if (simpleChordsOnly) ChordDetectorEngine.SIMPLE_QUALITIES else songQualities
    val states = ArrayList<Pair<Int, ChordQuality>>(12 * activeQualities.size)
    for (r in 0 until 12) {
      for (q in activeQualities) {
        states.add(r to q)
      }
    }
    val numStates = states.size
    val numFrames = rawFrames.size

    // 1. Beat/bar-scale tonality-weighted chroma integration
    val integratedChroma = Array(numFrames) { FloatArray(12) }
    val integratedBass = Array(numFrames) { FloatArray(12) }
    val frameActive = BooleanArray(numFrames)

    val radius = preset.windowRadiusFrames
    for (t in 0 until numFrames) {
      val start = maxOf(0, t - radius)
      val end = minOf(numFrames - 1, t + radius)
      var weightSum = 0f
      var rmsAccum = 0f
      val sumChroma = FloatArray(12)
      val sumBass = FloatArray(12)

      for (j in start..end) {
        val f = rawFrames[j]
        rmsAccum += f.rms
        // Gaussian-like temporal taper + tonality^2 gate suppresses drums & passing vocals
        val distNorm = (j - t).toFloat() / (radius + 1f)
        val timeW = 1f - 0.55f * distNorm * distNorm
        val tonalityW = (f.tonality * f.tonality).coerceAtLeast(0.05f)
        val energyW = sqrt(f.rms.coerceAtLeast(0f))
        val w = timeW * tonalityW * energyW

        for (pc in 0 until 12) {
          sumChroma[pc] += f.chroma[pc] * w
          sumBass[pc] += f.bassChroma[pc] * w
        }
        weightSum += w
      }

      val avgRms = rmsAccum / (end - start + 1)
      frameActive[t] = avgRms >= rmsThreshold && weightSum > 1e-6f
      integratedChroma[t] = engine.normalizeVector(sumChroma)
      integratedBass[t] = engine.normalizeVector(sumBass)
    }

    // Filter out leading/trailing or extended silence if every frame is inactive
    if (frameActive.none { it }) return emptyList()

    // 2. Viterbi DP forward pass
    val backPtr = Array(numFrames) { IntArray(numStates) }
    var dpPrev = FloatArray(numStates)
    var dpCurr = FloatArray(numStates)
    val frameConfidences = FloatArray(numFrames)
    val bestEmissionPerFrame = Array(numFrames) { FloatArray(numStates) }

    for (t in 0 until numFrames) {
      val chroma = integratedChroma[t]
      val bass = integratedBass[t]
      var bestBassIdx = -1
      var bestBassVal = 0f
      for (i in 0 until 12) {
        if (bass[i] > bestBassVal) {
          bestBassVal = bass[i]
          bestBassIdx = i
        }
      }
      val hasClearBass = bestBassVal >= 0.35f

      val scores = bestEmissionPerFrame[t]
      for (s in 0 until numStates) {
        scores[s] = if (frameActive[t]) {
          val (root, quality) = states[s]
          engine.scoreChordTemplate(
            chroma = chroma,
            bassChroma = bass,
            root = root,
            quality = quality,
            hasClearBass = hasClearBass,
            bestBassIdx = bestBassIdx,
            bestBassVal = bestBassVal,
          )
        } else {
          0f
        }
      }

      if (t == 0) {
        for (s in 0 until numStates) {
          dpPrev[s] = scores[s]
          backPtr[0][s] = s
        }
      } else {
        var best1Val = Float.NEGATIVE_INFINITY
        var best1Idx = 0
        var best2Val = Float.NEGATIVE_INFINITY
        var best2Idx = 0
        for (s in 0 until numStates) {
          val v = dpPrev[s]
          if (v > best1Val) {
            best2Val = best1Val
            best2Idx = best1Idx
            best1Val = v
            best1Idx = s
          } else if (v > best2Val) {
            best2Val = v
            best2Idx = s
          }
        }

        val penalty = if (frameActive[t]) preset.switchPenalty else 0.05f
        var maxCurr = Float.NEGATIVE_INFINITY

        for (s in 0 until numStates) {
          val stayScore = dpPrev[s]
          val altPrevIdx = if (best1Idx != s) best1Idx else best2Idx
          val altPrevVal = if (best1Idx != s) best1Val else best2Val
          val switchScore = altPrevVal - penalty

          val bestPrevScore = if (stayScore >= switchScore) {
            backPtr[t][s] = s
            stayScore
          } else {
            backPtr[t][s] = altPrevIdx
            switchScore
          }
          val total = bestPrevScore + scores[s]
          dpCurr[s] = total
          if (total > maxCurr) maxCurr = total
        }

        // Normalize to prevent floating-point overflow on long songs
        for (s in 0 until numStates) {
          dpCurr[s] -= maxCurr
        }
        val tmp = dpPrev
        dpPrev = dpCurr
        dpCurr = tmp
      }
    }

    // 3. Backtrack best state sequence
    val path = IntArray(numFrames)
    var lastBestIdx = 0
    var lastBestScore = Float.NEGATIVE_INFINITY
    for (s in 0 until numStates) {
      if (dpPrev[s] > lastBestScore) {
        lastBestScore = dpPrev[s]
        lastBestIdx = s
      }
    }
    path[numFrames - 1] = lastBestIdx
    for (t in numFrames - 1 downTo 1) {
      path[t - 1] = backPtr[t][path[t]]
    }

    for (t in 0 until numFrames) {
      val s = path[t]
      val rawScore = bestEmissionPerFrame[t][s]
      frameConfidences[t] = (rawScore * 0.88f + 0.14f).coerceIn(0.35f, 0.99f)
    }

    // 4. Build initial contiguous segments (skipping purely silent leading/trailing spans)
    data class MutableSeg(
      var startMs: Long,
      var endMs: Long,
      val rootIndex: Int,
      val quality: ChordQuality,
      var confidenceSum: Float,
      var frameCount: Int,
    )

    val rawSegments = ArrayList<MutableSeg>()
    for (t in 0 until numFrames) {
      if (!frameActive[t]) continue
      val (root, quality) = states[path[t]]
      val ts = rawFrames[t].timestampMs
      val prev = rawSegments.lastOrNull()
      if (prev != null && prev.rootIndex == root && prev.quality == quality) {
        prev.endMs = ts
        prev.confidenceSum += frameConfidences[t]
        prev.frameCount++
      } else {
        if (prev != null) {
          prev.endMs = ts
        }
        rawSegments.add(
          MutableSeg(
            startMs = if (rawSegments.isEmpty() && ts < 800L) 0L else ts,
            endMs = ts + 100L,
            rootIndex = root,
            quality = quality,
            confidenceSum = frameConfidences[t],
            frameCount = 1,
          ),
        )
      }
    }

    if (rawSegments.isEmpty()) return emptyList()
    rawSegments.last().endMs = maxOf(totalDurationMs, rawSegments.last().startMs + 500L)

    // 5. Enforce minimum segment duration (absorb micro-segments into neighbors) & merge duplicates
    val filtered = ArrayList<MutableSeg>()
    for (seg in rawSegments) {
      val dur = seg.endMs - seg.startMs
      if (dur < preset.minSegmentMs && filtered.isNotEmpty()) {
        filtered.last().endMs = seg.endMs
      } else {
        filtered.add(seg)
      }
    }

    val merged = ArrayList<MutableSeg>()
    for (seg in filtered) {
      val prev = merged.lastOrNull()
      if (prev != null && prev.rootIndex == seg.rootIndex && prev.quality == seg.quality) {
        prev.endMs = seg.endMs
        prev.confidenceSum += seg.confidenceSum
        prev.frameCount += seg.frameCount
      } else {
        merged.add(seg)
      }
    }

    var segId = 1L
    return merged.map { seg ->
      val avgConf = (seg.confidenceSum / maxOf(1, seg.frameCount)).coerceIn(0.40f, 0.99f)
      val match = ChordMatch(
        rootIndex = seg.rootIndex,
        quality = seg.quality,
        displayName = seg.quality.formatName(seg.rootIndex, notation),
        subtitleIndonesian = seg.quality.formatIndonesianSubtitle(seg.rootIndex, notation),
        confidence = avgConf,
        activeNotes = seg.quality.chordNotes(seg.rootIndex, notation),
        bassNote = null,
      )
      SongChordSegment(
        id = segId++,
        startMs = seg.startMs,
        endMs = seg.endMs,
        chord = match,
        voicing = GuitarChordCatalog.getVoicing(seg.rootIndex, seg.quality),
      )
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
