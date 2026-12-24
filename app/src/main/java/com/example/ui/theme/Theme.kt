package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val TacticalDarkColorScheme = darkColorScheme(
  primary = FlameOrange,
  onPrimary = ObsidianBg,
  primaryContainer = FlameAmber,
  onPrimaryContainer = ObsidianBg,
  secondary = StormCyan,
  onSecondary = ObsidianBg,
  secondaryContainer = StormBlue,
  onSecondaryContainer = TextPrimary,
  tertiary = HeadshotGold,
  onTertiary = ObsidianBg,
  background = ObsidianBg,
  onBackground = TextPrimary,
  surface = SlateSurface,
  onSurface = TextPrimary,
  surfaceVariant = SlateElevated,
  onSurfaceVariant = TextSecondary,
  outline = SlateBorder,
  error = TacticalRed,
  onError = TextPrimary,
)

private val TacticalShapes = Shapes(
  small = RoundedCornerShape(6.dp),
  medium = RoundedCornerShape(10.dp),
  large = RoundedCornerShape(16.dp),
  extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun FireDropTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = TacticalDarkColorScheme,
    typography = Typography,
    shapes = TacticalShapes,
    content = content,
  )
}
