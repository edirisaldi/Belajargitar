package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.CapoHelper
import com.example.data.GuitarChordVoicing
import com.example.ui.ChordHistoryItem
import com.example.ui.MainUiState
import com.example.ui.components.CapoSelectorCard
import com.example.ui.components.FretboardDiagram
import com.example.ui.components.SpectrumAndChromaView

@Composable
fun DetectorScreen(
  state: MainUiState,
  onRequestMicAndStart: () -> Unit,
  onToggleListening: () -> Unit,
  onClearHistory: () -> Unit,
  onPlayDetectedChord: (GuitarChordVoicing) -> Unit,
  onSelectHistoryChord: (ChordHistoryItem) -> Unit,
  onSelectCapo: (Int) -> Unit,
  onSelectSimpleChordsOnly: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val scrollState = rememberScrollState()

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 760.dp)
        .verticalScroll(scrollState)
        .padding(horizontal = 20.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      StudioHeader(
        isListening = state.isListening,
        isSignalActive = state.isSignalActive,
        simpleChordsOnly = state.settings.simpleChordsOnly,
        onToggleSimpleChords = { onSelectSimpleChordsOnly(!state.settings.simpleChordsOnly) },
      )

      if (!state.hasMicPermission && !state.isListening) {
        HeroOnboardingCard(
          onGrantAndStart = onRequestMicAndStart,
        )
      } else {
        LiveChordStageCard(
          state = state,
          onPlayChord = onPlayDetectedChord,
        )
      }

      // Primary Microphone Action Button
      ListenControlButton(
        isListening = state.isListening,
        hasPermission = state.hasMicPermission,
        onClick = {
          if (state.hasMicPermission) onToggleListening() else onRequestMicAndStart()
        },
      )

      CapoSelectorCard(
        capoFret = state.settings.capoFret,
        onSelectCapo = onSelectCapo,
        compact = true,
      )

      AnimatedVisibility(
        visible = state.errorMessage != null,
        enter = fadeIn(),
        exit = fadeOut(),
      ) {
        state.errorMessage?.let { msg ->
          Surface(
            color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
          ) {
            Text(
              text = msg,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.error,
              modifier = Modifier.padding(14.dp),
            )
          }
        }
      }

      SpectrumAndChromaView(
        spectrumBands = state.spectrumBands,
        chroma = state.chroma,
        activeChordNotes = state.detectedChord?.activeNotes ?: emptyList(),
        notation = state.settings.notation,
        isSignalActive = state.isSignalActive,
        rmsDb = state.rmsDb,
      )

      ChordHistorySection(
        history = state.chordHistory,
        capoFret = state.settings.capoFret,
        notation = state.settings.notation,
        onClearHistory = onClearHistory,
        onSelectHistoryChord = onSelectHistoryChord,
      )

      Spacer(modifier = Modifier.height(8.dp))
    }
  }
}

