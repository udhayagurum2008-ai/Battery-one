package com.batteryguard.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class BatteryStatusColors(
  val charging: Color,
  val chargingContainer: Color,
  val discharging: Color,
  val dischargingContainer: Color,
  val warm: Color,
  val warmContainer: Color,
  val hot: Color,
  val hotContainer: Color,
  val muted: Color,
  val mutedContainer: Color,
)

private val LightStatusColors = BatteryStatusColors(
  charging = StatusChargingLight,
  chargingContainer = StatusChargingContainerLight,
  discharging = StatusDischargingLight,
  dischargingContainer = StatusDischargingContainerLight,
  warm = StatusWarmLight,
  warmContainer = StatusWarmContainerLight,
  hot = StatusHotLight,
  hotContainer = StatusHotContainerLight,
  muted = StatusMutedLight,
  mutedContainer = StatusMutedContainerLight,
)

private val DarkStatusColors = BatteryStatusColors(
  charging = StatusChargingDark,
  chargingContainer = StatusChargingContainerDark,
  discharging = StatusDischargingDark,
  dischargingContainer = StatusDischargingContainerDark,
  warm = StatusWarmDark,
  warmContainer = StatusWarmContainerDark,
  hot = StatusHotDark,
  hotContainer = StatusHotContainerDark,
  muted = StatusMutedDark,
  mutedContainer = StatusMutedContainerDark,
)

val LocalBatteryStatusColors = staticCompositionLocalOf { LightStatusColors }

private val DarkColorScheme = darkColorScheme(
  primary = Emerald80,
  onPrimary = Emerald20,
  primaryContainer = EmeraldDarkContainer,
  onPrimaryContainer = Emerald90,
  secondary = SlateTeal80,
  onSecondary = SlateTeal10,
  secondaryContainer = SlateTealDarkContainer,
  onSecondaryContainer = SlateTeal90,
  background = DarkBackground,
  onBackground = DarkOnBackground,
  surface = DarkSurface,
  onSurface = DarkOnSurface,
  surfaceVariant = DarkSurfaceVariant,
  onSurfaceVariant = DarkOnSurfaceVariant,
  outline = DarkOutline,
  outlineVariant = DarkOutlineVariant,
  error = StatusHotDark,
  onError = Color(0xFF4A0E0E),
  errorContainer = StatusHotContainerDark,
  onErrorContainer = Color(0xFFFFDADA),
)

private val LightColorScheme = lightColorScheme(
  primary = Emerald40,
  onPrimary = Color.White,
  primaryContainer = Emerald90,
  onPrimaryContainer = Emerald10,
  secondary = SlateTeal40,
  onSecondary = Color.White,
  secondaryContainer = SlateTeal90,
  onSecondaryContainer = SlateTeal10,
  background = LightBackground,
  onBackground = LightOnBackground,
  surface = LightSurface,
  onSurface = LightOnSurface,
  surfaceVariant = LightSurfaceVariant,
  onSurfaceVariant = LightOnSurfaceVariant,
  outline = LightOutline,
  outlineVariant = LightOutlineVariant,
  error = StatusHotLight,
  onError = Color.White,
  errorContainer = StatusHotContainerLight,
  onErrorContainer = Color(0xFF410002),
)

private val AppShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(24.dp),
  extraLarge = RoundedCornerShape(32.dp),
)

object BatteryGuardTheme {
  val statusColors: BatteryStatusColors
    @Composable
    @ReadOnlyComposable
    get() = LocalBatteryStatusColors.current
}

@Composable
fun BatteryGuardTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
  val statusColors = if (darkTheme) DarkStatusColors else LightStatusColors

  CompositionLocalProvider(LocalBatteryStatusColors provides statusColors) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = Typography,
      shapes = AppShapes,
      content = content,
    )
  }
}
