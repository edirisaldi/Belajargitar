package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.CapoHelper
import com.example.audio.ChordStabilityPreset
import com.example.audio.SongAnalysisResult
import com.example.audio.SongChordSegment
import com.example.data.GuitarChordVoicing
import com.example.ui.MainUiState
import com.example.ui.SongAnalyzerUiState
import com.example.ui.components.CapoSelectorCard
import com.example.ui.components.FretboardDiagram
import com.example.ui.components.MovingChordTimeline
import java.util.Locale

private const val VISUAL_SYNC_LEAD_MS = 170L

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SongAnalyzerScreen(
  state: MainUiState,
  onSelectSongUri: (android.net.Uri) -> Unit,
  onTogglePlayback: () -> Unit,
  onSeekTo: (Long) -> Unit,
  onSkipBy: (Long) -> Unit,
  onToggleSpeed: () -> Unit,
  onPlayChordPreview: (GuitarChordVoicing) -> Unit,
  onSelectStabilityPreset: (ChordStabilityPreset) -> Unit,
  onSelectCapo: (Int) -> Unit,
  onSelectSimpleChordsOnly: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val songState = state.songState
  val notation = state.settings.notation
  val capoFret = state.settings.capoFret
  val scrollState = rememberScrollState()

  val audioPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    uri?.let { onSelectSongUri(it) }
  }

  val launchAudioPicker = {
    audioPickerLauncher.launch(arrayOf("audio/*"))
  }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 820.dp)
        .verticalScroll(scrollState)
        .padding(horizontal = 20.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "Analisis Chord Lagu",
          style = MaterialTheme.typography.headlineLarge,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text = "Masukkan file lagu dari perangkat Anda untuk mendeteksi progresi chord gitar.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      AnimatedVisibility(visible = songState.errorMessage != null) {
        songState.errorMessage?.let { err ->
          Surface(
            color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
              .fillMaxWidth()
              .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f), RoundedCornerShape(16.dp)),
          ) {
            Text(
              text = err,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.error,
              modifier = Modifier.padding(14.dp),
            )
          }
        }
      }

      if (songState.isAnalyzing) {
        AnalyzingSongCard(progress = songState.progress)
      } else if (songState.result == null) {
        EmptySongImportCard(onPickSong = launchAudioPicker)
        CapoSelectorCard(
          capoFret = capoFret,
          onSelectCapo = onSelectCapo,
        )
        ChordStabilitySelector(
          selectedPreset = songState.stabilityPreset,
          simpleChordsOnly = state.settings.simpleChordsOnly,
          onSelectPreset = onSelectStabilityPreset,
          onSelectSimpleChordsOnly = onSelectSimpleChordsOnly,
        )
      } else {
        val result = songState.result
        val capoRecommendation = remember(result.segments, notation) {
          CapoHelper.recommendBestCapo(result.segments, notation)
        }
        val syncPositionMs = if (songState.isPlaying) {
          (songState.positionMs + VISUAL_SYNC_LEAD_MS).coerceAtMost(result.durationMs)
        } else {
          songState.positionMs
        }
        val activeSegment = songState.currentSegmentAt(syncPositionMs)
        val activeIndex = result.segments.indexOfFirst { it.id == activeSegment?.id }
        val nextSegment = if (activeIndex >= 0 && activeIndex + 1 < result.segments.size) {
          result.segments[activeIndex + 1]
        } else {
          null
        }

        // Song file header bar
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = MaterialTheme.colorScheme.surface,
          modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp)),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              modifier = Modifier.weight(1f),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = CircleShape,
                modifier = Modifier.size(40.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Rounded.AudioFile,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                  )
                }
              }
              Column {
                Text(
                  text = result.fileName,
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "Durasi ${formatTimeMs(result.durationMs)} • ${result.segments.size} pergantian chord",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
              onClick = launchAudioPicker,
              modifier = Modifier
                .height(48.dp)
                .testTag("change_song_button"),
              shape = RoundedCornerShape(14.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.UploadFile,
                contentDescription = "Ganti lagu",
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text("Ganti")
            }
          }
        }

        // Active Synced Chord Stage (animated sliding fretboard diagram)
        ActiveSongChordStage(
          activeSegment = activeSegment,
          nextSegment = nextSegment,
          positionMs = syncPositionMs,
          notation = notation,
          capoFret = capoFret,
          playingChordKey = state.playingChordKey,
          onPlayChord = onPlayChordPreview,
        )

        // Moving Chord Diagram Conveyor synchronized with playback
        if (result.segments.isNotEmpty()) {
          MovingChordTimeline(
            segments = result.segments,
            activeIndex = activeIndex.coerceAtLeast(0),
            positionMs = syncPositionMs,
            isPlaying = songState.isPlaying,
            notation = notation,
            capoFret = capoFret,
            onSeekTo = onSeekTo,
          )
        }

        // Capo selector with smart recommendation
        CapoSelectorCard(
          capoFret = capoFret,
          onSelectCapo = onSelectCapo,
          recommendation = capoRecommendation,
        )

        // Guitar-focus stability & beginner chord complexity selector (re-segments instantaneously)
        ChordStabilitySelector(
          selectedPreset = songState.stabilityPreset,
          simpleChordsOnly = state.settings.simpleChordsOnly,
          onSelectPreset = onSelectStabilityPreset,
          onSelectSimpleChordsOnly = onSelectSimpleChordsOnly,
        )

        // Waveform Scrubber & Player Controls
        SongPlayerControlCard(
          songState = songState,
          result = result,
          onTogglePlayback = onTogglePlayback,
          onSeekTo = onSeekTo,
          onSkipBy = onSkipBy,
          onToggleSpeed = onToggleSpeed,
        )

        // Unique chords summary (transposed to Capo shapes when capoFret > 0)
        val displayUniqueChords = remember(result.uniqueChords, capoFret) {
          result.uniqueChords
            .map { CapoHelper.transposeVoicingForCapo(it, capoFret) }
            .distinctBy { it.rootIndex to it.quality }
        }
        if (displayUniqueChords.isNotEmpty()) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = if (capoFret > 0) {
                "Bentuk Chord Dasar - Capo Fret $capoFret (${displayUniqueChords.size})"
              } else {
                "Chord dalam Lagu Ini (${displayUniqueChords.size})"
              },
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onBackground,
            )
            LazyRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              contentPadding = PaddingValues(vertical = 2.dp),
            ) {
              items(
                items = displayUniqueChords,
                key = { "${it.rootIndex}:${it.quality.name}" },
              ) { voicing ->
                val isPlaying = state.playingChordKey == "${voicing.rootIndex}:${voicing.quality.name}"
                Surface(
                  color = if (isPlaying) {
                    MaterialTheme.colorScheme.primaryContainer
                  } else {
                    MaterialTheme.colorScheme.surface
                  },
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier
                    .border(
                      1.dp,
                      if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                      RoundedCornerShape(14.dp),
                    )
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onPlayChordPreview(voicing) },
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Text(
                      text = voicing.displayName(notation),
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.primary,
                    )
                    Icon(
                      imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                      contentDescription = "Petik ${voicing.displayName(notation)}",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(16.dp),
                    )
                  }
                }
              }
            }
          }
        }

        // Timestamped Chord Progression Sheet
        if (result.segments.isNotEmpty()) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
              text = "Linimasa Chord (Ketuk untuk melompat)",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onBackground,
            )

            FlowRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              result.segments.forEach { segment ->
                val isActive = segment.id == activeSegment?.id
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = if (isActive) {
                    MaterialTheme.colorScheme.primaryContainer
                  } else {
                    MaterialTheme.colorScheme.surface
                  },
                  modifier = Modifier
                    .border(
                      width = if (isActive) 1.5.dp else 1.dp,
                      color = if (isActive) {
                        MaterialTheme.colorScheme.primary
                      } else {
                        MaterialTheme.colorScheme.outline
                      },
                      shape = RoundedCornerShape(14.dp),
                    )
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSeekTo(segment.startMs) }
                    .testTag("song_segment_${segment.id}"),
                ) {
                  Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                  ) {
                    Text(
                      text = formatTimeMs(segment.startMs),
                      style = MaterialTheme.typography.labelSmall,
                      color = if (isActive) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                      } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                      },
                    )
                    val sheetRoot = CapoHelper.transposeRootForCapo(segment.chord.rootIndex, capoFret)
                    Text(
                      text = segment.chord.quality.formatName(sheetRoot, notation),
                      style = MaterialTheme.typography.titleLarge,
                      fontWeight = FontWeight.Bold,
                      color = if (isActive) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                      } else {
                        MaterialTheme.colorScheme.primary
                      },
                    )
                  }
                }
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
    }
  }
}

