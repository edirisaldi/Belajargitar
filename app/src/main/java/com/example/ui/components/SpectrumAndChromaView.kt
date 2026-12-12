package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.audio.NoteNames
import com.example.audio.PitchNotation

@Composable
fun SpectrumAndChromaView(
  spectrumBands: List<Float>,
  chroma: FloatArray,
  activeChordNotes: List<String>,
  notation: PitchNotation,
  isSignalActive: Boolean,
  rmsDb: Float,
  modifier: Modifier = Modifier,
) {
  val primary = MaterialTheme.colorScheme.primary
  val secondary = MaterialTheme.colorScheme.secondary
  val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
  val surfaceColor = MaterialTheme.colorScheme.surface
  val outlineColor = MaterialTheme.colorScheme.outline
  val emerald = MaterialTheme.colorScheme.tertiary

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(20.dp))
      .background(surfaceColor)
      .border(1.dp, outlineColor, RoundedCornerShape(20.dp))
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Spektrum & Profil Nada",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = if (isSignalActive) "${rmsDb.toInt()} dB" else "Sunyi",
        style = MaterialTheme.typography.labelMedium,
        color = if (isSignalActive) primary else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    // 24-band live frequency visualizer
    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(54.dp),
    ) {
      val count = spectrumBands.size.coerceAtLeast(24)
      val gap = size.width * 0.012f
      val barWidth = (size.width - gap * (count - 1)) / count
      val minHeight = 4f

      for (i in 0 until count) {
        val level = spectrumBands.getOrElse(i) { 0f }.coerceIn(0f, 1f)
        val barHeight = (minHeight + level * (size.height - minHeight)).coerceAtMost(size.height)
        val x = i * (barWidth + gap)
        val y = size.height - barHeight

        drawRoundRect(
          color = surfaceVariant,
          topLeft = Offset(x, 0f),
          size = Size(barWidth, size.height),
          cornerRadius = CornerRadius(4f, 4f),
        )

        if (level > 0.02f) {
          drawRoundRect(
            brush = Brush.verticalGradient(
              colors = listOf(primary, secondary),
              startY = y,
              endY = size.height,
            ),
            topLeft = Offset(x, y),
            size = Size(barWidth, barHeight),
            cornerRadius = CornerRadius(4f, 4f),
          )
        }
      }
    }

    // 12-pitch-class Chromagram strip
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.Bottom,
    ) {
      for (pc in 0 until 12) {
        val noteName = NoteNames.nameOf(pc, notation)
        val isChordTone = activeChordNotes.contains(noteName)
        val rawEnergy = chroma.getOrElse(pc) { 0f }.coerceIn(0f, 1f)
        val animatedEnergy by animateFloatAsState(
          targetValue = rawEnergy,
          animationSpec = spring(stiffness = 500f),
          label = "chroma_$pc",
        )

        Column(
          modifier = Modifier.weight(1f),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Canvas(
            modifier = Modifier
              .fillMaxWidth()
              .height(26.dp),
          ) {
            drawRoundRect(
              color = surfaceVariant,
              topLeft = Offset.Zero,
              size = size,
              cornerRadius = CornerRadius(4f, 4f),
            )
            val fillHeight = (animatedEnergy * size.height).coerceIn(0f, size.height)
            if (fillHeight > 1f) {
              drawRoundRect(
                color = if (isChordTone) emerald else primary.copy(alpha = 0.72f),
                topLeft = Offset(0f, size.height - fillHeight),
                size = Size(size.width, fillHeight),
                cornerRadius = CornerRadius(4f, 4f),
              )
            }
          }
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = noteName,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isChordTone) FontWeight.Bold else FontWeight.Normal,
            color = if (isChordTone) emerald else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
          )
        }
      }
    }
  }
}
