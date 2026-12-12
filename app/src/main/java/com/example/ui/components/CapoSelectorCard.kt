package com.example.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.CapoHelper
import com.example.audio.CapoRecommendation

@Composable
fun CapoSelectorCard(
  capoFret: Int,
  onSelectCapo: (Int) -> Unit,
  recommendation: CapoRecommendation? = null,
  compact: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val frets = (0..CapoHelper.MAX_CAPO_FRET).toList()

  Surface(
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    modifier = modifier
      .fillMaxWidth()
      .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp)),
  ) {
    Column(
      modifier = Modifier.padding(
        horizontal = 16.dp,
        vertical = if (compact) 12.dp else 14.dp,
      ),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Tune,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "Capo (Dasar Chord Gitar)",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }

        Surface(
          color = if (capoFret > 0) {
            MaterialTheme.colorScheme.primaryContainer
          } else {
            MaterialTheme.colorScheme.surfaceVariant
          },
          shape = RoundedCornerShape(50),
        ) {
          Text(
            text = if (capoFret == 0) "Tanpa Capo" else "Capo Fret $capoFret",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (capoFret > 0) {
              MaterialTheme.colorScheme.onPrimaryContainer
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      if (!compact) {
        Text(
          text = if (capoFret == 0) {
            "Pilih posisi fret capo untuk mengubah bentuk jari ke chord dasar yang lebih mudah dimainkan."
          } else {
            "Pasang capo di fret $capoFret. Diagram dan nama chord disesuaikan ke bentuk jari dasar relatif dari capo."
          },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      if (recommendation != null && recommendation.recommendedFret > 0) {
        val isApplied = capoFret == recommendation.recommendedFret
        AssistChip(
          onClick = { onSelectCapo(recommendation.recommendedFret) },
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.AutoAwesome,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
          },
          label = {
            Text(
              text = if (isApplied) {
                "Saran aktif: Capo Fret ${recommendation.recommendedFret} (Dasar ${recommendation.baseKeyLabel} • ${recommendation.openChordPercent}% open)"
              } else {
                "Saran Capo: Fret ${recommendation.recommendedFret} (Dasar ${recommendation.baseKeyLabel} • ${recommendation.openChordPercent}% mudah)"
              },
              style = MaterialTheme.typography.labelMedium,
            )
          },
          colors = AssistChipDefaults.assistChipColors(
            containerColor = if (isApplied) {
              MaterialTheme.colorScheme.tertiaryContainer
            } else {
              MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
            },
          ),
          modifier = Modifier.testTag("capo_recommendation_chip"),
        )
      }

      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 2.dp),
      ) {
        items(frets, key = { it }) { fret ->
          FilterChip(
            selected = capoFret == fret,
            onClick = { onSelectCapo(fret) },
            label = {
              Text(if (fret == 0) "Tanpa" else "Fret $fret")
            },
            modifier = Modifier.testTag("capo_fret_chip_$fret"),
          )
        }
      }
    }
  }
}
