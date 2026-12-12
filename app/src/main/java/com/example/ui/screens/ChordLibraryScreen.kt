package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.ChordDetectorEngine
import com.example.audio.ChordQuality
import com.example.data.GuitarChordCatalog
import com.example.data.GuitarChordVoicing
import com.example.ui.MainUiState
import com.example.ui.components.FretboardDiagram

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChordLibraryScreen(
  state: MainUiState,
  onQueryChange: (String) -> Unit,
  onSelectRoot: (Int?) -> Unit,
  onSelectQuality: (ChordQuality?) -> Unit,
  onSelectSimpleChordsOnly: (Boolean) -> Unit,
  onPlayChord: (GuitarChordVoicing) -> Unit,
  modifier: Modifier = Modifier,
) {
  val notation = state.settings.notation
  val simpleOnly = state.settings.simpleChordsOnly
  val availableQualities = remember(simpleOnly) {
    if (simpleOnly) ChordDetectorEngine.SIMPLE_QUALITIES else ChordQuality.entries
  }
  val filteredChords = remember(
    state.libraryQuery,
    state.librarySelectedRoot,
    state.librarySelectedQuality,
    notation,
    simpleOnly,
  ) {
    GuitarChordCatalog.searchChords(
      query = state.libraryQuery,
      selectedQuality = state.librarySelectedQuality,
      selectedRoot = state.librarySelectedRoot,
      notation = notation,
    ).filter { voicing ->
      !simpleOnly || voicing.quality in ChordDetectorEngine.SIMPLE_QUALITIES
    }
  }

  var inspectedChord by remember { mutableStateOf<GuitarChordVoicing?>(null) }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 900.dp)
        .padding(horizontal = 20.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "Kamus Chord Gitar",
          style = MaterialTheme.typography.headlineLarge,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text = "Ketuk chord untuk melihat posisi jari atau dengar bunyi petikannya.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      OutlinedTextField(
        value = state.libraryQuery,
        onValueChange = onQueryChange,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("chord_search_input"),
        placeholder = {
          Text(
            if (simpleOnly) {
              "Cari chord dasar (mis. C, Am, G, Dm)…"
            } else {
              "Cari chord (mis. Am, Fmaj7, G7)…"
            },
          )
        },
        leadingIcon = {
          Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = "Cari chord",
          )
        },
        trailingIcon = {
          if (state.libraryQuery.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Hapus pencarian",
              )
            }
          }
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
      )

      // Level filter row (Pemula vs Lengkap)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
          selected = simpleOnly,
          onClick = { onSelectSimpleChordsOnly(true) },
          label = { Text("Pemula (Mayor & Minor)") },
          modifier = Modifier.testTag("library_simple_chords_chip"),
        )
        FilterChip(
          selected = !simpleOnly,
          onClick = { onSelectSimpleChordsOnly(false) },
          label = { Text("Semua Chord") },
          modifier = Modifier.testTag("library_advanced_chords_chip"),
        )
      }

      // Root filter row
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        item {
          FilterChip(
            selected = state.librarySelectedRoot == null,
            onClick = { onSelectRoot(null) },
            label = { Text("Semua Nada") },
          )
        }
        items((0 until 12).toList()) { root ->
          FilterChip(
            selected = state.librarySelectedRoot == root,
            onClick = {
              onSelectRoot(if (state.librarySelectedRoot == root) null else root)
            },
            label = { Text(GuitarChordCatalog.rootDisplayLabel(root, notation)) },
          )
        }
      }

      // Quality filter row
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        item {
          FilterChip(
            selected = state.librarySelectedQuality == null,
            onClick = { onSelectQuality(null) },
            label = { Text("Semua Tipe") },
          )
        }
        items(availableQualities) { quality ->
          FilterChip(
            selected = state.librarySelectedQuality == quality,
            onClick = {
              onSelectQuality(if (state.librarySelectedQuality == quality) null else quality)
            },
            label = { Text(quality.indonesianName) },
          )
        }
      }

      if (filteredChords.isEmpty()) {
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "Chord tidak ditemukan. Coba kata kunci lain.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        LazyVerticalGrid(
          columns = GridCells.Adaptive(minSize = 156.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          contentPadding = PaddingValues(bottom = 16.dp),
          modifier = Modifier.fillMaxSize(),
        ) {
          items(
            items = filteredChords,
            key = { "${it.rootIndex}:${it.quality.name}" },
          ) { voicing ->
            val chordKey = "${voicing.rootIndex}:${voicing.quality.name}"
            val isPlaying = state.playingChordKey == chordKey
            Surface(
              shape = RoundedCornerShape(20.dp),
              color = MaterialTheme.colorScheme.surface,
              modifier = Modifier
                .fillMaxWidth()
                .border(
                  width = if (isPlaying) 1.5.dp else 1.dp,
                  color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                  shape = RoundedCornerShape(20.dp),
                )
                .clip(RoundedCornerShape(20.dp))
                .clickable { inspectedChord = voicing }
                .testTag("chord_card_${voicing.rootIndex}_${voicing.quality.name}"),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = voicing.displayName(notation),
                      style = MaterialTheme.typography.headlineMedium,
                      color = MaterialTheme.colorScheme.primary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = voicing.quality.indonesianName,
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  IconButton(
                    onClick = { onPlayChord(voicing) },
                    modifier = Modifier.size(48.dp),
                  ) {
                    Icon(
                      imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                      contentDescription = "Petik ${voicing.displayName(notation)}",
                      tint = if (isPlaying) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                    )
                  }
                }

                FretboardDiagram(
                  voicing = voicing,
                  width = 124.dp,
                  height = 140.dp,
                  compact = true,
                )

                Text(
                  text = voicing.notes(notation).joinToString(" • "),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }
  }

  inspectedChord?.let { voicing ->
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isPlaying = state.playingChordKey == "${voicing.rootIndex}:${voicing.quality.name}"
    ModalBottomSheet(
      onDismissRequest = { inspectedChord = null },
      sheetState = sheetState,
      containerColor = MaterialTheme.colorScheme.surface,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Text(
          text = voicing.displayName(notation),
          style = MaterialTheme.typography.displayMedium,
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = voicing.subtitleIndonesian(notation),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )

        FretboardDiagram(
          voicing = voicing,
          width = 210.dp,
          height = 240.dp,
          compact = false,
        )

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          voicing.notes(notation).forEach { note ->
            Surface(
              color = MaterialTheme.colorScheme.primaryContainer,
              shape = RoundedCornerShape(10.dp),
            ) {
              Text(
                text = note,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              )
            }
          }
        }

        val fretPattern = voicing.frets.joinToString("  ") { if (it < 0) "X" else it.toString() }
        Text(
          text = "Tab Senar (E A D G B e):  $fretPattern",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Button(
          onClick = { onPlayChord(voicing) },
          modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
          shape = RoundedCornerShape(16.dp),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = null,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(text = if (isPlaying) "Memetik Chord…" else "Petik & Dengarkan Chord")
        }

        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }
}