@Composable
private fun EmptySongImportCard(
  onPickSong: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(24.dp),
    color = MaterialTheme.colorScheme.surface,
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(24.dp)),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = CircleShape,
        modifier = Modifier.size(68.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Rounded.LibraryMusic,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(34.dp),
          )
        }
      }

      Text(
        text = "Cari Chord dari File Lagu",
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = "Pilih lagu MP3, M4A, WAV, atau OGG dari ponsel Anda. PetikChord akan memindai harmoni lagu secara offline dan menampilkan chord lengkap dengan diagram jari gitar.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Button(
        onClick = onPickSong,
        modifier = Modifier
          .fillMaxWidth()
          .height(54.dp)
          .testTag("pick_song_button"),
        shape = RoundedCornerShape(16.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.UploadFile,
          contentDescription = null,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "Pilih File Lagu",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }
}

@Composable
private fun AnalyzingSongCard(
  progress: Float,
) {
  val pct = (progress * 100).toInt().coerceIn(0, 100)
  Surface(
    shape = RoundedCornerShape(24.dp),
    color = MaterialTheme.colorScheme.surface,
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(24.dp)),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(24.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Menganalisis Harmoni Lagu…",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "$pct%",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.Bold,
        )
      }

      LinearProgressIndicator(
        progress = { progress.coerceIn(0.02f, 1f) },
        modifier = Modifier
          .fillMaxWidth()
          .height(8.dp)
          .clip(RoundedCornerShape(50)),
      )

      Text(
        text = "Mendekode audio dan memetakan progresi chord gitar pada setiap detik lagu.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveSongChordStage(
  activeSegment: SongChordSegment?,
  nextSegment: SongChordSegment?,
  positionMs: Long,
  notation: com.example.audio.PitchNotation,
  capoFret: Int,
  playingChordKey: String?,
  onPlayChord: (GuitarChordVoicing) -> Unit,
) {
  val primary = MaterialTheme.colorScheme.primary
  val surface = MaterialTheme.colorScheme.surface

  Surface(
    shape = RoundedCornerShape(24.dp),
    color = surface,
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, primary.copy(alpha = 0.5f), RoundedCornerShape(24.dp)),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(
          Brush.radialGradient(
            colors = listOf(primary.copy(alpha = 0.14f), surface),
          ),
        )
        .padding(20.dp),
    ) {
      if (activeSegment == null) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "Tekan Putar untuk Mulai Mengikuti Chord",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "Chord dan diagram fretboard akan bergerak otomatis mengikuti musik.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        val segDuration = (activeSegment.endMs - activeSegment.startMs).coerceAtLeast(1L)
        val segProgress = ((positionMs - activeSegment.startMs).toFloat() / segDuration.toFloat())
          .coerceIn(0f, 1f)

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          AnimatedContent(
            targetState = activeSegment to capoFret,
            transitionSpec = {
              (slideInHorizontally(animationSpec = tween(110)) { it / 6 } + fadeIn(tween(90)))
                .togetherWith(
                  slideOutHorizontally(animationSpec = tween(90)) { -it / 6 } + fadeOut(tween(80)),
                )
            },
            label = "active_chord_stage_anim",
          ) { (segment, activeCapo) ->
            val displayVoicing = CapoHelper.transposeVoicingForCapo(segment.voicing, activeCapo)
            val chordName = displayVoicing.displayName(notation)
            val soundingName = segment.chord.quality.formatName(segment.chord.rootIndex, notation)
            val subtitle = segment.chord.quality.formatIndonesianSubtitle(
              displayVoicing.rootIndex,
              notation,
            )
            val nextName = nextSegment?.let {
              val nextShapeRoot = CapoHelper.transposeRootForCapo(it.chord.rootIndex, activeCapo)
              it.chord.quality.formatName(nextShapeRoot, notation)
            }
            val isPlayingPreview =
              playingChordKey == "${segment.voicing.rootIndex}:${segment.voicing.quality.name}"

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
              val isWide = maxWidth >= 460.dp
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(
                  modifier = Modifier.weight(1f),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Surface(
                      color = MaterialTheme.colorScheme.primaryContainer,
                      shape = RoundedCornerShape(50),
                    ) {
                      Text(
                        text = "${formatTimeMs(segment.startMs)} - ${formatTimeMs(segment.endMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                      )
                    }
                    if (activeCapo > 0) {
                      Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(50),
                      ) {
                        Text(
                          text = "Nada asli: $soundingName • Capo $activeCapo",
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onTertiaryContainer,
                          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                      }
                    }
                    if (nextName != null) {
                      Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(50),
                      ) {
                        Text(
                          text = "Berikutnya: $nextName",
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                      }
                    }
                  }

                  Text(
                    text = chordName,
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = subtitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )

                  FilledTonalButton(
                    onClick = { onPlayChord(segment.voicing) },
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                  ) {
                    Icon(
                      imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                      contentDescription = "Petik contoh $chordName",
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isPlayingPreview) "Memetik…" else "Dengar Chord")
                  }
                }

                Spacer(modifier = Modifier.width(12.dp))

                FretboardDiagram(
                  voicing = displayVoicing,
                  width = if (isWide) 150.dp else 128.dp,
                  height = if (isWide) 172.dp else 150.dp,
                )
              }
            }
          }

          LinearProgressIndicator(
            progress = { segProgress },
            modifier = Modifier
              .fillMaxWidth()
              .height(5.dp)
              .clip(RoundedCornerShape(50)),
          )
        }
      }
    }
  }
}

