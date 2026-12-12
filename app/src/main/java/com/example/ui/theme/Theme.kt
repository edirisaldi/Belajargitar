package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.example.audio.AppThemeMode

private val DarkStudioColorScheme = darkColorScheme(
  primary = AmberGold,
  onPrimary = StudioEbony,
  primaryContainer = AmberDeep,
  onPrimaryContainer = AmberGlow,
  secondary = CopperAccent,
  onSecondary = StudioEbony,
  secondaryContainer = CopperContainer,
  onSecondaryContainer = AmberGlow,
  tertiary = TunerEmerald,
  onTertiary = StudioEbony,
  tertiaryContainer = TunerEmeraldContainer,
  onTertiaryContainer = TunerEmerald,
  background = StudioEbony,
  onBackground = SpruceCream,
  surface = StudioMahogany,
  onSurface = SpruceCream,
  surfaceVariant = StudioRosewood,
  onSurfaceVariant = WarmAsh,
  outline = StudioCedarBorder,
  outlineVariant = StudioRosewood,
  error = TunerCoral,
  onError = StudioEbony,
)

private val LightParchmentColorScheme = lightColorScheme(
  primary = AmberBurnished,
  onPrimary = ParchmentSurface,
  primaryContainer = AmberLightContainer,
  onPrimaryContainer = AmberDarkInk,
  secondary = CopperAccent,
  onSecondary = ParchmentSurface,
  secondaryContainer = AmberLightContainer,
  onSecondaryContainer = AmberDarkInk,
  tertiary = TunerEmeraldDark,
  onTertiary = ParchmentSurface,
  background = ParchmentBg,
  onBackground = EspressoInk,
  surface = ParchmentSurface,
  onSurface = EspressoInk,
  surfaceVariant = ParchmentVariant,
  onSurfaceVariant = EspressoMuted,
  outline = ParchmentBorder,
  outlineVariant = ParchmentVariant,
  error = TunerCoral,
  onError = ParchmentSurface,
)

val AppShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(24.dp),
  extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun PetikChordTheme(
  themeMode: AppThemeMode = AppThemeMode.DARK_STUDIO,
  content: @Composable () -> Unit,
) {
  val useDark = when (themeMode) {
    AppThemeMode.DARK_STUDIO -> true
    AppThemeMode.LIGHT_PARCHMENT -> false
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
  }

  val colorScheme = if (useDark) DarkStudioColorScheme else LightParchmentColorScheme

  MaterialTheme(
    colorScheme = colorScheme,
    typography = AppTypography,
    shapes = AppShapes,
    content = content,
  )
}
