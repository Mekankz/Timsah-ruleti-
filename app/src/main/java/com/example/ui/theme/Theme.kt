package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val NoelDarkColorScheme = darkColorScheme(
  primary = CranberryRed,
  onPrimary = SoftCream,
  secondary = WarmGold,
  onSecondary = MidnightBg,
  tertiary = PineGreen,
  onTertiary = MidnightBg,
  background = MidnightBg,
  onBackground = SoftCream,
  surface = GlassSurface,
  onSurface = SoftCream,
  surfaceVariant = GlassSurfaceElevated,
  onSurfaceVariant = MutedSand,
  outline = BorderGold
)

@Composable
fun TimsahRuletiTheme(
  content: @Composable () -> Unit
) {
  MaterialTheme(
    colorScheme = NoelDarkColorScheme,
    typography = AppTypography,
    content = content
  )
}
