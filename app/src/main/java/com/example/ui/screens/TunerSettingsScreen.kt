package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.AppThemeMode
import com.example.audio.PitchNotation
import com.example.audio.SensitivityLevel
import com.example.data.GuitarChordCatalog
import com.example.ui.MainUiState
import com.example.ui.components.TunerGauge
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TunerSettingsScreen(
  state: MainUiState,
  onRequestMicAndStart: () -> Unit,
  onToggleListening: () -> Unit,
  onPlayReferenceString: (Int, Float) -> Unit,
  onA4Change: (Float) -> Unit,
  onSensitivityChange: (SensitivityLevel) -> Unit,
  onNotationChange: (PitchNotation) -> Unit,
  onThemeModeChange: (AppThemeMode) -> Unit,
  onSimpleChordsOnlyChange: (Boolean) -> Unit,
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
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "Stempel Gitar & Pengaturan",
          style = MaterialTheme.typography.headlineLarge,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text = "Pastikan senar gitar tepat nada agar deteksi chord semakin akurat.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      // Guitar Tuner Card
      Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
          .fillMaxWidth()
          .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(24.dp)),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Tuner Kromatik",
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "Standar: E A D G B e",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          TunerGauge(pitch = state.tunerPitch)

          Button(
            onClick = {
              if (state.hasMicPermission) onToggleListening() else onRequestMicAndStart()
            },
            modifier = Modifier
              .fillMaxWidth()
              .height(52.dp)
              .testTag("tuner_listen_button"),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = if (state.isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
              contentColor = if (state.isListening) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary,
            ),
          ) {
            Icon(
              imageVector = if (state.isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
              contentDescription = null,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = if (state.isListening) "Hentikan Tuner" else "Aktifkan Tuner",
              style = MaterialTheme.typography.labelLarge,
            )
          }

          Text(
            text = "Nada Referensi Senar (Ketuk untuk mendengar)",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            GuitarChordCatalog.standardGuitarStrings.forEachIndexed { index, (label, hz) ->
              val isActiveDetected = state.tunerPitch?.nearestGuitarStringIndex == index
              val isPlayingRef = state.playingTunerStringIndex == index
              OutlinedButton(
                onClick = { onPlayReferenceString(index, hz) },
                modifier = Modifier
                  .height(48.dp)
                  .testTag("tuner_string_btn_$index"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                  containerColor = when {
                    isPlayingRef -> MaterialTheme.colorScheme.primaryContainer
                    isActiveDetected -> MaterialTheme.colorScheme.tertiaryContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                  },
                ),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                  contentDescription = "Putar nada $label",
                  modifier = Modifier.padding(end = 4.dp),
                )
                Text(
                  text = label.substringBefore(" "),
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          }
        }
      }

      // Detection & App Settings Card
      Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
          .fillMaxWidth()
          .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(24.dp)),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
          Text(
            text = "Kalibrasi & Preferensi",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )

          // A4 Calibration
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Referensi Nada A4: ${state.settings.a4ReferenceHz.roundToInt()} Hz",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              if (state.settings.a4ReferenceHz.roundToInt() != 440) {
                TextButton(onClick = { onA4Change(440f) }) {
                  Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Reset ke 440 Hz",
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("440 Hz")
                }
              }
            }
            Slider(
              value = state.settings.a4ReferenceHz,
              onValueChange = { onA4Change(it.roundToInt().toFloat()) },
              valueRange = 432f..446f,
              steps = 13,
              modifier = Modifier.testTag("a4_slider"),
            )
          }

          // Sensitivity
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Sensitivitas Mikrofon",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              SensitivityLevel.entries.forEach { level ->
                FilterChip(
                  selected = state.settings.sensitivity == level,
                  onClick = { onSensitivityChange(level) },
                  label = { Text(level.label) },
                  modifier = Modifier.testTag("sensitivity_${level.name.lowercase()}"),
                )
              }
            }
          }

          // Chord Complexity Level
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Tingkat Chord",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(
                selected = state.settings.simpleChordsOnly,
                onClick = { onSimpleChordsOnlyChange(true) },
                label = { Text("Pemula (Mayor & Minor)") },
                modifier = Modifier.testTag("settings_simple_chords_chip"),
              )
              FilterChip(
                selected = !state.settings.simpleChordsOnly,
                onClick = { onSimpleChordsOnlyChange(false) },
                label = { Text("Lengkap (Lanjutan)") },
                modifier = Modifier.testTag("settings_advanced_chords_chip"),
              )
            }
          }

          // Pitch Notation
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Notasi Enharmonik",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              PitchNotation.entries.forEach { notation ->
                FilterChip(
                  selected = state.settings.notation == notation,
                  onClick = { onNotationChange(notation) },
                  label = { Text(notation.labelId) },
                  modifier = Modifier.testTag("notation_${notation.name.lowercase()}"),
                )
              }
            }
          }

          // Theme Mode
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Tema Tampilan",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              AppThemeMode.entries.forEach { mode ->
                FilterChip(
                  selected = state.settings.themeMode == mode,
                  onClick = { onThemeModeChange(mode) },
                  label = { Text(mode.label) },
                  modifier = Modifier.testTag("theme_${mode.name.lowercase()}"),
                )
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
    }
  }
}