@Composable
private fun StudioHeader(
  isListening: Boolean,
  isSignalActive: Boolean,
  simpleChordsOnly: Boolean,
  onToggleSimpleChords: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = stringResource(R.string.app_name),
        style = MaterialTheme.typography.headlineLarge,
        color = MaterialTheme.colorScheme.onBackground,
      )
      Text(
        text = "Detektor Chord Gitar Real-Time",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        color = if (simpleChordsOnly) {
          MaterialTheme.colorScheme.primaryContainer
        } else {
          MaterialTheme.colorScheme.surfaceVariant
        },
        shape = RoundedCornerShape(50),
        modifier = Modifier
          .clip(RoundedCornerShape(50))
          .clickable { onToggleSimpleChords() }
          .testTag("detector_simple_mode_chip"),
      ) {
        Text(
          text = if (simpleChordsOnly) "Pemula" else "Lengkap",
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          color = if (simpleChordsOnly) {
            MaterialTheme.colorScheme.onPrimaryContainer
          } else {
            MaterialTheme.colorScheme.onSurfaceVariant
          },
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
      }

      val statusColor = when {
        isSignalActive -> MaterialTheme.colorScheme.tertiary
        isListening -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
      }
      Surface(
        color = statusColor.copy(alpha = 0.16f),
        shape = RoundedCornerShape(50),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Box(
            modifier = Modifier
              .size(8.dp)
              .clip(CircleShape)
              .background(statusColor),
          )
          Text(
            text = when {
              isSignalActive -> "Terdeteksi"
              isListening -> "Menunggu"
              else -> "Siap"
            },
            style = MaterialTheme.typography.labelSmall,
            color = statusColor,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }
}

@Composable
private fun HeroOnboardingCard(
  onGrantAndStart: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(24.dp),
    color = MaterialTheme.colorScheme.surface,
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(24.dp)),
  ) {
    Column {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(190.dp),
      ) {
        Image(
          painter = painterResource(id = R.drawable.img_guitar_hero),
          contentDescription = "Ilustrasi gitar akustik PetikChord",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                colors = listOf(
                  MaterialTheme.colorScheme.surface.copy(alpha = 0.05f),
                  MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                ),
              ),
            ),
        )
        Row(
          modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Surface(
            color = MaterialTheme.colorScheme.primary,
            shape = CircleShape,
            modifier = Modifier.size(40.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
              )
            }
          }
          Text(
            text = "Kenali Chord Langsung dari Petikan Gitar",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }

      Column(
        modifier = Modifier.padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = stringResource(R.string.hero_subtitle),
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = stringResource(R.string.mic_permission_rationale),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
        )
        Button(
          onClick = onGrantAndStart,
          modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag("grant_mic_button"),
          shape = RoundedCornerShape(16.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Mic,
            contentDescription = null,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = stringResource(R.string.btn_grant_mic),
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveChordStageCard(
  state: MainUiState,
  onPlayChord: (GuitarChordVoicing) -> Unit,
) {
  val match = state.detectedChord
  val voicing = state.detectedVoicing

  val glowAlpha = if (state.isStrumOnset) 0.28f else if (state.isSignalActive) 0.14f else 0.04f
  val primary = MaterialTheme.colorScheme.primary
  val surface = MaterialTheme.colorScheme.surface

  Surface(
    shape = RoundedCornerShape(26.dp),
    color = surface,
    modifier = Modifier
      .fillMaxWidth()
      .border(
        width = if (state.isSignalActive) 1.5.dp else 1.dp,
        color = if (state.isSignalActive) primary.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline,
        shape = RoundedCornerShape(26.dp),
      ),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(
          Brush.radialGradient(
            colors = listOf(primary.copy(alpha = glowAlpha), surface),
          ),
        )
        .padding(20.dp),
    ) {
      if (match == null) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 22.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = if (state.isListening) Icons.Rounded.GraphicEq else Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = if (state.isListening) primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(44.dp),
          )
          Text(
            text = if (state.isListening) {
              stringResource(R.string.prompt_strum_guitar)
            } else {
              "Tekan Mulai untuk Mendeteksi"
            },
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "Dekatkan ponsel ke lubang suara gitar akustik atau ampli gitar elektrik Anda.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        val capoFret = state.settings.capoFret
        val notation = state.settings.notation
        val displayMatch = CapoHelper.transposeMatchForCapo(match, capoFret, notation)
        val displayVoicing = voicing?.let { CapoHelper.transposeVoicingForCapo(it, capoFret) }
        val soundingName = match.displayName

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
          val isWide = maxWidth >= 480.dp
          if (isWide && displayVoicing != null) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                ChordReadoutDetails(
                  match = displayMatch,
                  soundingName = soundingName,
                  capoFret = capoFret,
                  voicing = displayVoicing,
                  soundingVoicing = voicing,
                  playingChordKey = state.playingChordKey,
                  onPlayChord = onPlayChord,
                )
              }
              Spacer(modifier = Modifier.width(16.dp))
              FretboardDiagram(
                voicing = displayVoicing,
                width = 152.dp,
                height = 176.dp,
              )
            }
          } else {
            Column(
              modifier = Modifier.fillMaxWidth(),
              verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
              ) {
                Column(
                  modifier = Modifier.weight(1f),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  ChordReadoutDetails(
                    match = displayMatch,
                    soundingName = soundingName,
                    capoFret = capoFret,
                    voicing = displayVoicing,
                    soundingVoicing = voicing,
                    playingChordKey = state.playingChordKey,
                    onPlayChord = onPlayChord,
                  )
                }
                if (displayVoicing != null) {
                  Spacer(modifier = Modifier.width(10.dp))
                  FretboardDiagram(
                    voicing = displayVoicing,
                    width = 128.dp,
                    height = 152.dp,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChordReadoutDetails(
  match: com.example.audio.ChordMatch,
  soundingName: String,
  capoFret: Int,
  voicing: GuitarChordVoicing?,
  soundingVoicing: GuitarChordVoicing?,
  playingChordKey: String?,
  onPlayChord: (GuitarChordVoicing) -> Unit,
) {
  val confidencePct = (match.confidence * 100).toInt().coerceIn(0, 99)
  val badgeColor = if (confidencePct >= 75) {
    MaterialTheme.colorScheme.tertiary
  } else {
    MaterialTheme.colorScheme.primary
  }

  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Surface(
      color = badgeColor.copy(alpha = 0.16f),
      shape = RoundedCornerShape(50),
    ) {
      Text(
        text = "$confidencePct% Akurat",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = badgeColor,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
      )
    }
    if (capoFret > 0) {
      Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = RoundedCornerShape(50),
      ) {
        Text(
          text = "Capo $capoFret • Bunyi: $soundingName",
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onTertiaryContainer,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
      }
    }
    match.bassNote?.let { bass ->
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(50),
      ) {
        Text(
          text = "Bas: $bass",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
      }
    }
  }

  Text(
    text = match.displayName,
    style = MaterialTheme.typography.displayLarge,
    color = MaterialTheme.colorScheme.primary,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = Modifier.testTag("detected_chord_name"),
  )

  Text(
    text = match.subtitleIndonesian,
    style = MaterialTheme.typography.titleMedium,
    color = MaterialTheme.colorScheme.onSurface,
  )

  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    match.activeNotes.forEach { note ->
      Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(8.dp),
      ) {
        Text(
          text = note,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        )
      }
    }
  }

  match.runnerUpName?.let { alt ->
    if (capoFret == 0) {
      Text(
        text = "Kemungkinan lain: $alt",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }

  val playTarget = soundingVoicing ?: voicing
  if (playTarget != null) {
    val isPlaying = playingChordKey == "${playTarget.rootIndex}:${playTarget.quality.name}"
    FilledTonalButton(
      onClick = { onPlayChord(playTarget) },
      modifier = Modifier
        .padding(top = 4.dp)
        .height(48.dp)
        .testTag("play_detected_chord_button"),
      shape = RoundedCornerShape(14.dp),
    ) {
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
        contentDescription = "Dengarkan contoh chord",
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(text = if (isPlaying) "Memetik…" else "Dengar Contoh")
    }
  }
}

@Composable
private fun ListenControlButton(
  isListening: Boolean,
  hasPermission: Boolean,
  onClick: () -> Unit,
) {
  val infiniteTransition = rememberInfiniteTransition(label = "mic_pulse")
  val pulseAlpha by infiniteTransition.animateFloat(
    initialValue = 0.45f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(850),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "pulse_alpha",
  )

  Button(
    onClick = onClick,
    modifier = Modifier
      .fillMaxWidth()
      .height(58.dp)
      .testTag("toggle_listen_button"),
    shape = RoundedCornerShape(18.dp),
    colors = ButtonDefaults.buttonColors(
      containerColor = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
      contentColor = if (isListening) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary,
    ),
  ) {
    Icon(
      imageVector = if (isListening) Icons.Rounded.Stop else if (hasPermission) Icons.Rounded.Mic else Icons.Rounded.MicOff,
      contentDescription = null,
      modifier = if (isListening) Modifier.alpha(pulseAlpha) else Modifier,
    )
    Spacer(modifier = Modifier.width(10.dp))
    Text(
      text = if (isListening) {
        stringResource(R.string.btn_stop_listening)
      } else {
        stringResource(R.string.btn_start_listening)
      },
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
    )
  }
}

@Composable
private fun ChordHistorySection(
  history: List<ChordHistoryItem>,
  capoFret: Int,
  notation: com.example.audio.PitchNotation,
  onClearHistory: () -> Unit,
  onSelectHistoryChord: (ChordHistoryItem) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Progresi Chord Terakhir",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
      )
      if (history.isNotEmpty()) {
        TextButton(
          onClick = onClearHistory,
          modifier = Modifier.testTag("clear_history_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = "Hapus riwayat chord",
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(text = stringResource(R.string.clear_history))
        }
      }
    }

    if (history.isEmpty()) {
      Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
          .fillMaxWidth()
          .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
      ) {
        Text(
          text = "Riwayat progresi chord yang Anda petik akan muncul di sini secara berurutan.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(16.dp),
        )
      }
    } else {
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 2.dp),
      ) {
        itemsIndexed(history, key = { _, item -> item.id }) { index, item ->
          val isLatest = index == 0
          val shapeRoot = CapoHelper.transposeRootForCapo(item.match.rootIndex, capoFret)
          val displayLabel = item.match.quality.formatName(shapeRoot, notation)
          Surface(
            color = if (isLatest) {
              MaterialTheme.colorScheme.primaryContainer
            } else {
              MaterialTheme.colorScheme.surface
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .border(
                1.dp,
                if (isLatest) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                RoundedCornerShape(14.dp),
              )
              .clip(RoundedCornerShape(14.dp))
              .clickable { onSelectHistoryChord(item) }
              .testTag("history_chord_chip_$index"),
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                text = displayLabel,
                style = MaterialTheme.typography.titleLarge,
                color = if (isLatest) {
                  MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                  MaterialTheme.colorScheme.onSurface
                },
              )
              Text(
                text = "${(item.match.confidence * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}
