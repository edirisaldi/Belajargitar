package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.GuitarChordVoicing
import com.example.ui.theme.JetBrainsMonoFontFamily

/**
 * Custom Canvas guitar fretboard diagram displaying 6 strings (E A D G B e),
 * nut or fret offset badge, X/O string markers, barre bars, and finger numbers.
 */
@Composable
fun FretboardDiagram(
  voicing: GuitarChordVoicing,
  modifier: Modifier = Modifier,
  width: Dp = 148.dp,
  height: Dp = 172.dp,
  compact: Boolean = false,
) {
  val textMeasurer = rememberTextMeasurer()
  val gridColor = MaterialTheme.colorScheme.outline
  val nutColor = MaterialTheme.colorScheme.onSurface
  val dotColor = MaterialTheme.colorScheme.primary
  val dotTextColor = MaterialTheme.colorScheme.onPrimary
  val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
  val openColor = MaterialTheme.colorScheme.tertiary
  val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

  val stringLabels = listOf("E", "A", "D", "G", "B", "e")
  val visibleFrets = 5

  // Determine starting fret window
  val minActiveFret = voicing.frets.filter { it > 0 }.minOrNull() ?: 1
  val maxActiveFret = voicing.frets.filter { it > 0 }.maxOrNull() ?: 1
  val startFret = if (voicing.baseFret > 1) {
    voicing.baseFret
  } else if (maxActiveFret > visibleFrets) {
    minActiveFret
  } else {
    1
  }

  Box(modifier = modifier.width(width).height(height)) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val topMargin = size.height * 0.16f
      val bottomMargin = size.height * 0.14f
      val leftMargin = if (startFret > 1) size.width * 0.18f else size.width * 0.11f
      val rightMargin = size.width * 0.08f

      val boardWidth = size.width - leftMargin - rightMargin
      val boardHeight = size.height - topMargin - bottomMargin
      val stringSpacing = boardWidth / 5f
      val fretSpacing = boardHeight / visibleFrets

      // Draw fret horizontal lines
      for (f in 0..visibleFrets) {
        val y = topMargin + f * fretSpacing
        val isNut = (f == 0 && startFret == 1)
        drawLine(
          color = if (isNut) nutColor else gridColor,
          start = Offset(leftMargin, y),
          end = Offset(leftMargin + boardWidth, y),
          strokeWidth = if (isNut) (if (compact) 4f else 6f) else (if (compact) 1.5f else 2f),
        )
      }

      // Draw 6 vertical string lines (thicker on Low E -> thinner on High e)
      for (s in 0 until 6) {
        val x = leftMargin + s * stringSpacing
        val thickness = (3.4f - s * 0.38f).coerceAtLeast(1.4f)
        drawLine(
          color = gridColor.copy(alpha = 0.85f),
          start = Offset(x, topMargin),
          end = Offset(x, topMargin + boardHeight),
          strokeWidth = thickness,
        )

        // Bottom string name label
        if (!compact) {
          val labelLayout = textMeasurer.measure(
            text = stringLabels[s],
            style = TextStyle(
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 10.sp,
              fontWeight = FontWeight.Medium,
              color = labelColor,
            ),
          )
          drawText(
            textLayoutResult = labelLayout,
            topLeft = Offset(
              x - labelLayout.size.width / 2f,
              topMargin + boardHeight + (bottomMargin - labelLayout.size.height) * 0.45f,
            ),
          )
        }
      }

      // Draw fret offset label (e.g. "3fr") if startFret > 1
      if (startFret > 1) {
        val fretLabel = textMeasurer.measure(
          text = "${startFret}fr",
          style = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = if (compact) 9.sp else 11.sp,
            fontWeight = FontWeight.Bold,
            color = dotColor,
          ),
        )
        drawText(
          textLayoutResult = fretLabel,
          topLeft = Offset(
            (leftMargin - fretLabel.size.width) * 0.35f,
            topMargin + fretSpacing * 0.5f - fretLabel.size.height / 2f,
          ),
        )
      }

      // Draw barre bar if applicable
      val barre = voicing.barreFret
      if (barre != null && barre in startFret until (startFret + visibleFrets)) {
        val relFret = barre - startFret + 1
        val firstBarreString = voicing.frets.indexOfFirst { it == barre }
        val lastBarreString = voicing.frets.indexOfLast { it == barre }
        if (firstBarreString in 0..5 && lastBarreString > firstBarreString) {
          val yCenter = topMargin + (relFret - 0.5f) * fretSpacing
          val xStart = leftMargin + firstBarreString * stringSpacing
          val xEnd = leftMargin + lastBarreString * stringSpacing
          val barRadius = (minOf(stringSpacing, fretSpacing) * 0.34f)
          drawRoundRect(
            color = dotColor,
            topLeft = Offset(xStart - barRadius * 0.7f, yCenter - barRadius),
            size = Size((xEnd - xStart) + barRadius * 1.4f, barRadius * 2f),
            cornerRadius = CornerRadius(barRadius, barRadius),
          )
        }
      }

      // Draw X / O markers above nut and finger dots
      val dotRadius = minOf(stringSpacing, fretSpacing) * (if (compact) 0.33f else 0.36f)
      for (s in 0 until 6) {
        val fret = voicing.frets.getOrElse(s) { -1 }
        val finger = voicing.fingers.getOrElse(s) { 0 }
        val x = leftMargin + s * stringSpacing
        val markerY = topMargin * 0.48f
        val markerRadius = (topMargin * 0.22f).coerceAtMost(stringSpacing * 0.25f)

        when {
          fret < 0 -> {
            // Draw X
            drawLine(
              color = mutedColor,
              start = Offset(x - markerRadius, markerY - markerRadius),
              end = Offset(x + markerRadius, markerY + markerRadius),
              strokeWidth = if (compact) 2f else 2.5f,
              cap = StrokeCap.Round,
            )
            drawLine(
              color = mutedColor,
              start = Offset(x + markerRadius, markerY - markerRadius),
              end = Offset(x - markerRadius, markerY + markerRadius),
              strokeWidth = if (compact) 2f else 2.5f,
              cap = StrokeCap.Round,
            )
          }
          fret == 0 -> {
            // Draw O
            drawCircle(
              color = openColor,
              radius = markerRadius,
              center = Offset(x, markerY),
              style = Stroke(width = if (compact) 2f else 2.6f),
            )
          }
          else -> {
            val relFret = fret - startFret + 1
            if (relFret in 1..visibleFrets) {
              val yCenter = topMargin + (relFret - 0.5f) * fretSpacing
              val isPartOfBarre = (barre != null && fret == barre)
              if (!isPartOfBarre) {
                drawCircle(
                  color = dotColor,
                  radius = dotRadius,
                  center = Offset(x, yCenter),
                )
              }
              if (!compact && finger > 0) {
                val fingerLayout = textMeasurer.measure(
                  text = finger.toString(),
                  style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = dotTextColor,
                  ),
                )
                drawText(
                  textLayoutResult = fingerLayout,
                  topLeft = Offset(
                    x - fingerLayout.size.width / 2f,
                    yCenter - fingerLayout.size.height / 2f,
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
