package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.TunerPitchResult
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun TunerGauge(
  pitch: TunerPitchResult?,
  modifier: Modifier = Modifier,
) {
  val primary = MaterialTheme.colorScheme.primary
  val emerald = MaterialTheme.colorScheme.tertiary
  val coral = MaterialTheme.colorScheme.error
  val trackColor = MaterialTheme.colorScheme.surfaceVariant
  val tickColor = MaterialTheme.colorScheme.onSurfaceVariant

  val rawCents = pitch?.centsOffset ?: 0f
  val animatedCents by animateFloatAsState(
    targetValue = rawCents.coerceIn(-50f, 50f),
    animationSpec = spring(stiffness = 380f, dampingRatio = 0.72f),
    label = "tuner_cents",
  )

  val isInTune = pitch != null && abs(pitch.centsOffset) <= 5f
  val indicatorColor = when {
    pitch == null -> tickColor.copy(alpha = 0.45f)
    isInTune -> emerald
    abs(pitch.centsOffset) <= 15f -> primary
    else -> coral
  }

  Column(
    modifier = modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(148.dp)
        .padding(horizontal = 16.dp),
    ) {
      val center = Offset(size.width / 2f, size.height * 0.88f)
      val radius = minOf(size.width * 0.42f, size.height * 0.78f)

      // Background arc (-50 to +50 cents mapped to 195 deg to 345 deg)
      drawArc(
        color = trackColor,
        startAngle = 195f,
        sweepAngle = 150f,
        useCenter = false,
        topLeft = Offset(center.x - radius, center.y - radius),
        size = androidx.compose.ui.geometry.Size(radius * 2f, radius * 2f),
        style = Stroke(width = 16f, cap = StrokeCap.Round),
      )

      // Sweet-spot emerald arc at center (±5 cents)
      drawArc(
        color = emerald.copy(alpha = 0.35f),
        startAngle = 262.5f,
        sweepAngle = 15f,
        useCenter = false,
        topLeft = Offset(center.x - radius, center.y - radius),
        size = androidx.compose.ui.geometry.Size(radius * 2f, radius * 2f),
        style = Stroke(width = 16f, cap = StrokeCap.Round),
      )

      // Tick marks every 10 cents
      for (centsTick in -50..50 step 10) {
        val angleDeg = 270.0 + (centsTick / 50.0) * 75.0
        val angleRad = angleDeg * PI / 180.0
        val innerR = radius - (if (centsTick == 0) 24f else 15f)
        val outerR = radius + 6f
        val start = Offset(
          center.x + (innerR * cos(angleRad)).toFloat(),
          center.y + (innerR * sin(angleRad)).toFloat(),
        )
        val end = Offset(
          center.x + (outerR * cos(angleRad)).toFloat(),
          center.y + (outerR * sin(angleRad)).toFloat(),
        )
        drawLine(
          color = if (centsTick == 0) emerald else tickColor.copy(alpha = 0.5f),
          start = start,
          end = end,
          strokeWidth = if (centsTick == 0) 4f else 2f,
          cap = StrokeCap.Round,
        )
      }

      // Needle
      val needleAngleDeg = 270.0 + (animatedCents / 50.0) * 75.0
      val needleRad = needleAngleDeg * PI / 180.0
      val needleTip = Offset(
        center.x + ((radius - 10f) * cos(needleRad)).toFloat(),
        center.y + ((radius - 10f) * sin(needleRad)).toFloat(),
      )
      drawLine(
        color = indicatorColor,
        start = center,
        end = needleTip,
        strokeWidth = 6f,
        cap = StrokeCap.Round,
      )
      drawCircle(
        color = indicatorColor,
        radius = 11f,
        center = center,
      )
    }

    if (pitch != null) {
      Text(
        text = "${pitch.noteName}${pitch.octave}",
        style = MaterialTheme.typography.displayMedium,
        color = indicatorColor,
      )
      Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = String.format("%.1f Hz", pitch.frequencyHz),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val sign = if (pitch.centsOffset >= 0f) "+" else ""
        Text(
          text = "${sign}${pitch.centsOffset.toInt()}¢",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          color = indicatorColor,
        )
      }
      val guidance = when {
        isInTune -> "Nada Pas! (In Tune)"
        pitch.centsOffset < -5f -> "Terlalu Rendah — Kencangkan senar ↑"
        else -> "Terlalu Tinggi — Kendurkan senar ↓"
      }
      Text(
        text = guidance,
        style = MaterialTheme.typography.bodyMedium,
        color = indicatorColor,
        fontWeight = FontWeight.SemiBold,
      )
    } else {
      Text(
        text = "--",
        style = MaterialTheme.typography.displayMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = "Petik satu senar gitar untuk menyetem",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
