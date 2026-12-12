package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.audio.AppThemeMode
import com.example.audio.PitchNotation
import com.example.audio.SensitivityLevel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "petikchord_prefs")

data class UserSettings(
  val a4ReferenceHz: Float = 440f,
  val sensitivity: SensitivityLevel = SensitivityLevel.MEDIUM,
  val notation: PitchNotation = PitchNotation.SHARP,
  val themeMode: AppThemeMode = AppThemeMode.DARK_STUDIO,
)

class UserSettingsRepository(private val context: Context) {
  private object Keys {
    val A4_REFERENCE_HZ = floatPreferencesKey("a4_reference_hz")
    val SENSITIVITY = stringPreferencesKey("sensitivity")
    val NOTATION = stringPreferencesKey("notation")
    val THEME_MODE = stringPreferencesKey("theme_mode")
  }

  val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
    val a4 = (prefs[Keys.A4_REFERENCE_HZ] ?: 440f).coerceIn(432f, 446f)
    val sensitivity = prefs[Keys.SENSITIVITY]?.let { name ->
      SensitivityLevel.entries.find { it.name == name }
    } ?: SensitivityLevel.MEDIUM
    val notation = prefs[Keys.NOTATION]?.let { name ->
      PitchNotation.entries.find { it.name == name }
    } ?: PitchNotation.SHARP
    val themeMode = prefs[Keys.THEME_MODE]?.let { name ->
      AppThemeMode.entries.find { it.name == name }
    } ?: AppThemeMode.DARK_STUDIO

    UserSettings(
      a4ReferenceHz = a4,
      sensitivity = sensitivity,
      notation = notation,
      themeMode = themeMode,
    )
  }

  suspend fun setA4Reference(hz: Float) {
    context.dataStore.edit { it[Keys.A4_REFERENCE_HZ] = hz.coerceIn(432f, 446f) }
  }

  suspend fun setSensitivity(level: SensitivityLevel) {
    context.dataStore.edit { it[Keys.SENSITIVITY] = level.name }
  }

  suspend fun setNotation(notation: PitchNotation) {
    context.dataStore.edit { it[Keys.NOTATION] = notation.name }
  }

  suspend fun setThemeMode(mode: AppThemeMode) {
    context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
  }
}
