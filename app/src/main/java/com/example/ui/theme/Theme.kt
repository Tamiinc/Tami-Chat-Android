package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val TamiDarkColorScheme =
  darkColorScheme(
    primary = NeonCyan,
    onPrimary = CosmicBlack,
    primaryContainer = DeepCyanContainer,
    onPrimaryContainer = SoftIce,
    secondary = ElectricIndigo,
    onSecondary = SoftIce,
    background = CosmicBlack,
    onBackground = SoftIce,
    surface = DeepNavy,
    onSurface = SoftIce,
    surfaceVariant = GlassSurface,
    onSurfaceVariant = MutedSlate,
    outline = GlassOutline,
    error = CoralAlert,
    onError = CosmicBlack,
  )

@Composable
fun TamiChatTheme(content: @Composable () -> Unit) {
  MaterialTheme(colorScheme = TamiDarkColorScheme, typography = Typography, content = content)
}
