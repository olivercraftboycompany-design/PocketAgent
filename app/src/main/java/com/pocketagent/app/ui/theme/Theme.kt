package com.pocketagent.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val SurfaceDeep = Color(0xFF07090F)
val SurfaceCard = Color(0xFF101522)
val SurfaceElevated = Color(0xFF171E30)
val AccentBlue = Color(0xFF4F8CFF)
val AccentViolet = Color(0xFF8B5CF6)
val AccentCyan = Color(0xFF22D3EE)
val TextPrimary = Color(0xFFF3F6FC)
val TextSecondary = Color(0xFF9AA7C0)
val StatusGreen = Color(0xFF34D399)
val StatusAmber = Color(0xFFFBBF24)
val StatusRed = Color(0xFFF87171)

private val PocketAgentDarkColors = darkColorScheme(
    primary = AccentBlue,
    secondary = AccentViolet,
    tertiary = AccentCyan,
    background = SurfaceDeep,
    surface = SurfaceCard,
    surfaceVariant = SurfaceElevated,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = SurfaceDeep,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextSecondary
)

@Composable
fun PocketAgentTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PocketAgentDarkColors,
        content = content
    )
}
