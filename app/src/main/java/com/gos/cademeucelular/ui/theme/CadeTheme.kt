package com.gos.cademeucelular.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDeep = Color(0xFF0A0F1C)
val BgCard = Color(0xFF111827)
val BgCardElevated = Color(0xFF1E293B)
val BorderSubtle = Color(0xFF263348)
val EmeraldPrimary = Color(0xFF10B981)
val CyanAccent = Color(0xFF22D3EE)
val CrimsonAlert = Color(0xFFEF4444)
val AmberWarn = Color(0xFFF59E0B)
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)

private val CadeDarkScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color(0xFF042F2E),
    secondary = CyanAccent,
    onSecondary = Color(0xFF083344),
    tertiary = AmberWarn,
    error = CrimsonAlert,
    onError = Color.White,
    background = BgDeep,
    onBackground = TextPrimary,
    surface = BgCard,
    onSurface = TextPrimary,
    surfaceVariant = BgCardElevated,
    onSurfaceVariant = TextSecondary,
    outline = BorderSubtle,
)

@Composable
fun CadeMeuCelularTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CadeDarkScheme,
        content = content,
    )
}
