package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.CapoHelper
import com.example.audio.PitchNotation
import com.example.audio.SongChordSegment
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Horizontal moving chord diagram conveyor that automatically scrolls and centers
 * the currently playing chord diagram while upcoming fretboard shapes glide in from the right.
 */
@Composable
fun MovingChordTimeline(
  segments: List<SongChordSegment>,
  activeIndex: Int,
  positionMs: Long,
  isPlaying: Boolean,
  notation: PitchNotation,
  capoFret: Int = 0,
  onSeekTo: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (segments.isEmpty()) return

  val listState = rememberLazyListState()
  val coroutineScope = rememberCoroutineScope()
  var autoFollow by remember { mutableStateOf(true) }

  // Detect manual drag to pause auto-follow temporarily
  LaunchedEffect(listState.isScrollInProgress) {
    if (listState.isScrollInProgress && isPlaying) {
      autoFollow = false
    }
  }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column {
        Text(
          text = "Diagram Chord Bergerak",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text = "Mengalir otomatis mengikuti irama lagu",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      FilterChip(
        selected = autoFollow,
        onClick = {
          autoFollow = !autoFollow
          if (autoFollow && activeIndex in segments.indices) {
            coroutineScope.launch {
              listState.animateScrollToItem(activeIndex)
            }
          }
        },
        leadingIcon = {
          Icon(
            imageVector = if (autoFollow) Icons.Rounded.Sync else Icons.Rounded.MyLocation,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
        },
        label = {
          Text(if (autoFollow) "Auto-Ikuti" else "Ikuti Lagi")
        },
        modifier = Modifier.testTag("moving_chord_autofollow_chip"),
      )
    }

    BoxWithConstraints(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(22.dp))
        .background(MaterialTheme.colorScheme.surface)
        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
        .padding(vertical = 14.dp),
    ) {
      val density = LocalDensity.current
      val cardWidthDp = 126.dp
      val centerOffsetPx = with(density) {
        ((maxWidth - cardWidthDp) / 2f).coerceAtLeast(16.dp).roundToPx()
      }

      LaunchedEffect(activeIndex, autoFollow) {
        if (autoFollow && activeIndex in segments.indices) {
          listState.animateScrollToItem(
            index = activeIndex,
            scrollOffset = -centerOffsetPx,
          )
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Subtle playhead dot aligned to center when auto-following
        Box(
          modifier = Modifier.fillMaxWidth(),
          contentAlignment = Alignment.Center,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Box(
              modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(
                  if (isPlaying) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                ),
            )
            val currentSeg = segments.getOrNull(activeIndex)
            val nextSeg = segments.getOrNull(activeIndex + 1)
            val statusText = when {
              currentSeg != null && nextSeg != null -> {
                val remSec = ((currentSeg.endMs - positionMs).coerceAtLeast(0L) / 1000f)
                val nextShapeRoot = CapoHelper.transposeRootForCapo(nextSeg.chord.rootIndex, capoFret)
                val nextName = nextSeg.chord.quality.formatName(nextShapeRoot, notation)
                String.format(Locale.US, "Pindah ke %s dalam %.1f dtk", nextName, remSec)
              }
              currentSeg != null -> "Bagian akhir lagu"
              else -> "Siap memutar"
            }
            Text(
              text = statusText,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }

        LazyRow(
          state = listState,
          contentPadding = PaddingValues(horizontal = 24.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.testTag("moving_chord_carousel"),
        ) {
          itemsIndexed(
            items = segments,
            key = { _, seg -> seg.id },
          ) { index, segment ->
            val isActive = index == activeIndex
            val isPast = activeIndex >= 0 && index < activeIndex
            val scale by animateFloatAsState(
              targetValue = if (isActive) 1.04f else 0.94f,
              animationSpec = spring(stiffness = 700f, dampingRatio = 0.86f),
              label = "card_scale_${segment.id}",
            )

            val segDuration = (segment.endMs - segment.startMs).coerceAtLeast(1L)
            val sweepFraction = when {
              isPast -> 1f
              isActive -> ((positionMs - segment.startMs).toFloat() / segDuration.toFloat()).coerceIn(0f, 1f)
              else -> 0f
            }

            val displayVoicing = CapoHelper.transposeVoicingForCapo(segment.voicing, capoFret)
            val chordName = displayVoicing.displayName(notation)

            Surface(
              shape = RoundedCornerShape(18.dp),
              color = if (isActive) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
              } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
              },
              modifier = Modifier
                .width(cardWidthDp)
                .graphicsLayer {
                  scaleX = scale
                  scaleY = scale
                }
                .alpha(if (isPast) 0.55f else 1f)
                .border(
                  width = if (isActive) 2.dp else 1.dp,
                  color = if (isActive) {
                    MaterialTheme.colorScheme.primary
                  } else {
                    MaterialTheme.colorScheme.outline
                  },
                  shape = RoundedCornerShape(18.dp),
                )
                .clip(RoundedCornerShape(18.dp))
                .clickable {
                  autoFollow = true
                  onSeekTo(segment.startMs)
                }
                .testTag("moving_chord_card_${segment.id}"),
            ) {
              Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = formatCarouselTime(segment.startMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isActive) {
                      MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                      MaterialTheme.colorScheme.onSurfaceVariant
                    },
                  )
                  Text(
                    text = chordName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }

                FretboardDiagram(
                  voicing = displayVoicing,
                  width = 96.dp,
                  height = 106.dp,
                  compact = true,
                )

                // Live sweep progress bar inside each chord diagram card
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                ) {
                  Box(
                    modifier = Modifier
                      .fillMaxHeight()
                      .fillMaxWidth(sweepFraction)
                      .clip(RoundedCornerShape(50))
                      .background(
                        if (isActive) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f),
                      ),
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

private fun formatCarouselTime(ms: Long): String {
  val totalSec = (ms / 1000L).coerceAtLeast(0L)
  val min = totalSec / 60L
  val sec = totalSec % 60L
  return String.format(Locale.US, "%d:%02d", min, sec)
}
