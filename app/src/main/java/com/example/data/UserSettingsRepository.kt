package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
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
  val capoFret: Int = 0,
  val simpleChordsOnly: Boolean = true,
)

class UserSettingsRepository(private val context: Context) {
  private object Keys {
    val A4_REFERENCE_HZ = floatPreferencesKey("a4_reference_hz")
    val SENSITIVITY = stringPreferencesKey("sensitivity")
    val NOTATION = stringPreferencesKey("notation")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val CAPO_FRET = intPreferencesKey("capo_fret")
    val SIMPLE_CHORDS_ONLY = booleanPreferencesKey("simple_chords_only")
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
    val capoFret = (prefs[Keys.CAPO_FRET] ?: 0).coerceIn(0, com.example.audio.CapoHelper.MAX_CAPO_FRET)
    val simpleChordsOnly = prefs[Keys.SIMPLE_CHORDS_ONLY] ?: true

    UserSettings(
      a4ReferenceHz = a4,
      sensitivity = sensitivity,
      notation = notation,
      themeMode = themeMode,
      capoFret = capoFret,
      simpleChordsOnly = simpleChordsOnly,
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

  suspend fun setCapoFret(fret: Int) {
    context.dataStore.edit {
      it[Keys.CAPO_FRET] = fret.coerceIn(0, com.example.audio.CapoHelper.MAX_CAPO_FRET)
    }
  }

  suspend fun setSimpleChordsOnly(simpleOnly: Boolean) {
    context.dataStore.edit { it[Keys.SIMPLE_CHORDS_ONLY] = simpleOnly }
  }
}