@Composable
private fun SongPlayerControlCard(
  songState: SongAnalyzerUiState,
  result: SongAnalysisResult,
  onTogglePlayback: () -> Unit,
  onSeekTo: (Long) -> Unit,
  onSkipBy: (Long) -> Unit,
  onToggleSpeed: () -> Unit,
) {
  val primary = MaterialTheme.colorScheme.primary
  val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
  val duration = result.durationMs.coerceAtLeast(1L)
  val progressFraction = (songState.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)

  Surface(
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surface,
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp)),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Waveform progress bar
      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(40.dp),
      ) {
        val bars = result.waveformEnvelope
        val count = bars.size.coerceAtLeast(1)
        val gap = 3f
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
        for (i in 0 until count) {
          val amp = bars[i].coerceIn(0.06f, 1f)
          val h = amp * size.height
          val x = i * (barWidth + gap)
          val y = (size.height - h) / 2f
          val barFrac = i.toFloat() / count.toFloat()
          drawRoundRect(
            color = if (barFrac <= progressFraction) primary else surfaceVariant,
            topLeft = Offset(x, y),
            size = Size(barWidth, h),
            cornerRadius = CornerRadius(3f, 3f),
          )
        }
      }

      Slider(
        value = progressFraction,
        onValueChange = { frac -> onSeekTo((frac * duration).toLong()) },
        modifier = Modifier.fillMaxWidth(),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = formatTimeMs(songState.positionMs),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = formatTimeMs(result.durationMs),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        FilterChip(
          selected = songState.playbackSpeed < 0.9f,
          onClick = onToggleSpeed,
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.Speed,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          },
          label = {
            Text(
              text = if (songState.playbackSpeed < 0.9f) "0.75x Latihan" else "1.0x Normal",
            )
          },
          modifier = Modifier.testTag("song_speed_chip"),
        )

        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = { onSkipBy(-5000L) },
            modifier = Modifier.size(48.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Replay5,
              contentDescription = "Mundur 5 detik",
            )
          }

          FilledIconButton(
            onClick = onTogglePlayback,
            modifier = Modifier
              .size(56.dp)
              .testTag("song_play_pause_button"),
          ) {
            Icon(
              imageVector = if (songState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
              contentDescription = if (songState.isPlaying) "Jeda lagu" else "Putar lagu",
              modifier = Modifier.size(30.dp),
            )
          }

          IconButton(
            onClick = { onSkipBy(5000L) },
            modifier = Modifier.size(48.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Forward5,
              contentDescription = "Maju 5 detik",
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChordStabilitySelector(
  selectedPreset: ChordStabilityPreset,
  simpleChordsOnly: Boolean,
  onSelectPreset: (ChordStabilityPreset) -> Unit,
  onSelectSimpleChordsOnly: (Boolean) -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp)),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "Tingkat Kesulitan Chord",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "Mode Pemula menyederhanakan deteksi hanya ke chord dasar Mayor & Minor.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = simpleChordsOnly,
            onClick = { onSelectSimpleChordsOnly(true) },
            label = { Text("Pemula (Dasar)") },
            modifier = Modifier.testTag("song_simple_chords_chip"),
          )
          FilterChip(
            selected = !simpleChordsOnly,
            onClick = { onSelectSimpleChordsOnly(false) },
            label = { Text("Lengkap (Lanjutan)") },
            modifier = Modifier.testTag("song_advanced_chords_chip"),
          )
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "Mode Fokus Chord Gitar",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "Menahan perubahan diagram dari suara vokal, drum, atau melodi cepat agar tetap mengikuti harmoni gitar.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          ChordStabilityPreset.entries.forEach { preset ->
            FilterChip(
              selected = selectedPreset == preset,
              onClick = { onSelectPreset(preset) },
              label = { Text(preset.label) },
              modifier = Modifier.testTag("stability_preset_${preset.name.lowercase()}"),
            )
          }
        }
      }
    }
  }
}

private fun formatTimeMs(ms: Long): String {
  val totalSec = (ms / 1000L).coerceAtLeast(0L)
  val min = totalSec / 60L
  val sec = totalSec % 60L
  return String.format(Locale.US, "%d:%02d", min, sec)
}
